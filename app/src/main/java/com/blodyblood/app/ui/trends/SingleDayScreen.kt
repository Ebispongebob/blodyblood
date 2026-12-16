package com.blodyblood.app.ui.trends

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.components.StatusLabel
import com.blodyblood.app.ui.history.RecordDetailSheet
import com.blodyblood.app.ui.history.toHistoryStatusKind
import com.blodyblood.app.ui.theme.BlodySpacing

@Composable
fun SingleDayScreen(
    onBack: () -> Unit,
    onEditRecordClick: (Long) -> Unit,
    onRecordDeleted: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: SingleDayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberTrendsPalette()
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var detailRecordId by remember { mutableStateOf<Long?>(null) }
    val detailRecord = remember(detailRecordId, state.recordsDesc) {
        detailRecordId?.let { id -> state.recordsDesc.firstOrNull { it.id == id } }
    }

    LaunchedEffect(state.selectedDate) {
        detailRecordId = null
        scrollState.scrollTo(0)
    }

    LaunchedEffect(detailRecordId, state.recordsDesc) {
        if (detailRecordId != null && state.recordsDesc.none { it.id == detailRecordId }) {
            detailRecordId = null
        }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回趋势分析",
                        tint = palette.ink,
                    )
                }
                Text(
                    text = "单日曲线",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { viewModel.stepDay(-1L) },
                    enabled = state.canGoPrev,
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "前一天",
                        tint = if (state.canGoPrev) palette.ink else palette.secondary.copy(alpha = 0.35f),
                    )
                }
                Text(
                    text = state.headerDateText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { viewModel.stepDay(1L) },
                    enabled = state.canGoNext,
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "后一天",
                        tint = if (state.canGoNext) palette.ink else palette.secondary.copy(alpha = 0.35f),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = BlodySpacing.ScreenHorizontal)
                .padding(top = BlodySpacing.CardSpacing, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
        ) {
            if (state.pointsAsc.isEmpty()) {
                SingleDayEmptyCard(
                    palette = palette,
                    onBack = onBack,
                )
            } else {
                TrendChartCard(
                    points = state.pointsAsc,
                    selectedRecordId = state.selectedRecordId,
                    settings = state.settings,
                    singleDay = true,
                    days = 1,
                    startDate = state.selectedDate,
                    referenceToday = state.timeContext.today,
                    headerTrailingText = "${state.pointsAsc.size} 次测量",
                    avgText = state.avgText ?: "--",
                    tirPercentRounded = state.tirPercentRounded ?: 0,
                    actionLabel = "查看详情",
                    onSelectRecord = viewModel::selectRecord,
                    onActionClick = { point -> detailRecordId = point.id },
                    palette = palette,
                )

                BlodyCard {
                    Text(
                        text = "当日记录",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = palette.ink,
                    )
                    Spacer(Modifier.height(6.dp))
                    state.recordsDesc.forEachIndexed { idx, record ->
                        if (idx > 0) {
                            HorizontalDivider(color = palette.line, thickness = 1.dp)
                        }
                        SingleDayRecordRow(
                            record = record,
                            palette = palette,
                            onClick = { detailRecordId = record.id },
                        )
                    }
                }
            }
        }
    }

    if (detailRecord != null) {
        RecordDetailSheet(
            records = listOf(detailRecord.toRecordListItem()),
            onDismiss = { detailRecordId = null },
            onEdit = { item ->
                detailRecordId = null
                onEditRecordClick(item.id)
            },
            onConfirmDelete = { item ->
                viewModel.deleteRecord(
                    id = item.id,
                    onSuccess = {
                        detailRecordId = null
                        onRecordDeleted()
                    },
                    onError = onShowMessage,
                )
            },
            deleting = state.deleting,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingleDayRecordRow(
    record: TrendPoint,
    palette: TrendsPalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "${record.clockText} · ${record.period.timeLabel}",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.ink,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = record.formattedValue,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.ink,
                )
                StatusLabel(kind = record.status.toHistoryStatusKind())
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "查看详情",
                    tint = palette.secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (record.trimmedNote.isNotEmpty()) {
            Text(
                text = record.trimmedNote,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
                color = palette.secondary,
            )
        }
    }
}

@Composable
private fun SingleDayEmptyCard(
    palette: TrendsPalette,
    onBack: () -> Unit,
) {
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
                text = "当天没有记录",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "可切换到其他日期",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = palette.secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onBack,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.teal,
                    contentColor = palette.onTeal,
                ),
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = "返回趋势",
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
