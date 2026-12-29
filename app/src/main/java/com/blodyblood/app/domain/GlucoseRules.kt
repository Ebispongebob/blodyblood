package com.blodyblood.app.domain

import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.TargetType
import kotlin.math.roundToInt

enum class GlucoseStatus(val label: String) {
    LOW("偏低"),
    NORMAL("正常"),
    HIGH("偏高"),
    CRITICAL("极高"),
}

object GlucoseThresholds {
    const val CRITICAL_MMOL = 13.9
    const val VALID_MIN_MMOL = 0.6
    const val VALID_MAX_MMOL = 33.3
    const val VALID_MIN_MGDL = 11
    const val VALID_MAX_MGDL = 600
    const val MGDL_PER_MMOL = 18.018
    const val LEGACY_STORAGE_MAX_MMOL = VALID_MAX_MGDL / MGDL_PER_MMOL + 1e-9
}

fun classifyGlucose(valueMmol: Double, lowerMmol: Double, upperMmol: Double): GlucoseStatus = when {
    valueMmol >= GlucoseThresholds.CRITICAL_MMOL -> GlucoseStatus.CRITICAL
    valueMmol < lowerMmol -> GlucoseStatus.LOW
    valueMmol <= upperMmol -> GlucoseStatus.NORMAL
    else -> GlucoseStatus.HIGH
}

fun targetRangeFor(period: Period, fastingLower: Double, fastingUpper: Double, postMealLower: Double, postMealUpper: Double): ClosedFloatingPointRange<Double> =
    when (period.targetType) {
        TargetType.FASTING -> fastingLower..fastingUpper
        TargetType.POST_MEAL -> postMealLower..postMealUpper
    }

fun mgdlToMmol(mgdl: Double): Double = mgdl / GlucoseThresholds.MGDL_PER_MMOL

fun mmolToMgdl(mmol: Double): Double = mmol * GlucoseThresholds.MGDL_PER_MMOL

fun formatGlucose(valueMmol: Double, unit: GlucoseUnit): String = when (unit) {
    GlucoseUnit.MMOL -> String.format(java.util.Locale.US, "%.1f", valueMmol)
    GlucoseUnit.MGDL -> (mmolToMgdl(valueMmol)).roundToInt().toString()
}

fun hasRoundedBoundaryNotice(
    valueMmol: Double,
    lowerMmol: Double,
    upperMmol: Double,
    unit: GlucoseUnit,
): Boolean {
    if (unit != GlucoseUnit.MGDL) return false
    val actualStatus = classifyGlucose(valueMmol, lowerMmol, upperMmol)
    val displayedMgdl = mmolToMgdl(valueMmol).roundToInt()
    val lowerMgdl = mmolToMgdl(lowerMmol).roundToInt()
    val upperMgdl = mmolToMgdl(upperMmol).roundToInt()
    val criticalMgdl = mmolToMgdl(GlucoseThresholds.CRITICAL_MMOL).roundToInt()
    val statusFromDisplay = when {
        displayedMgdl >= criticalMgdl -> GlucoseStatus.CRITICAL
        displayedMgdl < lowerMgdl -> GlucoseStatus.LOW
        displayedMgdl <= upperMgdl -> GlucoseStatus.NORMAL
        else -> GlucoseStatus.HIGH
    }
    return actualStatus != statusFromDisplay ||
        (actualStatus == GlucoseStatus.CRITICAL && displayedMgdl == criticalMgdl)
}

fun buildRoundingBoundaryNotice(
    valueMmol: Double,
    lowerMmol: Double,
    upperMmol: Double,
    status: GlucoseStatus,
    unit: GlucoseUnit,
): String? {
    if (!hasRoundedBoundaryNotice(valueMmol, lowerMmol, upperMmol, unit)) return null
    val displayed = formatGlucose(valueMmol, unit)
    val rawMmolText = String.format(java.util.Locale.US, "%.2f", valueMmol)
    val lowerText = formatGlucose(lowerMmol, GlucoseUnit.MMOL)
    val upperText = formatGlucose(upperMmol, GlucoseUnit.MMOL)
    return "显示值 $displayed ${unit.symbol} 为换算取整结果；系统按未舍入原值（约 $rawMmolText mmol/L）与对应时段目标（$lowerText–$upperText mmol/L，极高固定 ≥ 13.9 mmol/L）判定为「${status.label}」，取整显示不改变原始精度与分级。"
}

fun isValidMmol(valueMmol: Double): Boolean =
    !valueMmol.isNaN() && valueMmol.isFinite() &&
        valueMmol >= GlucoseThresholds.VALID_MIN_MMOL && valueMmol <= GlucoseThresholds.VALID_MAX_MMOL

fun isValidStoredMmol(valueMmol: Double): Boolean =
    valueMmol.isFinite() &&
        valueMmol >= GlucoseThresholds.VALID_MIN_MMOL &&
        valueMmol <= GlucoseThresholds.LEGACY_STORAGE_MAX_MMOL

fun isValidInput(value: Double, unit: GlucoseUnit): Boolean = when (unit) {
    GlucoseUnit.MMOL -> isValidMmol(value)
    GlucoseUnit.MGDL -> value.isFinite() && value >= GlucoseThresholds.VALID_MIN_MGDL && value <= GlucoseThresholds.VALID_MAX_MGDL
}

fun toStorageMmol(inputValue: Double, unit: GlucoseUnit): Double = when (unit) {
    GlucoseUnit.MMOL -> inputValue
    GlucoseUnit.MGDL -> if (inputValue == GlucoseThresholds.VALID_MAX_MGDL.toDouble()) {
        GlucoseThresholds.VALID_MAX_MMOL
    } else {
        mgdlToMmol(inputValue)
    }
}

enum class TargetField {
    FASTING_LOWER,
    FASTING_UPPER,
    POST_MEAL_LOWER,
    POST_MEAL_UPPER,
}

data class TargetValidationError(
    val field: TargetField,
    val message: String,
)

fun validateTargetValues(
    fastingLower: Double,
    fastingUpper: Double,
    postMealLower: Double,
    postMealUpper: Double,
): TargetValidationError? {
    val entries = listOf(
        TargetField.FASTING_LOWER to fastingLower,
        TargetField.FASTING_UPPER to fastingUpper,
        TargetField.POST_MEAL_LOWER to postMealLower,
        TargetField.POST_MEAL_UPPER to postMealUpper,
    )
    for ((field, value) in entries) {
        if (!value.isFinite() || value < GlucoseThresholds.VALID_MIN_MMOL || value >= GlucoseThresholds.CRITICAL_MMOL) {
            return TargetValidationError(field, "目标值须在有效测量范围内，且低于 13.9 mmol/L")
        }
    }

    val criticalMgdl = mmolToMgdl(GlucoseThresholds.CRITICAL_MMOL).roundToInt()
    val groups = listOf(
        Triple("空腹目标", TargetField.FASTING_LOWER to fastingLower, TargetField.FASTING_UPPER to fastingUpper),
        Triple("餐后目标", TargetField.POST_MEAL_LOWER to postMealLower, TargetField.POST_MEAL_UPPER to postMealUpper),
    )
    for ((label, lowerPair, upperPair) in groups) {
        val (lowerField, lower) = lowerPair
        val (upperField, upper) = upperPair
        if (lower >= upper) {
            return TargetValidationError(lowerField, "${label}的下限需小于上限")
        }
        val lowerMmolDisplay = (lower * 10.0).roundToInt()
        val upperMmolDisplay = (upper * 10.0).roundToInt()
        val criticalMmolDisplay = (GlucoseThresholds.CRITICAL_MMOL * 10.0).roundToInt()
        val lowerMgdlDisplay = mmolToMgdl(lower).roundToInt()
        val upperMgdlDisplay = mmolToMgdl(upper).roundToInt()
        if (upperMmolDisplay >= criticalMmolDisplay || upperMgdlDisplay >= criticalMgdl) {
            return TargetValidationError(
                upperField,
                "${label}上限换算后不可达到极高边界（13.9 mmol/L / 约 $criticalMgdl mg/dL）",
            )
        }
        if (lowerMmolDisplay >= upperMmolDisplay || lowerMgdlDisplay >= upperMgdlDisplay) {
            return TargetValidationError(
                upperField,
                "${label}换算到另一单位后上下限仍须能区分",
            )
        }
    }
    return null
}

fun preselectPeriod(hour: Int, minute: Int): Period {
    require(hour in 0..23 && minute in 0..59) { "非法时间 $hour:$minute" }
    val minutesOfDay = hour * 60 + minute
    return when (minutesOfDay) {
        in 5 * 60 until 8 * 60 + 30 -> Period.FASTING
        in 8 * 60 + 30 until 12 * 60 -> Period.AFTER_BREAKFAST
        in 12 * 60 until 15 * 60 -> Period.AFTER_LUNCH
        in 15 * 60 until 18 * 60 + 30 -> Period.AFTERNOON_SNACK
        in 18 * 60 + 30 until 20 * 60 + 30 -> Period.AFTER_DINNER
        in 20 * 60 + 30 until 22 * 60 -> Period.EVENING_SNACK
        in 22 * 60 until 24 * 60 -> Period.BEDTIME
        else -> Period.DAWN
    }
}
