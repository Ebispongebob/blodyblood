package com.blodyblood.app.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.domain.GlucoseThresholds
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.components.MorningLakeSceneryColors
import com.blodyblood.app.ui.components.StatusChip
import com.blodyblood.app.ui.components.StatusLabel
import com.blodyblood.app.ui.components.drawMorningLakeScenery
import com.blodyblood.app.ui.history.RecordDetailSheet
import com.blodyblood.app.ui.members.MemberSwitcherPill
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.KeyReadingTextStyle
import com.blodyblood.app.ui.theme.LocalBlodyColors
import kotlinx.coroutines.delay

private data class HomeLakePalette(
    val skyTop: Color,
    val skyBottom: Color,
    val pageBackground: Color,
    val sun: Color,
    val sunGlow: Color,
    val farHill: Color,
    val midHill: Color,
    val nearShore: Color,
    val pine: Color,
    val bird: Color,
    val waterLine: Color,
    val heroText: Color,
    val heroSubText: Color,
    val comparePillBg: Color,
    val targetBand: Color,
    val divider: Color,
)

@Composable
private fun rememberHomeLakePalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): HomeLakePalette {
    val pageBg = MaterialTheme.colorScheme.background
    val cardBg = LocalBlodyColors.current.card
    return if (darkTheme) {
        HomeLakePalette(
            skyTop = Color(0xFF132A27),
            skyBottom = Color(0xFF193531),
            pageBackground = pageBg,
            sun = Color(0xFFF6D49A),
            sunGlow = Color(0x33F6D49A),
            farHill = Color(0xFF1C3B36),
            midHill = Color(0xFF234943),
            nearShore = Color(0xFF2D5D55),
            pine = Color(0xFF3A736A),
            bird = Color(0xFF5A9A8F),
            waterLine = Color(0xFF336159),
            heroText = Color(0xFFEAF2F0),
            heroSubText = Color(0xFFA8BEBA),
            comparePillBg = cardBg.copy(alpha = 0.87f),
            targetBand = Color(0xFF235045),
            divider = Color(0xFF223330),
        )
    } else {
        HomeLakePalette(
            skyTop = Color(0xFFE1F3F0),
            skyBottom = Color(0xFFF2F9F8),
            pageBackground = pageBg,
            sun = Color(0xFFF7C780),
            sunGlow = Color(0x40F7C780),
            farHill = Color(0xFFC8E4DE),
            midHill = Color(0xFFA6D2CA),
            nearShore = Color(0xFF79B7AE),
            pine = Color(0xFF5D9E95),
            bird = Color(0xFF5C9C93),
            waterLine = Color(0xFFB3D8D1),
            heroText = Color(0xFF173733),
            heroSubText = Color(0xFF526E6A),
            comparePillBg = cardBg.copy(alpha = 0.87f),
            targetBand = Color(0xFFD6F0E6),
            divider = Color(0xFFE5ECEA),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddRecordClick: () -> Unit,
    onViewAllRecordsClick: () -> Unit,
    onCalendarClick: () -> Unit,
    onReminderClick: () -> Unit,
    onEditRecordClick: (Long) -> Unit,
    onRecordDeleted: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenMemberSwitcher: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberHomeLakePalette()
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var showTargetInfoSheet by remember { mutableStateOf(false) }
    var selectedRecords by remember { mutableStateOf<List<HomeRecordItem>>(emptyList()) }

    LaunchedEffect(state.activeMember.id) {
        selectedRecords = emptyList()
        showTargetInfoSheet = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDayWindow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                viewModel.refreshDayWindow()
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

    LaunchedEffect(state.dayWindow) {
        val delayMillis = (state.dayWindow.tomorrowStartMillis - System.currentTimeMillis())
            .coerceAtLeast(1_000L)
        delay(delayMillis)
        viewModel.refreshDayWindow()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .verticalScroll(scrollState),
    ) {
        HomeLakeHero(
            state = state,
            palette = palette,
            onAddRecordClick = onAddRecordClick,
            onCalendarClick = onCalendarClick,
            onReminderClick = onReminderClick,
            onOpenMemberSwitcher = onOpenMemberSwitcher,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = BlodySpacing.ScreenHorizontal,
                    end = BlodySpacing.ScreenHorizontal,
                    top = BlodySpacing.CardSpacing,
                    bottom = 20.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
        ) {
            TodayOverviewCard(
                state = state,
                palette = palette,
                onTargetInfoClick = { showTargetInfoSheet = true },
                onPointsSelected = { cluster -> selectedRecords = cluster },
            )

            RecentRecordsSection(
                records = state.recentRecords,
                dividerColor = palette.divider,
                onViewAllClick = onViewAllRecordsClick,
                onRecordClick = { record -> selectedRecords = listOf(record) },
            )
        }
    }

    if (showTargetInfoSheet) {
        TargetInfoBottomSheet(
            state = state,
            onDismiss = { showTargetInfoSheet = false },
        )
    }

    if (selectedRecords.isNotEmpty()) {
        RecordDetailSheet(
            records = selectedRecords.map { it.toRecordListItem() },
            deleting = state.deleting,
            onDismiss = { selectedRecords = emptyList() },
            onEdit = { item ->
                selectedRecords = emptyList()
                onEditRecordClick(item.id)
            },
            onConfirmDelete = { item ->
                viewModel.deleteRecord(
                    id = item.id,
                    onSuccess = {
                        selectedRecords = emptyList()
                        onRecordDeleted()
                    },
                    onError = onShowMessage,
                )
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeLakeHero(
    state: HomeUiState,
    palette: HomeLakePalette,
    onAddRecordClick: () -> Unit,
    onCalendarClick: () -> Unit,
    onReminderClick: () -> Unit,
    onOpenMemberSwitcher: () -> Unit,
) {
    val sceneryColors = remember(palette) {
        MorningLakeSceneryColors(
            fadeTarget = palette.pageBackground,
            sun = palette.sun,
            sunGlow = palette.sunGlow,
            farHill = palette.farHill,
            midHill = palette.midHill,
            nearShore = palette.nearShore,
            pine = palette.pine,
            bird = palette.bird,
            waterLine = palette.waterLine,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.skyTop, palette.skyBottom, palette.pageBackground),
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .defaultMinSize(minHeight = 56.dp)
                .padding(start = 16.dp, end = 6.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "今日血糖",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.heroText,
                    maxLines = 1,
                )
                MemberSwitcherPill(
                    member = state.activeMember,
                    onClick = onOpenMemberSwitcher,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onCalendarClick,
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = "日历",
                        tint = palette.heroText,
                        modifier = Modifier.size(23.dp),
                    )
                }
                IconButton(
                    onClick = onReminderClick,
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    val reminderDesc = when (state.postMealTimerStatus) {
                        PostMealTimerStatus.RUNNING -> "提醒，有餐后倒计时进行中"
                        PostMealTimerStatus.DUE -> "提醒，餐后测量时间到了"
                        PostMealTimerStatus.IDLE -> "提醒"
                    }
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = reminderDesc,
                            tint = palette.heroText,
                            modifier = Modifier.size(23.dp),
                        )
                        if (state.hasActivePostMealTimer) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE53935))
                                    .border(1.5.dp, palette.skyTop, CircleShape),
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (state.todayLatest == null) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = "记录血糖",
                            onClick = onAddRecordClick,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(120.dp),
            ) {
                drawMorningLakeScenery(sceneryColors, showBirds = false)
            }

            val latest = state.todayLatest
            if (latest != null) {
                var showBoundaryExplanation by remember(latest.id, latest.roundingBoundaryNotice) {
                    mutableStateOf(false)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "最新读数 · ${latest.period.timeLabel} · ${latest.clockText}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.heroSubText,
                        textAlign = TextAlign.Center,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                contentDescription = "最新读数 ${latest.formattedValue} ${latest.unit.symbol} ${latest.status.label}"
                            },
                    ) {
                        Text(
                            text = latest.formattedValue,
                            style = KeyReadingTextStyle,
                            color = palette.heroText,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Text(
                            text = latest.unit.symbol,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                            color = palette.heroSubText,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .padding(top = 14.dp),
                        )
                        StatusLabel(
                            kind = latest.status.toStatusKind(),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .padding(top = 2.dp),
                        )
                    }

                    state.heroSubInfo?.let { subInfo ->
                        HeroSubInfoPill(
                            subInfo = subInfo,
                            palette = palette,
                        )
                    }

                    val boundaryNotice = latest.roundingBoundaryNotice
                    if (boundaryNotice != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.comparePillBg)
                                .clickable(role = Role.Button) { showBoundaryExplanation = true }
                                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "换算取整，按原值分级，点击查看原因"
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = palette.heroText,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "换算取整，按原值分级",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.heroText,
                            )
                        }
                    }

                    if (showBoundaryExplanation && boundaryNotice != null) {
                        AlertDialog(
                            onDismissRequest = { showBoundaryExplanation = false },
                            containerColor = LocalBlodyColors.current.card,
                            title = {
                                Text(
                                    text = "换算取整分级说明",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            },
                            text = {
                                Text(
                                    text = boundaryNotice,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = { showBoundaryExplanation = false },
                                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                                ) {
                                    Text("知道了", fontWeight = FontWeight.SemiBold)
                                }
                            },
                        )
                    }
                }
            } else {
                val emptyTitle = if (state.hasAnyHistory) {
                    "今天还没有记录"
                } else {
                    "开始记录你的第一次血糖"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    Text(
                        text = emptyTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                        color = palette.heroText,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onAddRecordClick,
                        shape = RoundedCornerShape(25.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "记录血糖",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSubInfoPill(
    subInfo: HomeHeroSubInfo,
    palette: HomeLakePalette,
) {
    val text = when (subInfo) {
        is HomeHeroSubInfo.YesterdayDiff -> buildAnnotatedString {
            append("较昨日同一时段 ")
            withStyle(SpanStyle(color = palette.heroText, fontWeight = FontWeight.SemiBold)) {
                append(subInfo.signedValueWithUnit)
            }
        }
        is HomeHeroSubInfo.PeriodTarget -> buildAnnotatedString {
            append("时段目标  ")
            withStyle(SpanStyle(color = palette.heroText, fontWeight = FontWeight.Medium)) {
                append(subInfo.rangeWithUnit)
            }
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 13.sp,
            fontFeatureSettings = "tnum",
        ),
        color = palette.heroSubText,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(palette.comparePillBg)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayOverviewCard(
    state: HomeUiState,
    palette: HomeLakePalette,
    onTargetInfoClick: () -> Unit,
    onPointsSelected: (List<HomeRecordItem>) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val cardColor = LocalBlodyColors.current.card

    BlodyCard(contentPadding = BlodySpacing.CardPadding) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "今日数据概览",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "查看时段目标说明",
                        onClick = onTargetInfoClick,
                    )
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 8.dp, height = 14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(palette.targetBand),
                )
                Text(
                    text = "时段目标",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "时段目标说明",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        TodayGlucoseChart(
            points = state.todayPoints,
            unit = state.settings.unit,
            targetBandColor = palette.targetBand,
            gridLineColor = palette.divider,
            lineColor = scheme.primary,
            axisLabelColor = scheme.onSurfaceVariant,
            pointStrokeColor = cardColor,
            onPointsSelected = onPointsSelected,
        )

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = palette.divider, thickness = 1.dp)
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverviewMetricCell(
                label = "均值",
                value = state.averageText,
                suffix = "",
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                color = palette.divider,
                thickness = 1.dp,
                modifier = Modifier.fillMaxHeight(),
            )
            OverviewMetricCell(
                label = "达标率",
                value = state.tirPercent?.toString() ?: "—",
                suffix = if (state.tirPercent != null) "%" else "",
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                color = palette.divider,
                thickness = 1.dp,
                modifier = Modifier.fillMaxHeight(),
            )
            OverviewMetricCell(
                label = "记录",
                value = state.todayCount.toString(),
                suffix = "次",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun OverviewMetricCell(
    label: String,
    value: String,
    suffix: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = buildAnnotatedString {
                append(value)
                if (suffix.isNotEmpty()) {
                    withStyle(
                        SpanStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    ) {
                        append(" $suffix")
                    }
                }
            },
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentRecordsSection(
    records: List<HomeRecordItem>,
    dividerColor: Color,
    onViewAllClick: () -> Unit,
    onRecordClick: (HomeRecordItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "最近记录",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                color = scheme.onBackground,
            )
            if (records.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = onViewAllClick,
                        )
                        .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "查看全部",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        BlodyCard(contentPadding = 0.dp) {
            if (records.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 118.dp)
                        .padding(BlodySpacing.CardPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存后，最近的记录会显示在这里",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = BlodySpacing.CardPadding),
                ) {
                    records.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(color = dividerColor, thickness = 1.dp)
                        }
                        RecentRecordRow(
                            item = item,
                            onClick = { onRecordClick(item) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentRecordRow(
    item: HomeRecordItem,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val statusColors = LocalBlodyColors.current.statusPalette.colorsFor(item.status.toStatusKind())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 65.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(statusColors.dot),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.period.timeLabel,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = scheme.onSurface,
            )
            Text(
                text = item.listTimeText,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            if (item.roundingBoundaryNotice != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "换算取整，按原值分级",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        ),
                    ) {
                        append(item.formattedValue)
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = scheme.onSurfaceVariant,
                        ),
                    ) {
                        append(" ${item.unit.symbol}")
                    }
                },
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            StatusLabel(
                kind = item.status.toStatusKind(),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetInfoBottomSheet(
    state: HomeUiState,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LocalBlodyColors.current.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 22.dp, end = 22.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "时段目标说明",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "浅绿色竖条表示每次测量对应时段的目标范围。\n" +
                    "空腹及餐前等时段（空腹、午餐前、晚餐前、睡前、凌晨）：${state.fastingRangeWithUnit}\n" +
                    "餐后时段（早餐后、午餐后、晚餐后）：${state.postMealRangeWithUnit}\n" +
                    "达标率按今日落入各自时段目标区间的记录数除以总次数计算，四舍五入为整数百分比。\n" +
                    "（读数 ≥ 13.9 mmol/L（约 250 mg/dL）固定判为极高；状态与统计按换算前的原始精度判定，显示值已取整，直接输入 250 mg/dL 换算后不足 13.9 mmol/L，13.9 mmol/L 原值显示 250 时仍为极高。）",
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(25.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text("知道了")
            }
        }
    }
}
