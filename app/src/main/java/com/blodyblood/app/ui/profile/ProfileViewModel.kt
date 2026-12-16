package com.blodyblood.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.formatGlucose
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class ProfileTimeContext(
    val nowMillis: Long = System.currentTimeMillis(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

data class ProfileUiState(
    val recordedDaysCount: Int = 0,
    val settings: UserSettings = UserSettings(),
    val fastingRangeNumbers: String = "4.4 – 7.0",
    val postMealRangeNumbers: String = "4.4 – 10.0",
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    glucoseRepository: GlucoseRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val timeContextFlow = MutableStateFlow(ProfileTimeContext())

    val uiState: StateFlow<ProfileUiState> = combine(
        glucoseRepository.observeAll(),
        settingsRepository.settings,
        timeContextFlow,
    ) { records, settings, timeCtx ->
        val recordedDays = records
            .asSequence()
            .filter { it.measuredAt <= timeCtx.nowMillis }
            .map { Instant.ofEpochMilli(it.measuredAt).atZone(timeCtx.zoneId).toLocalDate() }
            .distinct()
            .count()

        val unit = settings.unit
        ProfileUiState(
            recordedDaysCount = recordedDays,
            settings = settings,
            fastingRangeNumbers = "${formatGlucose(settings.fastingLower, unit)} – ${formatGlucose(settings.fastingUpper, unit)}",
            postMealRangeNumbers = "${formatGlucose(settings.postMealLower, unit)} – ${formatGlucose(settings.postMealUpper, unit)}",
            unit = unit,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProfileUiState(),
    )

    fun refreshTimeContext() {
        timeContextFlow.value = ProfileTimeContext()
    }
}
