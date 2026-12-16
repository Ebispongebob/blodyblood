package com.blodyblood.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object ReminderChannels {
    const val SOUND_VIBRATE = "reminder_sound_vibrate"
    const val SOUND_ONLY = "reminder_sound_only"
    const val VIBRATE_ONLY = "reminder_vibrate_only"
    const val SILENT = "reminder_silent"

    val ALL_CHANNEL_IDS: List<String> = listOf(
        SOUND_VIBRATE,
        SOUND_ONLY,
        VIBRATE_ONLY,
        SILENT,
    )

    fun channelIdFor(soundEnabled: Boolean, vibrateEnabled: Boolean): String = when {
        soundEnabled && vibrateEnabled -> SOUND_VIBRATE
        soundEnabled && !vibrateEnabled -> SOUND_ONLY
        !soundEnabled && vibrateEnabled -> VIBRATE_ONLY
        else -> SILENT
    }

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val specs = listOf(
            ChannelSpec(
                id = SOUND_VIBRATE,
                name = "提醒（铃声与振动）",
                description = "测糖、用药、胰岛素及餐后倒计时提醒（默认提示音并振动）",
                sound = defaultSoundUri,
                vibrate = true,
            ),
            ChannelSpec(
                id = SOUND_ONLY,
                name = "提醒（仅铃声）",
                description = "测糖、用药与胰岛素提醒（默认提示音，不振动）",
                sound = defaultSoundUri,
                vibrate = false,
            ),
            ChannelSpec(
                id = VIBRATE_ONLY,
                name = "提醒（仅振动）",
                description = "测糖、用药与胰岛素提醒（静音，仅振动）",
                sound = null,
                vibrate = true,
            ),
            ChannelSpec(
                id = SILENT,
                name = "提醒（静音提示）",
                description = "测糖、用药与胰岛素提醒（静音且不振动）",
                sound = null,
                vibrate = false,
            ),
        )

        val toCreate = specs.mapNotNull { spec ->
            if (manager.getNotificationChannel(spec.id) != null) return@mapNotNull null
            NotificationChannel(spec.id, spec.name, NotificationManager.IMPORTANCE_HIGH).apply {
                description = spec.description
                enableVibration(spec.vibrate)
                if (spec.vibrate) {
                    vibrationPattern = longArrayOf(0L, 250L, 150L, 250L)
                }
                setSound(spec.sound, if (spec.sound != null) audioAttrs else null)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
        }
        if (toCreate.isNotEmpty()) {
            manager.createNotificationChannels(toCreate)
        }
    }

    private data class ChannelSpec(
        val id: String,
        val name: String,
        val description: String,
        val sound: Uri?,
        val vibrate: Boolean,
    )
}

data class ReminderPermissionStatus(
    val runtimeNotificationGranted: Boolean,
    val appNotificationsEnabled: Boolean,
    val disabledChannelNames: List<String>,
    val exactAlarmAllowed: Boolean,
    val requiresNotificationRuntimePermission: Boolean,
    val requiresExactAlarmSetting: Boolean,
) {
    val canPostNotifications: Boolean
        get() = runtimeNotificationGranted && appNotificationsEnabled

    val hasDisabledChannels: Boolean
        get() = disabledChannelNames.isNotEmpty()
}

object ReminderPermissionHelper {
    fun inspect(context: Context): ReminderPermissionStatus {
        val requiresRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val runtimeGranted = if (requiresRuntime) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val disabledChannels = if (notificationManager != null) {
            ReminderChannels.ALL_CHANNEL_IDS.mapNotNull { id ->
                val channel = notificationManager.getNotificationChannel(id)
                if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                    channel.name?.toString().orEmpty().ifBlank { id }
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }

        val requiresExactSetting = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val exactAllowed = if (requiresExactSetting) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }

        return ReminderPermissionStatus(
            runtimeNotificationGranted = runtimeGranted,
            appNotificationsEnabled = appEnabled,
            disabledChannelNames = disabledChannels,
            exactAlarmAllowed = exactAllowed,
            requiresNotificationRuntimePermission = requiresRuntime,
            requiresExactAlarmSetting = requiresExactSetting,
        )
    }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            notificationSettingsIntent(context)
        }
}
