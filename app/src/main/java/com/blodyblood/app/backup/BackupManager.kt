package com.blodyblood.app.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.blodyblood.app.data.local.BlodyDatabase
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordSource
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderSound
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class RecordContentKey(
    val valueMmolBits: Long,
    val period: Period,
    val measuredAt: Long,
    val tagsJson: String,
    val note: String,
    val source: RecordSource,
)

data class ReminderRuleKey(
    val type: ReminderType,
    val title: String,
    val hour: Int,
    val minute: Int,
    val repeatMask: Int,
    val dose: String?,
    val normalizedSound: String,
    val vibrate: Boolean,
    val medicineName: String?,
    val period: Period?,
)

data class RestoreVerificationPlan(
    val payload: BackupPayload,
    val totalRecordsInBackup: Int,
    val existingRecordsCount: Int,
    val newRecords: List<BackupRecordEntry>,
    val totalRemindersInBackup: Int,
    val newReminders: List<BackupReminderEntry>,
    val localRecordFingerprint: Map<RecordContentKey, Int>,
    val localReminderFingerprint: Map<ReminderRuleKey, Int>,
)

data class BackupExportSummary(
    val recordCount: Int,
    val reminderCount: Int,
)

sealed interface RestoreCommitResult {
    data class Succeeded(
        val addedRecords: Int,
        val addedReminders: Int,
        val appliedSettings: Boolean,
    ) : RestoreCommitResult

    data class DataChanged(val updatedPlan: RestoreVerificationPlan) : RestoreCommitResult

    data class PartialSettingsFailed(
        val addedRecords: Int,
        val addedReminders: Int,
        val targetSettings: UserSettings,
    ) : RestoreCommitResult
}

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: BlodyDatabase,
    private val settingsRepository: SettingsRepository,
) {
    fun buildDefaultFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(FILE_TIMESTAMP_FORMATTER)
        return "BlodyBlood_backup_$stamp.json"
    }

    suspend fun exportEncryptedBackup(
        targetUri: Uri,
        password: CharArray,
    ): BackupExportSummary = withContext(Dispatchers.IO) {
        val passwordCopy = password.copyOf()
        var plaintext: ByteArray? = null
        try {
            val (records, reminders) = database.withTransaction {
                database.glucoseRecordDao().getAllSnapshot() to
                    database.reminderDao().getAllSnapshot()
                        .filter { it.type != ReminderType.POST_MEAL_TIMER }
            }
            val settings = settingsRepository.settings.first()
            val payload = BackupPayload(
                version = BackupPayload.PAYLOAD_VERSION,
                createdAt = System.currentTimeMillis(),
                settings = settings,
                records = records.map { r ->
                    BackupRecordEntry(
                        valueMmol = r.valueMmol,
                        period = r.period,
                        measuredAt = r.measuredAt,
                        tagsJson = r.tagsJson,
                        note = r.note,
                        source = r.source,
                        createdAt = r.createdAt,
                        updatedAt = r.updatedAt,
                    )
                },
                reminders = reminders.map { rem ->
                    BackupReminderEntry(
                        type = rem.type,
                        title = rem.title,
                        hour = rem.hour,
                        minute = rem.minute,
                        repeatMask = rem.repeatMask,
                        dose = rem.dose,
                        ringtoneUri = rem.ringtoneUri,
                        vibrate = rem.vibrate,
                        createdAt = rem.createdAt,
                        medicineName = rem.medicineName,
                        period = rem.period,
                    )
                },
            )
            plaintext = BackupCodec.encode(payload)
            val encrypted = BackupCrypto.encrypt(plaintext, passwordCopy)

            val outputStream = context.contentResolver.openOutputStream(targetUri, "wt")
                ?: throw IOException("无法打开所选保存位置")
            outputStream.use { out ->
                out.write(encrypted)
                out.flush()
            }
            BackupExportSummary(
                recordCount = payload.records.size,
                reminderCount = payload.reminders.size,
            )
        } finally {
            passwordCopy.fill('\u0000')
            plaintext?.fill(0)
        }
    }

    suspend fun unlockAndPlanRestore(
        sourceUri: Uri,
        password: CharArray,
    ): RestoreVerificationPlan = withContext(Dispatchers.IO) {
        val passwordCopy = password.copyOf()
        var plaintext: ByteArray? = null
        try {
            val envelopeBytes = readUriBounded(sourceUri, BackupPayload.MAX_BACKUP_FILE_BYTES)
            plaintext = BackupCrypto.decrypt(envelopeBytes, passwordCopy)
            val payload = BackupCodec.decodeAndValidate(plaintext)
            buildRestorePlan(payload)
        } finally {
            passwordCopy.fill('\u0000')
            plaintext?.fill(0)
        }
    }

    suspend fun commitRestore(
        expectedPlan: RestoreVerificationPlan,
        restoreSettings: Boolean,
    ): RestoreCommitResult = withContext(Dispatchers.IO) {
        var changedPlan: RestoreVerificationPlan? = null
        var insertedRecordsCount = 0
        var insertedRemindersCount = 0

        database.withTransaction {
            val currentRecords = database.glucoseRecordDao().getAllSnapshot()
            val currentReminders = database.reminderDao().getAllSnapshot()
                .filter { it.type != ReminderType.POST_MEAL_TIMER }
            val currentRecordFp = buildRecordFingerprint(currentRecords)
            val currentReminderFp = buildReminderFingerprint(currentReminders)

            if (currentRecordFp != expectedPlan.localRecordFingerprint ||
                currentReminderFp != expectedPlan.localReminderFingerprint
            ) {
                changedPlan = computePlan(
                    payload = expectedPlan.payload,
                    localRecords = currentRecords,
                    localReminders = currentReminders,
                )
                return@withTransaction
            }

            if (expectedPlan.newRecords.isNotEmpty()) {
                database.glucoseRecordDao().insertAll(
                    expectedPlan.newRecords.map { it.toNewEntity() },
                )
                insertedRecordsCount = expectedPlan.newRecords.size
            }
            if (expectedPlan.newReminders.isNotEmpty()) {
                database.reminderDao().insertAll(
                    expectedPlan.newReminders.map { it.toDisabledNewEntity() },
                )
                insertedRemindersCount = expectedPlan.newReminders.size
            }
        }

        val updated = changedPlan
        if (updated != null) {
            return@withContext RestoreCommitResult.DataChanged(updated)
        }

        if (!restoreSettings) {
            return@withContext RestoreCommitResult.Succeeded(
                addedRecords = insertedRecordsCount,
                addedReminders = insertedRemindersCount,
                appliedSettings = false,
            )
        }

        val targetSettings = expectedPlan.payload.settings
        return@withContext try {
            settingsRepository.updateTargetsAndUnit(
                fastingLower = targetSettings.fastingLower,
                fastingUpper = targetSettings.fastingUpper,
                postMealLower = targetSettings.postMealLower,
                postMealUpper = targetSettings.postMealUpper,
                unit = targetSettings.unit,
            )
            RestoreCommitResult.Succeeded(
                addedRecords = insertedRecordsCount,
                addedReminders = insertedRemindersCount,
                appliedSettings = true,
            )
        } catch (_: Exception) {
            RestoreCommitResult.PartialSettingsFailed(
                addedRecords = insertedRecordsCount,
                addedReminders = insertedRemindersCount,
                targetSettings = targetSettings,
            )
        }
    }

    suspend fun retryRestoreSettings(settings: UserSettings) = withContext(Dispatchers.IO) {
        settingsRepository.updateTargetsAndUnit(
            fastingLower = settings.fastingLower,
            fastingUpper = settings.fastingUpper,
            postMealLower = settings.postMealLower,
            postMealUpper = settings.postMealUpper,
            unit = settings.unit,
        )
    }

    private suspend fun buildRestorePlan(payload: BackupPayload): RestoreVerificationPlan {
        val (localRecords, localReminders) = database.withTransaction {
            database.glucoseRecordDao().getAllSnapshot() to
                database.reminderDao().getAllSnapshot()
                    .filter { it.type != ReminderType.POST_MEAL_TIMER }
        }
        return computePlan(payload, localRecords, localReminders)
    }

    private fun computePlan(
        payload: BackupPayload,
        localRecords: List<GlucoseRecord>,
        localReminders: List<Reminder>,
    ): RestoreVerificationPlan {
        val localRecordFp = buildRecordFingerprint(localRecords)
        val remainingLocalRecords = localRecordFp.toMutableMap()
        var existingCount = 0
        val newRecords = mutableListOf<BackupRecordEntry>()
        for (entry in payload.records) {
            val key = entry.toContentKey()
            val available = remainingLocalRecords[key] ?: 0
            if (available > 0) {
                existingCount++
                if (available == 1) remainingLocalRecords.remove(key) else remainingLocalRecords[key] = available - 1
            } else {
                newRecords.add(entry)
            }
        }

        val localReminderFp = buildReminderFingerprint(localReminders)
        val remainingLocalReminders = localReminderFp.toMutableMap()
        val newReminders = mutableListOf<BackupReminderEntry>()
        for (entry in payload.reminders) {
            val key = entry.toRuleKey()
            val available = remainingLocalReminders[key] ?: 0
            if (available > 0) {
                if (available == 1) remainingLocalReminders.remove(key) else remainingLocalReminders[key] = available - 1
            } else {
                newReminders.add(entry)
            }
        }

        return RestoreVerificationPlan(
            payload = payload,
            totalRecordsInBackup = payload.records.size,
            existingRecordsCount = existingCount,
            newRecords = newRecords,
            totalRemindersInBackup = payload.reminders.size,
            newReminders = newReminders,
            localRecordFingerprint = localRecordFp,
            localReminderFingerprint = localReminderFp,
        )
    }

    private fun readUriBounded(uri: Uri, maxBytes: Int): ByteArray {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("无法读取所选文件")
        inputStream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw BackupFormatException("备份文件过大，已拒绝读取")
                }
                output.write(buffer, 0, read)
            }
            if (total == 0) {
                throw BackupFormatException("所选文件为空")
            }
            return output.toByteArray()
        }
    }

    private fun buildRecordFingerprint(records: List<GlucoseRecord>): Map<RecordContentKey, Int> {
        val counts = HashMap<RecordContentKey, Int>(records.size)
        for (r in records) {
            val key = r.toContentKey()
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    private fun buildReminderFingerprint(reminders: List<Reminder>): Map<ReminderRuleKey, Int> {
        val counts = HashMap<ReminderRuleKey, Int>(reminders.size)
        for (r in reminders) {
            val key = r.toRuleKey()
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    private fun GlucoseRecord.toContentKey(): RecordContentKey = RecordContentKey(
        valueMmolBits = normalizeDoubleBits(valueMmol),
        period = period,
        measuredAt = measuredAt,
        tagsJson = tagsJson,
        note = note,
        source = source,
    )

    private fun BackupRecordEntry.toContentKey(): RecordContentKey = RecordContentKey(
        valueMmolBits = normalizeDoubleBits(valueMmol),
        period = period,
        measuredAt = measuredAt,
        tagsJson = tagsJson,
        note = note,
        source = source,
    )

    private fun Reminder.toRuleKey(): ReminderRuleKey = ReminderRuleKey(
        type = type,
        title = title,
        hour = hour,
        minute = minute,
        repeatMask = repeatMask,
        dose = dose?.takeIf { it.isNotEmpty() },
        normalizedSound = if (ringtoneUri == ReminderSound.SILENT) ReminderSound.SILENT else ReminderSound.DEFAULT,
        vibrate = vibrate,
        medicineName = medicineName?.takeIf { it.isNotEmpty() },
        period = period,
    )

    private fun BackupReminderEntry.toRuleKey(): ReminderRuleKey = ReminderRuleKey(
        type = type,
        title = title,
        hour = hour,
        minute = minute,
        repeatMask = repeatMask,
        dose = dose?.takeIf { it.isNotEmpty() },
        normalizedSound = if (ringtoneUri == ReminderSound.SILENT) ReminderSound.SILENT else ReminderSound.DEFAULT,
        vibrate = vibrate,
        medicineName = medicineName?.takeIf { it.isNotEmpty() },
        period = period,
    )

    private fun normalizeDoubleBits(value: Double): Long =
        (if (value == 0.0) 0.0 else value).toBits()

    companion object {
        private val FILE_TIMESTAMP_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
    }
}
