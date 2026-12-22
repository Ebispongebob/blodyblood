package com.blodyblood.app.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.formatGlucose
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 36f
    private const val MARGIN_TOP = 36f
    private const val FOOTER_HEIGHT = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_H * 2f
    private const val CONTENT_BOTTOM = PAGE_HEIGHT - MARGIN_TOP - FOOTER_HEIGHT

    private val COLOR_INK = Color.parseColor("#173733")
    private val COLOR_SECONDARY = Color.parseColor("#456761")
    private val COLOR_TEAL = Color.parseColor("#006D61")
    private val COLOR_SUMMARY_BG = Color.parseColor("#E9F6F2")
    private val COLOR_HEADER_BG = Color.parseColor("#E0F0EB")
    private val COLOR_HEADER_INK = Color.parseColor("#174E45")
    private val COLOR_RULE = Color.parseColor("#DCE7E4")
    private val COLOR_BAND = Color.parseColor("#E6F4EE")
    private val COLOR_GRID = Color.parseColor("#DAE8E6")

    private val COLOR_OK = Color.parseColor("#146744")
    private val COLOR_HIGH = Color.parseColor("#A14C08")
    private val COLOR_CRITICAL = Color.parseColor("#B23137")
    private val COLOR_LOW = Color.parseColor("#205C9D")

    private val SEVEN_POINT_PERIODS = listOf(
        Period.FASTING,
        Period.AFTER_BREAKFAST,
        Period.BEFORE_LUNCH,
        Period.AFTER_LUNCH,
        Period.BEFORE_DINNER,
        Period.AFTER_DINNER,
        Period.BEDTIME,
    )

    fun generate(snapshot: ExportReportSnapshot, outputFile: File) {
        outputFile.parentFile?.mkdirs()

        val pages = mutableListOf<MutableList<(Canvas) -> Unit>>()
        var currentOps = mutableListOf<(Canvas) -> Unit>()
        var cursorY = MARGIN_TOP

        fun startNewPage() {
            if (currentOps.isNotEmpty()) {
                pages.add(currentOps)
            }
            currentOps = mutableListOf()
            cursorY = MARGIN_TOP
        }

        fun ensureSpace(requiredHeight: Float, onPageBreak: (() -> Unit)? = null) {
            if (cursorY + requiredHeight > CONTENT_BOTTOM && currentOps.isNotEmpty()) {
                startNewPage()
                onPageBreak?.invoke()
            }
        }

        cursorY = drawReportHeaderAndSummary(snapshot, currentOps, cursorY)

        val chartBlockHeight = 158f
        ensureSpace(chartBlockHeight)
        cursorY = drawTrendChartSection(snapshot, currentOps, cursorY)

        val crossYear = snapshot.startDate.year != snapshot.endDate.year
        val sevenPointDates = resolveSevenPointDates(snapshot)
        val byDateAndPeriod = snapshot.recordsAsc
            .filter { it.period != Period.DAWN }
            .groupBy { it.localDate to it.period }

        val sevenColWidths = buildSevenPointColumnWidths(crossYear)
        val sevenHeaders = listOf("日期") + SEVEN_POINT_PERIODS.map { it.timeLabel }

        val sectionTitleHeight = 24f
        val headerRowHeight = 22f
        ensureSpace(sectionTitleHeight + headerRowHeight + 24f)
        cursorY = drawSectionTitle(
            ops = currentOps,
            y = cursorY,
            title = "七点血糖表 · ${snapshot.unit.symbol}",
            subtitle = "同日同时段多次测量按时间顺序换行展示",
        )
        cursorY = drawTableHeader(currentOps, cursorY, sevenHeaders, sevenColWidths, headerRowHeight)

        val cellPaint = createTextPaint(8.5f, COLOR_INK, bold = false)
        val datePaint = createTextPaint(8.5f, COLOR_INK, bold = false)

        if (sevenPointDates.isEmpty()) {
            val emptyY = cursorY
            currentOps.add { canvas ->
                val p = createTextPaint(9f, COLOR_SECONDARY, bold = false)
                canvas.drawText("本周期无七点时段记录（请见下方凌晨补充表）。", MARGIN_H + 4f, emptyY + 14f, p)
            }
            cursorY += 22f
        } else {
            for (date in sevenPointDates) {
                val dateLabel = if (crossYear) {
                    date.format(ExportDateFormats.SLASH_FULL)
                } else {
                    date.format(ExportDateFormats.SLASH_MD)
                }
                val cellLines = SEVEN_POINT_PERIODS.map { period ->
                    val list = byDateAndPeriod[date to period].orEmpty()
                    if (list.isEmpty()) {
                        listOf("—" to COLOR_SECONDARY)
                    } else if (list.size == 1) {
                        val item = list.first()
                        listOf("${item.formattedValue}${statusSymbol(item.status)}" to statusColor(item.status))
                    } else {
                        list.map { item ->
                            "${item.timeText} ${item.formattedValue}${statusSymbol(item.status)}" to statusColor(item.status)
                        }
                    }
                }
                val maxLines = cellLines.maxOf { it.size }.coerceAtLeast(1)
                val lineHeight = 11.5f
                val rowHeight = max(20f, maxLines * lineHeight + 8f)

                ensureSpace(rowHeight) {
                    cursorY = drawSectionTitle(
                        ops = currentOps,
                        y = cursorY,
                        title = "七点血糖表（续） · ${snapshot.unit.symbol}",
                        subtitle = null,
                    )
                    cursorY = drawTableHeader(currentOps, cursorY, sevenHeaders, sevenColWidths, headerRowHeight)
                }

                val rowY = cursorY
                currentOps.add { canvas ->
                    var x = MARGIN_H
                    drawCenteredSingleLine(canvas, dateLabel, x, rowY, sevenColWidths[0], rowHeight, datePaint)
                    x += sevenColWidths[0]
                    cellLines.forEachIndexed { idx, lines ->
                        val colW = sevenColWidths[idx + 1]
                        val blockH = lines.size * lineHeight
                        var ly = rowY + (rowHeight - blockH) / 2f + 9f
                        lines.forEach { (text, color) ->
                            val lp = Paint(cellPaint).apply {
                                this.color = color
                                textAlign = Paint.Align.CENTER
                            }
                            canvas.drawText(text, x + colW / 2f, ly, lp)
                            ly += lineHeight
                        }
                        x += colW
                    }
                    drawHorizontalRule(canvas, rowY + rowHeight)
                }
                cursorY += rowHeight
            }
        }
        cursorY += 12f

        if (snapshot.dawnRecordsAsc.isNotEmpty()) {
            val dawnHeaders = listOf("日期", "时间", "血糖 (${snapshot.unit.symbol})", "状态")
            val dawnWidths = floatArrayOf(
                CONTENT_WIDTH * 0.28f,
                CONTENT_WIDTH * 0.20f,
                CONTENT_WIDTH * 0.26f,
                CONTENT_WIDTH * 0.26f,
            )
            ensureSpace(sectionTitleHeight + headerRowHeight + 22f)
            cursorY = drawSectionTitle(
                ops = currentOps,
                y = cursorY,
                title = "凌晨测量补充表",
                subtitle = "凌晨记录已计入趋势图与指标汇总",
            )
            cursorY = drawTableHeader(currentOps, cursorY, dawnHeaders, dawnWidths, headerRowHeight)

            for (item in snapshot.dawnRecordsAsc) {
                val rowHeight = 20f
                ensureSpace(rowHeight) {
                    cursorY = drawSectionTitle(currentOps, cursorY, "凌晨测量补充表（续）", null)
                    cursorY = drawTableHeader(currentOps, cursorY, dawnHeaders, dawnWidths, headerRowHeight)
                }
                val rowY = cursorY
                currentOps.add { canvas ->
                    var x = MARGIN_H
                    drawCenteredSingleLine(canvas, item.dateText, x, rowY, dawnWidths[0], rowHeight, datePaint)
                    x += dawnWidths[0]
                    drawCenteredSingleLine(canvas, item.timeText, x, rowY, dawnWidths[1], rowHeight, datePaint)
                    x += dawnWidths[1]
                    val valPaint = createTextPaint(8.5f, statusColor(item.status), bold = true)
                    drawCenteredSingleLine(
                        canvas,
                        "${item.formattedValue} ${statusSymbol(item.status)}",
                        x,
                        rowY,
                        dawnWidths[2],
                        rowHeight,
                        valPaint,
                    )
                    x += dawnWidths[2]
                    val stPaint = createTextPaint(8.5f, statusColor(item.status), bold = false)
                    drawCenteredSingleLine(
                        canvas,
                        "${statusSymbol(item.status)} ${item.status.label}",
                        x,
                        rowY,
                        dawnWidths[3],
                        rowHeight,
                        stPaint,
                    )
                    drawHorizontalRule(canvas, rowY + rowHeight)
                }
                cursorY += rowHeight
            }
            cursorY += 12f
        }

        val hasMultiInSameCell = byDateAndPeriod.values.any { it.size > 1 }
        if (snapshot.includeNotesAndTags || hasMultiInSameCell) {
            val detailHeaders = if (snapshot.includeNotesAndTags) {
                listOf("日期", "时间", "时段", "血糖 (${snapshot.unit.symbol})", "状态", "关联事件与备注")
            } else {
                listOf("日期", "时间", "时段", "血糖 (${snapshot.unit.symbol})", "状态")
            }
            val detailWidths = if (snapshot.includeNotesAndTags) {
                floatArrayOf(
                    CONTENT_WIDTH * 0.14f,
                    CONTENT_WIDTH * 0.09f,
                    CONTENT_WIDTH * 0.11f,
                    CONTENT_WIDTH * 0.13f,
                    CONTENT_WIDTH * 0.11f,
                    CONTENT_WIDTH * 0.42f,
                )
            } else {
                floatArrayOf(
                    CONTENT_WIDTH * 0.24f,
                    CONTENT_WIDTH * 0.16f,
                    CONTENT_WIDTH * 0.20f,
                    CONTENT_WIDTH * 0.22f,
                    CONTENT_WIDTH * 0.18f,
                )
            }
            val detailTitle = if (snapshot.includeNotesAndTags) {
                "逐条测量与备注附表"
            } else {
                "逐条测量附表（用于核对多次测量）"
            }

            ensureSpace(sectionTitleHeight + headerRowHeight + 24f)
            cursorY = drawSectionTitle(currentOps, cursorY, detailTitle, "共 ${snapshot.totalCount} 条，按实测时间升序排列")
            cursorY = drawTableHeader(currentOps, cursorY, detailHeaders, detailWidths, headerRowHeight)

            val notePaint = createTextPaint(8.5f, COLOR_INK, bold = false)
            val noteColWidth = if (snapshot.includeNotesAndTags) (detailWidths[5] - 8f).toInt().coerceAtLeast(40) else 0

            for (item in snapshot.recordsAsc) {
                val extraText = if (snapshot.includeNotesAndTags) buildRecordExtraText(item) else ""
                val noteLayout = if (snapshot.includeNotesAndTags) {
                    buildStaticLayout(extraText.ifEmpty { "—" }, notePaint, noteColWidth)
                } else {
                    null
                }
                val totalLines = noteLayout?.lineCount ?: 1

                if (noteLayout == null || totalLines <= 1) {
                    val rowHeight = 20f
                    ensureSpace(rowHeight) {
                        cursorY = drawSectionTitle(currentOps, cursorY, "$detailTitle（续）", null)
                        cursorY = drawTableHeader(currentOps, cursorY, detailHeaders, detailWidths, headerRowHeight)
                    }
                    val rowY = cursorY
                    currentOps.add { canvas ->
                        drawDetailRowCells(canvas, item, rowY, rowHeight, detailWidths, noteLayout, 0, totalLines)
                    }
                    cursorY += rowHeight
                } else {
                    var startLine = 0
                    while (startLine < totalLines) {
                        val availableH = CONTENT_BOTTOM - cursorY
                        val maxChunkH = (availableH - 8f).coerceAtLeast(0f)
                        var endLine = startLine
                        val baseTop = noteLayout.getLineTop(startLine)
                        while (endLine < totalLines) {
                            val nextBottom = noteLayout.getLineBottom(endLine) - baseTop
                            if (nextBottom > maxChunkH && endLine > startLine) break
                            endLine++
                            if (nextBottom > maxChunkH) break
                        }
                        val chunkTextH = (noteLayout.getLineBottom(endLine - 1) - baseTop).toFloat()
                        val rowHeight = max(20f, chunkTextH + 8f)

                        if (cursorY + rowHeight > CONTENT_BOTTOM && currentOps.isNotEmpty()) {
                            startNewPage()
                            cursorY = drawSectionTitle(currentOps, cursorY, "$detailTitle（续）", null)
                            cursorY = drawTableHeader(currentOps, cursorY, detailHeaders, detailWidths, headerRowHeight)
                            continue
                        }

                        val rowY = cursorY
                        val chunkStart = startLine
                        val chunkEnd = endLine
                        currentOps.add { canvas ->
                            drawDetailRowCells(
                                canvas = canvas,
                                item = if (chunkStart == 0) item else null,
                                rowY = rowY,
                                rowHeight = rowHeight,
                                widths = detailWidths,
                                noteLayout = noteLayout,
                                startLine = chunkStart,
                                endLine = chunkEnd,
                            )
                        }
                        cursorY += rowHeight
                        startLine = endLine
                    }
                }
            }
        }

        if (currentOps.isNotEmpty()) {
            pages.add(currentOps)
        }

        val totalPages = pages.size.coerceAtLeast(1)
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, ops ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                ops.forEach { drawOp -> drawOp(canvas) }
                drawFooter(canvas, index + 1, totalPages)
                document.finishPage(page)
            }
            FileOutputStream(outputFile).use { fos ->
                document.writeTo(fos)
                fos.flush()
            }
        } finally {
            document.close()
        }
        correctFoodCharacterMapping(outputFile)
    }

    private fun drawReportHeaderAndSummary(
        snapshot: ExportReportSnapshot,
        ops: MutableList<(Canvas) -> Unit>,
        startY: Float,
    ): Float {
        var y = startY
        val titleY = y + 18f
        val metaY = titleY + 16f
        val targetY = metaY + 13f
        val summaryTop = targetY + 10f
        val summaryHeight = 112f
        val legendY = summaryTop + summaryHeight + 16f

        ops.add { canvas ->
            val titlePaint = createTextPaint(18f, COLOR_INK, bold = true)
            canvas.drawText("血糖复诊报告 · ${snapshot.memberName}", MARGIN_H, titleY, titlePaint)

            val metaPaint = createTextPaint(9f, COLOR_SECONDARY, bold = false)
            val metaText = "成员：${snapshot.memberName}  ·  ${snapshot.dateRangeText}  ·  ${snapshot.unit.symbol}  ·  ${snapshot.totalCount} 次测量（${snapshot.recordedDaysCount} 天）  ·  生成于 ${snapshot.generatedAtText}"
            canvas.drawText(metaText, MARGIN_H, metaY, metaPaint)

            val targetText = "空腹目标 ${snapshot.fastingTargetText}  ·  餐后目标 ${snapshot.postMealTargetText}"
            canvas.drawText(targetText, MARGIN_H, targetY, metaPaint)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SUMMARY_BG }
            val rect = RectF(MARGIN_H, summaryTop, MARGIN_H + CONTENT_WIDTH, summaryTop + summaryHeight)
            canvas.drawRoundRect(rect, 8f, 8f, bgPaint)

            val padX = MARGIN_H + 14f
            val colW = (CONTENT_WIDTH - 28f) / 3f
            val labelPaint = createTextPaint(8.5f, COLOR_SECONDARY, bold = false)
            val valuePaint = createTextPaint(15f, COLOR_INK, bold = true)
            val subPaint = createTextPaint(8f, COLOR_SECONDARY, bold = false)

            val row1LabelY = summaryTop + 17f
            val row1ValY = summaryTop + 36f
            val row1SubY = summaryTop + 49f

            canvas.drawText("平均血糖", padX, row1LabelY, labelPaint)
            canvas.drawText("${snapshot.formattedAvg} ${snapshot.unit.symbol}", padX, row1ValY, valuePaint)
            canvas.drawText(snapshot.stabilityText, padX, row1SubY, subPaint)

            val col2X = padX + colW
            canvas.drawText("达标率 (TIR)", col2X, row1LabelY, labelPaint)
            canvas.drawText("${snapshot.tirPercentRounded}%", col2X, row1ValY, valuePaint)
            val tirStatus = if (snapshot.tirTargetMet) "达到 >80%" else "未达 >80%"
            canvas.drawText("${snapshot.inRangeCount}/${snapshot.totalCount} 次 · $tirStatus", col2X, row1SubY, subPaint)

            val col3X = padX + colW * 2f
            canvas.drawText("预估糖化 (eHbA1c)", col3X, row1LabelY, labelPaint)
            canvas.drawText(snapshot.formattedEhba1c, col3X, row1ValY, valuePaint)
            val ehbaSub = snapshot.eHbA1cHint.ifEmpty { "仅供参考，非静脉血检测" }
            canvas.drawText(ehbaSub, col3X, row1SubY, subPaint)

            val dividerY = summaryTop + 59f
            val divPaint = Paint().apply {
                color = COLOR_RULE
                strokeWidth = 0.8f
            }
            canvas.drawLine(padX, dividerY, MARGIN_H + CONTENT_WIDTH - 14f, dividerY, divPaint)

            val row2LabelY = dividerY + 15f
            val row2ValY = dividerY + 31f
            val row2SubY = dividerY + 43f
            val smallValPaint = createTextPaint(10.5f, COLOR_INK, bold = true)

            canvas.drawText("波动范围与标准差", padX, row2LabelY, labelPaint)
            canvas.drawText("${snapshot.formattedRange} ${snapshot.unit.symbol}", padX, row2ValY, smallValPaint)
            canvas.drawText("总体标准差 SD ${snapshot.formattedStdDev} ${snapshot.unit.symbol}", padX, row2SubY, subPaint)

            canvas.drawText("时段均值（空腹 / 三餐后合计 / 睡前）", col2X, row2LabelY, labelPaint)
            val meansLine = snapshot.periodMeans.joinToString("   ") { mean ->
                val avgStr = mean.formattedAvg?.let { "$it${statusSymbol(mean.status!!)}" } ?: "无记录"
                "${mean.label} $avgStr"
            }
            canvas.drawText(meansLine, col2X, row2ValY, smallValPaint)
            val countsLine = snapshot.periodMeans.joinToString("   ") { mean ->
                "${mean.label} ${mean.count} 次"
            }
            canvas.drawText(countsLine, col2X, row2SubY, subPaint)

            val legendPaint = createTextPaint(8.5f, COLOR_SECONDARY, bold = false)
            canvas.drawText("状态图例：", MARGIN_H, legendY, legendPaint)
            var lx = MARGIN_H + 46f
            val legendItems = listOf(
                Triple("● 正常", COLOR_OK, 56f),
                Triple("▲ 偏高", COLOR_HIGH, 56f),
                Triple("◆ 极高", COLOR_CRITICAL, 56f),
                Triple("▼ 偏低", COLOR_LOW, 56f),
            )
            legendItems.forEach { (text, color, step) ->
                val p = createTextPaint(8.5f, color, bold = true)
                canvas.drawText(text, lx, legendY, p)
                lx += step
            }
        }

        y = legendY + 14f
        return y
    }

    private fun drawTrendChartSection(
        snapshot: ExportReportSnapshot,
        ops: MutableList<(Canvas) -> Unit>,
        startY: Float,
    ): Float {
        val titleY = startY + 12f
        val chartTop = titleY + 10f
        val chartHeight = 114f
        val chartBottom = chartTop + chartHeight
        val plotLeft = MARGIN_H + 30f
        val plotRight = MARGIN_H + CONTENT_WIDTH - 8f
        val plotTop = chartTop + 12f
        val plotBottom = chartBottom - 20f
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        ops.add { canvas ->
            val headingPaint = createTextPaint(10.5f, COLOR_INK, bold = true)
            canvas.drawText("血糖趋势 · ${snapshot.unit.symbol}", MARGIN_H, titleY, headingPaint)
            val rangeSubPaint = createTextPaint(8f, COLOR_SECONDARY, bold = false).apply {
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(
                "最低 ${snapshot.formattedMin} / 最高 ${snapshot.formattedMax} ${snapshot.unit.symbol}",
                MARGIN_H + CONTENT_WIDTH,
                titleY,
                rangeSubPaint,
            )

            val records = snapshot.recordsAsc
            val minTarget = min(snapshot.fastingLowerMmol, snapshot.postMealLowerMmol)
            val maxTarget = max(snapshot.fastingUpperMmol, snapshot.postMealUpperMmol)
            val dataMin = records.minOf { it.valueMmol }
            val dataMax = records.maxOf { it.valueMmol }
            val rawSpan = (max(dataMax, maxTarget) - min(dataMin, minTarget)).coerceAtLeast(4.0)
            val pad = max(1.5, rawSpan * 0.12)
            val yMin = max(0.0, floor(min(dataMin, minTarget) - pad))
            val yMax = ceil(max(dataMax, maxTarget) + pad).coerceAtLeast(yMin + 4.0)

            fun yOf(mmol: Double): Float {
                val ratio = ((mmol - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)
                return (plotBottom - ratio * plotH).toFloat()
            }

            fun xOf(item: ExportRecordItem): Float {
                val dayOffset = ChronoUnit.DAYS.between(snapshot.startDate, item.localDate).toDouble()
                val frac = (dayOffset + item.dayFraction.toDouble()) / snapshot.spanDays.toDouble()
                return (plotLeft + frac.coerceIn(0.0, 1.0) * plotW).toFloat()
            }

            val bandTop = yOf(maxTarget)
            val bandBottom = yOf(minTarget)
            val bandPaint = Paint().apply { color = COLOR_BAND }
            canvas.drawRect(plotLeft, bandTop, plotRight, bandBottom, bandPaint)

            val gridPaint = Paint().apply {
                color = COLOR_GRID
                strokeWidth = 0.7f
            }
            val axisPaint = createTextPaint(7.5f, COLOR_SECONDARY, bold = false).apply {
                textAlign = Paint.Align.RIGHT
            }
            val ticks = 4
            for (i in 0..ticks) {
                val v = yMin + (yMax - yMin) * i / ticks.toDouble()
                val gy = yOf(v)
                canvas.drawLine(plotLeft, gy, plotRight, gy, gridPaint)
                val label = formatGlucose(v, snapshot.unit)
                canvas.drawText(label, plotLeft - 4f, gy + 2.5f, axisPaint)
            }

            val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_OK
                strokeWidth = 0.7f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
            }
            canvas.drawLine(plotLeft, bandTop, plotRight, bandTop, dashPaint)
            canvas.drawLine(plotLeft, bandBottom, plotRight, bandBottom, dashPaint)

            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEAL
                strokeWidth = 1.4f
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            if (records.size >= 2) {
                val path = Path()
                var started = false
                for (i in records.indices) {
                    val item = records[i]
                    val px = xOf(item)
                    val py = yOf(item.valueMmol)
                    val shouldBreak = if (i == 0) {
                        true
                    } else {
                        ChronoUnit.DAYS.between(records[i - 1].localDate, item.localDate) > 1L
                    }
                    if (shouldBreak) {
                        if (started) {
                            canvas.drawPath(path, linePaint)
                            path.reset()
                        }
                        path.moveTo(px, py)
                        started = true
                    } else {
                        path.lineTo(px, py)
                    }
                }
                if (started) {
                    canvas.drawPath(path, linePaint)
                }
            }

            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val minItem = records.minByOrNull { it.valueMmol }
            val maxItem = records.maxByOrNull { it.valueMmol }

            records.forEach { item ->
                val px = xOf(item)
                val py = yOf(item.valueMmol)
                val isExtreme = item === minItem || item === maxItem || records.size == 1
                val r = if (isExtreme) 3.2f else 2.2f
                canvas.drawCircle(px, py, r + 1.0f, haloPaint)
                pointPaint.color = statusColor(item.status)
                canvas.drawCircle(px, py, r, pointPaint)
            }

            if (records.size == 1) {
                val only = records.first()
                val singleLabelPaint = createTextPaint(7.5f, COLOR_INK, bold = true).apply {
                    textAlign = Paint.Align.CENTER
                }
                val px = xOf(only).coerceIn(plotLeft + 18f, plotRight - 18f)
                val py = (yOf(only.valueMmol) - 8f).coerceAtLeast(plotTop - 2f)
                canvas.drawText(only.formattedValue, px, py, singleLabelPaint)
            }

            val xLabelPaint = createTextPaint(7.5f, COLOR_SECONDARY, bold = false)
            val crossYear = snapshot.startDate.year != snapshot.endDate.year
            if (snapshot.spanDays == 1) {
                val clockTicks = listOf(0f to "00:00", 0.25f to "06:00", 0.5f to "12:00", 0.75f to "18:00", 1f to "24:00")
                clockTicks.forEachIndexed { idx, (frac, label) ->
                    xLabelPaint.textAlign = when (idx) {
                        0 -> Paint.Align.LEFT
                        clockTicks.lastIndex -> Paint.Align.RIGHT
                        else -> Paint.Align.CENTER
                    }
                    canvas.drawText(label, plotLeft + frac * plotW, chartBottom - 4f, xLabelPaint)
                }
            } else {
                val tickCount = min(5, snapshot.spanDays).coerceAtLeast(2)
                for (i in 0 until tickCount) {
                    val ratio = i.toDouble() / (tickCount - 1).toDouble()
                    val dayIdx = ((snapshot.spanDays - 1) * ratio).toLong()
                    val d = snapshot.startDate.plusDays(dayIdx)
                    val label = if (crossYear) {
                        d.format(ExportDateFormats.SLASH_FULL)
                    } else {
                        d.format(ExportDateFormats.SLASH_MD)
                    }
                    xLabelPaint.textAlign = when (i) {
                        0 -> Paint.Align.LEFT
                        tickCount - 1 -> Paint.Align.RIGHT
                        else -> Paint.Align.CENTER
                    }
                    canvas.drawText(label, plotLeft + (ratio * plotW).toFloat(), chartBottom - 4f, xLabelPaint)
                }
            }
        }

        return chartBottom + 14f
    }

    private fun drawSectionTitle(
        ops: MutableList<(Canvas) -> Unit>,
        y: Float,
        title: String,
        subtitle: String?,
    ): Float {
        val baseline = y + 12f
        ops.add { canvas ->
            val titlePaint = createTextPaint(10.5f, COLOR_INK, bold = true)
            canvas.drawText(title, MARGIN_H, baseline, titlePaint)
            if (!subtitle.isNullOrEmpty()) {
                val subPaint = createTextPaint(8f, COLOR_SECONDARY, bold = false).apply {
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(subtitle, MARGIN_H + CONTENT_WIDTH, baseline, subPaint)
            }
        }
        return y + 20f
    }

    private fun drawTableHeader(
        ops: MutableList<(Canvas) -> Unit>,
        y: Float,
        headers: List<String>,
        widths: FloatArray,
        height: Float,
    ): Float {
        ops.add { canvas ->
            val bgPaint = Paint().apply { color = COLOR_HEADER_BG }
            canvas.drawRect(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y + height, bgPaint)
            val textPaint = createTextPaint(8.5f, COLOR_HEADER_INK, bold = true)
            var x = MARGIN_H
            headers.forEachIndexed { idx, label ->
                drawCenteredSingleLine(canvas, label, x, y, widths[idx], height, textPaint)
                x += widths[idx]
            }
            drawHorizontalRule(canvas, y + height)
        }
        return y + height
    }

    private fun drawDetailRowCells(
        canvas: Canvas,
        item: ExportRecordItem?,
        rowY: Float,
        rowHeight: Float,
        widths: FloatArray,
        noteLayout: StaticLayout?,
        startLine: Int,
        endLine: Int,
    ) {
        val textPaint = createTextPaint(8.5f, COLOR_INK, bold = false)
        var x = MARGIN_H
        if (item != null) {
            drawCenteredSingleLine(canvas, item.dateText, x, rowY, widths[0], rowHeight, textPaint)
            x += widths[0]
            drawCenteredSingleLine(canvas, item.timeText, x, rowY, widths[1], rowHeight, textPaint)
            x += widths[1]
            drawCenteredSingleLine(canvas, item.period.timeLabel, x, rowY, widths[2], rowHeight, textPaint)
            x += widths[2]
            val valPaint = createTextPaint(8.5f, statusColor(item.status), bold = true)
            drawCenteredSingleLine(
                canvas,
                "${item.formattedValue} ${statusSymbol(item.status)}",
                x,
                rowY,
                widths[3],
                rowHeight,
                valPaint,
            )
            x += widths[3]
            val stPaint = createTextPaint(8.5f, statusColor(item.status), bold = false)
            drawCenteredSingleLine(
                canvas,
                "${statusSymbol(item.status)} ${item.status.label}",
                x,
                rowY,
                widths[4],
                rowHeight,
                stPaint,
            )
            x += widths[4]
        } else {
            x += widths[0] + widths[1] + widths[2] + widths[3] + widths[4]
        }

        if (noteLayout != null && widths.size > 5) {
            canvas.save()
            val clipTop = rowY + 4f
            val baseTop = noteLayout.getLineTop(startLine).toFloat()
            val clipBottom = clipTop + (noteLayout.getLineBottom(endLine - 1) - baseTop)
            canvas.clipRect(x + 4f, clipTop, x + widths[5] - 4f, clipBottom)
            canvas.translate(x + 4f, clipTop - baseTop)
            noteLayout.draw(canvas)
            canvas.restore()
        }
        drawHorizontalRule(canvas, rowY + rowHeight)
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, totalPages: Int) {
        val ruleY = PAGE_HEIGHT - MARGIN_TOP - FOOTER_HEIGHT + 8f
        drawHorizontalRule(canvas, ruleY)
        val disclaimerPaint = createTextPaint(7.8f, COLOR_SECONDARY, bold = false)
        canvas.drawText(
            ExportReportSnapshot.DISCLAIMER_COMBINED,
            MARGIN_H,
            ruleY + 15f,
            disclaimerPaint,
        )
        val pagePaint = createTextPaint(8f, COLOR_SECONDARY, bold = false).apply {
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            "第 $pageNumber / $totalPages 页",
            MARGIN_H + CONTENT_WIDTH,
            ruleY + 15f,
            pagePaint,
        )
    }

    private fun drawHorizontalRule(canvas: Canvas, y: Float) {
        val paint = Paint().apply {
            color = COLOR_RULE
            strokeWidth = 0.7f
        }
        canvas.drawLine(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y, paint)
    }

    private fun drawCenteredSingleLine(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        paint: TextPaint,
    ) {
        val p = Paint(paint).apply { textAlign = Paint.Align.CENTER }
        val fm = p.fontMetrics
        val baseline = y + (height - (fm.descent - fm.ascent)) / 2f - fm.ascent
        canvas.drawText(text, x + width / 2f, baseline, p)
    }

    private fun createTextPaint(sizePt: Float, color: Int, bold: Boolean): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizePt
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun buildStaticLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout =
        StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.0f)
            .setIncludePad(false)
            .build()

    private fun resolveSevenPointDates(snapshot: ExportReportSnapshot): List<LocalDate> {
        val recordedDates = snapshot.recordsAsc
            .filter { it.period != Period.DAWN }
            .map { it.localDate }
            .distinct()
            .sorted()
        return if (snapshot.spanDays <= 31 && recordedDates.isNotEmpty()) {
            (0 until snapshot.spanDays).map { snapshot.startDate.plusDays(it.toLong()) }
        } else {
            recordedDates
        }
    }

    private fun buildSevenPointColumnWidths(crossYear: Boolean): FloatArray {
        val dateW = if (crossYear) CONTENT_WIDTH * 0.16f else CONTENT_WIDTH * 0.125f
        val otherW = (CONTENT_WIDTH - dateW) / 7f
        return FloatArray(8) { idx -> if (idx == 0) dateW else otherW }
    }

    private fun buildRecordExtraText(item: ExportRecordItem): String {
        val parts = buildList {
            if (item.diet.isNotEmpty()) add("饮食：${item.diet}")
            if (item.medication.isNotEmpty()) add("用药：${item.medication}")
            if (item.exercise.isNotEmpty()) add("运动：${item.exercise}")
            if (item.note.isNotEmpty()) add("备注：${item.note}")
        }
        return parts.joinToString("；")
    }

    private fun statusSymbol(status: GlucoseStatus): String = when (status) {
        GlucoseStatus.NORMAL -> "●"
        GlucoseStatus.HIGH -> "▲"
        GlucoseStatus.CRITICAL -> "◆"
        GlucoseStatus.LOW -> "▼"
    }

    private fun statusColor(status: GlucoseStatus): Int = when (status) {
        GlucoseStatus.NORMAL -> COLOR_OK
        GlucoseStatus.HIGH -> COLOR_HIGH
        GlucoseStatus.CRITICAL -> COLOR_CRITICAL
        GlucoseStatus.LOW -> COLOR_LOW
    }
}
