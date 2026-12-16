package com.blodyblood.app.domain

import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.TargetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlucoseRulesTest {

    @Test
    fun `低于下限为偏低`() {
        assertEquals(GlucoseStatus.LOW, classifyGlucose(3.9, 4.4, 7.0))
        assertEquals(GlucoseStatus.LOW, classifyGlucose(4.3, 4.4, 7.0))
    }

    @Test
    fun `等于下限为正常`() {
        assertEquals(GlucoseStatus.NORMAL, classifyGlucose(4.4, 4.4, 7.0))
    }

    @Test
    fun `等于上限为正常`() {
        assertEquals(GlucoseStatus.NORMAL, classifyGlucose(7.0, 4.4, 7.0))
        assertEquals(GlucoseStatus.NORMAL, classifyGlucose(10.0, 4.4, 10.0))
    }

    @Test
    fun `高于上限为偏高`() {
        assertEquals(GlucoseStatus.HIGH, classifyGlucose(7.1, 4.4, 7.0))
        assertEquals(GlucoseStatus.HIGH, classifyGlucose(10.1, 4.4, 10.0))
        assertEquals(GlucoseStatus.HIGH, classifyGlucose(13.8, 4.4, 10.0))
    }

    @Test
    fun `大于等于 13_9 固定为极高`() {
        assertEquals(GlucoseStatus.CRITICAL, classifyGlucose(13.9, 4.4, 10.0))
        assertEquals(GlucoseStatus.CRITICAL, classifyGlucose(20.0, 4.4, 10.0))
        assertEquals(GlucoseStatus.CRITICAL, classifyGlucose(13.9, 4.4, 15.0))
    }

    @Test
    fun `八个时段的中文名与目标类型`() {
        assertEquals(Period.FASTING, Period.valueOf("FASTING"))
        assertEquals(TargetType.FASTING, Period.FASTING.targetType)
        assertEquals(TargetType.POST_MEAL, Period.AFTER_BREAKFAST.targetType)
        assertEquals(TargetType.FASTING, Period.BEFORE_LUNCH.targetType)
        assertEquals(TargetType.POST_MEAL, Period.AFTER_LUNCH.targetType)
        assertEquals(TargetType.FASTING, Period.BEFORE_DINNER.targetType)
        assertEquals(TargetType.POST_MEAL, Period.AFTER_DINNER.targetType)
        assertEquals(TargetType.FASTING, Period.BEDTIME.targetType)
        assertEquals(TargetType.FASTING, Period.DAWN.targetType)
        assertEquals(8, Period.entries.size)
        val labels = Period.entries.map { it.timeLabel }
        assertEquals(listOf("空腹", "早餐后", "午餐前", "午餐后", "晚餐前", "晚餐后", "睡前", "凌晨"), labels)
    }

    @Test
    fun `时段预选覆盖所有时间边界`() {
        assertEquals(Period.DAWN, preselectPeriod(0, 0))
        assertEquals(Period.DAWN, preselectPeriod(4, 59))
        assertEquals(Period.FASTING, preselectPeriod(5, 0))
        assertEquals(Period.FASTING, preselectPeriod(8, 29))
        assertEquals(Period.AFTER_BREAKFAST, preselectPeriod(8, 30))
        assertEquals(Period.AFTER_BREAKFAST, preselectPeriod(10, 59))
        assertEquals(Period.BEFORE_LUNCH, preselectPeriod(11, 0))
        assertEquals(Period.BEFORE_LUNCH, preselectPeriod(12, 29))
        assertEquals(Period.AFTER_LUNCH, preselectPeriod(12, 30))
        assertEquals(Period.AFTER_LUNCH, preselectPeriod(15, 59))
        assertEquals(Period.BEFORE_DINNER, preselectPeriod(16, 0))
        assertEquals(Period.BEFORE_DINNER, preselectPeriod(18, 29))
        assertEquals(Period.AFTER_DINNER, preselectPeriod(18, 30))
        assertEquals(Period.AFTER_DINNER, preselectPeriod(20, 59))
        assertEquals(Period.BEDTIME, preselectPeriod(21, 0))
        assertEquals(Period.BEDTIME, preselectPeriod(23, 59))
    }

    @Test
    fun `单位换算使用 18_018 系数`() {
        assertEquals(90.09, mmolToMgdl(5.0), 1e-9)
        assertEquals(5.0, mgdlToMmol(90.09), 1e-9)
        assertEquals(11.0, mgdlToMmol(198.198), 1e-9)
    }

    @Test
    fun `展示格式 mmol 保留一位小数 mgdl 取整`() {
        assertEquals("5.0", formatGlucose(5.0, GlucoseUnit.MMOL))
        assertEquals("6.2", formatGlucose(6.245, GlucoseUnit.MMOL))
        assertEquals("90", formatGlucose(5.0, GlucoseUnit.MGDL))
        assertEquals("180", formatGlucose(9.99, GlucoseUnit.MGDL))
        assertEquals("101", formatGlucose(5.6, GlucoseUnit.MGDL))
    }

    @Test
    fun `输入合法范围 0_6 到 33_3 mmol`() {
        assertFalse(isValidMmol(0.5))
        assertTrue(isValidMmol(0.6))
        assertTrue(isValidMmol(33.3))
        assertFalse(isValidMmol(33.4))
        assertFalse(isValidMmol(Double.NaN))
    }

    @Test
    fun `输入合法范围 11 到 600 mgdl`() {
        assertFalse(isValidInput(10.0, GlucoseUnit.MGDL))
        assertTrue(isValidInput(11.0, GlucoseUnit.MGDL))
        assertTrue(isValidInput(600.0, GlucoseUnit.MGDL))
        assertFalse(isValidInput(601.0, GlucoseUnit.MGDL))
        assertTrue(isValidInput(5.0, GlucoseUnit.MMOL))
        assertFalse(isValidInput(5.0, GlucoseUnit.MGDL))
    }

    @Test
    fun `mgdl 输入转回 mmol 存储`() {
        assertEquals(10.0, toStorageMmol(180.18, GlucoseUnit.MGDL), 1e-9)
        assertEquals(6.2, toStorageMmol(6.2, GlucoseUnit.MMOL), 1e-9)
    }

    @Test
    fun `按时段取目标区间`() {
        assertEquals(4.4..7.0, targetRangeFor(Period.FASTING, 4.4, 7.0, 4.4, 10.0))
        assertEquals(4.4..10.0, targetRangeFor(Period.AFTER_LUNCH, 4.4, 7.0, 4.4, 10.0))
        assertEquals(4.4..7.0, targetRangeFor(Period.DAWN, 4.4, 7.0, 4.4, 10.0))
        assertEquals(4.4..10.0, targetRangeFor(Period.AFTER_BREAKFAST, 4.4, 7.0, 4.4, 10.0))
    }
}
