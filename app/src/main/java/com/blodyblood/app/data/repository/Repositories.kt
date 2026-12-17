package com.blodyblood.app.data.repository

import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Reminder
import kotlinx.coroutines.flow.Flow

interface GlucoseRepository {
    fun observeAll(): Flow<List<GlucoseRecord>>
    fun observeByMember(memberId: Long): Flow<List<GlucoseRecord>>
    fun observeCountsByMember(): Flow<Map<Long, Int>>
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<GlucoseRecord>>
    suspend fun getSnapshotByMember(memberId: Long): List<GlucoseRecord>
    suspend fun getById(id: Long): GlucoseRecord?
    suspend fun getLatest(): GlucoseRecord?
    suspend fun countInRange(startMillis: Long, endMillis: Long): Int
    suspend fun countByMember(memberId: Long): Int
    suspend fun add(record: GlucoseRecord): Long
    suspend fun update(record: GlucoseRecord)
    suspend fun delete(record: GlucoseRecord)
    suspend fun deleteById(id: Long)
}

interface ReminderRepository {
    fun observeAll(): Flow<List<Reminder>>
    fun observeByMember(memberId: Long): Flow<List<Reminder>>
    fun observeScheduledCountsByMember(): Flow<Map<Long, Int>>
    suspend fun getEnabled(): List<Reminder>
    suspend fun getById(id: Long): Reminder?
    suspend fun countScheduledByMember(memberId: Long): Int
    suspend fun add(reminder: Reminder): Long
    suspend fun update(reminder: Reminder)
    suspend fun delete(reminder: Reminder)
    suspend fun deleteById(id: Long)
}

data class MemberTargets(
    val fastingLower: Double = 4.4,
    val fastingUpper: Double = 7.0,
    val postMealLower: Double = 4.4,
    val postMealUpper: Double = 10.0,
)

data class UserSettings(
    val fastingLower: Double = 4.4,
    val fastingUpper: Double = 7.0,
    val postMealLower: Double = 4.4,
    val postMealUpper: Double = 10.0,
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
) {
    fun toMemberTargets(): MemberTargets = MemberTargets(
        fastingLower = fastingLower,
        fastingUpper = fastingUpper,
        postMealLower = postMealLower,
        postMealUpper = postMealUpper,
    )
}

interface SettingsRepository {
    val activeMemberId: Flow<Long>
    val unit: Flow<GlucoseUnit>
    val settings: Flow<UserSettings>

    fun observeSettingsForMember(memberId: Long): Flow<UserSettings>
    suspend fun getActiveMemberId(): Long
    suspend fun setActiveMemberId(memberId: Long)
    suspend fun getUnit(): GlucoseUnit
    suspend fun getTargetsForMember(memberId: Long): MemberTargets
    suspend fun getSettingsForMember(memberId: Long): UserSettings
    suspend fun updateTargets(fastingLower: Double, fastingUpper: Double, postMealLower: Double, postMealUpper: Double)
    suspend fun updateTargetsForMember(memberId: Long, targets: MemberTargets)
    suspend fun updateUnit(unit: GlucoseUnit)
    suspend fun updateTargetsAndUnit(
        fastingLower: Double,
        fastingUpper: Double,
        postMealLower: Double,
        postMealUpper: Double,
        unit: GlucoseUnit,
    )
    suspend fun updateTargetsAndUnitForMember(
        memberId: Long,
        targets: MemberTargets,
        unit: GlucoseUnit,
    )
    suspend fun applyMemberTargetsBatch(
        memberTargets: Map<Long, MemberTargets>,
        unit: GlucoseUnit?,
    )
    suspend fun clearTargetsForMember(memberId: Long)
}

sealed interface MemberMutationResult {
    data class Success(val member: FamilyMember) : MemberMutationResult
    data class Error(val message: String) : MemberMutationResult
}

sealed interface MemberDeleteResult {
    data class Success(val fallbackMemberId: Long) : MemberDeleteResult
    data class Error(val message: String) : MemberDeleteResult
}

interface FamilyMemberRepository {
    val members: Flow<List<FamilyMember>>
    val activeMember: Flow<FamilyMember>

    suspend fun ensureDefaultMember(): FamilyMember
    suspend fun getAllSnapshot(): List<FamilyMember>
    suspend fun getActiveMember(): FamilyMember
    suspend fun getById(id: Long): FamilyMember?
    suspend fun switchActiveMember(memberId: Long): Boolean
    suspend fun addMember(name: String, avatarColorIndex: Int): MemberMutationResult
    suspend fun updateMember(memberId: Long, name: String, avatarColorIndex: Int): MemberMutationResult
    suspend fun deleteMember(memberId: Long): MemberDeleteResult
}
