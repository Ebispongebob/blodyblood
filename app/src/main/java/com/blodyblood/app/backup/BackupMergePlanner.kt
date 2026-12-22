package com.blodyblood.app.backup

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordSource
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderSound
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.MemberTargets
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.normalizeMemberName
import com.blodyblood.app.domain.validateMemberName
import com.blodyblood.app.domain.validateTargetValues

data class RecordContentKey(
    val memberId: Long,
    val valueMmolBits: Long,
    val period: Period,
    val measuredAt: Long,
    val tagsJson: String,
    val mealTag: MealTag?,
    val note: String,
    val source: RecordSource,
)

data class ReminderRuleKey(
    val memberId: Long,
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

data class MemberSnapshotKey(
    val id: Long,
    val name: String,
)

data class RestoreVerificationPlan(
    val payload: BackupPayload,
    val targetMemberIdForV1: Long?,
    val targetMemberNameForV1: String?,
    val totalMembersInBackup: Int,
    val newMembers: List<BackupMemberEntry>,
    val matchedMembersCount: Int,
    val totalRecordsInBackup: Int,
    val existingRecordsCount: Int,
    val newRecords: List<BackupRecordEntry>,
    val totalRemindersInBackup: Int,
    val newReminders: List<BackupReminderEntry>,
    val localMembersFingerprint: List<MemberSnapshotKey>,
    val localRecordFingerprint: Map<RecordContentKey, Int>,
    val localReminderFingerprint: Map<ReminderRuleKey, Int>,
)

data class SettingsRestoreBatch(
    val memberTargets: Map<Long, MemberTargets>,
    val unit: GlucoseUnit?,
) {
    val isEmpty: Boolean
        get() = memberTargets.isEmpty() && unit == null
}

object BackupMergePlanner {

    fun validatePayloadSemantics(payload: BackupPayload): String? {
        if (payload.version != BackupPayload.PAYLOAD_VERSION_V1 &&
            payload.version != BackupPayload.PAYLOAD_VERSION_V2
        ) {
            return "不支持的备份内容版本（v${payload.version}）"
        }
        if (payload.createdAt <= 0L) {
            return "备份创建时间无效"
        }
        if (payload.records.size > BackupPayload.MAX_RECORDS) {
            return "备份血糖记录数量超过上限（最多 ${BackupPayload.MAX_RECORDS} 条）"
        }
        if (payload.reminders.size > BackupPayload.MAX_REMINDERS) {
            return "备份定时提醒数量超过上限（最多 ${BackupPayload.MAX_REMINDERS} 条）"
        }
        if (payload.isLegacyV1) {
            val s = payload.legacySettings ?: return "备份缺少控糖目标与单位设置"
            val err = validateTargetValues(s.fastingLower, s.fastingUpper, s.postMealLower, s.postMealUpper)
            if (err != null) return "备份中的控糖目标无效：${err.message}"
            return null
        }

        if (payload.members.isEmpty() || payload.members.size > FamilyMemberLimits.MAX_MEMBERS) {
            return "备份家庭成员数量无效（须为 1–${FamilyMemberLimits.MAX_MEMBERS} 位）"
        }
        val seenNames = LinkedHashSet<String>()
        payload.members.forEachIndexed { idx, member ->
            val nameErr = validateMemberName(member.name, seenNames)
            if (nameErr != null) {
                return "第 ${idx + 1} 位家庭成员姓名无效：$nameErr"
            }
            if (member.avatarColorIndex !in 0 until FamilyMemberLimits.AVATAR_COLOR_COUNT) {
                return "第 ${idx + 1} 位家庭成员头像颜色超出范围"
            }
            val targetErr = validateTargetValues(
                member.fastingLower,
                member.fastingUpper,
                member.postMealLower,
                member.postMealUpper,
            )
            if (targetErr != null) {
                return "第 ${idx + 1} 位家庭成员控糖目标无效：${targetErr.message}"
            }
            seenNames.add(normalizeMemberName(member.name))
        }
        payload.records.forEachIndexed { idx, record ->
            val name = record.memberName?.let(::normalizeMemberName)
            if (name.isNullOrEmpty() || name !in seenNames) {
                return "第 ${idx + 1} 条血糖记录所属成员无效"
            }
        }
        payload.reminders.forEachIndexed { idx, reminder ->
            val name = reminder.memberName?.let(::normalizeMemberName)
            if (name.isNullOrEmpty() || name !in seenNames) {
                return "第 ${idx + 1} 条定时提醒所属成员无效"
            }
        }
        return null
    }

    fun computePlan(
        payload: BackupPayload,
        localMembers: List<FamilyMember>,
        activeMember: FamilyMember,
        localRecords: List<GlucoseRecord>,
        localReminders: List<Reminder>,
    ): RestoreVerificationPlan {
        val localMembersFp = buildMembersFingerprint(localMembers)
        val localRecordFp = buildRecordFingerprint(localRecords)
        val localReminderFp = buildReminderFingerprint(localReminders)

        val localByName = localMembers.associateBy { normalizeMemberName(it.name) }

        val newMembers: List<BackupMemberEntry>
        val matchedMembersCount: Int
        val targetMemberIdForV1: Long?
        val targetMemberNameForV1: String?

        if (payload.isLegacyV1) {
            newMembers = emptyList()
            matchedMembersCount = 1
            targetMemberIdForV1 = activeMember.id
            targetMemberNameForV1 = activeMember.name
        } else {
            val toCreate = mutableListOf<BackupMemberEntry>()
            var matched = 0
            for (member in payload.members) {
                val normalized = normalizeMemberName(member.name)
                if (localByName.containsKey(normalized)) {
                    matched++
                } else {
                    toCreate.add(member)
                }
            }
            if (localMembers.size + toCreate.size > FamilyMemberLimits.MAX_MEMBERS) {
                throw BackupFormatException(
                    "恢复后家庭成员总数将超过上限（最多 ${FamilyMemberLimits.MAX_MEMBERS} 位）",
                )
            }
            newMembers = toCreate
            matchedMembersCount = matched
            targetMemberIdForV1 = null
            targetMemberNameForV1 = null
        }

        val remainingLocalRecords = localRecordFp.toMutableMap()
        var existingRecordsCount = 0
        val newRecords = mutableListOf<BackupRecordEntry>()
        for (entry in payload.records) {
            val resolvedMemberId = if (payload.isLegacyV1) {
                activeMember.id
            } else {
                val normalized = normalizeMemberName(entry.memberName.orEmpty())
                localByName[normalized]?.id
            }
            if (resolvedMemberId == null) {
                newRecords.add(entry)
            } else {
                val key = entry.toContentKey(resolvedMemberId)
                val available = remainingLocalRecords[key] ?: 0
                if (available > 0) {
                    existingRecordsCount++
                    if (available == 1) {
                        remainingLocalRecords.remove(key)
                    } else {
                        remainingLocalRecords[key] = available - 1
                    }
                } else {
                    newRecords.add(entry)
                }
            }
        }

        val remainingLocalReminders = localReminderFp.toMutableMap()
        val newReminders = mutableListOf<BackupReminderEntry>()
        for (entry in payload.reminders) {
            val resolvedMemberId = if (payload.isLegacyV1) {
                activeMember.id
            } else {
                val normalized = normalizeMemberName(entry.memberName.orEmpty())
                localByName[normalized]?.id
            }
            if (resolvedMemberId == null) {
                newReminders.add(entry)
            } else {
                val key = entry.toRuleKey(resolvedMemberId)
                val available = remainingLocalReminders[key] ?: 0
                if (available > 0) {
                    if (available == 1) {
                        remainingLocalReminders.remove(key)
                    } else {
                        remainingLocalReminders[key] = available - 1
                    }
                } else {
                    newReminders.add(entry)
                }
            }
        }

        return RestoreVerificationPlan(
            payload = payload,
            targetMemberIdForV1 = targetMemberIdForV1,
            targetMemberNameForV1 = targetMemberNameForV1,
            totalMembersInBackup = if (payload.isLegacyV1) 1 else payload.members.size,
            newMembers = newMembers,
            matchedMembersCount = matchedMembersCount,
            totalRecordsInBackup = payload.records.size,
            existingRecordsCount = existingRecordsCount,
            newRecords = newRecords,
            totalRemindersInBackup = payload.reminders.size,
            newReminders = newReminders,
            localMembersFingerprint = localMembersFp,
            localRecordFingerprint = localRecordFp,
            localReminderFingerprint = localReminderFp,
        )
    }

    fun buildSettingsRestoreBatch(
        payload: BackupPayload,
        memberIdByNormalizedName: Map<String, Long>,
        newlyCreatedMemberIds: Set<Long>,
        targetMemberIdForV1: Long?,
        restoreSettingsChecked: Boolean,
    ): SettingsRestoreBatch {
        if (payload.isLegacyV1) {
            if (!restoreSettingsChecked || targetMemberIdForV1 == null) {
                return SettingsRestoreBatch(emptyMap(), null)
            }
            val legacy = payload.legacySettings ?: return SettingsRestoreBatch(emptyMap(), null)
            return SettingsRestoreBatch(
                memberTargets = mapOf(targetMemberIdForV1 to legacy.toMemberTargets()),
                unit = legacy.unit,
            )
        }

        val targetsMap = LinkedHashMap<Long, MemberTargets>()
        for (member in payload.members) {
            val normalized = normalizeMemberName(member.name)
            val id = memberIdByNormalizedName[normalized] ?: continue
            if (restoreSettingsChecked || id in newlyCreatedMemberIds) {
                targetsMap[id] = member.toTargets()
            }
        }
        val unit = if (restoreSettingsChecked) payload.unit else null
        return SettingsRestoreBatch(
            memberTargets = targetsMap,
            unit = unit,
        )
    }

    fun buildMembersFingerprint(members: List<FamilyMember>): List<MemberSnapshotKey> =
        members.sortedBy { it.id }.map { MemberSnapshotKey(id = it.id, name = normalizeMemberName(it.name)) }

    fun buildRecordFingerprint(records: List<GlucoseRecord>): Map<RecordContentKey, Int> {
        val counts = HashMap<RecordContentKey, Int>(records.size)
        for (r in records) {
            val key = r.toContentKey()
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    fun buildReminderFingerprint(reminders: List<Reminder>): Map<ReminderRuleKey, Int> {
        val counts = HashMap<ReminderRuleKey, Int>(reminders.size)
        for (r in reminders) {
            val key = r.toRuleKey()
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    fun GlucoseRecord.toContentKey(): RecordContentKey = RecordContentKey(
        memberId = memberId,
        valueMmolBits = normalizeDoubleBits(valueMmol),
        period = period,
        measuredAt = measuredAt,
        tagsJson = tagsJson,
        mealTag = mealTag,
        note = note,
        source = source,
    )

    fun BackupRecordEntry.toContentKey(memberId: Long): RecordContentKey = RecordContentKey(
        memberId = memberId,
        valueMmolBits = normalizeDoubleBits(valueMmol),
        period = period,
        measuredAt = measuredAt,
        tagsJson = tagsJson,
        mealTag = mealTag,
        note = note,
        source = source,
    )

    fun Reminder.toRuleKey(): ReminderRuleKey = ReminderRuleKey(
        memberId = memberId,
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

    fun BackupReminderEntry.toRuleKey(memberId: Long): ReminderRuleKey = ReminderRuleKey(
        memberId = memberId,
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
}
