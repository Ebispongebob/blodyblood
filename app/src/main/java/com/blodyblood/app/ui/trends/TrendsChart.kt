package com.blodyblood.app.ui.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.components.StatusLabel
import com.blodyblood.app.ui.history.toHistoryStatusKind
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.LocalBlodyColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendChartCard(
    points: List<TrendPoint>,
    selectedRecordId: Long?,
    settings: UserSettings,
    singleDay: Boolean,
    days: Int,
    startDate: LocalDate,
    referenceToday: LocalDate,
    headerTrailingText: String,
    avgText: String,
    tirPercentRounded: Int,
    actionLabel: String,
    onSelectRecord: (Long) -> Unit,
    onActionClick: (TrendPoint) -> Unit,
    palette: TrendsPalette,
    modifier: Modifier = Modifier,
) {
    val selectedPoint = remember(points, selectedRecordId) {
        points.firstOrNull { it.id == selectedRecordId } ?: points.lastOrNull()
    }
    var nearbyCluster by remember(points) { mutableStateOf<List<TrendPoint>>(emptyList()) }
    val density = LocalDensity.current

    BlodyCard(modifier = modifier) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ShowChart,
                    contentDescription = null,
                    tint = palette.teal,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (singleDay) "单日血糖趋势" else "近${days}天血糖趋势",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
                Text(
                    text = settings.unit.symbol,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = palette.secondary,
                )
            }
            Text(
                text = headerTrailingText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.secondary,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }

        Spacer(Modifier.height(7.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.band),
                )
                Text(
                    text = "各时段目标范围",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = palette.secondary,
                )
            }
            if (!singleDay) {
                Text(
                    text = "左右滑动选点",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = palette.secondary,
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        TrendLineCanvas(
            points = points,
            selectedPoint = selectedPoint,
            settings = settings,
            singleDay = singleDay,
            days = days,
            startDate = startDate,
            referenceToday = referenceToday,
            palette = palette,
            onSelectRecord = onSelectRecord,
            onClusterUpdated = { nearbyCluster = it },
        )

        if (selectedPoint != null) {
            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackVertically = maxWidth < 320.dp || density.fontScale >= 1.3f
                SelectedPointInfoBox(
                    selected = selectedPoint,
                    nearbyCluster = nearbyCluster,
                    actionLabel = actionLabel,
                    stackVertically = stackVertically,
                    palette = palette,
                    onSelectCandidate = onSelectRecord,
                    onActionClick = { onActionClick(selectedPoint) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = palette.line, thickness = 1.dp)
        Spacer(Modifier.height(12.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SummaryInlineItem(
                prefix = "平均 ",
                boldValue = avgText,
                suffix = " ${settings.unit.symbol}",
                palette = palette,
            )
            SummaryInlineItem(
                prefix = "达标率 ",
                boldValue = "$tirPercentRounded%",
                suffix = "",
                palette = palette,
            )
            SummaryInlineItem(
                prefix = "记录 ",
                boldValue = "${points.size}",
                suffix = " 次",
                palette = palette,
            )
        }
    }
}

@Composable
private fun SummaryInlineItem(
    prefix: String,
    boldValue: String,
    suffix: String,
    palette: TrendsPalette,
) {
    Text(
        text = buildAnnotatedString {
            append(prefix)
            withStyle(
                SpanStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink,
                ),
            ) {
                append(boldValue)
            }
            append(suffix)
        },
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 13.sp,
            fontFeatureSettings = "tnum",
        ),
        color = palette.secondary,
    )
}

@Composable
private fun TrendLineCanvas(
    points: List<TrendPoint>,
    selectedPoint: TrendPoint?,
    settings: UserSettings,
    singleDay: Boolean,
    days: Int,
    startDate: LocalDate,
    referenceToday: LocalDate,
    palette: TrendsPalette,
    onSelectRecord: (Long) -> Unit,
    onClusterUpdated: (List<TrendPoint>) -> Unit,
) {
    val statusPalette = LocalBlodyColors.current.statusPalette
    val textMeasurer = rememberTextMeasurer()
    val axisTextStyle = remember(palette.secondary) {
        TextStyle(
            fontSize = 11.sp,
            color = palette.secondary,
            fontFeatureSettings = "tnum",
        )
    }

    val yCeilMmol = remember(points, settings) {
        val maxData = points.maxOfOrNull { it.valueMmol } ?: 0.0
        val high = max(12.0, max(maxData, max(settings.fastingUpper, settings.postMealUpper)))
        ceil(high / 4.0) * 4.0
    }
    val yTicksMmol = remember(yCeilMmol) {
        (0..4).map { i -> i * yCeilMmol / 4.0 }
    }

    var plottedCenters by remember(points, days, singleDay, yCeilMmol) {
        mutableStateOf<List<Offset>>(emptyList())
    }
    val currentPoints by rememberUpdatedState(points)
    val currentCenters by rememberUpdatedState(plottedCenters)
    val currentOnSelect by rememberUpdatedState(onSelectRecord)
    val density = LocalDensity.current
    val clusterRadiusPx = with(density) { 16.dp.toPx() }

    LaunchedEffect(selectedPoint?.id, plottedCenters, points) {
        if (selectedPoint == null || plottedCenters.size != points.size) {
            onClusterUpdated(emptyList())
            return@LaunchedEffect
        }
        val selectedIdx = points.indexOfFirst { it.id == selectedPoint.id }
        if (selectedIdx < 0) {
            onClusterUpdated(emptyList())
            return@LaunchedEffect
        }
        val anchor = plottedCenters[selectedIdx]
        val cluster = points.indices
            .filter { idx ->
                val p = points[idx]
                val c = plottedCenters[idx]
                p.measuredAt == selectedPoint.measuredAt ||
                    hypot(c.x - anchor.x, c.y - anchor.y) <= clusterRadiusPx
            }
            .map { points[it] }
        onClusterUpdated(cluster)
    }

    val selectedIndex = remember(points, selectedPoint?.id) {
        selectedPoint?.let { sp -> points.indexOfFirst { it.id == sp.id } } ?: -1
    }
    val a11yDescription = remember(points.size, settings.unit, singleDay) {
        if (singleDay) {
            "单日血糖趋势图，共 ${points.size} 条记录，单位 ${settings.unit.symbol}"
        } else {
            "周期血糖趋势图，共 ${points.size} 条记录，单位 ${settings.unit.symbol}，可点击或左右滑动切换选中点"
        }
    }
    val a11yState = remember(selectedPoint, selectedIndex, points.size) {
        if (selectedPoint == null || selectedIndex < 0) {
            "暂无选中记录"
        } else {
            "第 ${selectedIndex + 1} / ${points.size} 条，${selectedPoint.shortDateText} ${selectedPoint.clockText} ${selectedPoint.period.timeLabel} ${selectedPoint.formattedValue} ${selectedPoint.unit.symbol} ${selectedPoint.status.label}"
        }
    }

    fun pickNearest(position: Offset, isHorizontalDrag: Boolean) {
        val pts = currentPoints
        val ctrs = currentCenters
        if (pts.isEmpty() || ctrs.size != pts.size) return
        val yWeight = if (isHorizontalDrag) 0.08f else 1f
        var bestIdx = 0
        var bestCost = Float.MAX_VALUE
        for (i in pts.indices) {
            val c = ctrs[i]
            val cost = hypot(c.x - position.x, (c.y - position.y) * yWeight)
            if (cost <= bestCost) {
                bestCost = cost
                bestIdx = i
            }
        }
        currentOnSelect(pts[bestIdx].id)
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(184.dp)
            .semantics {
                contentDescription = a11yDescription
                stateDescription = a11yState
                val actions = mutableListOf<CustomAccessibilityAction>()
                if (selectedIndex > 0) {
                    actions.add(
                        CustomAccessibilityAction("上一条记录") {
                            onSelectRecord(points[selectedIndex - 1].id)
                            true
                        },
                    )
                }
                if (selectedIndex >= 0 && selectedIndex < points.lastIndex) {
                    actions.add(
                        CustomAccessibilityAction("下一条记录") {
                            onSelectRecord(points[selectedIndex + 1].id)
                            true
                        },
                    )
                }
                if (actions.isNotEmpty()) {
                    customActions = actions
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    pickNearest(offset, isHorizontalDrag = false)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        pickNearest(offset, isHorizontalDrag = true)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        pickNearest(change.position, isHorizontalDrag = true)
                    },
                )
            },
    ) {
        val yLabels = yTicksMmol.map { formatYAxisLabel(it, settings.unit) }
        val maxYLabelWidth = yLabels.maxOfOrNull {
            textMeasurer.measure(it, axisTextStyle).size.width.toFloat()
        } ?: 24.dp.toPx()

        val sampleXHeight = textMeasurer.measure("12/31", axisTextStyle).size.height.toFloat()
        val plotLeft = maxYLabelWidth + 8.dp.toPx()
        val plotRight = (size.width - 10.dp.toPx()).coerceAtLeast(plotLeft + 1f)
        val plotTop = 12.dp.toPx()
        val plotBottom = (size.height - sampleXHeight - 14.dp.toPx()).coerceAtLeast(plotTop + 1f)
        val plotWidth = plotRight - plotLeft
        val plotHeight = plotBottom - plotTop

        fun mapY(mmol: Double): Float {
            val fraction = (mmol / yCeilMmol).toFloat().coerceIn(0f, 1f)
            return plotBottom - fraction * plotHeight
        }

        fun mapPointX(point: TrendPoint): Float {
            val frac = if (singleDay) {
                point.dayFraction
            } else {
                val dayOffset = ChronoUnit.DAYS.between(startDate, point.localDate)
                    .toFloat()
                    .coerceIn(0f, (days - 1).toFloat())
                (dayOffset + point.dayFraction) / days.toFloat()
            }
            return plotLeft + frac.coerceIn(0f, 1f) * plotWidth
        }

        val gridDash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
        val minYGap = sampleXHeight * 1.1f
        var lastLabelTop = Float.NEGATIVE_INFINITY
        yTicksMmol.forEachIndexed { idx, tick ->
            val y = mapY(tick)
            drawLine(
                color = palette.line.copy(alpha = 0.8f),
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = gridDash,
            )
            val measured = textMeasurer.measure(yLabels[idx], axisTextStyle)
            val labelTop = (y - measured.size.height / 2f).coerceIn(0f, plotBottom - measured.size.height / 2f)
            if (lastLabelTop == Float.NEGATIVE_INFINITY || abs(labelTop - lastLabelTop) >= minYGap) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (plotLeft - 6.dp.toPx() - measured.size.width).coerceAtLeast(0f),
                        y = labelTop,
                    ),
                )
                lastLabelTop = labelTop
            }
        }

        val xLabelTop = plotBottom + 8.dp.toPx()
        val minXGapPx = 8.dp.toPx()
        if (singleDay) {
            val hours = listOf(0, 6, 12, 18, 24)
            val measuredLabels = hours.map { hour ->
                textMeasurer.measure(String.format(Locale.US, "%02d:00", hour), axisTextStyle)
            }
            val firstLeft = plotLeft.coerceIn(0f, (size.width - measuredLabels.first().size.width).coerceAtLeast(0f))
            val firstRight = firstLeft + measuredLabels.first().size.width
            val lastLeft = (plotRight - measuredLabels.last().size.width)
                .coerceIn(0f, (size.width - measuredLabels.last().size.width).coerceAtLeast(0f))

            drawText(textLayoutResult = measuredLabels.first(), topLeft = Offset(firstLeft, xLabelTop))
            if (lastLeft >= firstRight + minXGapPx) {
                drawText(textLayoutResult = measuredLabels.last(), topLeft = Offset(lastLeft, xLabelTop))
            }

            val middleCandidates = listOf(listOf(1, 2, 3), listOf(2))
            for (candidate in middleCandidates) {
                var prevRight = firstRight
                val placements = mutableListOf<Pair<Int, Float>>()
                var allFit = true
                for (idx in candidate) {
                    val m = measuredLabels[idx]
                    val cx = plotLeft + (hours[idx] / 24f) * plotWidth
                    val left = (cx - m.size.width / 2f)
                        .coerceIn(0f, (size.width - m.size.width).coerceAtLeast(0f))
                    val right = left + m.size.width
                    if (left < prevRight + minXGapPx || right + minXGapPx > lastLeft) {
                        allFit = false
                        break
                    }
                    placements.add(idx to left)
                    prevRight = right
                }
                if (allFit) {
                    placements.forEach { (idx, left) ->
                        drawText(textLayoutResult = measuredLabels[idx], topLeft = Offset(left, xLabelTop))
                    }
                    break
                }
            }
        } else {
            fun measureDayTick(dayIdx: Int): Pair<androidx.compose.ui.text.TextLayoutResult, Float> {
                val tickDate = startDate.plusDays(dayIdx.toLong())
                val measured = textMeasurer.measure(formatSlashDate(tickDate, referenceToday), axisTextStyle)
                val cx = plotLeft + ((dayIdx + 0.5f) / days.toFloat()) * plotWidth
                val rawLeft = when {
                    dayIdx == 0 && days > 7 -> plotLeft
                    dayIdx == days - 1 && days > 7 -> plotRight - measured.size.width
                    else -> cx - measured.size.width / 2f
                }
                val left = rawLeft.coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                return measured to left
            }

            val (firstMeasured, firstLeft) = measureDayTick(0)
            val firstRight = firstLeft + firstMeasured.size.width
            drawText(textLayoutResult = firstMeasured, topLeft = Offset(firstLeft, xLabelTop))

            if (days > 1) {
                val (lastMeasured, lastLeft) = measureDayTick(days - 1)
                val canDrawLast = lastLeft >= firstRight + minXGapPx
                if (canDrawLast) {
                    drawText(textLayoutResult = lastMeasured, topLeft = Offset(lastLeft, xLabelTop))
                }

                val maxTicks = min(7, days)
                for (k in maxTicks downTo 3) {
                    val interiorDays = (1 until k - 1)
                        .map { i -> ((i.toFloat() * (days - 1)) / (k - 1)).roundToInt() }
                        .filter { it in 1 until (days - 1) }
                        .distinct()
                    var prevRight = firstRight
                    val placements = mutableListOf<Pair<androidx.compose.ui.text.TextLayoutResult, Float>>()
                    var allFit = true
                    for (dayIdx in interiorDays) {
                        val (m, left) = measureDayTick(dayIdx)
                        val right = left + m.size.width
                        val collidesEnd = canDrawLast && right + minXGapPx > lastLeft
                        if (left < prevRight + minXGapPx || collidesEnd) {
                            allFit = false
                            break
                        }
                        placements.add(m to left)
                        prevRight = right
                    }
                    if (allFit) {
                        placements.forEach { (m, left) ->
                            drawText(textLayoutResult = m, topLeft = Offset(left, xLabelTop))
                        }
                        break
                    }
                }
            }
        }

        val barWidth = if (singleDay) {
            18.dp.toPx()
        } else {
            (plotWidth / days.toFloat() * 0.28f).coerceIn(3.dp.toPx(), 12.dp.toPx())
        }
        val barRadius = min(4.dp.toPx(), barWidth / 2f)
        val centers = ArrayList<Offset>(points.size)
        points.forEach { p ->
            val cx = mapPointX(p)
            val cy = mapY(p.valueMmol)
            centers.add(Offset(cx, cy))

            val yUpper = mapY(p.targetUpperMmol)
            val yLower = mapY(p.targetLowerMmol)
            val topY = min(yUpper, yLower)
            val heightPx = max(abs(yLower - yUpper), 4.dp.toPx())
            drawRoundRect(
                color = palette.band,
                topLeft = Offset(cx - barWidth / 2f, topY),
                size = Size(barWidth, heightPx),
                cornerRadius = CornerRadius(barRadius, barRadius),
            )
        }
        if (plottedCenters != centers) {
            plottedCenters = centers
        }

        val lineStroke = 2.4.dp.toPx()
        // Draw contiguous segments with smooth Bezier area fill + curve
        if (centers.size > 1) {
            var segStart = 0
            while (segStart < centers.size) {
                var segEnd = segStart
                while (segEnd + 1 < centers.size) {
                    val gapDays = ChronoUnit.DAYS.between(
                        points[segEnd].localDate,
                        points[segEnd + 1].localDate,
                    )
                    if (singleDay || gapDays <= 1L) {
                        segEnd++
                    } else {
                        break
                    }
                }
                if (segEnd > segStart) {
                    val segLinePath = Path().apply {
                        moveTo(centers[segStart].x, centers[segStart].y)
                        for (i in segStart until segEnd) {
                            val p0 = centers[i]
                            val p1 = centers[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }
                    val segFillPath = Path().apply {
                        addPath(segLinePath)
                        lineTo(centers[segEnd].x, plotBottom)
                        lineTo(centers[segStart].x, plotBottom)
                        close()
                    }
                    drawPath(
                        path = segFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.teal.copy(alpha = 0.24f),
                                palette.teal.copy(alpha = 0.02f),
                            ),
                            startY = plotTop,
                            endY = plotBottom,
                        ),
                    )
                    drawPath(
                        path = segLinePath,
                        color = palette.teal,
                        style = Stroke(
                            width = lineStroke,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
                segStart = segEnd + 1
            }
        }

        val selIdx = selectedPoint?.let { sp -> points.indexOfFirst { it.id == sp.id } } ?: -1
        if (selIdx >= 0) {
            val selCenter = centers[selIdx]
            drawLine(
                color = palette.teal.copy(alpha = 0.65f),
                start = Offset(selCenter.x, (plotTop - 4.dp.toPx()).coerceAtLeast(0f)),
                end = Offset(selCenter.x, plotBottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()), 0f),
            )
        }

        val dotRadius = if (!singleDay && days > 30) 2.6.dp.toPx() else 4.dp.toPx()
        val dotStroke = 1.4.dp.toPx()
        points.forEachIndexed { idx, p ->
            if (idx == selIdx) return@forEachIndexed
            val c = centers[idx]
            val dotColor = if (!singleDay && days <= 14) palette.teal else statusPalette.colorsFor(p.status.toHistoryStatusKind()).dot
            drawCircle(color = palette.card, radius = dotRadius + dotStroke, center = c)
            drawCircle(color = dotColor, radius = dotRadius, center = c)
        }
        if (selIdx >= 0) {
            val sp = points[selIdx]
            val sc = centers[selIdx]
            val dotColor = palette.selection
            drawCircle(color = dotColor.copy(alpha = 0.22f), radius = 11.dp.toPx(), center = sc)
            drawCircle(color = palette.card, radius = 6.dp.toPx(), center = sc)
            drawCircle(
                color = dotColor,
                radius = 5.5.dp.toPx(),
                center = sc,
                style = Stroke(width = 2.8.dp.toPx()),
            )
            // Floating value pill above selected point
            val badgeText = "${sp.formattedValue} ${sp.unit.symbol}"
            val badgeStyle = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.selection,
                fontFeatureSettings = "tnum",
            )
            val measuredBadge = textMeasurer.measure(badgeText, badgeStyle)
            val padH = 8.dp.toPx()
            val padV = 4.dp.toPx()
            val pillW = measuredBadge.size.width + padH * 2f
            val pillH = measuredBadge.size.height + padV * 2f
            val pillLeft = (sc.x - pillW / 2f).coerceIn(plotLeft, (plotRight - pillW).coerceAtLeast(plotLeft))
            val pillTop = (sc.y - pillH - 12.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(
                color = palette.card,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
            )
            drawRoundRect(
                color = palette.selection.copy(alpha = 0.75f),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                style = Stroke(width = 1.dp.toPx()),
            )
            drawText(
                textLayoutResult = measuredBadge,
                topLeft = Offset(pillLeft + padH, pillTop + padV),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedPointInfoBox(
    selected: TrendPoint,
    nearbyCluster: List<TrendPoint>,
    actionLabel: String,
    stackVertically: Boolean,
    palette: TrendsPalette,
    onSelectCandidate: (Long) -> Unit,
    onActionClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(palette.pageBackground)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (stackVertically) {
            SelectedPointMainInfo(
                selected = selected,
                singleLineNote = false,
                palette = palette,
            )
            ActionLinkButton(
                label = actionLabel,
                palette = palette,
                onClick = onActionClick,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SelectedPointMainInfo(
                        selected = selected,
                        singleLineNote = true,
                        palette = palette,
                    )
                }
                ActionLinkButton(
                    label = actionLabel,
                    palette = palette,
                    onClick = onActionClick,
                )
            }
        }

        if (nearbyCluster.size > 1) {
            val spansMultipleDays = remember(nearbyCluster) {
                nearbyCluster.map { it.localDate }.distinct().size > 1
            }
            val spansMultipleYears = remember(nearbyCluster) {
                nearbyCluster.map { it.localDate.year }.distinct().size > 1
            }
            HorizontalDivider(color = palette.line, thickness = 1.dp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "该位置共 ${nearbyCluster.size} 条记录，点按切换",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = palette.secondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    nearbyCluster.forEach { candidate ->
                        val isSelected = candidate.id == selected.id
                        val datePrefix = when {
                            !spansMultipleDays -> null
                            spansMultipleYears -> "${candidate.localDate.year}/${candidate.localDate.monthValue}/${candidate.localDate.dayOfMonth}"
                            else -> candidate.shortDateText
                        }
                        val chipText = if (datePrefix != null) {
                            "$datePrefix ${candidate.clockText} ${candidate.period.timeLabel} · ${candidate.formattedValue}"
                        } else {
                            "${candidate.clockText} ${candidate.period.timeLabel} · ${candidate.formattedValue}"
                        }
                        val chipA11y = "${candidate.detailTimeText} ${candidate.period.timeLabel} ${candidate.formattedValue} ${candidate.unit.symbol} ${candidate.status.label}"
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) palette.active else palette.card)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) palette.teal else palette.line,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable(role = Role.RadioButton) { onSelectCandidate(candidate.id) }
                                .semantics {
                                    this.selected = isSelected
                                    this.contentDescription = chipA11y
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (isSelected) palette.selection else palette.ink,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedPointMainInfo(
    selected: TrendPoint,
    singleLineNote: Boolean,
    palette: TrendsPalette,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = "${selected.shortDateText} · ${selected.clockText} · ${selected.period.timeLabel}",
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                fontFeatureSettings = "tnum",
            ),
            color = palette.secondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink,
                        ),
                    ) {
                        append(selected.formattedValue)
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = palette.secondary,
                        ),
                    ) {
                        append(" ${selected.unit.symbol}")
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            StatusLabel(
                kind = selected.status.toHistoryStatusKind(),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
        if (selected.trimmedNote.isNotEmpty()) {
            Text(
                text = selected.trimmedNote,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = palette.secondary,
                maxLines = if (singleLineNote) 1 else Int.MAX_VALUE,
                overflow = if (singleLineNote) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun ActionLinkButton(
    label: String,
    palette: TrendsPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = palette.teal,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.teal,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun formatYAxisLabel(tickMmol: Double, unit: GlucoseUnit): String = when (unit) {
    GlucoseUnit.MMOL -> {
        val rounded = tickMmol.roundToInt()
        if (abs(tickMmol - rounded) < 0.05) {
            rounded.toString()
        } else {
            String.format(Locale.US, "%.1f", tickMmol)
        }
    }
    GlucoseUnit.MGDL -> formatGlucose(tickMmol, GlucoseUnit.MGDL)
}
