package com.blodyblood.app.backup

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.GlucoseRecordTags
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordSource
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderSound
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.model.RepeatMask
import com.blodyblood.app.data.repository.MemberTargets
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.isValidStoredMmol
import com.blodyblood.app.domain.normalizeMemberName
import com.blodyblood.app.domain.validateMemberName
import com.blodyblood.app.domain.validateTargetValues
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class BackupMemberEntry(
    val name: String,
    val avatarColorIndex: Int,
    val fastingLower: Double,
    val fastingUpper: Double,
    val postMealLower: Double,
    val postMealUpper: Double,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toTargets(): MemberTargets = MemberTargets(
        fastingLower = fastingLower,
        fastingUpper = fastingUpper,
        postMealLower = postMealLower,
        postMealUpper = postMealUpper,
    )

    fun toNewEntity(): FamilyMember = FamilyMember(
        id = 0L,
        name = normalizeMemberName(name),
        avatarColorIndex = avatarColorIndex,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

data class BackupRecordEntry(
    val memberName: String? = null,
    val valueMmol: Double,
    val period: Period,
    val measuredAt: Long,
    val tagsJson: String,
    val mealTag: MealTag? = null,
    val note: String,
    val source: RecordSource,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toNewEntity(memberId: Long): GlucoseRecord = GlucoseRecord(
        id = 0L,
        memberId = memberId,
        valueMmol = valueMmol,
        period = period,
        measuredAt = measuredAt,
        tagsJson = tagsJson,
        mealTag = mealTag,
        note = note,
        source = source,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

data class BackupReminderEntry(
    val memberName: String? = null,
    val type: ReminderType,
    val title: String,
    val hour: Int,
    val minute: Int,
    val repeatMask: Int,
    val dose: String?,
    val ringtoneUri: String?,
    val vibrate: Boolean,
    val createdAt: Long,
    val medicineName: String?,
    val period: Period?,
) {
    fun toDisabledNewEntity(memberId: Long): Reminder = Reminder(
        id = 0L,
        memberId = memberId,
        type = type,
        title = title,
        hour = hour,
        minute = minute,
        repeatMask = repeatMask,
        enabled = false,
        dose = dose,
        ringtoneUri = ringtoneUri,
        vibrate = vibrate,
        createdAt = createdAt,
        medicineName = medicineName,
        period = period,
    )
}

data class BackupPayload(
    val version: Int = PAYLOAD_VERSION_V2,
    val createdAt: Long,
    val unit: GlucoseUnit,
    val legacySettings: UserSettings? = null,
    val members: List<BackupMemberEntry> = emptyList(),
    val records: List<BackupRecordEntry>,
    val reminders: List<BackupReminderEntry>,
) {
    val isLegacyV1: Boolean
        get() = version == PAYLOAD_VERSION_V1

    companion object {
        const val PAYLOAD_VERSION_V1 = 1
        const val PAYLOAD_VERSION_V2 = 2
        const val MAX_BACKUP_FILE_BYTES = 10 * 1024 * 1024
        const val MAX_RECORDS = 50_000
        const val MAX_REMINDERS = 500
        const val MAX_NOTE_LENGTH = 2_000
        const val MAX_TITLE_LENGTH = 200
        const val MAX_FIELD_LENGTH = 500
    }
}

object BackupCodec {

    fun encode(payload: BackupPayload): ByteArray {
        val root = JSONObject().apply {
            put("version", payload.version)
            put("createdAt", payload.createdAt)
            if (payload.isLegacyV1) {
                val legacy = payload.legacySettings ?: UserSettings(unit = payload.unit)
                put(
                    "settings",
                    JSONObject().apply {
                        put("fastingLower", legacy.fastingLower)
                        put("fastingUpper", legacy.fastingUpper)
                        put("postMealLower", legacy.postMealLower)
                        put("postMealUpper", legacy.postMealUpper)
                        put("unit", legacy.unit.name)
                    },
                )
            } else {
                put(
                    "settings",
                    JSONObject().apply {
                        put("unit", payload.unit.name)
                    },
                )
                put(
                    "members",
                    JSONArray().apply {
                        payload.members.forEach { m ->
                            put(
                                JSONObject().apply {
                                    put("name", m.name)
                                    put("avatarColorIndex", m.avatarColorIndex)
                                    put("fastingLower", m.fastingLower)
                                    put("fastingUpper", m.fastingUpper)
                                    put("postMealLower", m.postMealLower)
                                    put("postMealUpper", m.postMealUpper)
                                    put("createdAt", m.createdAt)
                                    put("updatedAt", m.updatedAt)
                                },
                            )
                        }
                    },
                )
            }
            put(
                "records",
                JSONArray().apply {
                    payload.records.forEach { r ->
                        put(
                            JSONObject().apply {
                                if (!payload.isLegacyV1 && r.memberName != null) {
                                    put("memberName", r.memberName)
                                }
                                put("valueMmol", r.valueMmol)
                                put("period", r.period.name)
                                put("measuredAt", r.measuredAt)
                                put("tagsJson", r.tagsJson)
                                r.mealTag?.let { put("mealTag", it.name) }
                                put("note", r.note)
                                put("source", r.source.name)
                                put("createdAt", r.createdAt)
                                put("updatedAt", r.updatedAt)
                            },
                        )
                    }
                },
            )
            put(
                "reminders",
                JSONArray().apply {
                    payload.reminders.forEach { rem ->
                        put(
                            JSONObject().apply {
                                if (!payload.isLegacyV1 && rem.memberName != null) {
                                    put("memberName", rem.memberName)
                                }
                                put("type", rem.type.name)
                                put("title", rem.title)
                                put("hour", rem.hour)
                                put("minute", rem.minute)
                                put("repeatMask", rem.repeatMask)
                                put("dose", rem.dose ?: JSONObject.NULL)
                                put("ringtoneUri", rem.ringtoneUri ?: JSONObject.NULL)
                                put("vibrate", rem.vibrate)
                                put("createdAt", rem.createdAt)
                                put("medicineName", rem.medicineName ?: JSONObject.NULL)
                                put("period", rem.period?.name ?: JSONObject.NULL)
                            },
                        )
                    }
                },
            )
        }
        return root.toString().toByteArray(StandardCharsets.UTF_8)
    }

    fun decodeAndValidate(plaintextUtf8: ByteArray): BackupPayload {
        val text = try {
            String(plaintextUtf8, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            throw BackupFormatException("备份内容编码无效", e)
        }
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw BackupFormatException("备份内容格式损坏", e)
        }

        val version = requireInt(root, "version", "备份版本缺失或无效")
        if (version != BackupPayload.PAYLOAD_VERSION_V1 && version != BackupPayload.PAYLOAD_VERSION_V2) {
            throw BackupFormatException("不支持的备份内容版本（v$version）")
        }
        val createdAt = requireLong(root, "createdAt", "备份创建时间无效")
        if (createdAt <= 0L) {
            throw BackupFormatException("备份创建时间无效")
        }

        val settingsObj = root.optJSONObject("settings")
            ?: throw BackupFormatException("备份缺少控糖目标与单位设置")

        val unit: GlucoseUnit
        val legacySettings: UserSettings?
        val members: List<BackupMemberEntry>
        val memberNames: Set<String>

        if (version == BackupPayload.PAYLOAD_VERSION_V1) {
            val parsed = parseLegacySettings(settingsObj)
            unit = parsed.unit
            legacySettings = parsed
            members = emptyList()
            memberNames = emptySet()
        } else {
            unit = parseUnitOnlySettings(settingsObj)
            legacySettings = null
            val membersArr = root.optJSONArray("members")
                ?: throw BackupFormatException("备份缺少家庭成员列表")
            if (membersArr.length() < 1 || membersArr.length() > FamilyMemberLimits.MAX_MEMBERS) {
                throw BackupFormatException("备份家庭成员数量无效（须为 1–${FamilyMemberLimits.MAX_MEMBERS} 位）")
            }
            val parsedMembers = ArrayList<BackupMemberEntry>(membersArr.length())
            val seenNames = LinkedHashSet<String>()
            for (i in 0 until membersArr.length()) {
                val item = membersArr.optJSONObject(i)
                    ?: throw BackupFormatException("第 ${i + 1} 位家庭成员结构无效")
                val entry = parseMember(item, i, seenNames)
                seenNames.add(entry.name)
                parsedMembers.add(entry)
            }
            members = parsedMembers
            memberNames = seenNames
        }

        val recordsArr = root.optJSONArray("records")
            ?: throw BackupFormatException("备份缺少血糖记录列表")
        if (recordsArr.length() > BackupPayload.MAX_RECORDS) {
            throw BackupFormatException("备份血糖记录数量超过上限（最多 ${BackupPayload.MAX_RECORDS} 条）")
        }
        val records = ArrayList<BackupRecordEntry>(recordsArr.length())
        for (i in 0 until recordsArr.length()) {
            val item = recordsArr.optJSONObject(i)
                ?: throw BackupFormatException("第 ${i + 1} 条血糖记录结构无效")
            records.add(parseRecord(item, i, version == BackupPayload.PAYLOAD_VERSION_V2, memberNames))
        }

        val remindersArr = root.optJSONArray("reminders")
            ?: throw BackupFormatException("备份缺少定时提醒列表")
        if (remindersArr.length() > BackupPayload.MAX_REMINDERS) {
            throw BackupFormatException("备份定时提醒数量超过上限（最多 ${BackupPayload.MAX_REMINDERS} 条）")
        }
        val reminders = ArrayList<BackupReminderEntry>(remindersArr.length())
        for (i in 0 until remindersArr.length()) {
            val item = remindersArr.optJSONObject(i)
                ?: throw BackupFormatException("第 ${i + 1} 条定时提醒结构无效")
            reminders.add(parseReminder(item, i, version == BackupPayload.PAYLOAD_VERSION_V2, memberNames))
        }

        return BackupPayload(
            version = version,
            createdAt = createdAt,
            unit = unit,
            legacySettings = legacySettings,
            members = members,
            records = records,
            reminders = reminders,
        )
    }

    private fun parseLegacySettings(obj: JSONObject): UserSettings {
        val fl = requireDouble(obj, "fastingLower", "空腹目标下限无效")
        val fu = requireDouble(obj, "fastingUpper", "空腹目标上限无效")
        val pl = requireDouble(obj, "postMealLower", "餐后目标下限无效")
        val pu = requireDouble(obj, "postMealUpper", "餐后目标上限无效")
        val unit = parseUnitOnlySettings(obj)
        val targetError = validateTargetValues(fl, fu, pl, pu)
        if (targetError != null) {
            throw BackupFormatException("备份中的控糖目标无效：${targetError.message}")
        }
        return UserSettings(
            fastingLower = fl,
            fastingUpper = fu,
            postMealLower = pl,
            postMealUpper = pu,
            unit = unit,
        )
    }

    private fun parseUnitOnlySettings(obj: JSONObject): GlucoseUnit {
        val unitRaw = requireString(obj, "unit", "血糖单位无效")
        return GlucoseUnit.entries.firstOrNull { it.name == unitRaw }
            ?: throw BackupFormatException("备份中的血糖单位无效")
    }

    private fun parseMember(
        obj: JSONObject,
        index: Int,
        seenNames: Set<String>,
    ): BackupMemberEntry {
        val prefix = "第 ${index + 1} 位家庭成员"
        val rawName = requireString(obj, "name", "${prefix}姓名缺失")
        val nameError = validateMemberName(rawName, seenNames)
        if (nameError != null) {
            throw BackupFormatException("${prefix}姓名无效：$nameError")
        }
        val normalizedName = normalizeMemberName(rawName)
        val colorIndex = requireInt(obj, "avatarColorIndex", "${prefix}头像颜色无效")
        if (colorIndex !in 0 until FamilyMemberLimits.AVATAR_COLOR_COUNT) {
            throw BackupFormatException("${prefix}头像颜色超出范围")
        }
        val fl = requireDouble(obj, "fastingLower", "${prefix}空腹目标下限无效")
        val fu = requireDouble(obj, "fastingUpper", "${prefix}空腹目标上限无效")
        val pl = requireDouble(obj, "postMealLower", "${prefix}餐后目标下限无效")
        val pu = requireDouble(obj, "postMealUpper", "${prefix}餐后目标上限无效")
        val targetError = validateTargetValues(fl, fu, pl, pu)
        if (targetError != null) {
            throw BackupFormatException("${prefix}控糖目标无效：${targetError.message}")
        }
        val createdAt = requireLong(obj, "createdAt", "${prefix}创建时间无效")
        val updatedAt = requireLong(obj, "updatedAt", "${prefix}更新时间无效")
        if (createdAt <= 0L || updatedAt <= 0L) {
            throw BackupFormatException("${prefix}时间戳无效")
        }
        return BackupMemberEntry(
            name = normalizedName,
            avatarColorIndex = colorIndex,
            fastingLower = fl,
            fastingUpper = fu,
            postMealLower = pl,
            postMealUpper = pu,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun parseRecord(
        obj: JSONObject,
        index: Int,
        requireMember: Boolean,
        validMemberNames: Set<String>,
    ): BackupRecordEntry {
        val prefix = "第 ${index + 1} 条血糖记录"
        val memberName = if (requireMember) {
            val raw = requireString(obj, "memberName", "${prefix}缺少所属成员")
            val trimmed = normalizeMemberName(raw)
            if (trimmed !in validMemberNames) {
                throw BackupFormatException("${prefix}所属成员「$trimmed」不在成员列表中")
            }
            trimmed
        } else {
            null
        }
        val valueMmol = requireDouble(obj, "valueMmol", "${prefix}读数无效")
        if (!isValidStoredMmol(valueMmol)) {
            throw BackupFormatException("${prefix}读数超出合法范围")
        }
        val periodRaw = requireString(obj, "period", "${prefix}时段缺失")
        val period = Period.entries.firstOrNull { it.name == periodRaw }
            ?: throw BackupFormatException("${prefix}时段无效")
        val measuredAt = requireLong(obj, "measuredAt", "${prefix}测量时间无效")
        if (measuredAt <= 0L) {
            throw BackupFormatException("${prefix}测量时间无效")
        }
        val tagsJson = requireString(obj, "tagsJson", "${prefix}关联事件字段无效")
        validateTagsJson(tagsJson, prefix)
        val mealTag = if (obj.isNull("mealTag")) null else {
            MealTag.entries.firstOrNull { it.name == obj.optString("mealTag") }
                ?.takeIf { GlucoseRecordTags.deserialize(tagsJson).any { it.first == RecordTagType.DIET } }
                ?: throw BackupFormatException(prefix + "餐食标签无效")
        }
        val note = requireString(obj, "note", "${prefix}备注字段无效")
        if (note.length > BackupPayload.MAX_NOTE_LENGTH) {
            throw BackupFormatException("${prefix}备注长度超出上限")
        }
        val sourceRaw = requireString(obj, "source", "${prefix}来源缺失")
        val source = RecordSource.entries.firstOrNull { it.name == sourceRaw }
            ?: throw BackupFormatException("${prefix}来源无效")
        val createdAt = requireLong(obj, "createdAt", "${prefix}创建时间无效")
        val updatedAt = requireLong(obj, "updatedAt", "${prefix}更新时间无效")
        if (createdAt <= 0L || updatedAt <= 0L) {
            throw BackupFormatException("${prefix}时间戳无效")
        }
        return BackupRecordEntry(
            memberName = memberName,
            valueMmol = valueMmol,
            period = period,
            measuredAt = measuredAt,
            tagsJson = tagsJson,
            mealTag = mealTag,
            note = note,
            source = source,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun validateTagsJson(tagsJson: String, prefix: String) {
        val arr = try {
            JSONArray(tagsJson)
        } catch (e: Exception) {
            throw BackupFormatException("${prefix}关联事件格式损坏", e)
        }
        if (arr.length() > RecordTagType.entries.size * 4) {
            throw BackupFormatException("${prefix}关联事件数量异常")
        }
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i)
                ?: throw BackupFormatException("${prefix}关联事件项无效")
            val typeRaw = requireString(item, "type", "${prefix}关联事件类型无效")
            if (RecordTagType.entries.none { it.name == typeRaw }) {
                throw BackupFormatException("${prefix}包含不支持的关联事件类型")
            }
            val detail = requireString(item, "detail", "${prefix}关联事件详情无效")
            if (detail.length > BackupPayload.MAX_FIELD_LENGTH) {
                throw BackupFormatException("${prefix}关联事件详情过长")
            }
        }
    }

    private fun parseReminder(
        obj: JSONObject,
        index: Int,
        requireMember: Boolean,
        validMemberNames: Set<String>,
    ): BackupReminderEntry {
        val prefix = "第 ${index + 1} 条定时提醒"
        val memberName = if (requireMember) {
            val raw = requireString(obj, "memberName", "${prefix}缺少所属成员")
            val trimmed = normalizeMemberName(raw)
            if (trimmed !in validMemberNames) {
                throw BackupFormatException("${prefix}所属成员「$trimmed」不在成员列表中")
            }
            trimmed
        } else {
            null
        }
        val typeRaw = requireString(obj, "type", "${prefix}类型缺失")
        val type = ReminderType.entries.firstOrNull { it.name == typeRaw }
            ?: throw BackupFormatException("${prefix}类型无效")
        if (type == ReminderType.POST_MEAL_TIMER) {
            throw BackupFormatException("${prefix}包含不允许导入的活动计时类型")
        }
        val title = requireString(obj, "title", "${prefix}名称缺失")
        if (title.isBlank() || title.length > BackupPayload.MAX_TITLE_LENGTH) {
            throw BackupFormatException("${prefix}名称无效")
        }
        val hour = requireInt(obj, "hour", "${prefix}小时无效")
        val minute = requireInt(obj, "minute", "${prefix}分钟无效")
        if (hour !in 0..23 || minute !in 0..59) {
            throw BackupFormatException("${prefix}时间超出范围")
        }
        val repeatMask = requireInt(obj, "repeatMask", "${prefix}重复周期无效")
        if (repeatMask !in 0..RepeatMask.EVERY_DAY) {
            throw BackupFormatException("${prefix}重复周期位掩码无效")
        }
        val dose = optNullableString(obj, "dose", "${prefix}剂量字段无效")
        val ringtoneUri = optNullableString(obj, "ringtoneUri", "${prefix}铃声字段无效")
            ?.let { if (it == ReminderSound.SILENT) ReminderSound.SILENT else ReminderSound.DEFAULT }
        val vibrate = requireBoolean(obj, "vibrate", "${prefix}震动开关无效")
        val createdAt = requireLong(obj, "createdAt", "${prefix}创建时间无效")
        if (createdAt <= 0L) {
            throw BackupFormatException("${prefix}创建时间无效")
        }
        val medicineName = optNullableString(obj, "medicineName", "${prefix}药品名称无效")
        val periodRaw = optNullableString(obj, "period", "${prefix}时段字段无效")
        val period = if (periodRaw == null) {
            null
        } else {
            Period.entries.firstOrNull { it.name == periodRaw }
                ?: throw BackupFormatException("${prefix}测量时段无效")
        }
        return BackupReminderEntry(
            memberName = memberName,
            type = type,
            title = title,
            hour = hour,
            minute = minute,
            repeatMask = repeatMask,
            dose = dose,
            ringtoneUri = ringtoneUri,
            vibrate = vibrate,
            createdAt = createdAt,
            medicineName = medicineName,
            period = period,
        )
    }

    private fun requireString(obj: JSONObject, key: String, errorMsg: String): String {
        if (!obj.has(key) || obj.isNull(key)) throw BackupFormatException(errorMsg)
        val raw = obj.get(key)
        return raw as? String ?: throw BackupFormatException(errorMsg)
    }

    private fun optNullableString(obj: JSONObject, key: String, errorMsg: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.get(key)
        val str = raw as? String ?: throw BackupFormatException(errorMsg)
        if (str.length > BackupPayload.MAX_FIELD_LENGTH) throw BackupFormatException(errorMsg)
        return str
    }

    private fun requireBoolean(obj: JSONObject, key: String, errorMsg: String): Boolean {
        if (!obj.has(key) || obj.isNull(key)) throw BackupFormatException(errorMsg)
        val raw = obj.get(key)
        return raw as? Boolean ?: throw BackupFormatException(errorMsg)
    }

    private fun requireInt(obj: JSONObject, key: String, errorMsg: String): Int {
        if (!obj.has(key) || obj.isNull(key)) throw BackupFormatException(errorMsg)
        val raw = obj.get(key)
        if (raw is Boolean || raw !is Number) throw BackupFormatException(errorMsg)
        val asLong = raw.toLong()
        val asDouble = raw.toDouble()
        if (!asDouble.isFinite() || asDouble != asLong.toDouble() || asLong !in Int.MIN_VALUE..Int.MAX_VALUE) {
            throw BackupFormatException(errorMsg)
        }
        return asLong.toInt()
    }

    private fun requireLong(obj: JSONObject, key: String, errorMsg: String): Long {
        if (!obj.has(key) || obj.isNull(key)) throw BackupFormatException(errorMsg)
        val raw = obj.get(key)
        if (raw is Boolean || raw !is Number) throw BackupFormatException(errorMsg)
        val asLong = raw.toLong()
        val asDouble = raw.toDouble()
        if (!asDouble.isFinite() || asDouble != asLong.toDouble()) {
            throw BackupFormatException(errorMsg)
        }
        return asLong
    }

    private fun requireDouble(obj: JSONObject, key: String, errorMsg: String): Double {
        if (!obj.has(key) || obj.isNull(key)) throw BackupFormatException(errorMsg)
        val raw = obj.get(key)
        if (raw is Boolean || raw !is Number) throw BackupFormatException(errorMsg)
        val value = raw.toDouble()
        if (!value.isFinite()) throw BackupFormatException(errorMsg)
        return value
    }
}
