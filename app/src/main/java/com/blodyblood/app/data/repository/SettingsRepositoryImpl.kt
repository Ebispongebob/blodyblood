package com.blodyblood.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.blodyblood.app.data.model.GlucoseUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    override val settings: Flow<UserSettings> = dataStore.data.map { prefs ->
        UserSettings(
            fastingLower = prefs[KEY_FASTING_LOWER] ?: DEFAULT.fastingLower,
            fastingUpper = prefs[KEY_FASTING_UPPER] ?: DEFAULT.fastingUpper,
            postMealLower = prefs[KEY_POST_MEAL_LOWER] ?: DEFAULT.postMealLower,
            postMealUpper = prefs[KEY_POST_MEAL_UPPER] ?: DEFAULT.postMealUpper,
            unit = prefs[KEY_UNIT]?.let { stored -> GlucoseUnit.entries.firstOrNull { it.name == stored } }
                ?: DEFAULT.unit,
        )
    }

    override suspend fun updateTargets(
        fastingLower: Double,
        fastingUpper: Double,
        postMealLower: Double,
        postMealUpper: Double,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_FASTING_LOWER] = fastingLower
            prefs[KEY_FASTING_UPPER] = fastingUpper
            prefs[KEY_POST_MEAL_LOWER] = postMealLower
            prefs[KEY_POST_MEAL_UPPER] = postMealUpper
        }
    }

    override suspend fun updateUnit(unit: GlucoseUnit) {
        dataStore.edit { prefs ->
            prefs[KEY_UNIT] = unit.name
        }
    }

    override suspend fun updateTargetsAndUnit(
        fastingLower: Double,
        fastingUpper: Double,
        postMealLower: Double,
        postMealUpper: Double,
        unit: GlucoseUnit,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_FASTING_LOWER] = fastingLower
            prefs[KEY_FASTING_UPPER] = fastingUpper
            prefs[KEY_POST_MEAL_LOWER] = postMealLower
            prefs[KEY_POST_MEAL_UPPER] = postMealUpper
            prefs[KEY_UNIT] = unit.name
        }
    }

    private companion object {
        val DEFAULT = UserSettings()
        val KEY_FASTING_LOWER = doublePreferencesKey("fasting_lower")
        val KEY_FASTING_UPPER = doublePreferencesKey("fasting_upper")
        val KEY_POST_MEAL_LOWER = doublePreferencesKey("post_meal_lower")
        val KEY_POST_MEAL_UPPER = doublePreferencesKey("post_meal_upper")
        val KEY_UNIT = stringPreferencesKey("unit")
    }
}
