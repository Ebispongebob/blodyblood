package com.blodyblood.app.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.blodyblood.app.ui.components.StatusChip
import com.blodyblood.app.ui.history.RecordDetailSheet
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.CardMetricTextStyle
import com.blodyblood.app.ui.theme.CardShape
import com.blodyblood.app.ui.theme.KeyReadingTextStyle
import com.blodyblood.app.ui.theme.LocalBlodyColors
import kotlinx.coroutines.delay
import java.util.Calendar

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
    val scheme = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val density = LocalDensity.current

    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var showTargetInfoSheet by remember { mutableStateOf(false) }
    var selectedRecords by remember { mutableStateOf<List<HomeRecordItem>>(emptyList()) }

    LaunchedEffect(state.activeMember.id) {
        selectedRecords = emptyList()
        showTargetInfoSheet = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                viewModel.refreshDayWindow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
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
        currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        viewModel.refreshDayWindow()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(scrollState)
            .padding(horizontal = BlodySpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
    ) {
        HomeTopHeader(
            greeting = greetingForHour(currentHour),
            memberName = state.activeMember.name,
            todayCount = state.todayCount,
            postMealTimerStatus = state.postMealTimerStatus,
            hasActivePostMealTimer = state.hasActivePostMealTimer,
            onOpenMemberSwitcher = onOpenMemberSwitcher,
            onCalendarClick = onCalendarClick,
            onReminderClick = onReminderClick,
        )

        LatestReadingGaugeCard(
            state = state,
            onAddRecordClick = onAddRecordClick,
            onClickLatest = { latest -> selectedRecords = listOf(latest) },
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackVertically = maxWidth < 320.dp || density.fontScale >= 1.35f
            if (stackVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing)) {
                    TodayTirCard(
                        tirPercent = state.tirPercent,
                        targetMet = state.tirTargetMet,
                        todayCount = state.todayCount,
                        onClick = { showTargetInfoSheet = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TodayAverageCard(
                        averageText = state.averageText,
                        unitSymbol = state.settings.unit.symbol,
                        stabilityText = state.todayStabilityText,
                        points = state.todayPoints,
                        onClick = { showTargetInfoSheet = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
                ) {
                    TodayTirCard(
                        tirPercent = state.tirPercent,
                        targetMet = state.tirTargetMet,
                        todayCount = state.todayCount,
                        onClick = { showTargetInfoSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    TodayAverageCard(
                        averageText = state.averageText,
                        unitSymbol = state.settings.unit.symbol,
                        stabilityText = state.todayStabilityText,
                        points = state.todayPoints,
                        onClick = { showTargetInfoSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }

        val displayRecords = if (state.todayPoints.isNotEmpty()) {
            state.todayPoints.asReversed()
        } else {
            state.recentRecords
        }
        HomeRecordsSection(
            title = if (state.todayPoints.isNotEmpty()) "今日记录" else "最近记录",
            records = displayRecords,
            onViewAllClick = onViewAllRecordsClick,
            onRecordClick = { record -> selectedRecords = listOf(record) },
        )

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

private fun greetingForHour(hour: Int): String = when (hour) {
    in 5..10 -> "早安"
    in 11..13 -> "中午好"
    in 14..17 -> "下午好"
    else -> "晚上好"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeTopHeader(
    greeting: String,
    memberName: String,
    todayCount: Int,
    postMealTimerStatus: PostMealTimerStatus,
    hasActivePostMealTimer: Boolean,
    onOpenMemberSwitcher: () -> Unit,
    onCalendarClick: () -> Unit,
    onReminderClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = scheme.onSurface,
                maxLines = 1,
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onOpenMemberSwitcher)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$memberName，今天已记录 $todayCount 次，点击切换成员"
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = memberName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "今天已记录 $todayCount 次",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onCalendarClick,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = "日历",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = onReminderClick,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                val reminderDesc = when (postMealTimerStatus) {
                    PostMealTimerStatus.RUNNING -> "提醒，有餐后倒计时进行中"
                    PostMealTimerStatus.DUE -> "提醒，餐后测量时间到了"
                    PostMealTimerStatus.IDLE -> "提醒"
                }
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = reminderDesc,
                        tint = scheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                    if (hasActivePostMealTimer) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(scheme.secondary)
                                .border(1.5.dp, scheme.background, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LatestReadingGaugeCard(
    state: HomeUiState,
    onAddRecordClick: () -> Unit,
    onClickLatest: (HomeRecordItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    val latest = state.todayLatest

    BlodyCard(
        modifier = if (latest != null) {
            Modifier
                .clip(CardShape)
                .clickable(role = Role.Button) { onClickLatest(latest) }
        } else {
            Modifier
        },
        contentPadding = 18.dp,
    ) {
        Text(
            text = "最新读数",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp),
            contentAlignment = Alignment.Center,
        ) {
            val primaryColor = scheme.primary
            val emeraldColor = blody.statusPalette.normal.dot
            val midColor = if (blody.isDark) Color(0xFF38BDF8) else Color(0xFF3B82F6)
            val trackColor = scheme.outlineVariant.copy(alpha = if (blody.isDark) 0.55f else 0.7f)

            Canvas(
                modifier = Modifier
                    .size(width = 236.dp, height = 160.dp)
                    .align(Alignment.TopCenter),
            ) {
                val strokeWidth = 14.dp.toPx()
                val arcSize = Size(
                    width = size.width - strokeWidth,
                    height = size.width - strokeWidth,
                )
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f + 4.dp.toPx())
                val startAngle = 168f
                val sweepAngle = 204f

                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                if (latest != null) {
                    val gradientBrush = Brush.horizontalGradient(
                        colors = listOf(primaryColor, midColor, emeraldColor),
                        startX = topLeft.x,
                        endX = topLeft.x + arcSize.width,
                    )
                    // Soft glow under the arc
                    drawArc(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.22f),
                                midColor.copy(alpha = 0.18f),
                                emeraldColor.copy(alpha = 0.22f),
                            ),
                            startX = topLeft.x,
                            endX = topLeft.x + arcSize.width,
                        ),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth + 10.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        brush = gradientBrush,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }

            if (latest != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "最新读数 ${latest.formattedValue} ${latest.unit.symbol} ${latest.status.label}"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = latest.formattedValue,
                            style = KeyReadingTextStyle,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = latest.unit.symbol,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    StatusChip(
                        kind = latest.status.toStatusKind(),
                        useCheckIconForNormal = true,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (state.hasAnyHistory) "今天还没有记录" else "开始记录你的第一次血糖",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onAddRecordClick,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "记录血糖",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }

        if (latest != null) {
            var showBoundaryExplanation by remember(latest.id, latest.roundingBoundaryNotice) {
                mutableStateOf(false)
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${latest.period.timeLabel} · ${latest.clockText}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                val boundaryNotice = latest.roundingBoundaryNotice
                if (boundaryNotice != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(blody.surfaceVariant)
                            .clickable(role = Role.Button) { showBoundaryExplanation = true }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "换算取整，按原值分级",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                if (showBoundaryExplanation && boundaryNotice != null) {
                    AlertDialog(
                        onDismissRequest = { showBoundaryExplanation = false },
                        containerColor = blody.card,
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
        }
    }
}

@Composable
private fun TodayTirCard(
    tirPercent: Int?,
    targetMet: Boolean,
    todayCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val trackColor = scheme.outlineVariant
    val activeColor = scheme.primary
    val statusText = when {
        tirPercent == null || todayCount == 0 -> "今日暂无记录"
        targetMet -> "目标 >80% · 达标"
        else -> "目标 >80% · 需关注"
    }

    BlodyCard(
        modifier = modifier
            .clip(CardShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentPadding = 14.dp,
    ) {
        Text(
            text = "今日达标率",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tirPercent?.let { "$it%" } ?: "—",
                style = CardMetricTextStyle,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Canvas(modifier = Modifier.size(40.dp)) {
                val stroke = 5.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                if (tirPercent != null && tirPercent > 0) {
                    drawArc(
                        color = activeColor,
                        startAngle = -90f,
                        sweepAngle = (tirPercent.coerceIn(0, 100) / 100f) * 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TodayAverageCard(
    averageText: String,
    unitSymbol: String,
    stabilityText: String,
    points: List<HomeRecordItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val coral = scheme.secondary

    BlodyCard(
        modifier = modifier
            .clip(CardShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentPadding = 14.dp,
    ) {
        Text(
            text = "今日均值 ($unitSymbol)",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = averageText,
                color = scheme.onSurface,
                style = CardMetricTextStyle,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            MiniCoralSparkline(
                values = points.map { it.valueMmol },
                color = coral,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(width = 52.dp, height = 32.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stabilityText,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniCoralSparkline(
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padY = 4.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(1f)

        if (values.size < 2) {
            val midY = h * 0.6f
            drawLine(
                color = color.copy(alpha = 0.35f),
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }

        val minV = values.minOrNull() ?: 0.0
        val maxV = values.maxOrNull() ?: 1.0
        val span = (maxV - minV).coerceAtLeast(0.5)
        val stepX = w / (values.size - 1).coerceAtLeast(1)

        val coords = values.mapIndexed { i, v ->
            val norm = ((v - minV) / span).toFloat().coerceIn(0f, 1f)
            Offset(i * stepX, padY + (1f - norm) * usableH)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 0 until coords.lastIndex) {
                val p0 = coords[i]
                val p1 = coords[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, h)
            lineTo(coords.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = h,
            ),
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(
                width = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
private fun HomeRecordsSection(
    title: String,
    records: List<HomeRecordItem>,
    onViewAllClick: () -> Unit,
    onRecordClick: (HomeRecordItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = scheme.onSurface,
            )
            if (records.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onViewAllClick)
                        .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "查看全部",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (records.isEmpty()) {
            BlodyCard(contentPadding = 20.dp) {
                Text(
                    text = "暂无血糖记录，点击下方 + 号开始记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            records.take(5).forEach { item ->
                HomeRecordAccentCard(
                    item = item,
                    onClick = { onRecordClick(item) },
                )
            }
        }
    }
}

@Composable
private fun HomeRecordAccentCard(
    item: HomeRecordItem,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    val statusKind = item.status.toStatusKind()
    val statusColors = blody.statusPalette.colorsFor(statusKind)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "${item.period.timeLabel} ${item.listTimeText} ${item.formattedValue} ${item.unit.symbol} ${item.status.label}"
            },
        shape = CardShape,
        color = blody.card,
        border = BorderStroke(1.dp, blody.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = if (blody.isDark) 0.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .defaultMinSize(minHeight = 74.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(statusColors.dot),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (LocalDensity.current.fontScale >= 1.25f) {
                            "${item.period.timeLabel}\n${item.listTimeText}"
                        } else {
                            "${item.period.timeLabel} · ${item.listTimeText}"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = scheme.onSurface,
                    )
                    if (item.note.isNotBlank()) {
                        Text(
                            text = item.note.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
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
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                    StatusChip(
                        kind = statusKind,
                        useCheckIconForNormal = true,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetInfoBottomSheet(
    state: HomeUiState,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    val unit = state.settings.unit

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = blody.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "控糖目标区间说明",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                color = scheme.onSurface,
            )
            Text(
                text = "当前成员「${state.activeMember.name}」的参考目标范围：",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            HorizontalDivider(color = scheme.outlineVariant)
            TargetInfoRow(label = "空腹 / 睡前 / 凌晨 / 历史餐前", range = state.fastingRangeWithUnit)
            TargetInfoRow(label = "餐后（含下午和晚上加餐）", range = state.postMealRangeWithUnit)
            TargetInfoRow(
                label = "偏低阈值",
                range = "低于对应时段目标下限",
            )
            TargetInfoRow(
                label = "极高阈值",
                range = "≥ ${formatGlucose(GlucoseThresholds.CRITICAL_MMOL, unit)} ${unit.symbol}",
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text("知道了", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TargetInfoRow(
    label: String,
    range: String,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = range,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = scheme.onSurface,
        )
    }
}
