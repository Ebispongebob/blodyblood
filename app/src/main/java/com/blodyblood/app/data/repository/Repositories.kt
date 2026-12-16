package com.blodyblood.app.data.repository

import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Reminder
import kotlinx.coroutines.flow.Flow

interface GlucoseRepository {
    fun observeAll(): Flow<List<GlucoseRecord>>
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<GlucoseRecord>>
    suspend fun getById(id: Long): GlucoseRecord?
    suspend fun getLatest(): GlucoseRecord?
    suspend fun countInRange(startMillis: Long, endMillis: Long): Int
    suspend fun add(record: GlucoseRecord): Long
    suspend fun update(record: GlucoseRecord)
    suspend fun delete(record: GlucoseRecord)
    suspend fun deleteById(id: Long)
}

interface ReminderRepository {
    fun observeAll(): Flow<List<Reminder>>
    suspend fun getEnabled(): List<Reminder>
    suspend fun getById(id: Long): Reminder?
    suspend fun add(reminder: Reminder): Long
    suspend fun update(reminder: Reminder)
    suspend fun delete(reminder: Reminder)
    suspend fun deleteById(id: Long)
}

data class UserSettings(
    val fastingLower: Double = 4.4,
    val fastingUpper: Double = 7.0,
    val postMealLower: Double = 4.4,
    val postMealUpper: Double = 10.0,
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
)

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun updateTargets(fastingLower: Double, fastingUpper: Double, postMealLower: Double, postMealUpper: Double)
    suspend fun updateUnit(unit: GlucoseUnit)
    suspend fun updateTargetsAndUnit(
        fastingLower: Double,
        fastingUpper: Double,
        postMealLower: Double,
        postMealUpper: Double,
        unit: GlucoseUnit,
    )
}
