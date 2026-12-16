package com.blodyblood.app

import android.app.Application
import com.blodyblood.app.reminder.ReminderAlarmScheduler
import com.blodyblood.app.reminder.ReminderChannels
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class BlodyBloodApp : Application() {

    @Inject lateinit var reminderAlarmScheduler: ReminderAlarmScheduler

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ReminderChannels.ensureCreated(this)
        appScope.launch {
            reminderAlarmScheduler.rescheduleAll()
        }
    }
}
