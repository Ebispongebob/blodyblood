package com.blodyblood.app.ui.history

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.GlucoseThresholds
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.domain.isValidInput
import com.blodyblood.app.domain.toStorageMmol
import java.time.LocalDate

enum class HistoryQuickFilter(val label: String) {
    ALL("全部"),
    HIGH("偏高"),
    LOW("偏低"),
    FASTING("空腹"),
    POST_MEAL("餐后"),
    WITH_NOTE("含备注"),
    CHEAT_MEAL("放纵餐"),
}

data class AdvancedFilter(
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val minMmol: Double? = null,
    val maxMmol: Double? = null,
    val minSourceUnit: GlucoseUnit? = null,
    val maxSourceUnit: GlucoseUnit? = null,
    val minSourceText: String = "",
    val maxSourceText: String = "",
) {
    val isActive: Boolean
        get() = startDate != null || endDate != null || minMmol != null || maxMmol != null

    fun minDisplayText(unit: GlucoseUnit): String = when {
        minMmol == null -> ""
        minSourceUnit == unit && minSourceText.isNotEmpty() -> minSourceText
        else -> formatGlucose(minMmol, unit)
    }

    fun maxDisplayText(unit: GlucoseUnit): String = when {
        maxMmol == null -> ""
        maxSourceUnit == unit && maxSourceText.isNotEmpty() -> maxSourceText
        else -> formatGlucose(maxMmol, unit)
    }

    fun toDraft(unit: GlucoseUnit): AdvancedFilterDraft {
        val minText = minDisplayText(unit)
        val maxText = maxDisplayText(unit)
        return AdvancedFilterDraft(
            startDate = startDate,
            endDate = endDate,
            minValueText = minText,
            maxValueText = maxText,
            anchorMinText = minText,
            anchorMinMmol = minMmol,
            anchorMinSourceUnit = minSourceUnit,
            anchorMinSourceText = minSourceText,
            anchorMaxText = maxText,
            anchorMaxMmol = maxMmol,
            anchorMaxSourceUnit = maxSourceUnit,
            anchorMaxSourceText = maxSourceText,
        )
    }
}

data class AdvancedFilterDraft(
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val minValueText: String = "",
    val maxValueText: String = "",
    val anchorMinText: String = "",
    val anchorMinMmol: Double? = null,
    val anchorMinSourceUnit: GlucoseUnit? = null,
    val anchorMinSourceText: String = "",
    val anchorMaxText: String = "",
    val anchorMaxMmol: Double? = null,
    val anchorMaxSourceUnit: GlucoseUnit? = null,
    val anchorMaxSourceText: String = "",
)

data class ValidatedAdvancedFilter(
    val resolvedFilter: AdvancedFilter?,
    val errorMessage: String?,
) {
    val isValid: Boolean get() = errorMessage == null && resolvedFilter != null
}

private val MMOL_REGEX = Regex("^\\d{1,2}(\\.\\d)?$")
private val MGDL_REGEX = Regex("^\\d{1,3}$")
private const val FLOAT_EPSILON = 1e-9

private data class ResolvedBound(
    val mmol: Double?,
    val sourceUnit: GlucoseUnit?,
    val sourceText: String,
    val invalid: Boolean = false,
)

private fun resolveBound(
    rawText: String,
    anchorText: String,
    anchorMmol: Double?,
    anchorSourceUnit: GlucoseUnit?,
    anchorSourceText: String,
    unit: GlucoseUnit,
): ResolvedBound {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) {
        return ResolvedBound(mmol = null, sourceUnit = null, sourceText = "")
    }
    if (anchorMmol != null && trimmed == anchorText) {
        return ResolvedBound(
            mmol = anchorMmol,
            sourceUnit = anchorSourceUnit,
            sourceText = anchorSourceText,
        )
    }
    val patternMatched = when (unit) {
        GlucoseUnit.MMOL -> MMOL_REGEX.matches(trimmed)
        GlucoseUnit.MGDL -> MGDL_REGEX.matches(trimmed)
    }
    if (!patternMatched) {
        return ResolvedBound(null, null, "", invalid = true)
    }
    val numeric = trimmed.toDoubleOrNull() ?: return ResolvedBound(null, null, "", invalid = true)
    if (!isValidInput(numeric, unit)) {
        return ResolvedBound(null, null, "", invalid = true)
    }
    return ResolvedBound(
        mmol = toStorageMmol(numeric, unit),
        sourceUnit = unit,
        sourceText = trimmed,
    )
}

fun validateAdvancedFilterDraft(
    draft: AdvancedFilterDraft,
    unit: GlucoseUnit,
): ValidatedAdvancedFilter {
    if (draft.startDate != null && draft.endDate != null && draft.startDate.isAfter(draft.endDate)) {
        return ValidatedAdvancedFilter(null, "开始日期不能晚于结束日期")
    }
    val minBound = resolveBound(
        rawText = draft.minValueText,
        anchorText = draft.anchorMinText,
        anchorMmol = draft.anchorMinMmol,
        anchorSourceUnit = draft.anchorMinSourceUnit,
        anchorSourceText = draft.anchorMinSourceText,
        unit = unit,
    )
    val maxBound = resolveBound(
        rawText = draft.maxValueText,
        anchorText = draft.anchorMaxText,
        anchorMmol = draft.anchorMaxMmol,
        anchorSourceUnit = draft.anchorMaxSourceUnit,
        anchorSourceText = draft.anchorMaxSourceText,
        unit = unit,
    )
    if (minBound.invalid || maxBound.invalid) {
        val msg = when (unit) {
            GlucoseUnit.MMOL -> "请输入 ${GlucoseThresholds.VALID_MIN_MMOL}–${GlucoseThresholds.VALID_MAX_MMOL} 之间的值，最多一位小数"
            GlucoseUnit.MGDL -> "请输入 ${GlucoseThresholds.VALID_MIN_MGDL}–${GlucoseThresholds.VALID_MAX_MGDL} 之间的整数"
        }
        return ValidatedAdvancedFilter(null, msg)
    }
    if (minBound.mmol != null && maxBound.mmol != null && minBound.mmol > maxBound.mmol + FLOAT_EPSILON) {
        return ValidatedAdvancedFilter(null, "最低值不能高于最高值")
    }
    val resolved = AdvancedFilter(
        startDate = draft.startDate,
        endDate = draft.endDate,
        minMmol = minBound.mmol,
        maxMmol = maxBound.mmol,
        minSourceUnit = minBound.sourceUnit,
        maxSourceUnit = maxBound.sourceUnit,
        minSourceText = minBound.sourceText,
        maxSourceText = maxBound.sourceText,
    )
    return ValidatedAdvancedFilter(resolved, null)
}

fun matchesHistoryFilters(
    item: RecordListItem,
    quickFilter: HistoryQuickFilter,
    query: String,
    advanced: AdvancedFilter,
): Boolean {
    val quickMatched = when (quickFilter) {
        HistoryQuickFilter.ALL -> true
        HistoryQuickFilter.HIGH -> item.status == GlucoseStatus.HIGH || item.status == GlucoseStatus.CRITICAL
        HistoryQuickFilter.LOW -> item.status == GlucoseStatus.LOW
        HistoryQuickFilter.FASTING -> item.period == Period.FASTING
        HistoryQuickFilter.POST_MEAL -> item.period == Period.AFTER_BREAKFAST ||
            item.period == Period.AFTER_LUNCH ||
            item.period == Period.AFTER_DINNER
        HistoryQuickFilter.CHEAT_MEAL -> item.mealTag == MealTag.CHEAT_MEAL
        HistoryQuickFilter.WITH_NOTE -> item.trimmedNote.isNotEmpty()
    }
    if (!quickMatched) return false

    val needle = query.trim().lowercase()
    if (needle.isNotEmpty()) {
        val searchMatched = item.mealTag?.label?.contains(needle) == true || item.note.lowercase().contains(needle) ||
            item.period.timeLabel.lowercase().contains(needle) ||
            item.tags.any { (type, detail) ->
                type.label.lowercase().contains(needle) || detail.lowercase().contains(needle)
            }
        if (!searchMatched) return false
    }

    if (advanced.startDate != null && item.localDate.isBefore(advanced.startDate)) return false
    if (advanced.endDate != null && item.localDate.isAfter(advanced.endDate)) return false

    if (advanced.minMmol != null && item.valueMmol + FLOAT_EPSILON < advanced.minMmol) return false
    if (advanced.maxMmol != null && item.valueMmol - FLOAT_EPSILON > advanced.maxMmol) return false

    return true
}

fun formatAdvancedFilterSummary(
    filter: AdvancedFilter,
    unit: GlucoseUnit,
    today: LocalDate,
): String {
    val parts = buildList {
        if (filter.startDate != null || filter.endDate != null) {
            val start = filter.startDate?.let { formatShortDate(it, today) } ?: "不限"
            val end = filter.endDate?.let { formatShortDate(it, today) } ?: "不限"
            add("$start – $end")
        }
        if (filter.minMmol != null || filter.maxMmol != null) {
            val min = filter.minDisplayText(unit).ifEmpty { "不限" }
            val max = filter.maxDisplayText(unit).ifEmpty { "不限" }
            add("$min – $max ${unit.symbol}")
        }
    }
    return parts.joinToString(" · ")
}
