package com.blodyblood.app.domain

import com.blodyblood.app.data.model.GlucoseRecord
import kotlin.math.pow
import kotlin.math.sqrt

data class GlucoseStats(
    val count: Int,
    val averageMmol: Double?,
    val minMmol: Double?,
    val maxMmol: Double?,
    val stdDevMmol: Double?,
    val tirPercent: Double?,
    val eHbA1cPercent: Double?,
)

fun calculateTirPercent(
    records: List<GlucoseRecord>,
    fastingLower: Double,
    fastingUpper: Double,
    postMealLower: Double,
    postMealUpper: Double,
): Double? {
    if (records.isEmpty()) return null
    val inRange = records.count { record ->
        val range = targetRangeFor(
            record.period,
            fastingLower,
            fastingUpper,
            postMealLower,
            postMealUpper,
        )
        classifyGlucose(record.valueMmol, range.start, range.endInclusive) == GlucoseStatus.NORMAL
    }
    return inRange.toDouble() / records.size * 100.0
}

fun calculateEhba1c(records: List<GlucoseRecord>): Double? {
    if (records.size < 10) return null
    val avg = records.sumOf { it.valueMmol } / records.size
    return (avg + 2.59) / 1.59
}

fun calculateStdDev(records: List<GlucoseRecord>): Double? {
    if (records.isEmpty()) return null
    val mean = records.sumOf { it.valueMmol } / records.size
    val variance = records.sumOf { (it.valueMmol - mean).pow(2) } / records.size
    return sqrt(variance)
}

fun calculateAverage(records: List<GlucoseRecord>): Double? =
    if (records.isEmpty()) null else records.sumOf { it.valueMmol } / records.size

fun calculateMin(records: List<GlucoseRecord>): Double? =
    records.minOfOrNull { it.valueMmol }

fun calculateMax(records: List<GlucoseRecord>): Double? =
    records.maxOfOrNull { it.valueMmol }

fun calculateStats(
    records: List<GlucoseRecord>,
    fastingLower: Double = 4.4,
    fastingUpper: Double = 7.0,
    postMealLower: Double = 4.4,
    postMealUpper: Double = 10.0,
): GlucoseStats = GlucoseStats(
    count = records.size,
    averageMmol = calculateAverage(records),
    minMmol = calculateMin(records),
    maxMmol = calculateMax(records),
    stdDevMmol = calculateStdDev(records),
    tirPercent = calculateTirPercent(records, fastingLower, fastingUpper, postMealLower, postMealUpper),
    eHbA1cPercent = calculateEhba1c(records),
)
