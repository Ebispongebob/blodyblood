package com.blodyblood.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.MemberTargets
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.GlucoseThresholds
import com.blodyblood.app.domain.TargetField
import com.blodyblood.app.domain.TargetValidationError
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.toStorageMmol
import com.blodyblood.app.domain.validateTargetValues
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

data class TargetFieldDraft(
    val text: String = "",
    val anchorText: String = "",
    val mmol: Double = 0.0,
) {
    val isEdited: Boolean
        get() = text.trim() != anchorText
}

data class TargetSettingsUiState(
    val loading: Boolean = true,
    val memberId: Long = FamilyMemberLimits.DEFAULT_MEMBER_ID,
    val memberName: String = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
    val savedSettings: UserSettings = UserSettings(),
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
    val fastingLower: TargetFieldDraft = TargetFieldDraft(),
    val fastingUpper: TargetFieldDraft = TargetFieldDraft(),
    val postMealLower: TargetFieldDraft = TargetFieldDraft(),
    val postMealUpper: TargetFieldDraft = TargetFieldDraft(),
    val errorField: TargetField? = null,
    val errorMessage: String? = null,
    val errorPulse: Int = 0,
    val saving: Boolean = false,
) {
    val hasUnsavedChanges: Boolean
        get() {
            if (loading) return false
            if (unit != savedSettings.unit) return true
            if (fastingLower.isEdited || fastingUpper.isEdited || postMealLower.isEdited || postMealUpper.isEdited) {
                return true
            }
            return !almostEqual(fastingLower.mmol, savedSettings.fastingLower) ||
                !almostEqual(fastingUpper.mmol, savedSettings.fastingUpper) ||
                !almostEqual(postMealLower.mmol, savedSettings.postMealLower) ||
                !almostEqual(postMealUpper.mmol, savedSettings.postMealUpper)
        }
}

private fun almostEqual(a: Double, b: Double): Boolean = abs(a - b) <= 1e-12

private val MMOL_INPUT_REGEX = Regex("^\\d+(\\.\\d)?$")
private val MGDL_INPUT_REGEX = Regex("^\\d+$")

private data class ResolvedTargetQuad(
    val fastingLower: Double,
    val fastingUpper: Double,
    val postMealLower: Double,
    val postMealUpper: Double,
)

@HiltViewModel
class TargetSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TargetSettingsUiState())
    val uiState: StateFlow<TargetSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val member = runCatching { familyMemberRepository.getActiveMember() }.getOrNull()
            val memberId = member?.id ?: FamilyMemberLimits.DEFAULT_MEMBER_ID
            val memberName = member?.name ?: FamilyMemberLimits.DEFAULT_MEMBER_NAME
            val initial = runCatching { settingsRepository.getSettingsForMember(memberId) }
                .getOrDefault(UserSettings())
            _uiState.value = TargetSettingsUiState(
                loading = false,
                memberId = memberId,
                memberName = memberName,
                savedSettings = initial,
                unit = initial.unit,
                fastingLower = fieldDraftFor(initial.fastingLower, initial.unit),
                fastingUpper = fieldDraftFor(initial.fastingUpper, initial.unit),
                postMealLower = fieldDraftFor(initial.postMealLower, initial.unit),
                postMealUpper = fieldDraftFor(initial.postMealUpper, initial.unit),
            )
        }
    }

    fun onFieldChange(field: TargetField, value: String) {
        _uiState.update { state ->
            if (state.loading || state.saving) return@update state
            val updated = when (field) {
                TargetField.FASTING_LOWER -> state.copy(fastingLower = state.fastingLower.copy(text = value))
                TargetField.FASTING_UPPER -> state.copy(fastingUpper = state.fastingUpper.copy(text = value))
                TargetField.POST_MEAL_LOWER -> state.copy(postMealLower = state.postMealLower.copy(text = value))
                TargetField.POST_MEAL_UPPER -> state.copy(postMealUpper = state.postMealUpper.copy(text = value))
            }
            updated.copy(errorField = null, errorMessage = null)
        }
    }

    fun selectUnit(newUnit: GlucoseUnit) {
        val state = _uiState.value
        if (state.loading || state.saving || state.unit == newUnit) return
        val (resolved, error) = resolveAndValidate(state)
        if (error != null || resolved == null) {
            emitError(error ?: TargetValidationError(TargetField.FASTING_LOWER, "请检查目标数值"))
            return
        }
        _uiState.update { cur ->
            cur.copy(
                unit = newUnit,
                fastingLower = fieldDraftFor(resolved.fastingLower, newUnit),
                fastingUpper = fieldDraftFor(resolved.fastingUpper, newUnit),
                postMealLower = fieldDraftFor(resolved.postMealLower, newUnit),
                postMealUpper = fieldDraftFor(resolved.postMealUpper, newUnit),
                errorField = null,
                errorMessage = null,
            )
        }
    }

    fun restoreDefaults() {
        _uiState.update { state ->
            if (state.loading || state.saving) return@update state
            val defaults = UserSettings()
            val unit = state.unit
            state.copy(
                fastingLower = fieldDraftFor(defaults.fastingLower, unit),
                fastingUpper = fieldDraftFor(defaults.fastingUpper, unit),
                postMealLower = fieldDraftFor(defaults.postMealLower, unit),
                postMealUpper = fieldDraftFor(defaults.postMealUpper, unit),
                errorField = null,
                errorMessage = null,
            )
        }
    }

    fun save(onSaved: () -> Unit) {
        val state = _uiState.value
        if (state.loading || state.saving) return
        val (resolved, error) = resolveAndValidate(state)
        if (error != null || resolved == null) {
            emitError(error ?: TargetValidationError(TargetField.FASTING_LOWER, "请检查目标数值"))
            return
        }
        _uiState.update { it.copy(saving = true, errorField = null, errorMessage = null) }
        viewModelScope.launch {
            try {
                settingsRepository.updateTargetsAndUnitForMember(
                    memberId = state.memberId,
                    targets = MemberTargets(
                        fastingLower = resolved.fastingLower,
                        fastingUpper = resolved.fastingUpper,
                        postMealLower = resolved.postMealLower,
                        postMealUpper = resolved.postMealUpper,
                    ),
                    unit = state.unit,
                )
                val saved = UserSettings(
                    fastingLower = resolved.fastingLower,
                    fastingUpper = resolved.fastingUpper,
                    postMealLower = resolved.postMealLower,
                    postMealUpper = resolved.postMealUpper,
                    unit = state.unit,
                )
                _uiState.update {
                    it.copy(
                        saving = false,
                        savedSettings = saved,
                        fastingLower = fieldDraftFor(saved.fastingLower, saved.unit),
                        fastingUpper = fieldDraftFor(saved.fastingUpper, saved.unit),
                        postMealLower = fieldDraftFor(saved.postMealLower, saved.unit),
                        postMealUpper = fieldDraftFor(saved.postMealUpper, saved.unit),
                    )
                }
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        saving = false,
                        errorField = null,
                        errorMessage = "保存失败，请重试",
                        errorPulse = it.errorPulse + 1,
                    )
                }
            }
        }
    }

    private fun emitError(error: TargetValidationError) {
        _uiState.update {
            it.copy(
                errorField = error.field,
                errorMessage = error.message,
                errorPulse = it.errorPulse + 1,
            )
        }
    }

    private fun resolveAndValidate(state: TargetSettingsUiState): Pair<ResolvedTargetQuad?, TargetValidationError?> {
        val unit = state.unit
        val fields = listOf(
            TargetField.FASTING_LOWER to state.fastingLower,
            TargetField.FASTING_UPPER to state.fastingUpper,
            TargetField.POST_MEAL_LOWER to state.postMealLower,
            TargetField.POST_MEAL_UPPER to state.postMealUpper,
        )
        val resolvedValues = DoubleArray(4)
        for ((index, pair) in fields.withIndex()) {
            val (field, draft) = pair
            val trimmed = draft.text.trim()
            if (trimmed == draft.anchorText) {
                resolvedValues[index] = draft.mmol
                continue
            }
            if (trimmed.isEmpty()) {
                return null to TargetValidationError(field, "请输入完整的目标数值")
            }
            val matches = when (unit) {
                GlucoseUnit.MMOL -> MMOL_INPUT_REGEX.matches(trimmed)
                GlucoseUnit.MGDL -> MGDL_INPUT_REGEX.matches(trimmed)
            }
            if (!matches) {
                val msg = when (unit) {
                    GlucoseUnit.MMOL -> "请检查数值格式，mmol/L 最多支持一位小数"
                    GlucoseUnit.MGDL -> "请检查数值格式，mg/dL 仅支持整数"
                }
                return null to TargetValidationError(field, msg)
            }
            val numeric = trimmed.toDoubleOrNull()
                ?: return null to TargetValidationError(field, "请输入有效的数字")
            val minAllowed = when (unit) {
                GlucoseUnit.MMOL -> GlucoseThresholds.VALID_MIN_MMOL
                GlucoseUnit.MGDL -> GlucoseThresholds.VALID_MIN_MGDL.toDouble()
            }
            if (numeric < minAllowed) {
                val rangeHint = when (unit) {
                    GlucoseUnit.MMOL -> "${GlucoseThresholds.VALID_MIN_MMOL}–13.8 mmol/L"
                    GlucoseUnit.MGDL -> "${GlucoseThresholds.VALID_MIN_MGDL}–249 mg/dL"
                }
                return null to TargetValidationError(field, "目标值须在 $rangeHint 范围内")
            }
            val mmol = toStorageMmol(numeric, unit)
            if (mmol >= GlucoseThresholds.CRITICAL_MMOL) {
                return null to TargetValidationError(
                    field,
                    "目标值须低于固定极高阈值（13.9 mmol/L / 约 250 mg/dL）",
                )
            }
            resolvedValues[index] = mmol
        }

        val validationError = validateTargetValues(
            fastingLower = resolvedValues[0],
            fastingUpper = resolvedValues[1],
            postMealLower = resolvedValues[2],
            postMealUpper = resolvedValues[3],
        )
        if (validationError != null) {
            return null to validationError
        }
        return ResolvedTargetQuad(
            fastingLower = resolvedValues[0],
            fastingUpper = resolvedValues[1],
            postMealLower = resolvedValues[2],
            postMealUpper = resolvedValues[3],
        ) to null
    }

    private fun fieldDraftFor(mmol: Double, unit: GlucoseUnit): TargetFieldDraft {
        val formatted = formatGlucose(mmol, unit)
        return TargetFieldDraft(
            text = formatted,
            anchorText = formatted,
            mmol = mmol,
        )
    }
}
