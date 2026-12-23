package com.blodyblood.app.widget

import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.repository.PostMealTimerState
import com.blodyblood.app.data.repository.PostMealTimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class GlucoseWidgetLogicTest {

    private class FakeDisclosureStore : DisclosureKeyValueStore {
        private val map = mutableMapOf<String, Long>()
        override fun getLong(key: String, defaultValue: Long): Long = map[key] ?: defaultValue
        override fun putLong(key: String, value: Long) {
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
        override fun clearAll() {
            map.clear()
        }
    }

    private fun record(
        id: Long,
        memberId: Long = 1L,
        valueMmol: Double = 6.2,
        period: Period = Period.AFTER_LUNCH,
        measuredAt: Long,
    ) = GlucoseRecord(
        id = id,
        memberId = memberId,
        valueMmol = valueMmol,
        period = period,
        measuredAt = measuredAt,
        createdAt = measuredAt,
        updatedAt = measuredAt,
    )

    @Test
    fun disclosure_defaultsToMasked_andTogglesForActiveMember() {
        val policy = WidgetDisclosurePolicy(FakeDisclosureStore())

        assertFalse(policy.isRevealed(appWidgetId = 10, memberId = 1L))
        assertTrue(policy.toggle(appWidgetId = 10, memberId = 1L))
        assertTrue(policy.isRevealed(appWidgetId = 10, memberId = 1L))
        assertFalse(policy.isRevealed(appWidgetId = 10, memberId = 2L))
        assertFalse(policy.toggle(appWidgetId = 10, memberId = 1L))
        assertFalse(policy.isRevealed(appWidgetId = 10, memberId = 1L))
    }

    @Test
    fun disclosure_switchMemberAndBack_alwaysRemasksMemberA() {
        val policy = WidgetDisclosurePolicy(FakeDisclosureStore())

        // Member A explicitly reveals
        policy.toggle(appWidgetId = 10, memberId = 1L)
        assertTrue(policy.isRevealed(appWidgetId = 10, memberId = 1L))

        // Switching A -> B invokes clearAll()
        policy.clearAll()
        assertFalse(policy.isRevealed(appWidgetId = 10, memberId = 2L))

        // Switching B -> A invokes clearAll(), and even without it A must remain masked
        policy.clearAll()
        assertFalse(policy.isRevealed(appWidgetId = 10, memberId = 1L))
    }

    @Test
    fun disclosure_forgetDeletesOnlyRemovedWidgets_andClearAllHandlesBackupRestore() {
        val policy = WidgetDisclosurePolicy(FakeDisclosureStore())
        policy.toggle(appWidgetId = 1, memberId = 1L)
        policy.toggle(appWidgetId = 2, memberId = 1L)

        policy.forget(intArrayOf(1))
        assertFalse(policy.isRevealed(appWidgetId = 1, memberId = 1L))
        assertTrue(policy.isRevealed(appWidgetId = 2, memberId = 1L))

        policy.clearAll()
        assertFalse(policy.isRevealed(appWidgetId = 2, memberId = 1L))
    }

    @Test
    fun disclosure_rejectsInvalidMemberId() {
        val policy = WidgetDisclosurePolicy(FakeDisclosureStore())
        assertFalse(policy.toggle(appWidgetId = 5, memberId = 0L))
        assertFalse(policy.toggle(appWidgetId = 5, memberId = -1L))
        assertFalse(policy.isRevealed(appWidgetId = 5, memberId = 0L))
    }

    @Test
    fun requestCodes_areUniqueAcrossActionsSlotsAndWidgetIds() {
        val codes = mutableSetOf<Int>()
        for (widgetId in listOf(0, 1, 2, 17, 1024, 65535)) {
            for (action in WidgetNavAction.entries) {
                for (slot in 0..2) {
                    val code = WidgetRequestCodes.activity(widgetId, action, slot)
                    assertTrue("Code must be positive: $code", code > 0)
                    assertTrue(
                        "Collision for widgetId=$widgetId action=$action slot=$slot code=$code",
                        codes.add(code),
                    )
                }
            }
        }
        // Privacy button slot must not collide with root or record button for same widget
        val rootOpen = WidgetRequestCodes.activity(42, WidgetNavAction.OPEN_RECORDS, WidgetRequestCodes.SLOT_ROOT)
        val recordQuick = WidgetRequestCodes.activity(42, WidgetNavAction.QUICK_RECORD, WidgetRequestCodes.SLOT_RECORD_BUTTON)
        val privacy = WidgetRequestCodes.privacy(42)
        assertEquals(3, setOf(rootOpen, recordQuick, privacy).size)
    }

    @Test
    fun internalNavTokenVerifier_acceptsExactMatchAndRejectsSpoofed() {
        val expected = "abcdef1234567890abcdef1234567890"
        assertTrue(InternalNavTokenVerifier.isValid(expected, expected))
        assertFalse(InternalNavTokenVerifier.isValid(expected, null))
        assertFalse(InternalNavTokenVerifier.isValid(expected, ""))
        assertFalse(InternalNavTokenVerifier.isValid(expected, "   "))
        assertFalse(InternalNavTokenVerifier.isValid(expected, "abcdef1234567890abcdef1234567891"))
        assertFalse(InternalNavTokenVerifier.isValid(null, expected))
    }

    @Test
    fun summaryFormatter_maskedStateHidesAllHealthData_andKeepsRoutesDistinct() {
        val zone = ZoneId.of("Asia/Shanghai")
        val today = LocalDate.of(2026, 12, 23)
        val noon = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

        val state = WidgetSummaryFormatter.build(
            records = listOf(record(id = 1L, valueMmol = 7.4, measuredAt = noon)),
            unit = GlucoseUnit.MMOL,
            revealed = false,
            today = today,
            zone = zone,
        )
        assertFalse(state.revealed)
        assertEquals("•••", state.valueText)
        assertEquals("", state.unitText)
        assertEquals(0, state.todayCount)
        assertEquals(WidgetNavAction.OPEN_RECORDS, state.rootAction)
        assertEquals(WidgetNavAction.QUICK_RECORD, state.recordButtonAction)
    }

    @Test
    fun summaryFormatter_emptyState_returnsPlaceholderAndZeroCount() {
        val zone = ZoneId.of("Asia/Shanghai")
        val today = LocalDate.of(2026, 12, 23)

        val state = WidgetSummaryFormatter.build(
            records = emptyList(),
            unit = GlucoseUnit.MMOL,
            revealed = true,
            today = today,
            zone = zone,
        )
        assertTrue(state.revealed)
        assertTrue(state.isEmpty)
        assertEquals("暂无记录", state.valueText)
        assertEquals("", state.unitText)
        assertEquals(0, state.todayCount)
    }

    @Test
    fun summaryFormatter_handlesMidnightBoundaryOrderingAndUnits() {
        val zone = ZoneId.of("Asia/Shanghai")
        val today = LocalDate.of(2026, 12, 23)
        val yesterdayEnd = today.atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val todayNoon = today.atTime(12, 5).atZone(zone).toInstant().toEpochMilli()
        val tomorrowStart = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val records = listOf(
            record(id = 1L, valueMmol = 5.0, measuredAt = yesterdayEnd),
            record(id = 2L, valueMmol = 5.5, measuredAt = todayStart),
            record(id = 3L, valueMmol = 6.1, measuredAt = todayNoon, period = Period.BEFORE_LUNCH),
            record(id = 4L, valueMmol = 6.8, measuredAt = todayNoon, period = Period.AFTER_LUNCH),
            record(id = 5L, valueMmol = 7.2, measuredAt = tomorrowStart),
        )

        val mmolState = WidgetSummaryFormatter.build(
            records = records,
            unit = GlucoseUnit.MMOL,
            revealed = true,
            today = today,
            zone = zone,
        )
        // Latest is tomorrowStart (sorted by measuredAt then id), todayCount includes ONLY [todayStart, tomorrowStart)
        assertEquals("7.2", mmolState.valueText)
        assertEquals("mmol/L", mmolState.unitText)
        assertEquals(3, mmolState.todayCount)
        assertTrue(mmolState.measurementText.contains("12月24日 00:00"))

        val tieBreakState = WidgetSummaryFormatter.build(
            records = listOf(records[2], records[3]),
            unit = GlucoseUnit.MGDL,
            revealed = true,
            today = today,
            zone = zone,
        )
        // Same measuredAt -> higher id wins (id=4, 6.8 mmol/L -> 123 mg/dL via 18.0182)
        assertEquals("123", tieBreakState.valueText)
        assertEquals("mg/dL", tieBreakState.unitText)
        assertEquals(2, tieBreakState.todayCount)
        assertTrue(tieBreakState.measurementText.contains("午餐后"))
    }

    @Test
    fun timerFormatter_producesConciseStatesAndDueTime() {
        val zone = ZoneId.of("Asia/Shanghai")
        val baseWall = LocalDate.of(2026, 12, 23).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

        val idle = WidgetTimerFormatter.build(
            timer = PostMealTimerState(),
            activeMemberId = 1L,
            nowWallMillis = baseWall,
            nowElapsedRealtime = 10_000L,
            currentBootCount = 1,
            zone = zone,
        )
        assertEquals(WidgetTimerKind.IDLE, idle.kind)
        assertEquals("开始计时", idle.statusText)

        val running = WidgetTimerFormatter.build(
            timer = PostMealTimerState(
                status = PostMealTimerStatus.RUNNING,
                instanceId = 100L,
                memberId = 1L,
                period = Period.AFTER_LUNCH,
                startedWallMillis = baseWall,
                dueWallMillis = baseWall + 3_600_000L,
                startedElapsedRealtime = 10_000L,
                durationMillis = 3_600_000L,
                bootCountAtStart = 1,
            ),
            activeMemberId = 1L,
            nowWallMillis = baseWall,
            nowElapsedRealtime = 10_000L,
            currentBootCount = 1,
            zone = zone,
        )
        assertEquals(WidgetTimerKind.RUNNING, running.kind)
        assertEquals("13:00", running.statusText)
        assertEquals("到期", running.detailText)
        assertEquals("午餐后", running.titleText)

        val due = WidgetTimerFormatter.build(
            timer = PostMealTimerState(
                status = PostMealTimerStatus.DUE,
                instanceId = 100L,
                memberId = 1L,
                period = Period.AFTER_LUNCH,
                cheatMeal = true,
            ),
            activeMemberId = 1L,
            nowWallMillis = baseWall,
            nowElapsedRealtime = 10_000L,
            currentBootCount = 1,
            zone = zone,
        )
        assertEquals(WidgetTimerKind.DUE, due.kind)
        assertEquals("时间到了", due.statusText)
        assertEquals("点击记录", due.detailText)

        val otherMember = WidgetTimerFormatter.build(
            timer = PostMealTimerState(
                status = PostMealTimerStatus.DUE,
                instanceId = 100L,
                memberId = 1L,
                period = Period.AFTER_LUNCH,
                cheatMeal = true,
            ),
            activeMemberId = 2L,
            nowWallMillis = baseWall,
            nowElapsedRealtime = 10_000L,
            currentBootCount = 1,
            zone = zone,
        )
        assertEquals(WidgetTimerKind.OTHER_MEMBER, otherMember.kind)
        assertEquals("切换查看", otherMember.statusText)
        assertEquals("打开设置", otherMember.detailText)
    }

    @Test
    fun timerActionRouter_preservesDueContextWithoutClearing_andBlocksCrossMemberJump() {
        val baseWall = 1_000_000L
        val dueTimer = PostMealTimerState(
            status = PostMealTimerStatus.DUE,
            instanceId = 777L,
            memberId = 1L,
            period = Period.AFTER_LUNCH,
            cheatMeal = true,
        )

        // Idle -> OpenReminders
        assertEquals(
            WidgetTimerRouteDecision.OpenReminders,
            WidgetTimerActionRouter.decide(PostMealTimerState(), 1L, baseWall, 0L, 1),
        )

        // Running -> OpenReminders
        val runningTimer = PostMealTimerState(
            status = PostMealTimerStatus.RUNNING,
            instanceId = 777L,
            memberId = 1L,
            period = Period.AFTER_LUNCH,
            startedWallMillis = baseWall,
            dueWallMillis = baseWall + 60_000L,
            startedElapsedRealtime = 0L,
            durationMillis = 60_000L,
            bootCountAtStart = 1,
        )
        assertEquals(
            WidgetTimerRouteDecision.OpenReminders,
            WidgetTimerActionRouter.decide(runningTimer, 1L, baseWall, 10_000L, 1),
        )

        // Cross-member (even when DUE) -> OpenReminders (no cross-member jump!)
        assertEquals(
            WidgetTimerRouteDecision.OpenReminders,
            WidgetTimerActionRouter.decide(dueTimer, activeMemberId = 2L, baseWall, 0L, 1),
        )

        // Owning member DUE -> OpenDueRecord with full context (and pure function cannot clear state)
        assertEquals(
            WidgetTimerRouteDecision.OpenDueRecord(
                period = Period.AFTER_LUNCH,
                memberId = 1L,
                cheatMeal = true,
                timerInstanceId = 777L,
            ),
            WidgetTimerActionRouter.decide(dueTimer, activeMemberId = 1L, baseWall, 0L, 1),
        )

        // Running timer whose elapsed time has reached duration -> also routes to OpenDueRecord
        assertEquals(
            WidgetTimerRouteDecision.OpenDueRecord(
                period = Period.AFTER_LUNCH,
                memberId = 1L,
                cheatMeal = false,
                timerInstanceId = 777L,
            ),
            WidgetTimerActionRouter.decide(runningTimer, activeMemberId = 1L, baseWall, 60_000L, 1),
        )
    }

    @Test
    fun widgetNavAction_fromExtra_rejectsUnknownActions() {
        assertEquals(WidgetNavAction.QUICK_RECORD, WidgetNavAction.fromExtra("quick_record"))
        assertEquals(WidgetNavAction.OPEN_RECORDS, WidgetNavAction.fromExtra("open_records"))
        assertEquals(WidgetNavAction.OPEN_REMINDERS, WidgetNavAction.fromExtra("open_reminders"))
        assertEquals(WidgetNavAction.POST_MEAL_TIMER, WidgetNavAction.fromExtra("post_meal_timer"))
        assertEquals(null, WidgetNavAction.fromExtra("unknown"))
        assertEquals(null, WidgetNavAction.fromExtra(null))
    }
}
