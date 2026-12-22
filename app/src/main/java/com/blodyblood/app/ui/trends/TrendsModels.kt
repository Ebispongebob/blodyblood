package com.blodyblood.app.ui.trends

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseRecordTags
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.calculateAverage
import com.blodyblood.app.domain.calculateStats
import com.blodyblood.app.domain.classifyGlucose
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.targetRangeFor
import com.blodyblood.app.ui.history.RecordListItem
import com.blodyblood.app.ui.history.formatClockText
import com.blodyblood.app.ui.history.formatShortDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class TrendRange(val days: Int, val label: String) {
    DAYS_7(7, "7天"),
    DAYS_14(14, "14天"),
    DAYS_30(30, "30天"),
    DAYS_90(90, "90天");

    companion object {
        fun fromDays(days: Int): TrendRange =
            entries.firstOrNull { it.days == days } ?: DAYS_7
    }
}

data class TrendTimeContext(
    val zoneId: ZoneId,
    val today: LocalDate,
    val nowMillis: Long,
) {
    companion object {
        fun now(zoneId: ZoneId = ZoneId.systemDefault()): TrendTimeContext {
            val nowMs = System.currentTimeMillis()
            val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            return TrendTimeContext(
                zoneId = zoneId,
                today = today,
                nowMillis = nowMs,
            )
        }
    }
}

data class TrendPoint(
    val id: Long,
    val period: Period,
    val measuredAt: Long,
    val localDate: LocalDate,
    val dayFraction: Float,
    val valueMmol: Double,
    val formattedValue: String,
    val unit: GlucoseUnit,
    val status: GlucoseStatus,
    val targetLowerMmol: Double,
    val targetUpperMmol: Double,
    val targetRangeWithUnit: String,
    val shortDateText: String,
    val clockText: String,
    val detailTimeText: String,
    val mealTag: MealTag?,
    val tags: List<Pair<RecordTagType, String>>,
    val note: String,
) {
    val trimmedNote: String get() = note.trim()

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
    )
}

data class PeriodComparisonRow(
    val label: String,
    val count: Int,
    val formattedAvg: String?,
    val fillFraction: Float,
    val status: GlucoseStatus?,
)

data class TrendPeriodSummary(
    val count: Int,
    val formattedAvg: String,
    val tirPercentRounded: Int,
    val highPercentRounded: Int,
    val lowPercentRounded: Int,
    val inRangeCount: Int,
    val tirTargetMet: Boolean,
    val stabilityText: String,
    val formattedEhba1c: String?,
    val formattedRange: String,
    val formattedStdDev: String,
    val maxValueMmol: Double,
    val formattedMax: String,
    val maxTimeText: String,
    val formattedMin: String,
    val minTimeText: String,
)

data class TrendsUiState(
    val excludeCheatMeals: Boolean = false,
    val excludedCount: Int = 0,
    val overallTir: Int? = null,
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val range: TrendRange = TrendRange.DAYS_7,
    val timeContext: TrendTimeContext = TrendTimeContext.now(),
    val settings: UserSettings = UserSettings(),
    val startDate: LocalDate = LocalDate.now().minusDays(6),
    val endDate: LocalDate = LocalDate.now(),
    val dateRangeText: String = "",
    val hasAnyVisibleRecord: Boolean = false,
    val points: List<TrendPoint> = emptyList(),
    val selectedRecordId: Long? = null,
    val summary: TrendPeriodSummary? = null,
    val periodRows: List<PeriodComparisonRow> = emptyList(),
)

data class SingleDayUiState(
    val range: TrendRange = TrendRange.DAYS_7,
    val timeContext: TrendTimeContext = TrendTimeContext.now(),
    val settings: UserSettings = UserSettings(),
    val periodStartDate: LocalDate = LocalDate.now().minusDays(6),
    val periodEndDate: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val headerDateText: String = "",
    val canGoPrev: Boolean = false,
    val canGoNext: Boolean = false,
    val pointsAsc: List<TrendPoint> = emptyList(),
    val recordsDesc: List<TrendPoint> = emptyList(),
    val selectedRecordId: Long? = null,
    val avgText: String? = null,
    val tirPercentRounded: Int? = null,
    val deleting: Boolean = false,
)

internal fun buildTrendPoint(
    record: GlucoseRecord,
    settings: UserSettings,
    today: LocalDate,
    zoneId: ZoneId,
): TrendPoint {
    val unit = settings.unit
    val range = targetRangeFor(
        period = record.period,
        fastingLower = settings.fastingLower,
        fastingUpper = settings.fastingUpper,
        postMealLower = settings.postMealLower,
        postMealUpper = settings.postMealUpper,
    )
    val status = classifyGlucose(record.valueMmol, range.start, range.endInclusive)
    val zoned = Instant.ofEpochMilli(record.measuredAt).atZone(zoneId)
    val localDate = zoned.toLocalDate()
    val dayStart = localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val nextDayStart = localDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val dayDuration = (nextDayStart - dayStart).coerceAtLeast(1L)
    val dayFraction = ((record.measuredAt - dayStart).toDouble() / dayDuration.toDouble())
        .toFloat()
        .coerceIn(0f, 0.9999f)

    val clock = formatClockText(zoned)
    val shortDate = formatSlashDate(localDate, today)
    val detailDate = formatShortDate(localDate, today)
    return TrendPoint(
        id = record.id,
        period = record.period,
        measuredAt = record.measuredAt,
        localDate = localDate,
        dayFraction = dayFraction,
        valueMmol = record.valueMmol,
        formattedValue = formatGlucose(record.valueMmol, unit),
        unit = unit,
        status = status,
        targetLowerMmol = range.start,
        targetUpperMmol = range.endInclusive,
        targetRangeWithUnit = "${formatGlucose(range.start, unit)}–${formatGlucose(range.endInclusive, unit)} ${unit.symbol}",
        shortDateText = shortDate,
        clockText = clock,
        detailTimeText = "$detailDate $clock",
        mealTag = record.mealTag,
        tags = GlucoseRecordTags.deserialize(record.tagsJson),
        note = record.note,
    )
}

internal fun formatSlashDate(date: LocalDate, referenceDate: LocalDate): String =
    if (date.year != referenceDate.year) {
        "${date.year}/${date.monthValue}/${date.dayOfMonth}"
    } else {
        "${date.monthValue}/${date.dayOfMonth}"
    }

internal fun formatDateRange(start: LocalDate, end: LocalDate): String =
    if (start.year != end.year) {
        "${start.year}/${start.monthValue}/${start.dayOfMonth} – ${end.year}/${end.monthValue}/${end.dayOfMonth}"
    } else {
        "${start.monthValue}/${start.dayOfMonth} – ${end.monthValue}/${end.dayOfMonth}"
    }

internal fun formatSingleDayHeader(date: LocalDate, today: LocalDate): String {
    val base = if (date.year != today.year) {
        "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
    } else {
        "${date.monthValue}月${date.dayOfMonth}日"
    }
    return if (date == today) "$base · 今天" else base
}

internal fun buildPeriodAnalytics(
    currentRecordsAsc: List<GlucoseRecord>,
    prevRecords: List<GlucoseRecord>,
    settings: UserSettings,
): Pair<TrendPeriodSummary?, List<PeriodComparisonRow>> {
    if (currentRecordsAsc.isEmpty()) return null to emptyList()
    val unit = settings.unit
    val currentStats = calculateStats(
        records = currentRecordsAsc,
        fastingLower = settings.fastingLower,
        fastingUpper = settings.fastingUpper,
        postMealLower = settings.postMealLower,
        postMealUpper = settings.postMealUpper,
    )
    val prevStats = calculateStats(
        records = prevRecords,
        fastingLower = settings.fastingLower,
        fastingUpper = settings.fastingUpper,
        postMealLower = settings.postMealLower,
        postMealUpper = settings.postMealUpper,
    )

    var inRangeCount = 0
    var highCount = 0
    var lowCount = 0
    currentRecordsAsc.forEach { record ->
        val range = targetRangeFor(
            record.period,
            settings.fastingLower,
            settings.fastingUpper,
            settings.postMealLower,
            settings.postMealUpper,
        )
        when (classifyGlucose(record.valueMmol, range.start, range.endInclusive)) {
            GlucoseStatus.NORMAL -> inRangeCount++
            GlucoseStatus.HIGH, GlucoseStatus.CRITICAL -> highCount++
            GlucoseStatus.LOW -> lowCount++
        }
    }
    val totalCount = currentRecordsAsc.size.coerceAtLeast(1)
    val rawTir = currentStats.tirPercent ?: 0.0
    val tirRounded = rawTir.roundToInt()
    val lowRounded = if (highCount == 0) 100 - tirRounded else ((lowCount * 100.0) / totalCount).roundToInt().coerceAtMost(100 - tirRounded)
    val highRounded = (100 - tirRounded - lowRounded).coerceAtLeast(0)
    val tirMet = rawTir > 80.0

    val stabilityText = when {
        currentRecordsAsc.size < 2 -> "仅 1 次，无法比较波动"
        prevRecords.size < 2 -> "上期记录不足，无法比较"
        else -> {
            val currTenth = ((currentStats.stdDevMmol ?: 0.0) * 10.0).roundToInt()
            val prevTenth = ((prevStats.stdDevMmol ?: 0.0) * 10.0).roundToInt()
            when {
                currTenth < prevTenth -> "比上期更平稳"
                currTenth > prevTenth -> "波动比上期大"
                else -> "与上期波动相近"
            }
        }
    }

    val avgMmol = currentStats.averageMmol ?: 0.0
    val minMmol = currentStats.minMmol ?: 0.0
    val maxMmol = currentStats.maxMmol ?: 0.0
    val sdMmol = currentStats.stdDevMmol ?: 0.0

    val zoneId = ZoneId.systemDefault()
    val maxRec = currentRecordsAsc.maxByOrNull { it.valueMmol }
    val minRec = currentRecordsAsc.minByOrNull { it.valueMmol }
    val maxTimeText = maxRec?.let { formatExtremeTimestamp(it.measuredAt, zoneId) }.orEmpty()
    val minTimeText = minRec?.let { formatExtremeTimestamp(it.measuredAt, zoneId) }.orEmpty()

    val summary = TrendPeriodSummary(
        count = currentStats.count,
        formattedAvg = formatGlucose(avgMmol, unit),
        tirPercentRounded = tirRounded,
        highPercentRounded = highRounded,
        lowPercentRounded = lowRounded,
        inRangeCount = inRangeCount,
        tirTargetMet = tirMet,
        stabilityText = stabilityText,
        formattedEhba1c = currentStats.eHbA1cPercent?.let {
            String.format(Locale.US, "%.1f%%", it)
        },
        formattedRange = "${formatGlucose(minMmol, unit)}–${formatGlucose(maxMmol, unit)}",
        formattedStdDev = formatGlucose(sdMmol, unit),
        maxValueMmol = maxMmol,
        formattedMax = formatGlucose(maxMmol, unit),
        maxTimeText = maxTimeText,
        formattedMin = formatGlucose(minMmol, unit),
        minTimeText = minTimeText,
    )

    val scaleMax = max(maxMmol, max(settings.fastingUpper, settings.postMealUpper)).coerceAtLeast(1.0)
    val groups = listOf(
        Triple("空腹", setOf(Period.FASTING), settings.fastingLower to settings.fastingUpper),
        Triple(
            "餐后",
            setOf(Period.AFTER_BREAKFAST, Period.AFTER_LUNCH, Period.AFTER_DINNER),
            settings.postMealLower to settings.postMealUpper,
        ),
        Triple("睡前", setOf(Period.BEDTIME), settings.fastingLower to settings.fastingUpper),
    )

    val periodRows = groups.map { (label, periods, target) ->
        val groupRecords = currentRecordsAsc.filter { it.period in periods }
        val groupAvg = calculateAverage(groupRecords)
        if (groupAvg == null) {
            PeriodComparisonRow(
                label = label,
                count = 0,
                formattedAvg = null,
                fillFraction = 0f,
                status = null,
            )
        } else {
            val status = classifyGlucose(groupAvg, target.first, target.second)
            PeriodComparisonRow(
                label = label,
                count = groupRecords.size,
                formattedAvg = formatGlucose(groupAvg, unit),
                fillFraction = (groupAvg / scaleMax).toFloat().coerceIn(0f, 1f),
                status = status,
            )
        }
    }

    return summary to periodRows
}

private fun formatExtremeTimestamp(measuredAt: Long, zoneId: ZoneId): String {
    val zoned = Instant.ofEpochMilli(measuredAt).atZone(zoneId)
    val clock = formatClockText(zoned)
    return "${zoned.monthValue}/${zoned.dayOfMonth} $clock"
}
