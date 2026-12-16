package com.blodyblood.app.reminder

import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.model.RepeatMask
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

object ReminderTimeCalculator {

    fun nextTriggerMillis(
        hour: Int,
        minute: Int,
        repeatMask: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val normalizedMask = repeatMask and RepeatMask.EVERY_DAY
        if (normalizedMask == 0 || hour !in 0..23 || minute !in 0..59) return null

        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = nowZdt.toLocalDate()
        val targetTime = LocalTime.of(hour, minute)

        for (dayOffset in 0L..7L) {
            val candidateDate = today.plusDays(dayOffset)
            if (!RepeatMask.contains(normalizedMask, candidateDate.dayOfWeek)) continue
            val candidateZdt = ZonedDateTime.of(candidateDate, targetTime, zoneId)
            val candidateMillis = candidateZdt.toInstant().toEpochMilli()
            if (candidateMillis > nowMillis) {
                return candidateMillis
            }
        }
        return null
    }

    fun matchesReminderSchedule(
        reminder: Reminder,
        expectedTriggerMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (expectedTriggerMillis <= 0L) return false
        val zdt = Instant.ofEpochMilli(expectedTriggerMillis).atZone(zoneId)
        return zdt.hour == reminder.hour &&
            zdt.minute == reminder.minute &&
            RepeatMask.contains(reminder.repeatMask, zdt.dayOfWeek)
    }

    fun defaultTitle(type: ReminderType, period: Period?): String = when (type) {
        ReminderType.GLUCOSE_TEST -> {
            if (period != null) "${period.timeLabel}测血糖" else "测血糖提醒"
        }
        ReminderType.MEDICATION -> "用药提醒"
        ReminderType.INSULIN -> "胰岛素提醒"
        ReminderType.POST_MEAL_TIMER -> {
            if (period != null) "${period.timeLabel}测血糖" else "餐后测量提醒"
        }
    }

    fun formatClock(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour, minute)

    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = ((remainingMillis + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatDueTimeHint(
        dueWallMillis: Long,
        nowWallMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dueZdt = Instant.ofEpochMilli(dueWallMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowWallMillis).atZone(zoneId).toLocalDate()
        val dueDate: LocalDate = dueZdt.toLocalDate()
        val clock = formatClock(dueZdt.hour, dueZdt.minute)
        return when {
            dueDate == today -> "$clock 提醒测血糖"
            dueDate == today.plusDays(1) -> "明天 $clock 提醒测血糖"
            else -> "${dueDate.monthValue}月${dueDate.dayOfMonth}日 $clock 提醒测血糖"
        }
    }
}
