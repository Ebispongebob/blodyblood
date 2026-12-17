package com.blodyblood.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.blodyblood.app.data.local.FamilyMemberDao
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.data.repository.ReminderRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var familyMemberDao: FamilyMemberDao
    @Inject lateinit var postMealTimerRepository: PostMealTimerRepository
    @Inject lateinit var scheduler: ReminderAlarmScheduler
    @Inject lateinit var deliveryStore: ReminderDeliveryStore

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ReminderAlarmScheduler.ACTION_REMINDER_ALARM -> handleScheduledReminder(context, intent)
                    ReminderAlarmScheduler.ACTION_POST_MEAL_ALARM -> handlePostMealTimer(context, intent)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleScheduledReminder(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(ReminderAlarmScheduler.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return
        val expectedTrigger = intent.getLongExtra(ReminderAlarmScheduler.EXTRA_EXPECTED_TRIGGER_MILLIS, -1L)

        val reminder = reminderRepository.getById(reminderId)
        if (reminder == null || !reminder.enabled) {
            scheduler.cancelReminder(reminderId)
            deliveryStore.remove(reminderId)
            return
        }

        val now = System.currentTimeMillis()
        val effectiveTrigger = if (expectedTrigger > 0L) expectedTrigger else now
        if (expectedTrigger > 0L) {
            val matchesSchedule = ReminderTimeCalculator.matchesReminderSchedule(reminder, expectedTrigger)
            val tooEarly = now < expectedTrigger - EARLY_TOLERANCE_MILLIS
            if (!matchesSchedule || tooEarly) {
                scheduler.scheduleReminder(reminder, fromMillis = now)
                return
            }
        }

        val shouldNotify = deliveryStore.claimDeliveryIfNew(
            reminderId = reminder.id,
            expectedTriggerMillis = effectiveTrigger,
        )
        if (shouldNotify) {
            val memberName = runCatching { familyMemberDao.getById(reminder.memberId)?.name }.getOrNull()
            ReminderNotificationHelper.showScheduledReminder(
                context = context,
                reminder = reminder,
                expectedTriggerMillis = effectiveTrigger,
                memberName = memberName,
            )
        }

        val nextBase = maxOf(now, effectiveTrigger) + 1_000L
        scheduler.scheduleReminder(reminder, fromMillis = nextBase)
    }

    private suspend fun handlePostMealTimer(context: Context, intent: Intent) {
        val instanceId = intent.getLongExtra(ReminderAlarmScheduler.EXTRA_TIMER_INSTANCE_ID, -1L)
        if (instanceId <= 0L) return

        val state = postMealTimerRepository.currentState()
        if (state.status != PostMealTimerStatus.RUNNING || state.instanceId != instanceId) {
            return
        }
        val period = state.period ?: return

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val bootCount = postMealTimerRepository.currentBootCount()
        val remaining = state.remainingMillis(nowWall, nowElapsed, bootCount)
        if (remaining > TIMER_EARLY_TOLERANCE_MILLIS) {
            scheduler.schedulePostMealTimer(state)
            return
        }

        val firstDue = postMealTimerRepository.markDue(instanceId = instanceId, notified = true)
        if (firstDue) {
            val memberName = runCatching { familyMemberDao.getById(state.memberId)?.name }.getOrNull()
            ReminderNotificationHelper.showPostMealDue(
                context = context,
                period = period,
                instanceId = instanceId,
                memberId = state.memberId,
                memberName = memberName,
            )
        }
    }

    private companion object {
        const val EARLY_TOLERANCE_MILLIS = 60_000L
        const val TIMER_EARLY_TOLERANCE_MILLIS = 5_000L
    }
}
