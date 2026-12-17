package com.blodyblood.app.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek

@Entity(
    tableName = "reminders",
    indices = [Index(value = ["member_id", "enabled"])],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "member_id", defaultValue = "1")
    val memberId: Long = 1L,
    @ColumnInfo(name = "type")
    val type: ReminderType,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "hour")
    val hour: Int,
    @ColumnInfo(name = "minute")
    val minute: Int,
    @ColumnInfo(name = "repeat_mask")
    val repeatMask: Int = RepeatMask.EVERY_DAY,
    @ColumnInfo(name = "enabled")
    val enabled: Boolean = true,
    @ColumnInfo(name = "dose")
    val dose: String? = null,
    @ColumnInfo(name = "ringtone_uri")
    val ringtoneUri: String? = null,
    @ColumnInfo(name = "vibrate")
    val vibrate: Boolean = true,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "medicine_name")
    val medicineName: String? = null,
    @ColumnInfo(name = "period")
    val period: Period? = null,
) {
    val soundEnabled: Boolean
        get() = ringtoneUri != ReminderSound.SILENT
}

object ReminderSound {
    const val DEFAULT = "default"
    const val SILENT = "silent"

    fun toUri(enabled: Boolean): String = if (enabled) DEFAULT else SILENT
}

object RepeatMask {
    const val MONDAY = 1 shl 0
    const val TUESDAY = 1 shl 1
    const val WEDNESDAY = 1 shl 2
    const val THURSDAY = 1 shl 3
    const val FRIDAY = 1 shl 4
    const val SATURDAY = 1 shl 5
    const val SUNDAY = 1 shl 6

    const val EVERY_DAY = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKENDS = 0b1100000

    val ALL_BITS = intArrayOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY)
    val SHORT_LABELS = arrayOf("一", "二", "三", "四", "五", "六", "日")

    fun bitFor(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.MONDAY -> MONDAY
        DayOfWeek.TUESDAY -> TUESDAY
        DayOfWeek.WEDNESDAY -> WEDNESDAY
        DayOfWeek.THURSDAY -> THURSDAY
        DayOfWeek.FRIDAY -> FRIDAY
        DayOfWeek.SATURDAY -> SATURDAY
        DayOfWeek.SUNDAY -> SUNDAY
    }

    fun contains(mask: Int, dayOfWeek: DayOfWeek): Boolean = (mask and bitFor(dayOfWeek)) != 0

    fun formatLabel(mask: Int): String {
        val normalized = mask and EVERY_DAY
        return when (normalized) {
            EVERY_DAY -> "每天"
            WEEKDAYS -> "工作日"
            WEEKENDS -> "周末"
            0 -> "不重复"
            else -> {
                val days = buildList {
                    ALL_BITS.forEachIndexed { index, bit ->
                        if ((normalized and bit) != 0) add(SHORT_LABELS[index])
                    }
                }
                "周${days.joinToString("、")}"
            }
        }
    }
}
