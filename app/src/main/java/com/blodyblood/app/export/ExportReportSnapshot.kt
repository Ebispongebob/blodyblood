package com.blodyblood.app.export

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseRecordTags
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.calculateAverage
import com.blodyblood.app.domain.calculateStats
import com.blodyblood.app.domain.classifyGlucose
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.mmolToMgdl
import com.blodyblood.app.domain.sanitizeExportMemberName
import com.blodyblood.app.domain.targetRangeFor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

enum class ExportFormat(val label: String) {
    PDF("PDF"),
    EXCEL("Excel"),
}

// 主表的七列和补充表按同一组 ID 划分，凌晨和旧版餐前记录不能遗漏。
internal val reportTablePeriods = Period.presets.filterNot { it == Period.DAWN }

enum class ExportPresetRange(val days: Int, val label: String) {
    DAYS_7(7, "7 天"),
    DAYS_14(14, "14 天"),
    DAYS_30(30, "30 天"),
    DAYS_90(90, "90 天");

    companion object {
        fun fromDaysOrNull(days: Int): ExportPresetRange? =
            entries.firstOrNull { it.days == days }

        fun fromDaysOrDefault(days: Int): ExportPresetRange =
            fromDaysOrNull(days) ?: DAYS_14
    }
}

data class ExportRecordItem(
    val measuredAt: Long,
    val localDate: LocalDate,
    val dateText: String,
    val timeText: String,
    val hour: Int,
    val minute: Int,
    val dayFraction: Float,
    val period: Period,
    val valueMmol: Double,
    val displayNumericValue: Double,
    val formattedValue: String,
    val status: GlucoseStatus,
    val diet: String,
    val medication: String,
    val exercise: String,
    val note: String,
) {
    val hasEventsOrNote: Boolean
        get() = diet.isNotEmpty() || medication.isNotEmpty() || exercise.isNotEmpty() || note.isNotEmpty()
}

data class ExportPeriodMean(
    val label: String,
    val count: Int,
    val averageMmol: Double?,
    val formattedAvg: String?,
    val displayNumericValue: Double?,
    val status: GlucoseStatus?,
)

data class ExportReportSnapshot(
    val memberId: Long,
    val memberName: String,
    val format: ExportFormat,
    val includeNotesAndTags: Boolean,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val spanDays: Int,
    val zoneId: ZoneId,
    val generatedAtMillis: Long,
    val generatedAtText: String,
    val dateRangeText: String,
    val unit: GlucoseUnit,
    val fastingLowerMmol: Double,
    val fastingUpperMmol: Double,
    val postMealLowerMmol: Double,
    val postMealUpperMmol: Double,
    val fastingTargetText: String,
    val postMealTargetText: String,
    val totalCount: Int,
    val recordedDaysCount: Int,
    val averageMmol: Double,
    val displayAverageValue: Double,
    val formattedAvg: String,
    val inRangeCount: Int,
    val tirPercentRaw: Double,
    val tirPercentRounded: Int,
    val tirTargetMet: Boolean,
    val minMmol: Double,
    val maxMmol: Double,
    val displayMinValue: Double,
    val displayMaxValue: Double,
    val formattedMin: String,
    val formattedMax: String,
    val formattedRange: String,
    val stdDevMmol: Double,
    val displayStdDevValue: Double,
    val formattedStdDev: String,
    val stabilityText: String,
    val eHbA1cPercent: Double?,
    val formattedEhba1c: String,
    val eHbA1cHint: String,
    val periodMeans: List<ExportPeriodMean>,
    val recordsAsc: List<ExportRecordItem>,
    val supplementalRecordsAsc: List<ExportRecordItem>,
    val fileName: String,
    val mimeType: String,
) {
    companion object {
        const val MAX_RANGE_DAYS = 366
        const val DISCLAIMER_EHBA1C = "预估糖化仅供参考，不能替代医院静脉血检测。"
        const val DISCLAIMER_TARGET = "具体控糖目标请遵医嘱。"
        const val DISCLAIMER_COMBINED = "预估糖化仅供参考，不能替代医院静脉血检测。具体控糖目标请遵医嘱。"
        const val EHBA1C_MIN_HINT = "记录满 10 条后生成估算值"
        const val MIME_PDF = "application/pdf"
        const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}

object ExportDateFormats {
    val SLASH_FULL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.US)
    val SLASH_MD: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd", Locale.US)
    val FILE_COMPACT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    val TIME_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    val DATETIME_FULL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.US)
}

fun validateCustomDateRange(
    startDate: LocalDate?,
    endDate: LocalDate?,
    today: LocalDate,
): String? {
    if (startDate == null || endDate == null) {
        return "请选择完整的开始和结束日期"
    }
    if (startDate.isAfter(today) || endDate.isAfter(today)) {
        return "不能选择晚于今天的日期"
    }
    if (endDate.isBefore(startDate)) {
        return "结束日期不能早于开始日期"
    }
    val spanDays = ChronoUnit.DAYS.between(startDate, endDate) + 1
    if (spanDays > ExportReportSnapshot.MAX_RANGE_DAYS) {
        return "日期范围最长支持 ${ExportReportSnapshot.MAX_RANGE_DAYS} 天（含首尾）"
    }
    return null
}

fun filterRecordsForWindow(
    allRecords: List<GlucoseRecord>,
    startDate: LocalDate,
    endDate: LocalDate,
    zoneId: ZoneId,
    nowMillis: Long,
): List<GlucoseRecord> {
    val startMillis = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endExclusiveMillis = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    return allRecords
        .filter { record ->
            record.measuredAt <= nowMillis &&
                record.measuredAt >= startMillis &&
                record.measuredAt < endExclusiveMillis
        }
        .sortedWith(compareBy<GlucoseRecord> { it.measuredAt }.thenBy { it.id })
}

fun toDisplayNumeric(valueMmol: Double, unit: GlucoseUnit): Double = when (unit) {
    GlucoseUnit.MMOL -> (valueMmol * 10.0).roundToInt() / 10.0
    GlucoseUnit.MGDL -> mmolToMgdl(valueMmol).roundToInt().toDouble()
}

fun buildExportSnapshot(
    memberId: Long,
    memberName: String,
    allRecords: List<GlucoseRecord>,
    settings: UserSettings,
    startDate: LocalDate,
    endDate: LocalDate,
    format: ExportFormat,
    includeNotesAndTags: Boolean,
    zoneId: ZoneId,
    nowMillis: Long,
): ExportReportSnapshot? {
    val currentAsc = filterRecordsForWindow(allRecords, startDate, endDate, zoneId, nowMillis)
    if (currentAsc.isEmpty()) return null

    val spanDays = (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt()
    val prevStartDate = startDate.minusDays(spanDays.toLong())
    val prevEndDate = startDate.minusDays(1)
    val prevRecords = filterRecordsForWindow(allRecords, prevStartDate, prevEndDate, zoneId, nowMillis)

    val unit = settings.unit
    val currentStats = calculateStats(
        records = currentAsc,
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

    val inRangeCount = currentAsc.count { record ->
        val range = targetRangeFor(
            period = record.period,
            fastingLower = settings.fastingLower,
            fastingUpper = settings.fastingUpper,
            postMealLower = settings.postMealLower,
            postMealUpper = settings.postMealUpper,
        )
        classifyGlucose(record.valueMmol, range.start, range.endInclusive) == GlucoseStatus.NORMAL
    }
    val tirRaw = currentStats.tirPercent ?: 0.0
    val tirRounded = tirRaw.roundToInt()
    val tirMet = tirRaw > 80.0

    val stabilityText = when {
        currentAsc.size < 2 -> "仅 1 次，无法比较波动"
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
    val stdDevMmol = currentStats.stdDevMmol ?: 0.0

    val eHbA1c = currentStats.eHbA1cPercent
    val formattedEhba1c = eHbA1c?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
    val eHbA1cHint = if (eHbA1c == null) ExportReportSnapshot.EHBA1C_MIN_HINT else ""

    val periodGroups = listOf(
        Triple("空腹", setOf(Period.FASTING), settings.fastingLower to settings.fastingUpper),
        Triple(
            "餐后",
            Period.postMealPeriods,
            settings.postMealLower to settings.postMealUpper,
        ),
        Triple("睡前", setOf(Period.BEDTIME), settings.fastingLower to settings.fastingUpper),
    )

    val periodMeans = periodGroups.map { (label, periods, target) ->
        val groupRecords = currentAsc.filter { it.period in periods }
        val groupAvg = calculateAverage(groupRecords)
        if (groupAvg == null) {
            ExportPeriodMean(
                label = label,
                count = 0,
                averageMmol = null,
                formattedAvg = null,
                displayNumericValue = null,
                status = null,
            )
        } else {
            ExportPeriodMean(
                label = label,
                count = groupRecords.size,
                averageMmol = groupAvg,
                formattedAvg = formatGlucose(groupAvg, unit),
                displayNumericValue = toDisplayNumeric(groupAvg, unit),
                status = classifyGlucose(groupAvg, target.first, target.second),
            )
        }
    }

    val recordItems = currentAsc.map { record ->
        val zoned = Instant.ofEpochMilli(record.measuredAt).atZone(zoneId)
        val localDate = zoned.toLocalDate()
        val dayStart = localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nextDayStart = localDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayDuration = (nextDayStart - dayStart).coerceAtLeast(1L)
        val dayFraction = ((record.measuredAt - dayStart).toDouble() / dayDuration.toDouble())
            .toFloat()
            .coerceIn(0f, 0.9999f)

        val range = targetRangeFor(
            period = record.period,
            fastingLower = settings.fastingLower,
            fastingUpper = settings.fastingUpper,
            postMealLower = settings.postMealLower,
            postMealUpper = settings.postMealUpper,
        )
        val status = classifyGlucose(record.valueMmol, range.start, range.endInclusive)

        var diet = ""
        var medication = ""
        var exercise = ""
        var note = ""
        if (includeNotesAndTags) {
            val tags = GlucoseRecordTags.deserialize(record.tagsJson)
            val byType = tags.groupBy({ it.first }, { it.second.trim().forReport() })
            val meal = record.mealTag?.label?.forReport()
            val details = byType[RecordTagType.DIET].orEmpty()
            diet = formatTagGroup(if (meal == null) details else listOf(meal) + details)
            medication = formatTagGroup(byType[RecordTagType.MEDICATION])
            exercise = formatTagGroup(byType[RecordTagType.EXERCISE])
            note = record.note.trim().forReport()
        }

        ExportRecordItem(
            measuredAt = record.measuredAt,
            localDate = localDate,
            dateText = localDate.format(ExportDateFormats.SLASH_FULL),
            timeText = zoned.format(ExportDateFormats.TIME_HM),
            hour = zoned.hour,
            minute = zoned.minute,
            dayFraction = dayFraction,
            period = record.period,
            valueMmol = record.valueMmol,
            displayNumericValue = toDisplayNumeric(record.valueMmol, unit),
            formattedValue = formatGlucose(record.valueMmol, unit),
            status = status,
            diet = diet,
            medication = medication,
            exercise = exercise,
            note = note,
        )
    }

    val recordedDaysCount = recordItems.map { it.localDate }.distinct().size
    val supplementalRecordsAsc = recordItems.filterNot { it.period in reportTablePeriods }

    val startCompact = startDate.format(ExportDateFormats.FILE_COMPACT)
    val endCompact = endDate.format(ExportDateFormats.FILE_COMPACT)
    val ext = when (format) {
        ExportFormat.PDF -> "pdf"
        ExportFormat.EXCEL -> "xlsx"
    }
    val safeMemberName = sanitizeExportMemberName(memberName.forReport())
    val fileName = "血糖复诊报告_${safeMemberName}_${startCompact}-${endCompact}.$ext"
    val mimeType = when (format) {
        ExportFormat.PDF -> ExportReportSnapshot.MIME_PDF
        ExportFormat.EXCEL -> ExportReportSnapshot.MIME_XLSX
    }
    val generatedAtText = Instant.ofEpochMilli(nowMillis).atZone(zoneId).format(ExportDateFormats.DATETIME_FULL)
    val dateRangeText = "${startDate.format(ExportDateFormats.SLASH_FULL)} – ${endDate.format(ExportDateFormats.SLASH_FULL)}"
    val fastingTargetText = "${formatGlucose(settings.fastingLower, unit)}–${formatGlucose(settings.fastingUpper, unit)} ${unit.symbol}"
    val postMealTargetText = "${formatGlucose(settings.postMealLower, unit)}–${formatGlucose(settings.postMealUpper, unit)} ${unit.symbol}"

    return ExportReportSnapshot(
        memberId = memberId,
        memberName = memberName.forReport(),
        format = format,
        includeNotesAndTags = includeNotesAndTags,
        startDate = startDate,
        endDate = endDate,
        spanDays = spanDays,
        zoneId = zoneId,
        generatedAtMillis = nowMillis,
        generatedAtText = generatedAtText,
        dateRangeText = dateRangeText,
        unit = unit,
        fastingLowerMmol = settings.fastingLower,
        fastingUpperMmol = settings.fastingUpper,
        postMealLowerMmol = settings.postMealLower,
        postMealUpperMmol = settings.postMealUpper,
        fastingTargetText = fastingTargetText,
        postMealTargetText = postMealTargetText,
        totalCount = currentStats.count,
        recordedDaysCount = recordedDaysCount,
        averageMmol = avgMmol,
        displayAverageValue = toDisplayNumeric(avgMmol, unit),
        formattedAvg = formatGlucose(avgMmol, unit),
        inRangeCount = inRangeCount,
        tirPercentRaw = tirRaw,
        tirPercentRounded = tirRounded,
        tirTargetMet = tirMet,
        minMmol = minMmol,
        maxMmol = maxMmol,
        displayMinValue = toDisplayNumeric(minMmol, unit),
        displayMaxValue = toDisplayNumeric(maxMmol, unit),
        formattedMin = formatGlucose(minMmol, unit),
        formattedMax = formatGlucose(maxMmol, unit),
        formattedRange = "${formatGlucose(minMmol, unit)}–${formatGlucose(maxMmol, unit)}",
        stdDevMmol = stdDevMmol,
        displayStdDevValue = toDisplayNumeric(stdDevMmol, unit),
        formattedStdDev = formatGlucose(stdDevMmol, unit),
        stabilityText = stabilityText,
        eHbA1cPercent = eHbA1c,
        formattedEhba1c = formattedEhba1c,
        eHbA1cHint = eHbA1cHint,
        periodMeans = periodMeans,
        recordsAsc = recordItems,
        supplementalRecordsAsc = supplementalRecordsAsc,
        fileName = fileName,
        mimeType = mimeType,
    )
}

private fun String.forReport() = replace(MealTag.CHEAT_MEAL.label, "特殊餐食")

private fun formatTagGroup(details: List<String>?): String {
    if (details.isNullOrEmpty()) return ""
    val nonEmpty = details.filter { it.isNotEmpty() }
    return if (nonEmpty.isEmpty()) "已标记" else nonEmpty.joinToString("；")
}
