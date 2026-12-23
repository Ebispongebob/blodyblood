package com.blodyblood.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.ui.navigation.BlodyThemeApp
import com.blodyblood.app.ui.navigation.ReminderNavEvent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val pendingNavEvent = MutableStateFlow<ReminderNavEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            dispatchNotificationIntent(intent)
        } else {
            ReminderNavEvent.clearExtras(intent)
        }
        setContent {
            val navEvent by pendingNavEvent.collectAsStateWithLifecycle()
            BlodyThemeApp(
                pendingNavEvent = navEvent,
                onConsumeNavEvent = { token ->
                    if (pendingNavEvent.value?.token == token) {
                        pendingNavEvent.value = null
                    }
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchNotificationIntent(intent)
    }

    private fun dispatchNotificationIntent(intent: Intent?) {
        val parsed = ReminderNavEvent.fromIntent(intent, applicationContext) ?: return
        ReminderNavEvent.clearExtras(intent)
        pendingNavEvent.value = parsed
    }
}
