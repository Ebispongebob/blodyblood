package com.blodyblood.app.reminder

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.blodyblood.app.data.repository.PostMealTimerRepositoryImpl
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class ReminderDeliveryStore @Inject constructor(
    @Named(PostMealTimerRepositoryImpl.DATASTORE_NAME)
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun claimDeliveryIfNew(reminderId: Long, expectedTriggerMillis: Long): Boolean {
        if (reminderId <= 0L || expectedTriggerMillis <= 0L) return true
        val key = keyFor(reminderId)
        var claimed = false
        dataStore.edit { prefs ->
            val lastDelivered = prefs[key]
            if (lastDelivered == null || expectedTriggerMillis > lastDelivered) {
                prefs[key] = expectedTriggerMillis
                claimed = true
            }
        }
        return claimed
    }

    suspend fun remove(reminderId: Long) {
        if (reminderId <= 0L) return
        val key = keyFor(reminderId)
        dataStore.edit { prefs ->
            prefs.remove(key)
        }
    }

    suspend fun pruneStale(validReminderIds: Set<Long>) {
        dataStore.edit { prefs ->
            val staleKeys = prefs.asMap().keys.filter { key ->
                val name = key.name
                if (!name.startsWith(KEY_PREFIX)) return@filter false
                val id = name.removePrefix(KEY_PREFIX).toLongOrNull() ?: return@filter true
                id !in validReminderIds
            }
            staleKeys.forEach { prefs.remove(it) }
        }
    }

    private fun keyFor(reminderId: Long) = longPreferencesKey("$KEY_PREFIX$reminderId")

    private companion object {
        const val KEY_PREFIX = "delivered_trigger_"
    }
}
