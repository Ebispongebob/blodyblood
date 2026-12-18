package com.blodyblood.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.update.AppUpdateManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class ProfileTimeContext(
    val nowMillis: Long = System.currentTimeMillis(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

data class ProfileUiState(
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val memberCount: Int = 1,
    val streakDays: Int = 0,
    val settings: UserSettings = UserSettings(),
    val fastingRangeNumbers: String = "4.4 – 7.0",
    val postMealRangeNumbers: String = "4.4 – 10.0",
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
    val currentVersionName: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    familyMemberRepository: FamilyMemberRepository,
    appUpdateManager: AppUpdateManager,
) : ViewModel() {

    private val timeContextFlow = MutableStateFlow(ProfileTimeContext())
    private val currentVersionName = appUpdateManager.getCurrentVersionName()

    val uiState: StateFlow<ProfileUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                familyMemberRepository.members,
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                timeContextFlow,
            ) { allMembers, records, settings, timeCtx ->
                val recordedDays = records
                    .asSequence()
                    .filter { it.measuredAt <= timeCtx.nowMillis }
                    .map { Instant.ofEpochMilli(it.measuredAt).atZone(timeCtx.zoneId).toLocalDate() }
                    .toSet()
                val today = Instant.ofEpochMilli(timeCtx.nowMillis).atZone(timeCtx.zoneId).toLocalDate()
                val streak = generateSequence(today) { it.minusDays(1) }
                    .takeWhile { it in recordedDays }
                    .count()

                val unit = settings.unit
                ProfileUiState(
                    activeMember = member,
                    memberCount = allMembers.size.coerceAtLeast(1),
                    streakDays = streak,
                    settings = settings,
                    fastingRangeNumbers = "${formatGlucose(settings.fastingLower, unit)} – ${formatGlucose(settings.fastingUpper, unit)}",
                    postMealRangeNumbers = "${formatGlucose(settings.postMealLower, unit)} – ${formatGlucose(settings.postMealUpper, unit)}",
                    unit = unit,
                    currentVersionName = currentVersionName,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = ProfileUiState(currentVersionName = currentVersionName),
        )

    fun refreshTimeContext() {
        timeContextFlow.value = ProfileTimeContext()
    }

    fun updateUnit(unit: GlucoseUnit) {
        if (uiState.value.unit == unit) return
        viewModelScope.launch {
            runCatching { settingsRepository.updateUnit(unit) }
        }
    }
}
