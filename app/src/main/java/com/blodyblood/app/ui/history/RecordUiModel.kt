package com.blodyblood.app.ui.history

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseRecordTags
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.buildRoundingBoundaryNotice
import com.blodyblood.app.domain.classifyGlucose
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.targetRangeFor
import com.blodyblood.app.ui.theme.StatusKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

data class RecordListItem(
    val id: Long,
    val valueMmol: Double,
    val formattedValue: String,
    val unit: GlucoseUnit,
    val period: Period,
    val measuredAt: Long,
    val localDate: LocalDate,
    val clockText: String,
    val detailTimeText: String,
    val status: GlucoseStatus,
    val targetRangeWithUnit: String,
    val mealTag: MealTag?,
    val tags: List<Pair<RecordTagType, String>>,
    val note: String,
    val roundingBoundaryNotice: String? = null,
) {
    val selectedTagTypes: List<RecordTagType>
        get() {
            val present = tags.map { it.first }.toSet()
            return RecordTagType.entries.filter { it in present }
        }

    val trimmedNote: String
        get() = note.trim()
}

data class RecordDateGroup(
    val date: LocalDate,
    val headerTitle: String,
    val items: List<RecordListItem>,
)

fun GlucoseStatus.toHistoryStatusKind(): StatusKind = when (this) {
    GlucoseStatus.NORMAL -> StatusKind.NORMAL
    GlucoseStatus.HIGH -> StatusKind.HIGH
    GlucoseStatus.CRITICAL -> StatusKind.CRITICAL
    GlucoseStatus.LOW -> StatusKind.LOW
}

fun GlucoseRecord.toRecordListItem(
    settings: UserSettings,
    today: LocalDate,
    zoneId: ZoneId,
): RecordListItem {
    val unit = settings.unit
    val range = targetRangeFor(
        period = period,
        fastingLower = settings.fastingLower,
        fastingUpper = settings.fastingUpper,
        postMealLower = settings.postMealLower,
        postMealUpper = settings.postMealUpper,
    )
    val status = classifyGlucose(valueMmol, range.start, range.endInclusive)
    val zoned = Instant.ofEpochMilli(measuredAt).atZone(zoneId)
    val localDate = zoned.toLocalDate()
    val clock = formatClockText(zoned)
    val parsedTags = GlucoseRecordTags.deserialize(tagsJson)
    return RecordListItem(
        id = id,
        valueMmol = valueMmol,
        formattedValue = formatGlucose(valueMmol, unit),
        unit = unit,
        period = period,
        measuredAt = measuredAt,
        localDate = localDate,
        clockText = clock,
        detailTimeText = "${formatShortDate(localDate, today)} $clock",
        status = status,
        targetRangeWithUnit = "${formatGlucose(range.start, unit)}–${formatGlucose(range.endInclusive, unit)} ${unit.symbol}",
        tags = parsedTags,
        mealTag = mealTag,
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

fun formatClockText(zoned: ZonedDateTime): String =
    String.format(Locale.US, "%02d:%02d", zoned.hour, zoned.minute)

fun formatShortDate(date: LocalDate, today: LocalDate): String =
    if (date.year != today.year) {
        "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
    } else {
        "${date.monthValue}月${date.dayOfMonth}日"
    }

fun formatDateGroupHeader(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "今天 · ${date.monthValue}月${date.dayOfMonth}日"
    today.minusDays(1) -> "昨天 · ${date.monthValue}月${date.dayOfMonth}日"
    else -> formatShortDate(date, today)
}

val CalendarStatusOrder: List<GlucoseStatus> = listOf(
    GlucoseStatus.LOW,
    GlucoseStatus.NORMAL,
    GlucoseStatus.HIGH,
    GlucoseStatus.CRITICAL,
)
