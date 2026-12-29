package com.blodyblood.app

import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.export.ExportFormat
import com.blodyblood.app.export.XlsxReportGenerator
import com.blodyblood.app.export.buildExportSnapshot
import com.blodyblood.app.export.reportTablePeriods
import com.blodyblood.app.ui.addrecord.AddRecordUiState
import com.blodyblood.app.ui.history.AdvancedFilter
import com.blodyblood.app.ui.history.HistoryQuickFilter
import com.blodyblood.app.ui.history.matchesHistoryFilters
import com.blodyblood.app.ui.history.toRecordListItem
import com.blodyblood.app.ui.trends.buildPeriodAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipFile

class PeriodIntegrationTest {
    private val date = LocalDate.of(2026, 1, 5)
    private val zone = ZoneId.systemDefault()
    private val settings = UserSettings()
    private fun time(hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun record(period: Period, hour: Int, value: Double) = GlucoseRecord(
        period = period, valueMmol = value, measuredAt = time(hour), createdAt = time(hour), updatedAt = time(hour),
    )

    private val records = listOf(
        record(Period.DAWN, 2, 6.0),
        record(Period.BEFORE_LUNCH, 11, 8.0).copy(mealTag = MealTag.SNACK),
        record(Period.AFTER_LUNCH, 13, 7.0),
        record(Period.AFTERNOON_SNACK, 16, 8.0),
        record(Period.BEFORE_DINNER, 17, 8.0),
        record(Period.EVENING_SNACK, 21, 9.0),
    )

    @Test
    fun `补录时间带动自动预选但不覆盖手选提醒或旧记录时段`() {
        val initial = AddRecordUiState(period = Period.FASTING, measuredAtMillis = time(7))
        val afternoon = initial.withMeasuredAt(time(16))
        assertEquals(Period.AFTERNOON_SNACK, afternoon.period)
        assertEquals(Period.EVENING_SNACK, afternoon.withMeasuredAt(time(21)).period)
        val manual = afternoon.withSelectedPeriod(Period.AFTERNOON_SNACK)
        assertEquals(Period.AFTERNOON_SNACK, manual.withMeasuredAt(time(21)).period)
        val reminder = initial.copy(period = Period.AFTER_DINNER, autoSelectPeriod = false)
        assertEquals(Period.AFTER_DINNER, reminder.withMeasuredAt(time(21)).period)
        val legacy = records.first { it.period == Period.BEFORE_DINNER }
        val edit = AddRecordUiState(
            isEditMode = true, originalRecord = legacy, period = legacy.period, initialPeriod = legacy.period,
            measuredAtMillis = legacy.measuredAt, initialMeasuredAtMillis = legacy.measuredAt,
            input = "8.0", initialInput = "8.0",
        )
        assertEquals(Period.BEFORE_DINNER, edit.withMeasuredAt(time(21)).period)
        assertEquals(GlucoseStatus.HIGH, edit.status)
        val changed = edit.withSelectedPeriod(Period.EVENING_SNACK)
        assertTrue(changed.hasUnsavedChanges)
        assertEquals(GlucoseStatus.NORMAL, changed.status)
    }

    @Test
    fun `餐后筛选包含两个加餐时段且不混淆加餐饮食标签`() {
        val items = records.map { it.toRecordListItem(settings, date, zone) }
        fun filter(query: String) = items.filter {
            matchesHistoryFilters(it, HistoryQuickFilter.POST_MEAL, query, AdvancedFilter())
        }.map { it.period }
        assertEquals(listOf(Period.AFTER_LUNCH, Period.AFTERNOON_SNACK, Period.EVENING_SNACK), filter(""))
        assertEquals(listOf(Period.AFTERNOON_SNACK), filter("下午加餐"))
        assertEquals(listOf(Period.EVENING_SNACK), filter("晚上加餐"))
    }

    @Test
    fun `趋势和报告使用相同目标与分组且主表和补充表完整覆盖新旧时段`() {
        val (summary, rows) = buildPeriodAnalytics(records, emptyList(), settings)
        val snapshot = requireNotNull(buildExportSnapshot(
            memberId = 1L, memberName = "我", allRecords = records, settings = settings,
            startDate = date, endDate = date, format = ExportFormat.EXCEL, includeNotesAndTags = false,
            zoneId = zone, nowMillis = time(23),
        ))
        assertEquals(4, summary?.inRangeCount)
        assertEquals(summary?.inRangeCount, snapshot.inRangeCount)
        val postMeal = rows.single { it.label == "餐后" }
        val exported = snapshot.periodMeans.single { it.label == "餐后" }
        assertEquals(3, postMeal.count)
        assertEquals("8.0", postMeal.formattedAvg)
        assertEquals(postMeal.count, exported.count)
        assertEquals(postMeal.formattedAvg, exported.formattedAvg)
        assertEquals(Period.presets.dropLast(1), reportTablePeriods)
        assertEquals(
            listOf(Period.DAWN, Period.BEFORE_LUNCH, Period.BEFORE_DINNER),
            snapshot.supplementalRecordsAsc.map { it.period },
        )
        assertEquals(records.map { it.period }, snapshot.recordsAsc.map { it.period })

        val file = File.createTempFile("periods", ".xlsx")
        try {
            XlsxReportGenerator.generate(snapshot, file)
            ZipFile(file).use { zip ->
                val strings = zip.getInputStream(zip.getEntry("xl/sharedStrings.xml")).bufferedReader().readText()
                records.forEach { assertTrue(strings.contains(">${it.period.timeLabel}<")) }
            }
        } finally {
            file.delete()
        }
    }
}
