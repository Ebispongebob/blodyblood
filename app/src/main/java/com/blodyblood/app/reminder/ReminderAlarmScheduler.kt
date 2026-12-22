package com.blodyblood.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import com.blodyblood.app.data.local.FamilyMemberDao
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.PostMealTimerState
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.data.repository.ReminderRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class ScheduleResult(
    val scheduled: Boolean,
    val exact: Boolean,
    val triggerAtMillis: Long? = null,
    val error: Throwable? = null,
)

@Singleton
class ReminderAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderRepository: ReminderRepository,
    private val familyMemberDao: FamilyMemberDao,
    private val postMealTimerRepository: PostMealTimerRepository,
    private val deliveryStore: ReminderDeliveryStore,
) {
    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    fun scheduleReminder(
        reminder: Reminder,
        fromMillis: Long = System.currentTimeMillis(),
    ): ScheduleResult {
        if (!reminder.enabled || reminder.type == ReminderType.POST_MEAL_TIMER) {
            cancelReminder(reminder.id)
            return ScheduleResult(scheduled = false, exact = false)
        }
        val triggerAt = ReminderTimeCalculator.nextTriggerMillis(
            hour = reminder.hour,
            minute = reminder.minute,
            repeatMask = reminder.repeatMask,
            nowMillis = fromMillis,
        ) ?: run {
            cancelReminder(reminder.id)
            return ScheduleResult(scheduled = false, exact = false)
        }

        val manager = alarmManager ?: return ScheduleResult(
            scheduled = false,
            exact = false,
            error = IllegalStateException("AlarmManager unavailable"),
        )
        val pendingIntent = reminderPendingIntent(
            reminderId = reminder.id,
            expectedTriggerMillis = triggerAt,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return ScheduleResult(scheduled = false, exact = false)

        return setAlarm(
            manager = manager,
            type = AlarmManager.RTC_WAKEUP,
            triggerAtMillis = triggerAt,
            operation = pendingIntent,
        )
    }

    fun cancelReminder(reminderId: Long) {
        val manager = alarmManager ?: return
        val existing = reminderPendingIntent(
            reminderId = reminderId,
            expectedTriggerMillis = 0L,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing != null) {
            manager.cancel(existing)
            existing.cancel()
        }
        ReminderNotificationHelper.cancelReminderNotification(context, reminderId)
    }

    fun schedulePostMealTimer(state: PostMealTimerState): ScheduleResult {
        if (state.status != PostMealTimerStatus.RUNNING || state.period == null) {
            cancelPostMealTimer()
            return ScheduleResult(scheduled = false, exact = false)
        }
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val bootCount = postMealTimerRepository.currentBootCount()
        val remaining = state.remainingMillis(nowWall, nowElapsed, bootCount)
        val triggerElapsed = nowElapsed + remaining
        val expectedDueWall = state.effectiveDueWallMillis(nowWall, nowElapsed, bootCount)

        val manager = alarmManager ?: return ScheduleResult(
            scheduled = false,
            exact = false,
            error = IllegalStateException("AlarmManager unavailable"),
        )
        val pendingIntent = postMealPendingIntent(
            instanceId = state.instanceId,
            expectedDueWallMillis = expectedDueWall,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return ScheduleResult(scheduled = false, exact = false)

        return setAlarm(
            manager = manager,
            type = AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtMillis = triggerElapsed,
            operation = pendingIntent,
        )
    }

    fun cancelPostMealTimer() {
        val manager = alarmManager ?: return
        val existing = postMealPendingIntent(
            instanceId = 0L,
            expectedDueWallMillis = 0L,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing != null) {
            manager.cancel(existing)
            existing.cancel()
        }
        ReminderNotificationHelper.cancelPostMealNotification(context)
    }

    suspend fun rescheduleAll() {
        val enabledReminders = runCatching { reminderRepository.getEnabled() }.getOrDefault(emptyList())
        deliveryStore.pruneStale(enabledReminders.mapTo(HashSet()) { it.id })
        val nowWall = System.currentTimeMillis()
        enabledReminders.forEach { reminder ->
            scheduleReminder(reminder, fromMillis = nowWall)
        }

        val timerState = runCatching { postMealTimerRepository.restoreForScheduling() }.getOrNull() ?: return
        if (timerState.status == PostMealTimerStatus.RUNNING && timerState.period != null) {
            val nowElapsed = SystemClock.elapsedRealtime()
            val bootCount = postMealTimerRepository.currentBootCount()
            val remaining = timerState.remainingMillis(nowWall, nowElapsed, bootCount)
            if (remaining <= 0L) {
                val shouldNotify = postMealTimerRepository.markDue(
                    instanceId = timerState.instanceId,
                    notified = true,
                )
                if (shouldNotify) {
                    val memberName = runCatching { familyMemberDao.getById(timerState.memberId)?.name }.getOrNull()
                    ReminderNotificationHelper.showPostMealDue(
                        context = context,
                        period = timerState.period,
                        instanceId = timerState.instanceId,
                        memberId = timerState.memberId,
                        memberName = memberName,
                    )
                }
            } else {
                schedulePostMealTimer(timerState)
            }
        }
    }

    private fun setAlarm(
        manager: AlarmManager,
        type: Int,
        triggerAtMillis: Long,
        operation: PendingIntent,
    ): ScheduleResult {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            try {
                manager.setExactAndAllowWhileIdle(type, triggerAtMillis, operation)
                return ScheduleResult(
                    scheduled = true,
                    exact = true,
                    triggerAtMillis = triggerAtMillis,
                )
            } catch (_: SecurityException) {
            } catch (e: Throwable) {
                return ScheduleResult(scheduled = false, exact = false, error = e)
            }
        }

        return try {
            manager.setAndAllowWhileIdle(type, triggerAtMillis, operation)
            ScheduleResult(
                scheduled = true,
                exact = false,
                triggerAtMillis = triggerAtMillis,
            )
        } catch (e: Throwable) {
            ScheduleResult(scheduled = false, exact = false, error = e)
        }
    }

    private fun reminderPendingIntent(
        reminderId: Long,
        expectedTriggerMillis: Long,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_REMINDER_ALARM
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_EXPECTED_TRIGGER_MILLIS, expectedTriggerMillis)
        }
        val requestCode = REQUEST_CODE_REMINDER_BASE + (reminderId.toInt() and 0x00FFFFFF)
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun postMealPendingIntent(
        instanceId: Long,
        expectedDueWallMillis: Long,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_POST_MEAL_ALARM
            putExtra(EXTRA_TIMER_INSTANCE_ID, instanceId)
            putExtra(EXTRA_EXPECTED_TRIGGER_MILLIS, expectedDueWallMillis)
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_POST_MEAL, intent, flags)
    }

    companion object {
        const val ACTION_REMINDER_ALARM = "com.blodyblood.app.action.REMINDER_ALARM"
        const val ACTION_POST_MEAL_ALARM = "com.blodyblood.app.action.POST_MEAL_ALARM"

        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_TIMER_INSTANCE_ID = "extra_timer_instance_id"
        const val EXTRA_EXPECTED_TRIGGER_MILLIS = "extra_expected_trigger_millis"

        private const val REQUEST_CODE_REMINDER_BASE = 100_000
        private const val REQUEST_CODE_POST_MEAL = 200_000
    }
}
