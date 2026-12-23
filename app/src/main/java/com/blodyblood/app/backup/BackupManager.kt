package com.blodyblood.app.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.blodyblood.app.data.local.BlodyDatabase
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.widget.WidgetDisclosureStore
import com.blodyblood.app.widget.WidgetRefresh
import com.blodyblood.app.domain.normalizeMemberName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class BackupExportSummary(
    val memberCount: Int,
    val recordCount: Int,
    val reminderCount: Int,
)

sealed interface RestoreCommitResult {
    data class Succeeded(
        val addedMembers: Int,
        val addedRecords: Int,
        val addedReminders: Int,
        val appliedSettings: Boolean,
    ) : RestoreCommitResult

    data class DataChanged(val updatedPlan: RestoreVerificationPlan) : RestoreCommitResult

    data class PartialSettingsFailed(
        val addedMembers: Int,
        val addedRecords: Int,
        val addedReminders: Int,
        val pendingBatch: SettingsRestoreBatch,
    ) : RestoreCommitResult
}

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: BlodyDatabase,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
) {
    fun buildDefaultFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(FILE_TIMESTAMP_FORMATTER)
        return "控糖伙伴_backup_$stamp.json"
    }

    suspend fun exportEncryptedBackup(
        targetUri: Uri,
        password: CharArray,
    ): BackupExportSummary = withContext(Dispatchers.IO) {
        val passwordCopy = password.copyOf()
        var plaintext: ByteArray? = null
        try {
            familyMemberRepository.ensureDefaultMember()
            val (members, records, reminders) = database.withTransaction {
                Triple(
                    database.familyMemberDao().getAllSnapshot(),
                    database.glucoseRecordDao().getAllSnapshot(),
                    database.reminderDao().getAllSnapshot()
                        .filter { it.type != ReminderType.POST_MEAL_TIMER },
                )
            }
            val unit = settingsRepository.getUnit()
            val memberNameById = members.associate { it.id to normalizeMemberName(it.name) }
            val backupMembers = members.map { member ->
                val targets = settingsRepository.getTargetsForMember(member.id)
                BackupMemberEntry(
                    name = normalizeMemberName(member.name),
                    avatarColorIndex = member.avatarColorIndex,
                    fastingLower = targets.fastingLower,
                    fastingUpper = targets.fastingUpper,
                    postMealLower = targets.postMealLower,
                    postMealUpper = targets.postMealUpper,
                    createdAt = member.createdAt,
                    updatedAt = member.updatedAt,
                )
            }
            val backupRecords = records.mapNotNull { r ->
                val memberName = memberNameById[r.memberId] ?: return@mapNotNull null
                BackupRecordEntry(
                    memberName = memberName,
                    valueMmol = r.valueMmol,
                    period = r.period,
                    measuredAt = r.measuredAt,
                    tagsJson = r.tagsJson,
                    mealTag = r.mealTag,
                    note = r.note,
                    source = r.source,
                    createdAt = r.createdAt,
                    updatedAt = r.updatedAt,
                )
            }
            val backupReminders = reminders.mapNotNull { rem ->
                val memberName = memberNameById[rem.memberId] ?: return@mapNotNull null
                BackupReminderEntry(
                    memberName = memberName,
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
            }

            val payload = BackupPayload(
                version = BackupPayload.PAYLOAD_VERSION_V2,
                createdAt = System.currentTimeMillis(),
                unit = unit,
                legacySettings = null,
                members = backupMembers,
                records = backupRecords,
                reminders = backupReminders,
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
                memberCount = payload.members.size,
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
        val activeMember = familyMemberRepository.ensureDefaultMember()
        var changedPlan: RestoreVerificationPlan? = null
        var insertedMembersCount = 0
        var insertedRecordsCount = 0
        var insertedRemindersCount = 0
        val memberIdByName = LinkedHashMap<String, Long>()
        val newlyCreatedMemberIds = LinkedHashSet<Long>()
        var resolvedV1TargetId: Long? = null

        database.withTransaction {
            val currentMembers = database.familyMemberDao().getAllSnapshot()
            val currentRecords = database.glucoseRecordDao().getAllSnapshot()
            val currentReminders = database.reminderDao().getAllSnapshot()
                .filter { it.type != ReminderType.POST_MEAL_TIMER }

            val currentMembersFp = BackupMergePlanner.buildMembersFingerprint(currentMembers)
            val currentRecordFp = BackupMergePlanner.buildRecordFingerprint(currentRecords)
            val currentReminderFp = BackupMergePlanner.buildReminderFingerprint(currentReminders)

            val v1TargetChanged = expectedPlan.payload.isLegacyV1 &&
                expectedPlan.targetMemberIdForV1 != activeMember.id

            if (v1TargetChanged ||
                currentMembersFp != expectedPlan.localMembersFingerprint ||
                currentRecordFp != expectedPlan.localRecordFingerprint ||
                currentReminderFp != expectedPlan.localReminderFingerprint
            ) {
                changedPlan = BackupMergePlanner.computePlan(
                    payload = expectedPlan.payload,
                    localMembers = currentMembers,
                    activeMember = activeMember,
                    localRecords = currentRecords,
                    localReminders = currentReminders,
                )
                return@withTransaction
            }

            if (expectedPlan.payload.isLegacyV1) {
                val targetId = activeMember.id
                resolvedV1TargetId = targetId
                if (expectedPlan.newRecords.isNotEmpty()) {
                    database.glucoseRecordDao().insertAll(
                        expectedPlan.newRecords.map { it.toNewEntity(targetId) },
                    )
                    insertedRecordsCount = expectedPlan.newRecords.size
                }
                if (expectedPlan.newReminders.isNotEmpty()) {
                    database.reminderDao().insertAll(
                        expectedPlan.newReminders.map { it.toDisabledNewEntity(targetId) },
                    )
                    insertedRemindersCount = expectedPlan.newReminders.size
                }
            } else {
                currentMembers.forEach { member ->
                    memberIdByName[normalizeMemberName(member.name)] = member.id
                }
                for (newMember in expectedPlan.newMembers) {
                    val newId = database.familyMemberDao().insert(newMember.toNewEntity())
                    val normalized = normalizeMemberName(newMember.name)
                    memberIdByName[normalized] = newId
                    newlyCreatedMemberIds.add(newId)
                    insertedMembersCount++
                }
                if (expectedPlan.newRecords.isNotEmpty()) {
                    val entities = expectedPlan.newRecords.map { entry ->
                        val normalized = normalizeMemberName(entry.memberName.orEmpty())
                        val memberId = memberIdByName[normalized]
                            ?: throw IllegalStateException("找不到记录所属成员：$normalized")
                        entry.toNewEntity(memberId)
                    }
                    database.glucoseRecordDao().insertAll(entities)
                    insertedRecordsCount = entities.size
                }
                if (expectedPlan.newReminders.isNotEmpty()) {
                    val entities = expectedPlan.newReminders.map { entry ->
                        val normalized = normalizeMemberName(entry.memberName.orEmpty())
                        val memberId = memberIdByName[normalized]
                            ?: throw IllegalStateException("找不到提醒所属成员：$normalized")
                        entry.toDisabledNewEntity(memberId)
                    }
                    database.reminderDao().insertAll(entities)
                    insertedRemindersCount = entities.size
                }
            }
        }

        if (insertedRecordsCount > 0 || insertedMembersCount > 0) {
            WidgetDisclosureStore.clearAll(context)
            WidgetRefresh.request(context)
        }

        val updated = changedPlan
        if (updated != null) {
            return@withContext RestoreCommitResult.DataChanged(updated)
        }

        val settingsBatch = BackupMergePlanner.buildSettingsRestoreBatch(
            payload = expectedPlan.payload,
            memberIdByNormalizedName = memberIdByName,
            newlyCreatedMemberIds = newlyCreatedMemberIds,
            targetMemberIdForV1 = resolvedV1TargetId,
            restoreSettingsChecked = restoreSettings,
        )

        if (settingsBatch.isEmpty) {
            familyMemberRepository.ensureDefaultMember()
            return@withContext RestoreCommitResult.Succeeded(
                addedMembers = insertedMembersCount,
                addedRecords = insertedRecordsCount,
                addedReminders = insertedRemindersCount,
                appliedSettings = false,
            )
        }

        return@withContext try {
            settingsRepository.applyMemberTargetsBatch(
                memberTargets = settingsBatch.memberTargets,
                unit = settingsBatch.unit,
            )
            familyMemberRepository.ensureDefaultMember()
            RestoreCommitResult.Succeeded(
                addedMembers = insertedMembersCount,
                addedRecords = insertedRecordsCount,
                addedReminders = insertedRemindersCount,
                appliedSettings = restoreSettings,
            )
        } catch (_: Exception) {
            RestoreCommitResult.PartialSettingsFailed(
                addedMembers = insertedMembersCount,
                addedRecords = insertedRecordsCount,
                addedReminders = insertedRemindersCount,
                pendingBatch = settingsBatch,
            )
        }
    }

    suspend fun retryRestoreSettings(batch: SettingsRestoreBatch) = withContext(Dispatchers.IO) {
        settingsRepository.applyMemberTargetsBatch(
            memberTargets = batch.memberTargets,
            unit = batch.unit,
        )
        familyMemberRepository.ensureDefaultMember()
    }

    private suspend fun buildRestorePlan(payload: BackupPayload): RestoreVerificationPlan {
        val activeMember = familyMemberRepository.ensureDefaultMember()
        val (localMembers, localRecords, localReminders) = database.withTransaction {
            Triple(
                database.familyMemberDao().getAllSnapshot(),
                database.glucoseRecordDao().getAllSnapshot(),
                database.reminderDao().getAllSnapshot()
                    .filter { it.type != ReminderType.POST_MEAL_TIMER },
            )
        }
        return BackupMergePlanner.computePlan(
            payload = payload,
            localMembers = localMembers,
            activeMember = activeMember,
            localRecords = localRecords,
            localReminders = localReminders,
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

    companion object {
        private val FILE_TIMESTAMP_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
    }
}
