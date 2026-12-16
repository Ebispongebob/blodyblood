package com.blodyblood.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.mmolToMgdl
import com.blodyblood.app.ui.theme.LocalBlodyColors
import com.blodyblood.app.ui.theme.StatusKind
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun TodayGlucoseChart(
    points: List<HomeRecordItem>,
    unit: GlucoseUnit,
    targetBandColor: Color,
    gridLineColor: Color,
    lineColor: Color,
    axisLabelColor: Color,
    pointStrokeColor: Color,
    onPointsSelected: (List<HomeRecordItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .height(132.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Insights,
                contentDescription = null,
                tint = lineColor,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "记录后可查看今日变化",
                style = MaterialTheme.typography.bodyMedium,
                color = axisLabelColor,
            )
        }
        return
    }

    val statusPalette = LocalBlodyColors.current.statusPalette
    val textMeasurer = rememberTextMeasurer()
    val axisTextStyle = remember(axisLabelColor) {
        TextStyle(
            fontSize = 11.sp,
            color = axisLabelColor,
            fontFeatureSettings = "tnum",
        )
    }

    val xAxis = remember(points) { computeXAxis(points) }
    val yAxis = remember(points, unit) { computeYAxis(points, unit) }

    var plottedCenters by remember(points, xAxis, yAxis) {
        mutableStateOf<List<Offset>>(emptyList())
    }

    val chartAccessibilityDesc = remember(points, unit) {
        "今日血糖折线图，共 ${points.size} 条记录，单位 ${unit.symbol}，点击数据点可查看详情"
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(142.dp)
            .semantics { contentDescription = chartAccessibilityDesc }
            .pointerInput(points, plottedCenters) {
                detectTapGestures { tapOffset ->
                    if (plottedCenters.size != points.size || points.isEmpty()) return@detectTapGestures
                    val hitRadiusPx = 38.dp.toPx()
                    val clusterRadiusPx = 22.dp.toPx()

                    var nearestIndex = -1
                    var nearestDist = Float.MAX_VALUE
                    plottedCenters.forEachIndexed { idx, center ->
                        val d = hypot(tapOffset.x - center.x, tapOffset.y - center.y)
                        if (d < nearestDist) {
                            nearestDist = d
                            nearestIndex = idx
                        }
                    }

                    if (nearestIndex >= 0 && nearestDist <= hitRadiusPx) {
                        val anchor = plottedCenters[nearestIndex]
                        val cluster = points.indices
                            .filter { idx ->
                                val c = plottedCenters[idx]
                                hypot(c.x - anchor.x, c.y - anchor.y) <= clusterRadiusPx
                            }
                            .map { points[it] }
                        onPointsSelected(cluster.ifEmpty { listOf(points[nearestIndex]) })
                    }
                }
            },
    ) {
        val yLabels = yAxis.ticks.map { formatYAxisTick(it, unit) }
        val maxYLabelWidth = yLabels.maxOfOrNull {
            textMeasurer.measure(it, axisTextStyle).size.width.toFloat()
        } ?: 24.dp.toPx()

        val sampleXLabelSize: IntSize = textMeasurer.measure("00:00", axisTextStyle).size
        val leftPad = maxYLabelWidth + 10.dp.toPx()
        val rightPad = max(sampleXLabelSize.width / 2f, 12.dp.toPx())
        val topPad = 10.dp.toPx()
        val bottomPad = sampleXLabelSize.height + 10.dp.toPx()

        val plotLeft = leftPad
        val plotRight = (size.width - rightPad).coerceAtLeast(plotLeft + 1f)
        val plotTop = topPad
        val plotBottom = (size.height - bottomPad).coerceAtLeast(plotTop + 1f)
        val plotWidth = plotRight - plotLeft
        val plotHeight = plotBottom - plotTop

        fun mapX(hour: Float): Float {
            val span = (xAxis.endHour - xAxis.startHour).coerceAtLeast(1)
            val fraction = ((hour - xAxis.startHour) / span.toFloat()).coerceIn(0f, 1f)
            return plotLeft + fraction * plotWidth
        }

        fun mapY(displayValue: Double): Float {
            val span = (yAxis.maxVal - yAxis.minVal).coerceAtLeast(1e-3)
            val fraction = ((displayValue - yAxis.minVal) / span).toFloat().coerceIn(0f, 1f)
            return plotBottom - fraction * plotHeight
        }

        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
        val minYLabelGap = (sampleXLabelSize.height * 1.15f).coerceAtLeast(12.dp.toPx())
        var lastDrawnLabelTop = Float.NEGATIVE_INFINITY
        yAxis.ticks.forEachIndexed { idx, tick ->
            val y = mapY(tick)
            drawLine(
                color = gridLineColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect,
            )
            val measured = textMeasurer.measure(yLabels[idx], axisTextStyle)
            val labelTop = (y - measured.size.height / 2f).coerceIn(0f, plotBottom - measured.size.height)
            if (lastDrawnLabelTop == Float.NEGATIVE_INFINITY || kotlin.math.abs(labelTop - lastDrawnLabelTop) >= minYLabelGap) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (plotLeft - 8.dp.toPx() - measured.size.width).coerceAtLeast(0f),
                        y = labelTop,
                    ),
                )
                lastDrawnLabelTop = labelTop
            }
        }

        val xTicks = xAxis.ticks
        val minXLabelGap = sampleXLabelSize.width + 6.dp.toPx()
        var lastDrawnXRight = Float.NEGATIVE_INFINITY
        val xLabelTop = plotBottom + 6.dp.toPx()
        xTicks.forEach { hour ->
            val cx = mapX(hour.toFloat())
            val label = String.format(Locale.US, "%02d:00", hour)
            val measured = textMeasurer.measure(label, axisTextStyle)
            val left = (cx - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width)
            if (lastDrawnXRight == Float.NEGATIVE_INFINITY || left >= lastDrawnXRight + 6.dp.toPx()) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(x = left, y = xLabelTop),
                )
                lastDrawnXRight = left + measured.size.width
            }
        }

        val barWidth = 18.dp.toPx()
        val barRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
        val centers = ArrayList<Offset>(points.size)
        points.forEach { item ->
            val cx = mapX(item.localHourFloat)
            val cy = mapY(toDisplayUnit(item.valueMmol, unit))
            centers.add(Offset(cx, cy))

            val yUpper = mapY(toDisplayUnit(item.targetUpperMmol, unit))
            val yLower = mapY(toDisplayUnit(item.targetLowerMmol, unit))
            val barTop = min(yUpper, yLower)
            val barHeight = max(kotlin.math.abs(yLower - yUpper), 6.dp.toPx())

            drawRoundRect(
                color = targetBandColor,
                topLeft = Offset(cx - barWidth / 2f, barTop),
                size = Size(barWidth, barHeight),
                cornerRadius = barRadius,
            )
        }
        plottedCenters = centers

        if (centers.size > 1) {
            val linePath = Path().apply {
                moveTo(centers[0].x, centers[0].y)
                for (i in 1 until centers.size) {
                    lineTo(centers[i].x, centers[i].y)
                }
            }
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(
                    width = 2.3.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        val outerRadius = 6.2.dp.toPx()
        val innerRadius = 4.4.dp.toPx()
        points.forEachIndexed { idx, item ->
            val center = centers[idx]
            val dotColor = statusPalette.colorsFor(item.status.toStatusKind()).dot
            drawCircle(
                color = pointStrokeColor,
                radius = outerRadius,
                center = center,
            )
            drawCircle(
                color = dotColor,
                radius = innerRadius,
                center = center,
            )
        }
    }
}

private data class XAxisSpec(
    val startHour: Int,
    val endHour: Int,
    val ticks: List<Int>,
)

private data class YAxisSpec(
    val minVal: Double,
    val maxVal: Double,
    val ticks: List<Double>,
)

private fun computeXAxis(points: List<HomeRecordItem>): XAxisSpec {
    var startHour = 6
    var endHour = 21
    if (points.isNotEmpty()) {
        val minH = points.minOf { it.localHourFloat }
        val maxH = points.maxOf { it.localHourFloat }
        if (minH < startHour) {
            startHour = (floor(minH / 3f).toInt() * 3).coerceAtLeast(0)
        }
        if (maxH > endHour) {
            endHour = (ceil(maxH / 3f).toInt() * 3).coerceAtMost(24)
        }
    }
    val ticks = (startHour..endHour step 3).toList()
    return XAxisSpec(startHour = startHour, endHour = endHour, ticks = ticks)
}

private fun computeYAxis(points: List<HomeRecordItem>, unit: GlucoseUnit): YAxisSpec {
    val allValues = buildList {
        points.forEach { p ->
            add(toDisplayUnit(p.valueMmol, unit))
            add(toDisplayUnit(p.targetLowerMmol, unit))
            add(toDisplayUnit(p.targetUpperMmol, unit))
        }
    }
    val rawMin = allValues.minOrNull() ?: toDisplayUnit(4.4, unit)
    val rawMax = allValues.maxOrNull() ?: toDisplayUnit(10.0, unit)

    return when (unit) {
        GlucoseUnit.MMOL -> {
            if (rawMin >= 3.5 && rawMax <= 10.5) {
                YAxisSpec(
                    minVal = min(3.2, rawMin - 0.5),
                    maxVal = max(10.6, rawMax + 0.5),
                    ticks = listOf(4.0, 7.0, 10.0),
                )
            } else {
                val span = (rawMax - rawMin).coerceAtLeast(3.0)
                val step = when {
                    span <= 6.0 -> 2.0
                    span <= 10.0 -> 3.0
                    span <= 14.0 -> 4.0
                    span <= 18.0 -> 5.0
                    span <= 24.0 -> 6.0
                    else -> 8.0
                }
                val tickMin = max(0.0, floor(rawMin / step) * step)
                val tickMax = ceil(rawMax / step) * step
                val ticks = generateSequence(tickMin) { it + step }
                    .takeWhile { it <= tickMax + 1e-6 }
                    .toList()
                val pad = step * 0.25
                YAxisSpec(
                    minVal = max(0.0, min(tickMin, rawMin) - pad),
                    maxVal = max(tickMax, rawMax) + pad,
                    ticks = ticks,
                )
            }
        }
        GlucoseUnit.MGDL -> {
            val span = (rawMax - rawMin).coerceAtLeast(60.0)
            val step = when {
                span <= 100.0 -> 40.0
                span <= 160.0 -> 60.0
                span <= 240.0 -> 80.0
                span <= 360.0 -> 100.0
                else -> 150.0
            }
            val tickMin = max(0.0, floor(rawMin / step) * step)
            val tickMax = ceil(rawMax / step) * step
            val ticks = generateSequence(tickMin) { it + step }
                .takeWhile { it <= tickMax + 1e-6 }
                .toList()
            val pad = step * 0.25
            YAxisSpec(
                minVal = max(0.0, min(tickMin, rawMin) - pad),
                maxVal = max(tickMax, rawMax) + pad,
                ticks = ticks,
            )
        }
    }
}

private fun toDisplayUnit(valueMmol: Double, unit: GlucoseUnit): Double = when (unit) {
    GlucoseUnit.MMOL -> valueMmol
    GlucoseUnit.MGDL -> mmolToMgdl(valueMmol)
}

private fun formatYAxisTick(tick: Double, unit: GlucoseUnit): String = when (unit) {
    GlucoseUnit.MMOL -> {
        val roundedInt = tick.roundToInt()
        if (kotlin.math.abs(tick - roundedInt) < 0.05) {
            roundedInt.toString()
        } else {
            String.format(Locale.US, "%.1f", tick)
        }
    }
    GlucoseUnit.MGDL -> tick.roundToInt().toString()
}

internal fun GlucoseStatus.toStatusKind(): StatusKind = when (this) {
    GlucoseStatus.LOW -> StatusKind.LOW
    GlucoseStatus.NORMAL -> StatusKind.NORMAL
    GlucoseStatus.HIGH -> StatusKind.HIGH
    GlucoseStatus.CRITICAL -> StatusKind.CRITICAL
}
