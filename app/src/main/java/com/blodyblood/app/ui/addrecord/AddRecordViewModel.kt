package com.blodyblood.app.ui.addrecord

import com.blodyblood.app.data.model.MealTag
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseRecordTags
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordSource
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.GlucoseThresholds
import com.blodyblood.app.domain.classifyGlucose
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.isValidInput
import com.blodyblood.app.domain.preselectPeriod
import com.blodyblood.app.domain.targetRangeFor
import com.blodyblood.app.domain.toStorageMmol
import com.blodyblood.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class AddRecordUiState(
    val isEditMode: Boolean = false,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
    val memberId: Long = FamilyMemberLimits.DEFAULT_MEMBER_ID,
    val memberName: String = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
    val originalRecord: GlucoseRecord? = null,
    val initialInput: String = "",
    val initialUnit: GlucoseUnit = GlucoseUnit.MMOL,
    val initialPeriod: Period = Period.FASTING,
    val initialMeasuredAtMillis: Long = 0L,
    val initialNote: String = "",
    val initialTagDetails: Map<RecordTagType, String> = emptyMap(),
    val input: String = "",
    // 单位切换只改变显示，保留原始数值，直到用户实际修改读数。
    val convertedMmol: Double? = null,
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
    val settings: UserSettings = UserSettings(),
    val period: Period,
    val autoSelectPeriod: Boolean = !isEditMode,
    val measuredAtMillis: Long,
    val note: String = "",
    val mealTag: MealTag? = null,
    val tagDetails: Map<RecordTagType, String> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val errorMessage: String? = null,
) {
    internal fun withMeasuredAt(millis: Long): AddRecordUiState = copy(
        measuredAtMillis = millis,
        period = if (autoSelectPeriod) preselectPeriodAt(millis) else period,
    )

    internal fun withSelectedPeriod(selected: Period): AddRecordUiState =
        copy(period = selected, autoSelectPeriod = false)

    val inputValue: Double?
        get() = input.takeIf { it.isNotEmpty() && !it.endsWith(".") }?.toDoubleOrNull()

    val isEmpty: Boolean
        get() = input.isEmpty()

    private val readingUnchangedInEdit: Boolean
        get() = isEditMode && originalRecord != null && input == initialInput && unit == initialUnit

    val storageMmol: Double?
        get() = convertedMmol ?: if (readingUnchangedInEdit) {
            originalRecord?.valueMmol
        } else {
            inputValue?.takeIf { isValidInput(it, unit) }?.let { toStorageMmol(it, unit) }
        }

    val isValid: Boolean
        get() = storageMmol != null

    val isInteractive: Boolean
        get() = !loading && !loadFailed && !saving && !saved

    val canSave: Boolean
        get() = isValid && isInteractive && (!isEditMode || originalRecord != null)

    val hasUnsavedChanges: Boolean
        get() = if (isEditMode) {
            if (loading || loadFailed || originalRecord == null) {
                false
            } else {
                storageMmol != originalRecord.valueMmol ||
                    period != initialPeriod ||
                    mealTag != originalRecord.mealTag ||
                    measuredAtMillis != initialMeasuredAtMillis ||
                    note.trim() != initialNote.trim() ||
                    normalizeTagMap(tagDetails) != normalizeTagMap(initialTagDetails)
            }
        } else {
            input.isNotEmpty() || note.isNotBlank() || tagDetails.isNotEmpty()
        }

    val status: GlucoseStatus?
        get() {
            val mmol = storageMmol ?: return null
            val range = targetRangeFor(
                period = period,
                fastingLower = settings.fastingLower,
                fastingUpper = settings.fastingUpper,
                postMealLower = settings.postMealLower,
                postMealUpper = settings.postMealUpper,
            )
            return classifyGlucose(mmol, range.start, range.endInclusive)
        }

    val targetRangeHint: String
        get() {
            val range = targetRangeFor(
                period = period,
                fastingLower = settings.fastingLower,
                fastingUpper = settings.fastingUpper,
                postMealLower = settings.postMealLower,
                postMealUpper = settings.postMealUpper,
            )
            val rangeText = "${formatGlucose(range.start, unit)}–${formatGlucose(range.endInclusive, unit)} ${unit.symbol}"
            return when (status) {
                GlucoseStatus.NORMAL -> "处于${period.timeLabel}目标区间（$rangeText）"
                GlucoseStatus.LOW -> "低于${period.timeLabel}目标区间（$rangeText）"
                GlucoseStatus.HIGH, GlucoseStatus.CRITICAL -> "高于${period.timeLabel}目标区间（$rangeText）"
                null -> "${period.timeLabel}目标区间：$rangeText"
            }
        }

    val validationMessage: String?
        get() = when {
            loading -> "正在加载记录…"
            loadFailed -> "未找到该条记录"
            isEmpty -> "请输入血糖值"
            input.endsWith(".") || inputValue == null -> "请输入完整的血糖值"
            !isValid -> "请输入 ${rangeNumbers()} 之间的数值"
            else -> null
        }

    private fun rangeNumbers(): String = when (unit) {
        GlucoseUnit.MMOL -> "${GlucoseThresholds.VALID_MIN_MMOL}–${GlucoseThresholds.VALID_MAX_MMOL}"
        GlucoseUnit.MGDL -> "${GlucoseThresholds.VALID_MIN_MGDL}–${GlucoseThresholds.VALID_MAX_MGDL}"
    }
}

private fun preselectPeriodAt(millis: Long): Period {
    val local = Calendar.getInstance().apply { timeInMillis = millis }
    return preselectPeriod(local.get(Calendar.HOUR_OF_DAY), local.get(Calendar.MINUTE))
}

private fun normalizeTagMap(tags: Map<RecordTagType, String>): Map<RecordTagType, String> =
    tags.mapValues { (_, detail) -> detail.trim() }

@HiltViewModel
class AddRecordViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
    private val postMealTimerRepository: PostMealTimerRepository,
) : ViewModel() {

    private val editRecordId: Long? = savedStateHandle.get<Long>(Routes.EDIT_RECORD_ARG)?.takeIf { it > 0L }
    private val isEditMode: Boolean = editRecordId != null
    private val presetPeriod: Period? = savedStateHandle.get<String>(Routes.ADD_RECORD_PERIOD_ARG)
        ?.let { Period.fromId(it) }
    private val lockedMemberId: Long? = savedStateHandle.get<Long>(Routes.ADD_RECORD_MEMBER_ID_ARG)
        ?.takeIf { it > 0L }
    private val pendingTimerInstanceId: Long? = savedStateHandle.get<Long>(Routes.ADD_RECORD_TIMER_INSTANCE_ARG)
        ?.takeIf { it > 0L }

    private val initialNow: Long = System.currentTimeMillis()
    private val defaultPeriod = presetPeriod ?: preselectPeriodAt(initialNow)

    private val _uiState = MutableStateFlow(
        AddRecordUiState(
            isEditMode = isEditMode,
            loading = true,
            period = defaultPeriod,
            // 编辑、提醒带入和手动选择的时段均不随补录时间改变。
            autoSelectPeriod = !isEditMode && presetPeriod == null,
            measuredAtMillis = initialNow,
            initialPeriod = defaultPeriod,
            initialMeasuredAtMillis = initialNow,
        ),
    )
    val uiState: StateFlow<AddRecordUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (isEditMode && editRecordId != null) {
                val existing = runCatching { glucoseRepository.getById(editRecordId) }.getOrNull()
                if (existing == null) {
                    val active = runCatching { familyMemberRepository.getActiveMember() }.getOrNull()
                    val fallbackId = active?.id ?: FamilyMemberLimits.DEFAULT_MEMBER_ID
                    val fallbackName = active?.name ?: FamilyMemberLimits.DEFAULT_MEMBER_NAME
                    val initialSettings = settingsRepository.getSettingsForMember(fallbackId)
                    _uiState.update {
                        it.copy(
                            loading = false,
                            loadFailed = true,
                            memberId = fallbackId,
                            memberName = fallbackName,
                            settings = initialSettings,
                            unit = initialSettings.unit,
                            errorMessage = "未找到该条记录",
                        )
                    }
                    return@launch
                }
                val owner = runCatching { familyMemberRepository.getById(existing.memberId) }.getOrNull()
                val ownerName = owner?.name ?: FamilyMemberLimits.DEFAULT_MEMBER_NAME
                val initialSettings = settingsRepository.getSettingsForMember(existing.memberId)
                val formattedInput = formatGlucose(existing.valueMmol, initialSettings.unit)
                val parsedTags = GlucoseRecordTags.deserialize(existing.tagsJson)
                    .associate { (type, detail) -> type to detail }
                _uiState.update {
                    it.copy(
                        loading = false,
                        loadFailed = false,
                        memberId = existing.memberId,
                        memberName = ownerName,
                        originalRecord = existing,
                        settings = initialSettings,
                        unit = initialSettings.unit,
                        initialInput = formattedInput,
                        initialUnit = initialSettings.unit,
                        initialPeriod = existing.period,
                        initialMeasuredAtMillis = existing.measuredAt,
                        initialNote = existing.note,
                        initialTagDetails = parsedTags,
                        input = formattedInput,
                        period = existing.period,
                        measuredAtMillis = existing.measuredAt,
                        note = existing.note,
                        tagDetails = parsedTags,
                        mealTag = existing.mealTag?.takeIf { RecordTagType.DIET in parsedTags },
                    )
                }
                settingsRepository.observeSettingsForMember(existing.memberId).collect { settings ->
                    _uiState.update { state ->
                        state.copy(settings = settings)
                    }
                }
            } else {
                val targetMember = lockedMemberId?.let { id ->
                    runCatching { familyMemberRepository.getById(id) }.getOrNull()
                } ?: familyMemberRepository.getActiveMember()
                val presetCheat = lockedMemberId == targetMember.id &&
                    savedStateHandle.get<Boolean>(Routes.ADD_RECORD_CHEAT_ARG) == true
                val initialSettings = settingsRepository.getSettingsForMember(targetMember.id)
                _uiState.update { state ->
                    state.copy(
                        loading = false,
                        memberId = targetMember.id,
                        memberName = targetMember.name,
                        tagDetails = if (presetCheat) mapOf(RecordTagType.DIET to "") else emptyMap(),
                        mealTag = if (presetCheat) MealTag.CHEAT_MEAL else null,
                        settings = initialSettings,
                        unit = initialSettings.unit,
                    )
                }
                settingsRepository.observeSettingsForMember(targetMember.id).collect { settings ->
                    _uiState.update { state ->
                        state.copy(settings = settings)
                    }
                }
            }
        }
    }

    fun onDigit(digit: Char) {
        require(digit in '0'..'9')
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            val next = appendDigit(state.input, digit, state.unit)
            if (next == state.input) state else state.copy(input = next, convertedMmol = null, errorMessage = null)
        }
    }

    fun onDecimal() {
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            if (state.unit != GlucoseUnit.MMOL || state.input.contains('.')) return@update state
            state.copy(convertedMmol = null, input = if (state.input.isEmpty()) "0." else state.input + ".", errorMessage = null)
        }
    }

    fun onBackspace() {
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            state.copy(input = state.input.dropLast(1), convertedMmol = null, errorMessage = null)
        }
    }

    fun onRulerValueChange(displayValue: Double) {
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            val formatted = when (state.unit) {
                GlucoseUnit.MMOL -> {
                    val clamped = displayValue.coerceIn(
                        GlucoseThresholds.VALID_MIN_MMOL,
                        GlucoseThresholds.VALID_MAX_MMOL,
                    )
                    String.format(java.util.Locale.US, "%.1f", clamped)
                }
                GlucoseUnit.MGDL -> {
                    val clamped = displayValue.coerceIn(
                        GlucoseThresholds.VALID_MIN_MGDL.toDouble(),
                        GlucoseThresholds.VALID_MAX_MGDL.toDouble(),
                    )
                    kotlin.math.round(clamped).toInt().toString()
                }
            }
            if (formatted == state.input) state else state.copy(input = formatted, convertedMmol = null, errorMessage = null)
        }
    }

    fun onUnitSelected(newUnit: GlucoseUnit) {
        _uiState.update { state ->
            if (!state.isInteractive || state.unit == newUnit) return@update state
            val mmol = state.storageMmol
            if (!state.isEmpty && mmol == null) {
                return@update state.copy(errorMessage = "请先补全或清空读数，再切换单位")
            }
            state.copy(
                unit = newUnit,
                input = mmol?.let { formatGlucose(it, newUnit) }.orEmpty(),
                convertedMmol = mmol,
                errorMessage = null,
            )
        }
    }

    fun onPeriodSelected(period: Period) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.withSelectedPeriod(period)
        }
    }

    fun onMeasuredAtChange(millis: Long) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.withMeasuredAt(millis)
        }
    }

    fun onNoteChange(note: String) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(note = note)
        }
    }

    fun onTagToggled(type: RecordTagType) {
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            val current = state.tagDetails
            val next = if (current.containsKey(type)) current - type else current + (type to "")
            state.copy(tagDetails = next, mealTag = state.mealTag?.takeIf { RecordTagType.DIET in next })
        }
    }

    fun onMealTagClick(tag: MealTag) {
        _uiState.update { state ->
            if (!state.isInteractive || RecordTagType.DIET !in state.tagDetails) state
            else state.copy(mealTag = tag.takeUnless { it == state.mealTag })
        }
    }

    fun onTagDetailChange(type: RecordTagType, detail: String) {
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            if (!state.tagDetails.containsKey(type)) return@update state
            state.copy(tagDetails = state.tagDetails + (type to detail))
        }
    }

    fun save() {
        var recordToSave: GlucoseRecord? = null
        var isUpdate = false
        _uiState.update { snapshot ->
            if (!snapshot.canSave) return@update snapshot
            val mmol = snapshot.storageMmol ?: return@update snapshot
            val now = System.currentTimeMillis()
            val serializedTags = GlucoseRecordTags.serialize(
                snapshot.tagDetails.mapValues { (_, detail) -> detail.trim() },
            )
            if (snapshot.isEditMode) {
                val original = snapshot.originalRecord ?: return@update snapshot
                isUpdate = true
                recordToSave = original.copy(
                    valueMmol = mmol,
                    period = snapshot.period,
                    measuredAt = snapshot.measuredAtMillis,
                    tagsJson = serializedTags,
                    mealTag = snapshot.mealTag,
                    note = snapshot.note.trim(),
                    updatedAt = now,
                )
            } else {
                isUpdate = false
                recordToSave = GlucoseRecord(
                    memberId = snapshot.memberId,
                    valueMmol = mmol,
                    period = snapshot.period,
                    measuredAt = snapshot.measuredAtMillis,
                    tagsJson = serializedTags,
                    mealTag = snapshot.mealTag,
                    note = snapshot.note.trim(),
                    source = RecordSource.MANUAL,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            snapshot.copy(saving = true, errorMessage = null)
        }
        val record = recordToSave ?: return

        viewModelScope.launch {
            try {
                if (isUpdate) {
                    val stillExists = glucoseRepository.getById(record.id) != null
                    if (!stillExists) {
                        _uiState.update {
                            it.copy(
                                saving = false,
                                loadFailed = true,
                                errorMessage = "记录不存在或已被删除，无法保存",
                            )
                        }
                        return@launch
                    }
                    glucoseRepository.update(record)
                } else {
                    glucoseRepository.add(record)
                    val timerInstanceId = pendingTimerInstanceId
                    if (timerInstanceId != null) {
                        // Clear only if this exact timer instance is still active; do not fail the saved record.
                        try {
                            postMealTimerRepository.clear(expectedInstanceId = timerInstanceId)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Keep saved result successful even if clearing stale timer state fails.
                        }
                    }
                }
                _uiState.update { it.copy(saving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(saving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }

    fun consumeErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}

internal fun appendDigit(current: String, digit: Char, unit: GlucoseUnit): String = when (unit) {
    GlucoseUnit.MMOL -> {
        val dotIndex = current.indexOf('.')
        when {
            dotIndex >= 0 -> {
                val decimals = current.length - dotIndex - 1
                if (decimals >= 1) current else current + digit
            }
            current.isEmpty() -> digit.toString()
            current == "0" -> digit.toString()
            current.length >= 2 -> current
            else -> current + digit
        }
    }
    GlucoseUnit.MGDL -> when {
        current.isEmpty() -> digit.toString()
        current == "0" -> digit.toString()
        current.length >= 3 -> current
        else -> current + digit
    }
}
