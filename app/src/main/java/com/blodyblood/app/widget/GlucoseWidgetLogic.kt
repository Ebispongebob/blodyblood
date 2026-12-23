package com.blodyblood.app.widget

import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.repository.PostMealTimerState
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.domain.formatGlucose
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class WidgetNavAction(val extraValue: String, val code: Int) {
    QUICK_RECORD("quick_record", 1),
    OPEN_RECORDS("open_records", 2),
    OPEN_REMINDERS("open_reminders", 3),
    POST_MEAL_TIMER("post_meal_timer", 4);

    companion object {
        fun fromExtra(raw: String?): WidgetNavAction? =
            entries.firstOrNull { it.extraValue == raw }
    }
}

object WidgetRequestCodes {
    const val BASE = 70_000
    const val SLOT_ROOT = 0
    const val SLOT_RECORD_BUTTON = 1
    const val SLOT_PRIVACY_BUTTON = 2

    /**
     * Collision-free PendingIntent requestCode derived from (appWidgetId, slot, actionCode).
     * Never uses hashCode().and(0x7).
     */
    fun activity(appWidgetId: Int, action: WidgetNavAction, slot: Int): Int {
        require(slot in 0..3) { "slot out of range: $slot" }
        val maskedId = appWidgetId and 0xFFFF
        return BASE + maskedId * 32 + slot * 8 + (action.code and 0x7)
    }

    fun privacy(appWidgetId: Int): Int =
        activity(appWidgetId, WidgetNavAction.OPEN_RECORDS, SLOT_PRIVACY_BUTTON)
}

object InternalNavTokenVerifier {
    const val EXTRA_SOURCE_TOKEN = "com.blodyblood.app.extra.INTERNAL_NAV_TOKEN"

    fun isValid(expectedToken: String?, actualToken: String?): Boolean {
        if (expectedToken.isNullOrBlank() || actualToken.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            expectedToken.toByteArray(Charsets.UTF_8),
            actualToken.toByteArray(Charsets.UTF_8),
        )
    }
}

/**
 * Pure key-value backing interface so disclosure rules can be unit-tested without Android framework.
 */
interface DisclosureKeyValueStore {
    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)
    fun remove(key: String)
    fun clearAll()
}

class WidgetDisclosurePolicy(private val store: DisclosureKeyValueStore) {
    fun isRevealed(appWidgetId: Int, memberId: Long): Boolean =
        memberId > 0L && store.getLong(key(appWidgetId), UNSET_MEMBER_ID) == memberId

    fun toggle(appWidgetId: Int, memberId: Long): Boolean {
        if (memberId <= 0L) return false
        val k = key(appWidgetId)
        val currentlyRevealed = store.getLong(k, UNSET_MEMBER_ID) == memberId
        return if (currentlyRevealed) {
            store.putLong(k, UNSET_MEMBER_ID)
            false
        } else {
            store.putLong(k, memberId)
            true
        }
    }

    fun forget(appWidgetIds: IntArray) {
        appWidgetIds.forEach { store.remove(key(it)) }
    }

    /**
     * Must be invoked whenever the active member changes or backup restore modifies records/members
     * so returning to a previously revealed member always starts masked.
     */
    fun clearAll() {
        store.clearAll()
    }

    internal fun key(appWidgetId: Int): String = "widget_${appWidgetId}_member"

    companion object {
        const val UNSET_MEMBER_ID = -1L
    }
}

data class SummaryDisplayState(
    val revealed: Boolean,
    val isEmpty: Boolean,
    val valueText: String,
    val unitText: String,
    val measurementText: String,
    val todayCount: Int,
    val rootAction: WidgetNavAction = WidgetNavAction.OPEN_RECORDS,
    val recordButtonAction: WidgetNavAction = WidgetNavAction.QUICK_RECORD,
)

object WidgetSummaryFormatter {
    private val measureDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE)

    fun build(
        records: List<GlucoseRecord>,
        unit: GlucoseUnit,
        revealed: Boolean,
        today: LocalDate,
        zone: ZoneId,
    ): SummaryDisplayState {
        val sorted = records.sortedWith(compareBy<GlucoseRecord> { it.measuredAt }.thenBy { it.id })
        val latest = sorted.lastOrNull()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val nextDayStart = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayCount = sorted.count { it.measuredAt >= dayStart && it.measuredAt < nextDayStart }

        if (!revealed) {
            return SummaryDisplayState(
                revealed = false,
                isEmpty = latest == null,
                valueText = "•••",
                unitText = "",
                measurementText = "日期时段已隐藏",
                todayCount = 0,
            )
        }
        if (latest == null) {
            return SummaryDisplayState(
                revealed = true,
                isEmpty = true,
                valueText = "暂无记录",
                unitText = "",
                measurementText = "点击记录新增血糖",
                todayCount = 0,
            )
        }
        val measuredAt = Instant.ofEpochMilli(latest.measuredAt).atZone(zone)
        return SummaryDisplayState(
            revealed = true,
            isEmpty = false,
            valueText = formatGlucose(latest.valueMmol, unit),
            unitText = unit.symbol,
            measurementText = "${latest.period.timeLabel} · ${measureDateFormatter.format(measuredAt)}",
            todayCount = todayCount,
        )
    }
}

enum class WidgetTimerKind { IDLE, RUNNING, DUE, OTHER_MEMBER }

data class TimerDisplayState(
    val kind: WidgetTimerKind,
    val titleText: String,
    val statusText: String,
    val detailText: String,
)

object WidgetTimerFormatter {
    private val dueTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    /**
     * Concise, high-priority copy designed to remain legible without truncation even at 2.0x font scale
     * inside a 2x2 launcher cell.
     */
    fun build(
        timer: PostMealTimerState,
        activeMemberId: Long,
        nowWallMillis: Long,
        nowElapsedRealtime: Long,
        currentBootCount: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): TimerDisplayState {
        if (timer.isActive && timer.memberId != activeMemberId) {
            return TimerDisplayState(
                kind = WidgetTimerKind.OTHER_MEMBER,
                titleText = "餐后计时",
                statusText = "切换查看",
                detailText = "打开设置",
            )
        }
        if (!timer.isActive || timer.status == PostMealTimerStatus.IDLE) {
            return TimerDisplayState(
                kind = WidgetTimerKind.IDLE,
                titleText = "餐后计时",
                statusText = "开始计时",
                detailText = "选择餐后",
            )
        }
        val remaining = timer.remainingMillis(
            nowWallMillis = nowWallMillis,
            nowElapsedRealtime = nowElapsedRealtime,
            currentBootCount = currentBootCount,
        )
        if (timer.status == PostMealTimerStatus.DUE || remaining <= 0L) {
            return TimerDisplayState(
                kind = WidgetTimerKind.DUE,
                titleText = timer.period?.timeLabel ?: "餐后计时",
                statusText = "时间到了",
                detailText = "点击记录",
            )
        }
        val dueMillis = timer.effectiveDueWallMillis(
            nowWallMillis = nowWallMillis,
            nowElapsedRealtime = nowElapsedRealtime,
            currentBootCount = currentBootCount,
        )
        val dueText = dueTimeFormatter.format(Instant.ofEpochMilli(dueMillis).atZone(zone))
        return TimerDisplayState(
            kind = WidgetTimerKind.RUNNING,
            titleText = timer.period?.timeLabel ?: "餐后计时",
            statusText = dueText,
            detailText = "到期",
        )
    }
}

sealed interface WidgetTimerRouteDecision {
    data object OpenReminders : WidgetTimerRouteDecision
    data class OpenDueRecord(
        val period: Period,
        val memberId: Long,
        val cheatMeal: Boolean,
        val timerInstanceId: Long,
    ) : WidgetTimerRouteDecision
}

object WidgetTimerActionRouter {
    /**
     * Decides where tapping the 2x2 post-meal timer widget should navigate.
     * Deliberately NEVER clears the timer here so backing out without saving preserves DUE state.
     */
    fun decide(
        timer: PostMealTimerState,
        activeMemberId: Long,
        nowWallMillis: Long,
        nowElapsedRealtime: Long,
        currentBootCount: Int,
    ): WidgetTimerRouteDecision {
        if (!timer.isActive || timer.memberId != activeMemberId) {
            return WidgetTimerRouteDecision.OpenReminders
        }
        val remaining = timer.remainingMillis(
            nowWallMillis = nowWallMillis,
            nowElapsedRealtime = nowElapsedRealtime,
            currentBootCount = currentBootCount,
        )
        val period = timer.period
        val isDue = timer.status == PostMealTimerStatus.DUE || remaining <= 0L
        return if (isDue && period != null) {
            WidgetTimerRouteDecision.OpenDueRecord(
                period = period,
                memberId = timer.memberId,
                cheatMeal = timer.cheatMeal,
                timerInstanceId = timer.instanceId,
            )
        } else {
            WidgetTimerRouteDecision.OpenReminders
        }
    }
}
