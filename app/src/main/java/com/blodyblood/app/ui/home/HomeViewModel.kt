package com.blodyblood.app.ui.home

import com.blodyblood.app.data.model.MealTag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseRecordTags
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.buildRoundingBoundaryNotice
import com.blodyblood.app.domain.calculateStats
import com.blodyblood.app.domain.classifyGlucose
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.mmolToMgdl
import com.blodyblood.app.domain.targetRangeFor
import com.blodyblood.app.ui.history.RecordListItem
import com.blodyblood.app.ui.history.formatShortDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import javax.inject.Inject
import kotlin.math.round
import kotlin.math.roundToInt

data class LocalDayWindow(
    val zoneId: ZoneId,
    val today: LocalDate,
    val yesterdayStartMillis: Long,
    val todayStartMillis: Long,
    val tomorrowStartMillis: Long,
) {
    companion object {
        fun now(zoneId: ZoneId = ZoneId.systemDefault()): LocalDayWindow {
            val today = LocalDate.now(zoneId)
            val todayStart = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val tomorrowStart = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val yesterdayStart = today.minusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            return LocalDayWindow(
                zoneId = zoneId,
                today = today,
                yesterdayStartMillis = yesterdayStart,
                todayStartMillis = todayStart,
                tomorrowStartMillis = tomorrowStart,
            )
        }
    }
}

sealed interface HomeHeroSubInfo {
    data class YesterdayDiff(val signedValueWithUnit: String) : HomeHeroSubInfo
    data class PeriodTarget(val rangeWithUnit: String) : HomeHeroSubInfo
}

data class HomeRecordItem(
    val id: Long,
    val period: Period,
    val measuredAt: Long,
    val localDate: LocalDate,
    val localHourFloat: Float,
    val valueMmol: Double,
    val formattedValue: String,
    val unit: GlucoseUnit,
    val status: GlucoseStatus,
    val targetLowerMmol: Double,
    val targetUpperMmol: Double,
    val targetRangeWithUnit: String,
    val clockText: String,
    val listTimeText: String,
    val detailTimeText: String,
    val mealTag: MealTag?,
    val tags: List<Pair<RecordTagType, String>>,
    val note: String,
    val roundingBoundaryNotice: String? = null,
) {
    fun toRecordListItem(): RecordListItem = RecordListItem(
        id = id,
        valueMmol = valueMmol,
        formattedValue = formattedValue,
        unit = unit,
        period = period,
        measuredAt = measuredAt,
        localDate = localDate,
        clockText = clockText,
        detailTimeText = detailTimeText,
        status = status,
        targetRangeWithUnit = targetRangeWithUnit,
        mealTag = mealTag,
        tags = tags,
        note = note,
        roundingBoundaryNotice = roundingBoundaryNotice,
    )
}

data class HomeUiState(
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val dayWindow: LocalDayWindow = LocalDayWindow.now(),
    val settings: UserSettings = UserSettings(),
    val hasAnyHistory: Boolean = false,
    val todayLatest: HomeRecordItem? = null,
    val heroSubInfo: HomeHeroSubInfo? = null,
    val todayPoints: List<HomeRecordItem> = emptyList(),
    val averageText: String = "—",
    val todayStabilityText: String = "今日暂无记录",
    val tirPercent: Int? = null,
    val tirTargetMet: Boolean = false,
    val todayCount: Int = 0,
    val recentRecords: List<HomeRecordItem> = emptyList(),
    val fastingRangeWithUnit: String = "4.4–7.0 mmol/L",
    val postMealRangeWithUnit: String = "4.4–10.0 mmol/L",
    val postMealTimerStatus: PostMealTimerStatus = PostMealTimerStatus.IDLE,
    val deleting: Boolean = false,
) {
    val hasActivePostMealTimer: Boolean
        get() = postMealTimerStatus != PostMealTimerStatus.IDLE
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
    postMealTimerRepository: PostMealTimerRepository,
) : ViewModel() {

    private val dayWindowFlow = MutableStateFlow(LocalDayWindow.now())
    private val deletingFlow = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                dayWindowFlow,
                deletingFlow,
                postMealTimerRepository.state,
            ) { allRecords, settings, window, deleting, timerState ->
                val effectiveTimerStatus = if (timerState.memberId == member.id) {
                    timerState.status
                } else {
                    PostMealTimerStatus.IDLE
                }
                buildUiState(member, allRecords, settings, window, deleting, effectiveTimerStatus)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HomeUiState(dayWindow = dayWindowFlow.value),
        )

    fun refreshDayWindow() {
        val current = LocalDayWindow.now()
        if (current != dayWindowFlow.value) {
            dayWindowFlow.value = current
        }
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

    private fun buildUiState(
        activeMember: FamilyMember,
        allRecords: List<GlucoseRecord>,
        settings: UserSettings,
        window: LocalDayWindow,
        deleting: Boolean,
        postMealTimerStatus: PostMealTimerStatus,
    ): HomeUiState {
        val unit = settings.unit

        val sortedDesc = allRecords.sortedWith(
            compareByDescending<GlucoseRecord> { it.measuredAt }.thenByDescending { it.id },
        )

        val todayRawAsc = allRecords
            .filter { it.measuredAt >= window.todayStartMillis && it.measuredAt < window.tomorrowStartMillis }
            .sortedWith(compareBy<GlucoseRecord> { it.measuredAt }.thenBy { it.id })

        val yesterdayRawAsc = allRecords
            .filter { it.measuredAt >= window.yesterdayStartMillis && it.measuredAt < window.todayStartMillis }
            .sortedWith(compareBy<GlucoseRecord> { it.measuredAt }.thenBy { it.id })

        val todayItems = todayRawAsc.map { it.toHomeItem(settings, window) }
        val todayLatest = todayItems.lastOrNull()

        val heroSubInfo = todayLatest?.let { latest ->
            val yesterdaySamePeriod = yesterdayRawAsc.lastOrNull { it.period == latest.period }
            if (yesterdaySamePeriod != null) {
                val diffMmol = latest.valueMmol - yesterdaySamePeriod.valueMmol
                HomeHeroSubInfo.YesterdayDiff(
                    signedValueWithUnit = "${formatSignedDiff(diffMmol, unit)} ${unit.symbol}",
                )
            } else {
                HomeHeroSubInfo.PeriodTarget(rangeWithUnit = latest.targetRangeWithUnit)
            }
        }

        val stats = calculateStats(
            records = todayRawAsc,
            fastingLower = settings.fastingLower,
            fastingUpper = settings.fastingUpper,
            postMealLower = settings.postMealLower,
            postMealUpper = settings.postMealUpper,
        )

        val recentItems = sortedDesc.take(3).map { it.toHomeItem(settings, window) }

        val stabilityText = stats.stdDevMmol?.let { "标准差 ${formatGlucose(it, unit)} ${unit.symbol}" }
            ?: "今日暂无记录"

        val fastingRange = formatRangeWithUnit(settings.fastingLower, settings.fastingUpper, unit)
        val postMealRange = formatRangeWithUnit(settings.postMealLower, settings.postMealUpper, unit)

        return HomeUiState(
            activeMember = activeMember,
            dayWindow = window,
            settings = settings,
            hasAnyHistory = allRecords.isNotEmpty(),
            todayLatest = todayLatest,
            heroSubInfo = heroSubInfo,
            todayPoints = todayItems,
            averageText = stats.averageMmol?.let { formatGlucose(it, unit) } ?: "—",
            todayStabilityText = stabilityText,
            tirPercent = stats.tirPercent?.roundToInt(),
            tirTargetMet = (stats.tirPercent ?: 0.0) > 80.0,
            todayCount = stats.count,
            recentRecords = recentItems,
            fastingRangeWithUnit = fastingRange,
            postMealRangeWithUnit = postMealRange,
            postMealTimerStatus = postMealTimerStatus,
            deleting = deleting,
        )
    }

    private fun GlucoseRecord.toHomeItem(
        settings: UserSettings,
        window: LocalDayWindow,
    ): HomeRecordItem {
        val unit = settings.unit
        val range = targetRangeFor(
            period = period,
            fastingLower = settings.fastingLower,
            fastingUpper = settings.fastingUpper,
            postMealLower = settings.postMealLower,
            postMealUpper = settings.postMealUpper,
        )
        val status = classifyGlucose(valueMmol, range.start, range.endInclusive)
        val zoned = Instant.ofEpochMilli(measuredAt).atZone(window.zoneId)
        val localDate = zoned.toLocalDate()
        val localHour = zoned.hour + zoned.minute / 60f + zoned.second / 3600f
        val clock = formatClock(zoned)

        return HomeRecordItem(
            id = id,
            period = period,
            measuredAt = measuredAt,
            localDate = localDate,
            localHourFloat = localHour,
            valueMmol = valueMmol,
            formattedValue = formatGlucose(valueMmol, unit),
            unit = unit,
            status = status,
            targetLowerMmol = range.start,
            targetUpperMmol = range.endInclusive,
            targetRangeWithUnit = formatRangeWithUnit(range.start, range.endInclusive, unit),
            clockText = clock,
            listTimeText = formatListTime(zoned, window.today),
            detailTimeText = "${formatShortDate(localDate, window.today)} $clock",
            mealTag = mealTag,
            tags = GlucoseRecordTags.deserialize(tagsJson),
            note = note,
            roundingBoundaryNotice = buildRoundingBoundaryNotice(
                valueMmol = valueMmol,
                lowerMmol = range.start,
                upperMmol = range.endInclusive,
                status = status,
                unit = unit,
            ),
        )
    }
}

internal fun formatSignedDiff(diffMmol: Double, unit: GlucoseUnit): String = when (unit) {
    GlucoseUnit.MMOL -> {
        val rounded = round(diffMmol * 10.0) / 10.0
        when {
            rounded == 0.0 -> "0.0"
            rounded > 0.0 -> String.format(Locale.US, "+%.1f", rounded)
            else -> String.format(Locale.US, "%.1f", rounded)
        }
    }
    GlucoseUnit.MGDL -> {
        val rounded = mmolToMgdl(diffMmol).roundToInt()
        when {
            rounded == 0 -> "0"
            rounded > 0 -> "+$rounded"
            else -> "$rounded"
        }
    }
}

internal fun formatRangeWithUnit(lowerMmol: Double, upperMmol: Double, unit: GlucoseUnit): String =
    "${formatGlucose(lowerMmol, unit)}–${formatGlucose(upperMmol, unit)} ${unit.symbol}"

private fun formatClock(zoned: ZonedDateTime): String =
    String.format(Locale.US, "%02d:%02d", zoned.hour, zoned.minute)

private fun formatListTime(zoned: ZonedDateTime, today: LocalDate): String {
    val date = zoned.toLocalDate()
    val clock = formatClock(zoned)
    return when {
        date == today -> clock
        date == today.minusDays(1) -> "昨天 $clock"
        date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日 $clock"
        else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 $clock"
    }
}
