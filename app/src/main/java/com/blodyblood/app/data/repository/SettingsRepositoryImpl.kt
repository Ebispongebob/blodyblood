package com.blodyblood.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.widget.WidgetDisclosureStore
import com.blodyblood.app.widget.WidgetRefresh
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    override val activeMemberId: Flow<Long> = dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_MEMBER_ID] ?: FamilyMemberLimits.DEFAULT_MEMBER_ID
    }

    override val unit: Flow<GlucoseUnit> = dataStore.data.map { prefs ->
        readUnit(prefs)
    }

    override val settings: Flow<UserSettings> = dataStore.data.map { prefs ->
        val memberId = prefs[KEY_ACTIVE_MEMBER_ID] ?: FamilyMemberLimits.DEFAULT_MEMBER_ID
        readSettingsForMember(prefs, memberId)
    }

    override fun observeSettingsForMember(memberId: Long): Flow<UserSettings> =
        dataStore.data.map { prefs -> readSettingsForMember(prefs, memberId) }

    override suspend fun getActiveMemberId(): Long = activeMemberId.first()

    override suspend fun setActiveMemberId(memberId: Long) {
        var changed = false
        dataStore.edit { prefs ->
            if ((prefs[KEY_ACTIVE_MEMBER_ID] ?: FamilyMemberLimits.DEFAULT_MEMBER_ID) != memberId) {
                prefs[KEY_ACTIVE_MEMBER_ID] = memberId
                changed = true
            }
        }
        if (changed) {
            WidgetDisclosureStore.clearAll(context)
            WidgetRefresh.request(context)
        }
    }

    override suspend fun getUnit(): GlucoseUnit = unit.first()

    override suspend fun getTargetsForMember(memberId: Long): MemberTargets =
        readTargetsForMember(dataStore.data.first(), memberId)

    override suspend fun getSettingsForMember(memberId: Long): UserSettings =
        readSettingsForMember(dataStore.data.first(), memberId)

    override suspend fun updateTargets(
        fastingLower: Double,
        fastingUpper: Double,
        postMealLower: Double,
        postMealUpper: Double,
    ) {
        dataStore.edit { prefs ->
            val memberId = prefs[KEY_ACTIVE_MEMBER_ID] ?: FamilyMemberLimits.DEFAULT_MEMBER_ID
            writeTargets(
                prefs = prefs,
                memberId = memberId,
                targets = MemberTargets(fastingLower, fastingUpper, postMealLower, postMealUpper),
            )
        }
    }

    override suspend fun updateTargetsForMember(memberId: Long, targets: MemberTargets) {
        dataStore.edit { prefs ->
            writeTargets(prefs, memberId, targets)
        }
    }

    override suspend fun updateUnit(unit: GlucoseUnit) {
        dataStore.edit { prefs ->
            prefs[KEY_UNIT] = unit.name
        }
        WidgetRefresh.request(context)
    }

    override suspend fun updateTargetsAndUnit(
        fastingLower: Double,
        fastingUpper: Double,
        postMealLower: Double,
        postMealUpper: Double,
        unit: GlucoseUnit,
    ) {
        dataStore.edit { prefs ->
            val memberId = prefs[KEY_ACTIVE_MEMBER_ID] ?: FamilyMemberLimits.DEFAULT_MEMBER_ID
            writeTargets(
                prefs = prefs,
                memberId = memberId,
                targets = MemberTargets(fastingLower, fastingUpper, postMealLower, postMealUpper),
            )
            prefs[KEY_UNIT] = unit.name
        }
        WidgetRefresh.request(context)
    }

    override suspend fun updateTargetsAndUnitForMember(
        memberId: Long,
        targets: MemberTargets,
        unit: GlucoseUnit,
    ) {
        dataStore.edit { prefs ->
            writeTargets(prefs, memberId, targets)
            prefs[KEY_UNIT] = unit.name
        }
        WidgetRefresh.request(context)
    }

    override suspend fun applyMemberTargetsBatch(
        memberTargets: Map<Long, MemberTargets>,
        unit: GlucoseUnit?,
    ) {
        dataStore.edit { prefs ->
            memberTargets.forEach { (memberId, targets) ->
                writeTargets(prefs, memberId, targets)
            }
            if (unit != null) {
                prefs[KEY_UNIT] = unit.name
            }
        }
        if (unit != null) WidgetRefresh.request(context)
    }

    override suspend fun clearTargetsForMember(memberId: Long) {
        dataStore.edit { prefs ->
            val keys = targetKeysFor(memberId)
            prefs.remove(keys.fastingLower)
            prefs.remove(keys.fastingUpper)
            prefs.remove(keys.postMealLower)
            prefs.remove(keys.postMealUpper)
        }
    }

    private fun readUnit(prefs: Preferences): GlucoseUnit =
        prefs[KEY_UNIT]?.let { stored -> GlucoseUnit.entries.firstOrNull { it.name == stored } }
            ?: DEFAULT.unit

    private fun readTargetsForMember(prefs: Preferences, memberId: Long): MemberTargets {
        val keys = targetKeysFor(memberId)
        return MemberTargets(
            fastingLower = prefs[keys.fastingLower] ?: DEFAULT.fastingLower,
            fastingUpper = prefs[keys.fastingUpper] ?: DEFAULT.fastingUpper,
            postMealLower = prefs[keys.postMealLower] ?: DEFAULT.postMealLower,
            postMealUpper = prefs[keys.postMealUpper] ?: DEFAULT.postMealUpper,
        )
    }

    private fun readSettingsForMember(prefs: Preferences, memberId: Long): UserSettings {
        val targets = readTargetsForMember(prefs, memberId)
        return UserSettings(
            fastingLower = targets.fastingLower,
            fastingUpper = targets.fastingUpper,
            postMealLower = targets.postMealLower,
            postMealUpper = targets.postMealUpper,
            unit = readUnit(prefs),
        )
    }

    private fun writeTargets(prefs: MutablePreferences, memberId: Long, targets: MemberTargets) {
        val keys = targetKeysFor(memberId)
        prefs[keys.fastingLower] = targets.fastingLower
        prefs[keys.fastingUpper] = targets.fastingUpper
        prefs[keys.postMealLower] = targets.postMealLower
        prefs[keys.postMealUpper] = targets.postMealUpper
    }

    private data class MemberTargetKeys(
        val fastingLower: Preferences.Key<Double>,
        val fastingUpper: Preferences.Key<Double>,
        val postMealLower: Preferences.Key<Double>,
        val postMealUpper: Preferences.Key<Double>,
    )

    private fun targetKeysFor(memberId: Long): MemberTargetKeys =
        if (memberId == FamilyMemberLimits.DEFAULT_MEMBER_ID) {
            DEFAULT_MEMBER_KEYS
        } else {
            MemberTargetKeys(
                fastingLower = doublePreferencesKey("member_${memberId}_fasting_lower"),
                fastingUpper = doublePreferencesKey("member_${memberId}_fasting_upper"),
                postMealLower = doublePreferencesKey("member_${memberId}_post_meal_lower"),
                postMealUpper = doublePreferencesKey("member_${memberId}_post_meal_upper"),
            )
        }

    private companion object {
        val DEFAULT = UserSettings()
        val KEY_ACTIVE_MEMBER_ID = longPreferencesKey("active_member_id")
        val KEY_UNIT = stringPreferencesKey("unit")
        val DEFAULT_MEMBER_KEYS = MemberTargetKeys(
            fastingLower = doublePreferencesKey("fasting_lower"),
            fastingUpper = doublePreferencesKey("fasting_upper"),
            postMealLower = doublePreferencesKey("post_meal_lower"),
            postMealUpper = doublePreferencesKey("post_meal_upper"),
        )
    }
}
