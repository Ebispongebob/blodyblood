package com.blodyblood.app.backup

import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordSource
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderSound
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.model.RepeatMask
import com.blodyblood.app.data.repository.MemberTargets
import com.blodyblood.app.data.repository.UserSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMergePlannerTest {

    private fun member(id: Long, name: String): FamilyMember = FamilyMember(
        id = id,
        name = name,
        avatarColorIndex = 0,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L,
    )

    private fun backupMember(
        name: String,
        fl: Double = 4.4,
        fu: Double = 7.0,
        pl: Double = 4.4,
        pu: Double = 10.0,
    ): BackupMemberEntry = BackupMemberEntry(
        name = name,
        avatarColorIndex = 1,
        fastingLower = fl,
        fastingUpper = fu,
        postMealLower = pl,
        postMealUpper = pu,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L,
    )

    private fun backupRecord(memberName: String?, value: Double, measuredAt: Long): BackupRecordEntry =
        BackupRecordEntry(
            memberName = memberName,
            valueMmol = value,
            period = Period.FASTING,
            measuredAt = measuredAt,
            tagsJson = "[]",
            note = "",
            source = RecordSource.MANUAL,
            createdAt = measuredAt,
            updatedAt = measuredAt,
        )

    private fun localRecord(memberId: Long, value: Double, measuredAt: Long): GlucoseRecord =
        GlucoseRecord(
            id = measuredAt,
            memberId = memberId,
            valueMmol = value,
            period = Period.FASTING,
            measuredAt = measuredAt,
            tagsJson = "[]",
            note = "",
            source = RecordSource.MANUAL,
            createdAt = measuredAt,
            updatedAt = measuredAt,
        )

    private fun backupReminder(memberName: String?, title: String): BackupReminderEntry =
        BackupReminderEntry(
            memberName = memberName,
            type = ReminderType.GLUCOSE_TEST,
            title = title,
            hour = 7,
            minute = 30,
            repeatMask = RepeatMask.EVERY_DAY,
            dose = null,
            ringtoneUri = ReminderSound.DEFAULT,
            vibrate = true,
            createdAt = 1_700_000_000_000L,
            medicineName = null,
            period = Period.FASTING,
        )

    private fun localReminder(memberId: Long, title: String): Reminder =
        Reminder(
            id = memberId * 10L,
            memberId = memberId,
            type = ReminderType.GLUCOSE_TEST,
            title = title,
            hour = 7,
            minute = 30,
            repeatMask = RepeatMask.EVERY_DAY,
            enabled = false,
            dose = null,
            ringtoneUri = ReminderSound.DEFAULT,
            vibrate = true,
            createdAt = 1_700_000_000_000L,
            medicineName = null,
            period = Period.FASTING,
        )

    @Test
    fun `备份 v2 语义校验覆盖成员列表与引用完整性`() {
        val valid = BackupPayload(
            version = BackupPayload.PAYLOAD_VERSION_V2,
            createdAt = 1_700_000_000_000L,
            unit = GlucoseUnit.MMOL,
            members = listOf(backupMember("我"), backupMember("妈妈")),
            records = listOf(backupRecord("妈妈", 5.8, 1_700_000_001_000L)),
            reminders = listOf(backupReminder("我", "空腹测糖")),
        )
        assertNull(BackupMergePlanner.validatePayloadSemantics(valid))

        val missingMemberRef = valid.copy(
            records = listOf(backupRecord("爸爸", 5.8, 1_700_000_001_000L)),
        )
        assertNotNull(BackupMergePlanner.validatePayloadSemantics(missingMemberRef))

        val duplicateMember = valid.copy(
            members = listOf(backupMember("我"), backupMember(" 我 ")),
        )
        assertNotNull(BackupMergePlanner.validatePayloadSemantics(duplicateMember))

        val emptyMembers = valid.copy(members = emptyList(), records = emptyList(), reminders = emptyList())
        assertNotNull(BackupMergePlanner.validatePayloadSemantics(emptyMembers))

        val invalidVersion = valid.copy(version = 3)
        assertNotNull(BackupMergePlanner.validatePayloadSemantics(invalidVersion))
    }

    @Test
    fun `同时间同数值记录在不同成员间不误合并且同成员重复恢复增量为 0`() {
        val me = member(1L, "我")
        val mom = member(2L, "妈妈")
        val ts = 1_700_000_100_000L

        val payload = BackupPayload(
            version = BackupPayload.PAYLOAD_VERSION_V2,
            createdAt = ts,
            unit = GlucoseUnit.MMOL,
            members = listOf(backupMember("我"), backupMember("妈妈")),
            records = listOf(
                backupRecord("我", 6.1, ts),
                backupRecord("妈妈", 6.1, ts),
            ),
            reminders = listOf(
                backupReminder("我", "空腹测糖"),
                backupReminder("妈妈", "空腹测糖"),
            ),
        )

        val planOnlyMeLocal = BackupMergePlanner.computePlan(
            payload = payload,
            localMembers = listOf(me, mom),
            activeMember = me,
            localRecords = listOf(localRecord(1L, 6.1, ts)),
            localReminders = listOf(localReminder(1L, "空腹测糖")),
        )
        assertEquals(0, planOnlyMeLocal.newMembers.size)
        assertEquals(1, planOnlyMeLocal.existingRecordsCount)
        assertEquals(1, planOnlyMeLocal.newRecords.size)
        assertEquals("妈妈", planOnlyMeLocal.newRecords.single().memberName)
        assertEquals(1, planOnlyMeLocal.newReminders.size)
        assertEquals("妈妈", planOnlyMeLocal.newReminders.single().memberName)

        val planAfterRestore = BackupMergePlanner.computePlan(
            payload = payload,
            localMembers = listOf(me, mom),
            activeMember = me,
            localRecords = listOf(localRecord(1L, 6.1, ts), localRecord(2L, 6.1, ts)),
            localReminders = listOf(localReminder(1L, "空腹测糖"), localReminder(2L, "空腹测糖")),
        )
        assertEquals(0, planAfterRestore.newMembers.size)
        assertEquals(2, planAfterRestore.existingRecordsCount)
        assertEquals(0, planAfterRestore.newRecords.size)
        assertEquals(0, planAfterRestore.newReminders.size)
    }

    @Test
    fun `新旧时段在备份 JSON 往返和恢复为记录与提醒实体后保持不变`() {
        val periods = listOf(
            Period.AFTERNOON_SNACK, Period.EVENING_SNACK, Period.BEFORE_LUNCH, Period.BEFORE_DINNER,
        )
        // 固定备份格式中的标识，避免编解码同时改名后往返仍通过。
        val ids = listOf("AFTERNOON_SNACK", "EVENING_SNACK", "BEFORE_LUNCH", "BEFORE_DINNER")
        val ts = 1_700_000_100_000L
        for (version in listOf(BackupPayload.PAYLOAD_VERSION_V1, BackupPayload.PAYLOAD_VERSION_V2)) {
            val legacy = version == BackupPayload.PAYLOAD_VERSION_V1
            val owner = if (legacy) null else "我"
            val payload = BackupPayload(
                version = version,
                createdAt = ts,
                unit = GlucoseUnit.MMOL,
                legacySettings = if (legacy) UserSettings() else null,
                members = if (owner == null) emptyList() else listOf(backupMember(owner)),
                records = periods.map { backupRecord(owner, 6.1, ts).copy(period = it) },
                reminders = periods.map { backupReminder(owner, "测糖").copy(period = it) },
            )

            val encoded = BackupCodec.encode(payload)
            val json = JSONObject(encoded.toString(Charsets.UTF_8))
            for (key in listOf("records", "reminders")) {
                val entries = json.getJSONArray(key)
                val actualIds = List(entries.length()) { entries.getJSONObject(it).getString("period") }
                assertEquals("v$version $key", ids, actualIds)
            }

            val decoded = BackupCodec.decodeAndValidate(encoded)
            assertEquals(payload, decoded)
            assertEquals(periods, decoded.records.map { it.toNewEntity(memberId = 1L).period })
            assertEquals(periods, decoded.reminders.map { it.toDisabledNewEntity(memberId = 1L).period })
        }
    }

    @Test
    fun `同名提醒和同值同时测量的加餐与旧餐前记录按时段区分`() {
        val me = member(1L, "我")
        val ts = 1_700_000_100_000L
        val periods = listOf(Period.AFTERNOON_SNACK, Period.EVENING_SNACK, Period.BEFORE_DINNER)
        val payload = BackupPayload(
            version = BackupPayload.PAYLOAD_VERSION_V2,
            createdAt = ts,
            unit = GlucoseUnit.MMOL,
            members = listOf(backupMember("我")),
            records = periods.map { backupRecord("我", 6.1, ts).copy(period = it) },
            reminders = periods.map { backupReminder("我", "测糖").copy(period = it) },
        )
        val plan = BackupMergePlanner.computePlan(
            payload = payload,
            localMembers = listOf(me),
            activeMember = me,
            // 本地只匹配末项，忽略时段就会错误地去掉首项。
            localRecords = listOf(payload.records.last().toNewEntity(me.id)),
            localReminders = listOf(payload.reminders.last().toDisabledNewEntity(me.id)),
        )
        val expected = listOf(Period.AFTERNOON_SNACK, Period.EVENING_SNACK)
        assertEquals(expected, plan.newRecords.map { it.period })
        assertEquals(expected, plan.newReminders.map { it.period })
    }

    @Test
    fun `旧版 v1 单人备份归属当前选中成员并支持去重`() {
        val me = member(1L, "我")
        val mom = member(2L, "妈妈")
        val ts = 1_700_000_200_000L
        val v1Payload = BackupPayload(
            version = BackupPayload.PAYLOAD_VERSION_V1,
            createdAt = ts,
            unit = GlucoseUnit.MGDL,
            legacySettings = UserSettings(4.2, 6.8, 4.5, 9.5, GlucoseUnit.MGDL),
            members = emptyList(),
            records = listOf(backupRecord(null, 5.5, ts)),
            reminders = listOf(backupReminder(null, "空腹提醒")),
        )

        val planForMom = BackupMergePlanner.computePlan(
            payload = v1Payload,
            localMembers = listOf(me, mom),
            activeMember = mom,
            localRecords = listOf(localRecord(1L, 5.5, ts)),
            localReminders = emptyList(),
        )
        assertEquals(2L, planForMom.targetMemberIdForV1)
        assertEquals("妈妈", planForMom.targetMemberNameForV1)
        assertEquals(0, planForMom.existingRecordsCount)
        assertEquals(1, planForMom.newRecords.size)
        assertEquals(1, planForMom.newReminders.size)

        val planRepeatForMom = BackupMergePlanner.computePlan(
            payload = v1Payload,
            localMembers = listOf(me, mom),
            activeMember = mom,
            localRecords = listOf(localRecord(2L, 5.5, ts)),
            localReminders = listOf(localReminder(2L, "空腹提醒")),
        )
        assertEquals(1, planRepeatForMom.existingRecordsCount)
        assertEquals(0, planRepeatForMom.newRecords.size)
        assertEquals(0, planRepeatForMom.newReminders.size)
    }

    @Test
    fun `v2 与 v1 设置恢复开关按规则决定覆盖目标与单位`() {
        val v2Payload = BackupPayload(
            version = BackupPayload.PAYLOAD_VERSION_V2,
            createdAt = 1_700_000_000_000L,
            unit = GlucoseUnit.MGDL,
            members = listOf(
                backupMember("我", 4.0, 6.5, 4.0, 9.0),
                backupMember("爸爸", 4.5, 7.2, 4.5, 10.5),
            ),
            records = emptyList(),
            reminders = emptyList(),
        )
        val idMap = mapOf("我" to 1L, "爸爸" to 3L)

        val uncheckedBatch = BackupMergePlanner.buildSettingsRestoreBatch(
            payload = v2Payload,
            memberIdByNormalizedName = idMap,
            newlyCreatedMemberIds = setOf(3L),
            targetMemberIdForV1 = null,
            restoreSettingsChecked = false,
        )
        assertNull(uncheckedBatch.unit)
        assertEquals(setOf(3L), uncheckedBatch.memberTargets.keys)
        assertEquals(MemberTargets(4.5, 7.2, 4.5, 10.5), uncheckedBatch.memberTargets[3L])

        val checkedBatch = BackupMergePlanner.buildSettingsRestoreBatch(
            payload = v2Payload,
            memberIdByNormalizedName = idMap,
            newlyCreatedMemberIds = setOf(3L),
            targetMemberIdForV1 = null,
            restoreSettingsChecked = true,
        )
        assertEquals(GlucoseUnit.MGDL, checkedBatch.unit)
        assertEquals(setOf(1L, 3L), checkedBatch.memberTargets.keys)
        assertEquals(MemberTargets(4.0, 6.5, 4.0, 9.0), checkedBatch.memberTargets[1L])

        val v1Payload = BackupPayload(
            version = BackupPayload.PAYLOAD_VERSION_V1,
            createdAt = 1_700_000_000_000L,
            unit = GlucoseUnit.MGDL,
            legacySettings = UserSettings(4.1, 6.9, 4.2, 9.8, GlucoseUnit.MGDL),
            records = emptyList(),
            reminders = emptyList(),
        )
        assertTrue(
            BackupMergePlanner.buildSettingsRestoreBatch(
                payload = v1Payload,
                memberIdByNormalizedName = emptyMap(),
                newlyCreatedMemberIds = emptySet(),
                targetMemberIdForV1 = 2L,
                restoreSettingsChecked = false,
            ).isEmpty,
        )
        val v1Checked = BackupMergePlanner.buildSettingsRestoreBatch(
            payload = v1Payload,
            memberIdByNormalizedName = emptyMap(),
            newlyCreatedMemberIds = emptySet(),
            targetMemberIdForV1 = 2L,
            restoreSettingsChecked = true,
        )
        assertEquals(GlucoseUnit.MGDL, v1Checked.unit)
        assertEquals(MemberTargets(4.1, 6.9, 4.2, 9.8), v1Checked.memberTargets[2L])
    }
}
