package com.blodyblood.app.domain

import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.Period
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlucoseStatisticsTest {

    private fun record(value: Double, period: Period = Period.FASTING, id: Long = 0): GlucoseRecord =
        GlucoseRecord(
            id = id,
            valueMmol = value,
            period = period,
            measuredAt = 1_700_000_000_000L + id,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L,
        )

    @Test
    fun `空列表统计全为空`() {
        val stats = calculateStats(emptyList())
        assertEquals(0, stats.count)
        assertNull(stats.averageMmol)
        assertNull(stats.minMmol)
        assertNull(stats.maxMmol)
        assertNull(stats.stdDevMmol)
        assertNull(stats.tirPercent)
        assertNull(stats.eHbA1cPercent)
    }

    @Test
    fun `TIR 按各自时段目标计算 含边界值`() {
        val records = listOf(
            record(4.4, Period.FASTING),
            record(7.0, Period.FASTING),
            record(7.1, Period.FASTING),
            record(10.0, Period.AFTER_LUNCH),
            record(10.1, Period.AFTER_LUNCH),
            record(3.9, Period.BEDTIME),
        )
        assertEquals(50.0, calculateTirPercent(records, 4.4, 7.0, 4.4, 10.0)!!, 1e-9)
    }

    @Test
    fun `TIR 自定义目标动态生效`() {
        val records = listOf(record(5.0, Period.FASTING), record(8.0, Period.AFTER_DINNER))
        assertEquals(100.0, calculateTirPercent(records, 5.0, 7.0, 5.0, 8.0)!!, 1e-9)
        assertEquals(0.0, calculateTirPercent(records, 4.4, 4.9, 4.4, 7.9)!!, 1e-9)
    }

    @Test
    fun `eHbA1c 少于 10 条返回空`() {
        val nine = (1..9).map { record(6.0, id = it.toLong()) }
        assertNull(calculateEhba1c(nine))
        assertNull(calculateStats(nine).eHbA1cPercent)
    }

    @Test
    fun `eHbA1c 达到 10 条按 ADAG 公式计算`() {
        val ten = (1..10).map { record(7.0, id = it.toLong()) }
        val expected = (7.0 + 2.59) / 1.59
        assertEquals(expected, calculateEhba1c(ten)!!, 1e-9)
        assertEquals(expected, calculateStats(ten).eHbA1cPercent!!, 1e-9)
    }

    @Test
    fun `eHbA1c 基于平均血糖而非单条`() {
        val records = (1..5).map { record(5.0, id = it.toLong()) } +
            (6..10).map { record(9.0, id = it.toLong()) }
        val expected = (7.0 + 2.59) / 1.59
        assertEquals(expected, calculateEhba1c(records)!!, 1e-9)
    }

    @Test
    fun `标准差 最低 最高 平均值`() {
        val records = listOf(record(4.0), record(6.0), record(8.0))
        assertEquals(6.0, calculateAverage(records)!!, 1e-9)
        assertEquals(4.0, calculateMin(records)!!, 1e-9)
        assertEquals(8.0, calculateMax(records)!!, 1e-9)
        assertEquals(1.632993161855452, calculateStdDev(records)!!, 1e-9)
    }

    @Test
    fun `单条记录标准差为 0`() {
        val records = listOf(record(5.5))
        assertEquals(0.0, calculateStdDev(records)!!, 1e-9)
        val stats = calculateStats(records)
        assertEquals(5.5, stats.minMmol!!, 1e-9)
        assertEquals(5.5, stats.maxMmol!!, 1e-9)
        assertEquals(100.0, stats.tirPercent!!, 1e-9)
        assertNull(stats.eHbA1cPercent)
    }
}
