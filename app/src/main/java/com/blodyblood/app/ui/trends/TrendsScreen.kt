package com.blodyblood.app.ui.trends

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.components.StatusLabel
import com.blodyblood.app.ui.history.toHistoryStatusKind
import com.blodyblood.app.ui.members.AdaptiveMemberTopBar
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.LocalBlodyColors
import java.time.LocalDate

private enum class TrendInfoSheetType {
    TIR,
    EHBA1C,
}

@Composable
fun TrendsScreen(
    onExportClick: (days: Int) -> Unit,
    onAddRecordClick: () -> Unit,
    onOpenSingleDay: (days: Int, date: LocalDate, recordId: Long) -> Unit,
    onOpenMemberSwitcher: () -> Unit,
    viewModel: TrendsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberTrendsPalette()
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val density = LocalDensity.current

    var activeInfoSheet by remember { mutableStateOf<TrendInfoSheetType?>(null) }

    DisposableEffect(viewModel) {
        onDispose { viewModel.setExcludeCheatMeals(false) }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTimeContext()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                viewModel.refreshTimeContext()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        onDispose { context.unregisterReceiver(receiver) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.skyTop, palette.pageBackground),
                    ),
                )
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            AdaptiveMemberTopBar(
                member = state.activeMember,
                onOpenMemberSwitcher = onOpenMemberSwitcher,
                title = {
                    Text(
                        text = "趋势分析",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.ink,
                        maxLines = 1,
                    )
                },
                actions = {
                    IconButton(
                        onClick = { onExportClick(state.range.days) },
                        modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.IosShare,
                            contentDescription = "导出复诊报告",
                            tint = palette.ink,
                        )
                    }
                },
            )

            RangeSegmentedPill(
                selected = state.range,
                palette = palette,
                onSelect = viewModel::selectRange,
                modifier = Modifier.padding(horizontal = BlodySpacing.ScreenHorizontal),
            )
            Spacer(Modifier.height(4.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = BlodySpacing.ScreenHorizontal)
                .padding(top = BlodySpacing.CardSpacing, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
        ) {
            val summary = state.summary
            if (state.points.isEmpty() || summary == null) {
                if (state.excludeCheatMeals) {
                    BlodyCard { MealExclusion(state, viewModel::setExcludeCheatMeals) }
                }
                if (state.excludedCount == 0) TrendsEmptyCard(
                    hasAnyVisibleRecord = state.hasAnyVisibleRecord,
                    range = state.range,
                    palette = palette,
                    onAddRecordClick = onAddRecordClick,
                    onSwitchTo90Days = { viewModel.selectRange(TrendRange.DAYS_90) },
                )
            } else {
                TrendChartCard(
                    points = state.points,
                    selectedRecordId = state.selectedRecordId,
                    settings = state.settings,
                    singleDay = false,
                    days = state.range.days,
                    startDate = state.startDate,
                    referenceToday = state.timeContext.today,
                    headerTrailingText = state.dateRangeText,
                    avgText = summary.formattedAvg,
                    tirPercentRounded = summary.tirPercentRounded,
                    actionLabel = "单日曲线",
                    onSelectRecord = viewModel::selectRecord,
                    onActionClick = { point ->
                        onOpenSingleDay(state.range.days, point.localDate, point.id)
                    },
                    palette = palette,
                )

                TirDistributionCard(
                    state = state,
                    onExcludeChange = viewModel::setExcludeCheatMeals,
                    summary = summary,
                    palette = palette,
                    onClick = { activeInfoSheet = TrendInfoSheetType.TIR },
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val singleColumn = maxWidth < 330.dp || density.fontScale >= 1.3f
                    MetricTilesGrid(
                        summary = summary,
                        unit = state.settings.unit,
                        singleColumn = singleColumn,
                        palette = palette,
                        onOpenEhba1cInfo = { activeInfoSheet = TrendInfoSheetType.EHBA1C },
                    )
                }

                PeriodComparisonCard(
                    rows = state.periodRows,
                    unit = state.settings.unit,
                    palette = palette,
                )
            }
        }
    }

    val summary = state.summary
    when (activeInfoSheet) {
        TrendInfoSheetType.TIR -> if (summary != null) {
            TrendInfoBottomSheet(
                title = "记录达标率",
                paragraphs = listOf(
                    "共 ${summary.count} 次记录，其中 ${summary.inRangeCount} 次在对应时段的目标范围内。按记录次数计算，无法反映全天达标时长。",
                    "参考目标为大于 80%。本期${if (summary.tirTargetMet) "达到" else "未达到"}参考目标。",
                ),
                palette = palette,
                onDismiss = { activeInfoSheet = null },
            )
        }
        TrendInfoSheetType.EHBA1C -> {
            TrendInfoBottomSheet(
                title = "预估糖化 · eHbA1c",
                paragraphs = listOf(
                    "根据所选周期的平均血糖估算。记录满 10 条后生成估算值。",
                    "仅供参考，不能替代医院静脉血检测。",
                ),
                palette = palette,
                onDismiss = { activeInfoSheet = null },
            )
        }
        null -> Unit
    }
}

@Composable
private fun RangeSegmentedPill(
    selected: TrendRange,
    palette: TrendsPalette,
    onSelect: (TrendRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(palette.pad)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrendRange.entries.forEach { range ->
            val isSelected = range == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (isSelected) palette.teal else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(range) }
                    .semantics { this.selected = isSelected },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = range.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isSelected) palette.onTeal else palette.secondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MealExclusion(state: TrendsUiState, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("目标区间分布 (TIR)", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Row(
            Modifier.toggleable(state.excludeCheatMeals, role = Role.Switch, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("排除放纵餐", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(6.dp))
            Switch(checked = state.excludeCheatMeals, onCheckedChange = null)
        }
    }
    if (state.excludeCheatMeals) {
        val overall = state.overallTir?.let { "$it%" } ?: "—"
        val daily = state.summary?.let { it.tirPercentRounded.toString() + "%" } ?: "—"
        Text(
            "已排除 " + state.excludedCount + " 条放纵餐记录 · 整体达标率 $overall → 日常达标率 $daily",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.excludedCount > 0 && state.summary == null) {
            Text("排除后暂无记录，可关闭开关查看全部记录")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TirDistributionCard(
    state: TrendsUiState,
    onExcludeChange: (Boolean) -> Unit,
    summary: TrendPeriodSummary,
    palette: TrendsPalette,
    onClick: () -> Unit,
) {
    val statusPalette = LocalBlodyColors.current.statusPalette
    val normalColor = statusPalette.normal.dot
    val highColor = palette.coral
    val lowColor = statusPalette.low.dot

    BlodyCard(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        MealExclusion(state, onExcludeChange)

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.pad),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (summary.tirPercentRounded > 0) {
                Box(
                    modifier = Modifier
                        .weight(summary.tirPercentRounded.toFloat())
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(normalColor),
                )
            }
            if (summary.highPercentRounded > 0) {
                Box(
                    modifier = Modifier
                        .weight(summary.highPercentRounded.toFloat())
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(highColor),
                )
            }
            if (summary.lowPercentRounded > 0) {
                Box(
                    modifier = Modifier
                        .weight(summary.lowPercentRounded.toFloat())
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(lowColor),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TirLegendItem(color = normalColor, label = "达标 ${summary.tirPercentRounded}%", textColor = palette.secondary)
            TirLegendItem(color = highColor, label = "偏高 ${summary.highPercentRounded}%", textColor = palette.secondary)
            TirLegendItem(color = lowColor, label = "偏低 ${summary.lowPercentRounded}%", textColor = palette.secondary)
        }
    }
}

@Composable
private fun TirLegendItem(
    color: Color,
    label: String,
    textColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                fontFeatureSettings = "tnum",
            ),
            color = textColor,
        )
    }
}

@Composable
private fun MetricTilesGrid(
    summary: TrendPeriodSummary,
    unit: GlucoseUnit,
    singleColumn: Boolean,
    palette: TrendsPalette,
    onOpenEhba1cInfo: () -> Unit,
) {
    if (singleColumn) {
        Column(verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing)) {
            AverageMetricTile(summary, unit, palette, Modifier.fillMaxWidth())
            Ehba1cMetricTile(summary, palette, onOpenEhba1cInfo, Modifier.fillMaxWidth())
            ExtremeMetricTile(
                title = "最高值",
                value = summary.formattedMax,
                unit = unit,
                timestamp = summary.maxTimeText,
                timestampColor = palette.coral,
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
            )
            ExtremeMetricTile(
                title = "最低值",
                value = summary.formattedMin,
                unit = unit,
                timestamp = summary.minTimeText,
                timestampColor = LocalBlodyColors.current.statusPalette.low.text,
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
            ) {
                AverageMetricTile(
                    summary = summary,
                    unit = unit,
                    palette = palette,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                Ehba1cMetricTile(
                    summary = summary,
                    palette = palette,
                    onClick = onOpenEhba1cInfo,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
            ) {
                ExtremeMetricTile(
                    title = "最高值",
                    value = summary.formattedMax,
                    unit = unit,
                    timestamp = summary.maxTimeText,
                    timestampColor = palette.coral,
                    palette = palette,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                ExtremeMetricTile(
                    title = "最低值",
                    value = summary.formattedMin,
                    unit = unit,
                    timestamp = summary.minTimeText,
                    timestampColor = LocalBlodyColors.current.statusPalette.low.text,
                    palette = palette,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun AverageMetricTile(
    summary: TrendPeriodSummary,
    unit: GlucoseUnit,
    palette: TrendsPalette,
    modifier: Modifier = Modifier,
) {
    BlodyCard(modifier = modifier) {
        Text(
            text = "平均血糖",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = palette.secondary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink,
                    ),
                ) {
                    append(summary.formattedAvg)
                }
                withStyle(
                    SpanStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.secondary,
                    ),
                ) {
                    append(" ${unit.symbol}")
                }
            },
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFeatureSettings = "tnum",
            ),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (summary.count >= 2) {
                "标准差 ${summary.formattedStdDev} ${unit.symbol}"
            } else {
                "标准差 —（不足 2 条）"
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.ink,
        )
        Text(
            text = summary.stabilityText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = palette.secondary,
        )
    }
}

@Composable
private fun ExtremeMetricTile(
    title: String,
    value: String,
    unit: GlucoseUnit,
    timestamp: String,
    timestampColor: Color,
    palette: TrendsPalette,
    modifier: Modifier = Modifier,
) {
    BlodyCard(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = palette.secondary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink,
                    ),
                ) {
                    append(value)
                }
                withStyle(
                    SpanStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.secondary,
                    ),
                ) {
                    append(" ${unit.symbol}")
                }
            },
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = timestamp.ifEmpty { "—" },
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = timestampColor,
        )
    }
}

@Composable
private fun Ehba1cMetricTile(
    summary: TrendPeriodSummary,
    palette: TrendsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BlodyCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "预估糖化",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = palette.secondary,
            )
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "预估糖化说明",
                tint = palette.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink,
                    ),
                ) {
                    append(summary.formattedEhba1c ?: "--")
                }
                if (summary.formattedEhba1c != null) {
                    withStyle(
                        SpanStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            color = palette.secondary,
                        ),
                    ) {
                        append(" HbA1c 估算")
                    }
                }
            },
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (summary.formattedEhba1c == null) "记录满 10 条后生成" else "仅供参考",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = palette.secondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodComparisonCard(
    rows: List<PeriodComparisonRow>,
    unit: GlucoseUnit,
    palette: TrendsPalette,
) {
    val statusPalette = LocalBlodyColors.current.statusPalette
    BlodyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = palette.teal,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "时段均值",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = palette.ink,
                )
            }
            Text(
                text = unit.symbol,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = palette.secondary,
            )
        }

        Spacer(Modifier.height(14.dp))

        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val labelStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
        val valueStyle = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        )
        val badgeStyle = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val labelColWidth = remember(rows, labelStyle, density) {
                val maxPx = rows.maxOfOrNull { row ->
                    textMeasurer.measure(row.label, labelStyle).size.width
                } ?: 0
                with(density) { maxPx.toDp() }
            }
            val valueColWidth = remember(rows, valueStyle, density) {
                val maxPx = rows.maxOfOrNull { row ->
                    textMeasurer.measure(row.formattedAvg ?: "--", valueStyle).size.width
                } ?: 0
                with(density) { maxPx.toDp() }
            }
            val trailingColWidth = remember(rows, badgeStyle, density) {
                val maxPx = rows.maxOfOrNull { row ->
                    val text = row.status?.label ?: "无记录"
                    val textPx = textMeasurer.measure(text, badgeStyle).size.width
                    val extraPx = if (row.status != null) with(density) { 16.dp.roundToPx() } else 0
                    textPx + extraPx
                } ?: 0
                with(density) { maxPx.toDp() }
            }

            val availableTrackWidth = maxWidth - labelColWidth - valueColWidth - trailingColWidth - 30.dp
            val stackTrackBelow = availableTrackWidth < 48.dp

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { row ->
                    if (stackTrackBelow) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = row.label,
                                    style = labelStyle,
                                    color = palette.ink,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.widthIn(min = labelColWidth),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = row.formattedAvg ?: "--",
                                        style = valueStyle,
                                        color = palette.ink,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    PeriodComparisonTrailing(row = row, palette = palette)
                                }
                            }
                            PeriodComparisonTrack(
                                row = row,
                                statusPalette = statusPalette,
                                palette = palette,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = row.label,
                                style = labelStyle,
                                color = palette.ink,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.widthIn(min = labelColWidth),
                            )
                            PeriodComparisonTrack(
                                row = row,
                                statusPalette = statusPalette,
                                palette = palette,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = row.formattedAvg ?: "--",
                                style = valueStyle,
                                color = palette.ink,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.widthIn(min = valueColWidth),
                            )
                            PeriodComparisonTrailing(row = row, palette = palette)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "餐后包含三餐后和两次加餐时段。凌晨及历史餐前记录仅计入周期统计。",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = palette.secondary,
        )
    }
}

@Composable
private fun PeriodComparisonTrack(
    row: PeriodComparisonRow,
    statusPalette: com.blodyblood.app.ui.theme.StatusPalette,
    palette: TrendsPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(palette.pad),
    ) {
        if (row.status != null && row.fillFraction > 0f) {
            val barColor = statusPalette.colorsFor(row.status.toHistoryStatusKind()).dot
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(row.fillFraction.coerceIn(0.03f, 1f))
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun PeriodComparisonTrailing(
    row: PeriodComparisonRow,
    palette: TrendsPalette,
) {
    if (row.status != null) {
        StatusLabel(kind = row.status.toHistoryStatusKind())
    } else {
        Text(
            text = "无记录",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = palette.secondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun TrendsEmptyCard(
    hasAnyVisibleRecord: Boolean,
    range: TrendRange,
    palette: TrendsPalette,
    onAddRecordClick: () -> Unit,
    onSwitchTo90Days: () -> Unit,
) {
    val isAllEmpty = !hasAnyVisibleRecord
    val canExpandRange = !isAllEmpty && range != TrendRange.DAYS_90
    val title = if (isAllEmpty) {
        "记录第一笔血糖，开始查看趋势"
    } else {
        "近 ${range.days} 天没有记录"
    }
    val description = when {
        isAllEmpty -> "每次测量都会在这里留下一个点"
        range == TrendRange.DAYS_90 -> "可补记这段时间的血糖"
        else -> "可选择更长周期或补记血糖"
    }
    val ctaLabel = if (canExpandRange) "查看近 90 天" else "记录血糖"
    val ctaAction = if (canExpandRange) onSwitchTo90Days else onAddRecordClick

    BlodyCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 34.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ShowChart,
                contentDescription = null,
                tint = palette.teal,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = palette.secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = ctaAction,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.teal,
                    contentColor = palette.onTeal,
                ),
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = ctaLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrendInfoBottomSheet(
    title: String,
    paragraphs: List<String>,
    palette: TrendsPalette,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
            paragraphs.forEach { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                    ),
                    color = palette.secondary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.teal,
                    contentColor = palette.onTeal,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = "知道了",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}
