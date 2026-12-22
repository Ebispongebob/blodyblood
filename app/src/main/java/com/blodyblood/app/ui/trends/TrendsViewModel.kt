package com.blodyblood.app.ui.trends

import com.blodyblood.app.data.model.MealTag
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.calculateStats
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt

private const val MAX_WAKE_DELAY_MS = 24L * 60L * 60L * 1000L

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrendsViewModel @Inject constructor(
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val excludeCheatMeals = MutableStateFlow(false)

    fun setExcludeCheatMeals(enabled: Boolean) {
        excludeCheatMeals.value = enabled
    }

    private val rangeFlow = MutableStateFlow(TrendRange.DAYS_7)
    private val selectedRecordIdFlow = MutableStateFlow<Long?>(null)
    private val timeContextFlow = MutableStateFlow(TrendTimeContext.now())

    init {
        scheduleAutoRefresh(glucoseRepository, familyMemberRepository, timeContextFlow)
        viewModelScope.launch {
            familyMemberRepository.activeMember
                .map { it.id }
                .distinctUntilChanged()
                .collect {
                    selectedRecordIdFlow.value = null
                    excludeCheatMeals.value = false
                }
        }
    }

    val uiState: StateFlow<TrendsUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                combine(rangeFlow, excludeCheatMeals) { range, exclude -> range to exclude },
                selectedRecordIdFlow,
                timeContextFlow,
            ) { allRecords, settings, (range, exclude), selectedId, ctx ->
                buildTrendsUiState(member, allRecords, settings, range, selectedId, ctx, exclude)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = TrendsUiState(timeContext = timeContextFlow.value),
        )

    fun selectRange(range: TrendRange) {
        if (rangeFlow.value != range) {
            rangeFlow.value = range
            selectedRecordIdFlow.value = null
        }
    }

    fun selectRecord(recordId: Long) {
        if (selectedRecordIdFlow.value != recordId) {
            selectedRecordIdFlow.value = recordId
        }
    }

    fun refreshTimeContext() {
        timeContextFlow.value = TrendTimeContext.now()
    }

    private fun buildTrendsUiState(
        activeMember: FamilyMember,
        allRecords: List<GlucoseRecord>,
        settings: UserSettings,
        range: TrendRange,
        selectedId: Long?,
        ctx: TrendTimeContext,
        exclude: Boolean,
    ): TrendsUiState {
        val visibleAll = allRecords.filter { it.measuredAt <= ctx.nowMillis }
        val startDate = ctx.today.minusDays((range.days - 1).toLong())
        val endDate = ctx.today
        val startMillis = startDate.atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()
        val endExclusiveMillis = endDate.plusDays(1).atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()

        val prevStartDate = startDate.minusDays(range.days.toLong())
        val prevStartMillis = prevStartDate.atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()

        val original = visibleAll
            .filter { it.measuredAt >= startMillis && it.measuredAt < endExclusiveMillis }
            .sortedWith(compareBy<GlucoseRecord> { it.measuredAt }.thenBy { it.id })

        fun List<GlucoseRecord>.forAnalysis() = if (exclude) filterNot { it.mealTag == MealTag.CHEAT_MEAL } else this
        val currentAsc = original.forAnalysis()
        val overall = if (exclude) calculateStats(
            original, settings.fastingLower, settings.fastingUpper, settings.postMealLower, settings.postMealUpper,
        ).tirPercent?.roundToInt() else null
        val prevRecords = visibleAll
            .filter { it.measuredAt >= prevStartMillis && it.measuredAt < startMillis }.forAnalysis()

        val points = currentAsc.map { buildTrendPoint(it, settings, ctx.today, ctx.zoneId) }
        val resolvedSelectedId = if (selectedId != null && points.any { it.id == selectedId }) {
            selectedId
        } else {
            points.lastOrNull()?.id
        }

        val (summary, periodRows) = buildPeriodAnalytics(currentAsc, prevRecords, settings)

        return TrendsUiState(
            excludeCheatMeals = exclude,
            excludedCount = original.size - currentAsc.size,
            overallTir = overall,
            activeMember = activeMember,
            range = range,
            timeContext = ctx,
            settings = settings,
            startDate = startDate,
            endDate = endDate,
            dateRangeText = formatDateRange(startDate, endDate),
            hasAnyVisibleRecord = visibleAll.isNotEmpty(),
            points = points,
            selectedRecordId = resolvedSelectedId,
            summary = summary,
            periodRows = periodRows,
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SingleDayViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val range: TrendRange = TrendRange.fromDays(
        savedStateHandle.get<Int>(Routes.SINGLE_DAY_DAYS_ARG) ?: TrendRange.DAYS_7.days,
    )
    private val initialDate: LocalDate = LocalDate.ofEpochDay(
        savedStateHandle.get<Long>(Routes.SINGLE_DAY_EPOCH_ARG) ?: LocalDate.now().toEpochDay(),
    )
    private val initialRecordId: Long? = savedStateHandle
        .get<Long>(Routes.SINGLE_DAY_RECORD_ID_ARG)
        ?.takeIf { it > 0L }

    private val selectedDateFlow = MutableStateFlow(initialDate)
    private val selectedRecordIdFlow = MutableStateFlow(initialRecordId)
    private val timeContextFlow = MutableStateFlow(TrendTimeContext.now())
    private val deletingFlow = MutableStateFlow(false)

    init {
        scheduleAutoRefresh(glucoseRepository, familyMemberRepository, timeContextFlow)
    }

    val uiState: StateFlow<SingleDayUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                selectedDateFlow,
                selectedRecordIdFlow,
                timeContextFlow,
                deletingFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val allRecords = values[0] as List<GlucoseRecord>
                val settings = values[1] as UserSettings
                val requestedDate = values[2] as LocalDate
                val selectedId = values[3] as Long?
                val ctx = values[4] as TrendTimeContext
                val deleting = values[5] as Boolean
                buildSingleDayState(allRecords, settings, requestedDate, selectedId, ctx, deleting)
            }
        }
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SingleDayUiState(
            range = range,
            timeContext = timeContextFlow.value,
            selectedDate = initialDate,
            selectedRecordId = initialRecordId,
        ),
    )

    fun selectRecord(recordId: Long) {
        if (selectedRecordIdFlow.value != recordId) {
            selectedRecordIdFlow.value = recordId
        }
    }

    fun stepDay(deltaDays: Long) {
        val ctx = timeContextFlow.value
        val minDate = ctx.today.minusDays((range.days - 1).toLong())
        val maxDate = ctx.today
        val current = selectedDateFlow.value.coerceIn(minDate, maxDate)
        val next = current.plusDays(deltaDays).coerceIn(minDate, maxDate)
        if (next != selectedDateFlow.value) {
            selectedDateFlow.value = next
            selectedRecordIdFlow.value = null
        }
    }

    fun refreshTimeContext() {
        timeContextFlow.value = TrendTimeContext.now()
    }

    fun deleteRecord(
        id: Long,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (deletingFlow.value) return
        deletingFlow.value = true
        viewModelScope.launch {
            try {
                val existing = glucoseRepository.getById(id)
                if (existing == null) {
                    onError("记录不存在或已被删除")
                } else {
                    glucoseRepository.deleteById(id)
                    onSuccess()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError("删除失败，请重试")
            } finally {
                deletingFlow.value = false
            }
        }
    }

    private fun buildSingleDayState(
        allRecords: List<GlucoseRecord>,
        settings: UserSettings,
        requestedDate: LocalDate,
        selectedId: Long?,
        ctx: TrendTimeContext,
        deleting: Boolean,
    ): SingleDayUiState {
        val periodStart = ctx.today.minusDays((range.days - 1).toLong())
        val periodEnd = ctx.today
        val clampedDate = requestedDate.coerceIn(periodStart, periodEnd)

        val dayStartMillis = clampedDate.atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()
        val dayEndExclusiveMillis = clampedDate.plusDays(1).atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()

        val dayRecordsAsc = allRecords
            .filter {
                it.measuredAt <= ctx.nowMillis &&
                    it.measuredAt >= dayStartMillis &&
                    it.measuredAt < dayEndExclusiveMillis
            }
            .sortedWith(compareBy<GlucoseRecord> { it.measuredAt }.thenBy { it.id })

        val pointsAsc = dayRecordsAsc.map { buildTrendPoint(it, settings, ctx.today, ctx.zoneId) }
        val recordsDesc = pointsAsc.asReversed()
        val resolvedSelectedId = if (selectedId != null && pointsAsc.any { it.id == selectedId }) {
            selectedId
        } else {
            pointsAsc.lastOrNull()?.id
        }

        val stats = calculateStats(
            records = dayRecordsAsc,
            fastingLower = settings.fastingLower,
            fastingUpper = settings.fastingUpper,
            postMealLower = settings.postMealLower,
            postMealUpper = settings.postMealUpper,
        )

        return SingleDayUiState(
            range = range,
            timeContext = ctx,
            settings = settings,
            periodStartDate = periodStart,
            periodEndDate = periodEnd,
            selectedDate = clampedDate,
            headerDateText = formatSingleDayHeader(clampedDate, ctx.today),
            canGoPrev = clampedDate.isAfter(periodStart),
            canGoNext = clampedDate.isBefore(periodEnd),
            pointsAsc = pointsAsc,
            recordsDesc = recordsDesc,
            selectedRecordId = resolvedSelectedId,
            avgText = stats.averageMmol?.let { formatGlucose(it, settings.unit) },
            tirPercentRounded = stats.tirPercent?.roundToInt(),
            deleting = deleting,
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun ViewModel.scheduleAutoRefresh(
    glucoseRepository: GlucoseRepository,
    familyMemberRepository: FamilyMemberRepository,
    timeContextFlow: MutableStateFlow<TrendTimeContext>,
) {
    viewModelScope.launch {
        familyMemberRepository.activeMember
            .flatMapLatest { member ->
                combine(glucoseRepository.observeByMember(member.id), timeContextFlow) { records, ctx ->
                    records to ctx
                }
            }
            .collectLatest { (records, ctx) ->
            val nextMidnight = ctx.today.plusDays(1).atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()
            val nextFutureRecord = records
                .asSequence()
                .map { it.measuredAt }
                .filter { it > ctx.nowMillis }
                .minOrNull()
            val nextWake = listOfNotNull(nextMidnight, nextFutureRecord).minOrNull() ?: return@collectLatest
            val waitMs = (nextWake - System.currentTimeMillis() + 50L)
                .coerceIn(50L, MAX_WAKE_DELAY_MS)
            delay(waitMs)
            timeContextFlow.value = TrendTimeContext.now()
        }
    }
}
