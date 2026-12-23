package com.blodyblood.app.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.blodyblood.app.MainActivity
import com.blodyblood.app.R
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.widget.InternalNavToken

object ReminderNotificationHelper {
    const val EXTRA_NAV_ACTION = "com.blodyblood.app.extra.REMINDER_NAV_ACTION"
    const val EXTRA_PERIOD = "com.blodyblood.app.extra.REMINDER_PERIOD"
    const val EXTRA_REMINDER_ID = "com.blodyblood.app.extra.REMINDER_ID"
    const val EXTRA_TIMER_INSTANCE_ID = "com.blodyblood.app.extra.TIMER_INSTANCE_ID"
    const val EXTRA_EVENT_TOKEN = "com.blodyblood.app.extra.EVENT_TOKEN"
    const val EXTRA_MEMBER_ID = "com.blodyblood.app.extra.REMINDER_MEMBER_ID"

    const val NAV_ADD_RECORD = "add_record"
    const val NAV_EDIT_REMINDER = "edit_reminder"
    const val NAV_POST_MEAL_RECORD = "post_meal_record"

    private const val NOTIFICATION_ID_REMINDER_BASE = 300_000
    private const val NOTIFICATION_ID_POST_MEAL = 400_000
    private const val CONTENT_PI_REMINDER_BASE = 500_000
    private const val CONTENT_PI_POST_MEAL = 600_000

    fun reminderNotificationId(reminderId: Long): Int =
        NOTIFICATION_ID_REMINDER_BASE + (reminderId.toInt() and 0x00FFFFFF)

    fun showScheduledReminder(
        context: Context,
        reminder: Reminder,
        expectedTriggerMillis: Long,
        memberName: String? = null,
    ): Boolean {
        ReminderChannels.ensureCreated(context)
        val status = ReminderPermissionHelper.inspect(context)
        if (!status.canPostNotifications) return false

        val channelId = ReminderChannels.channelIdFor(
            soundEnabled = reminder.soundEnabled,
            vibrateEnabled = reminder.vibrate,
        )

        val token = "reminder_${reminder.id}_$expectedTriggerMillis"
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_EVENT_TOKEN, token)
            putExtra(EXTRA_MEMBER_ID, reminder.memberId)
            InternalNavToken.attach(context, this)
            when (reminder.type) {
                ReminderType.GLUCOSE_TEST -> {
                    putExtra(EXTRA_NAV_ACTION, NAV_ADD_RECORD)
                    putExtra(EXTRA_REMINDER_ID, reminder.id)
                    reminder.period?.let { putExtra(EXTRA_PERIOD, it.name) }
                }
                ReminderType.MEDICATION, ReminderType.INSULIN -> {
                    putExtra(EXTRA_NAV_ACTION, NAV_EDIT_REMINDER)
                    putExtra(EXTRA_REMINDER_ID, reminder.id)
                }
                ReminderType.POST_MEAL_TIMER -> {
                    putExtra(EXTRA_NAV_ACTION, NAV_ADD_RECORD)
                    reminder.period?.let { putExtra(EXTRA_PERIOD, it.name) }
                }
            }
        }

        val contentIntent = PendingIntent.getActivity(
            context,
            CONTENT_PI_REMINDER_BASE + (reminder.id.toInt() and 0x00FFFFFF),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val baseTitle = reminder.title.ifBlank {
            ReminderTimeCalculator.defaultTitle(reminder.type, reminder.period)
        }
        val cleanMemberName = memberName?.trim()?.takeIf { it.isNotEmpty() }
        val displayTitle = if (cleanMemberName != null) "【$cleanMemberName】$baseTitle" else baseTitle
        val privateText = when (reminder.type) {
            ReminderType.GLUCOSE_TEST -> {
                val periodText = reminder.period?.timeLabel?.let { "${it}测血糖时间到了，" } ?: "测血糖时间到了，"
                "${periodText}点击记录本次血糖"
            }
            ReminderType.MEDICATION, ReminderType.INSULIN -> {
                val medPart = listOfNotNull(
                    reminder.medicineName?.takeIf { it.isNotBlank() },
                    reminder.dose?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (medPart.isNotEmpty()) "$medPart，点击查看提醒" else "到点提醒，点击查看详情"
            }
            ReminderType.POST_MEAL_TIMER -> "测量时间到了，点击记录血糖"
        }

        val publicTitle = when (reminder.type) {
            ReminderType.GLUCOSE_TEST -> "测糖提醒"
            ReminderType.MEDICATION -> "用药提醒"
            ReminderType.INSULIN -> "胰岛素提醒"
            ReminderType.POST_MEAL_TIMER -> "测量提醒"
        }
        val publicText = when (reminder.type) {
            ReminderType.GLUCOSE_TEST -> "到点测量血糖"
            ReminderType.MEDICATION, ReminderType.INSULIN -> "到点提醒，解锁查看详情"
            ReminderType.POST_MEAL_TIMER -> "餐后测量时间到了"
        }

        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(publicTitle)
            .setContentText(publicText)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(displayTitle)
            .setContentText(privateText)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(
                reminderNotificationId(reminder.id),
                notification,
            )
            true
        }.getOrDefault(false)
    }

    fun showPostMealDue(
        context: Context,
        period: Period,
        instanceId: Long,
        memberId: Long,
        memberName: String? = null,
    ): Boolean {
        ReminderChannels.ensureCreated(context)
        val status = ReminderPermissionHelper.inspect(context)
        if (!status.canPostNotifications) return false

        val channelId = ReminderChannels.SOUND_VIBRATE
        val token = "timer_$instanceId"
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_EVENT_TOKEN, token)
            putExtra(EXTRA_NAV_ACTION, NAV_POST_MEAL_RECORD)
            putExtra(EXTRA_PERIOD, period.name)
            putExtra(EXTRA_TIMER_INSTANCE_ID, instanceId)
            putExtra(EXTRA_MEMBER_ID, memberId)
            InternalNavToken.attach(context, this)
        }

        val contentIntent = PendingIntent.getActivity(
            context,
            CONTENT_PI_POST_MEAL,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("测量提醒")
            .setContentText("餐后测量时间到了")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        val cleanMemberName = memberName?.trim()?.takeIf { it.isNotEmpty() }
        val baseTitle = "${period.timeLabel}测量时间到了"
        val privateTitle = if (cleanMemberName != null) "【$cleanMemberName】$baseTitle" else baseTitle

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(privateTitle)
            .setContentText("可以记录这次测量了")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID_POST_MEAL,
                notification,
            )
            true
        }.getOrDefault(false)
    }

    fun cancelReminderNotification(context: Context, reminderId: Long) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(reminderNotificationId(reminderId))
        }
    }

    fun cancelPostMealNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_POST_MEAL)
        }
    }
}
