package com.blodyblood.app.ui.export

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.export.ExportDateFormats
import com.blodyblood.app.export.ExportFormat
import com.blodyblood.app.export.ExportPresetRange
import com.blodyblood.app.export.ExportReportSnapshot
import com.blodyblood.app.export.validateCustomDateRange
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.trends.TrendsPalette
import com.blodyblood.app.ui.trends.rememberTrendsPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportReportScreen(
    onBack: () -> Unit,
    onAddRecordClick: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: ExportReportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberTrendsPalette()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    var showCustomDateSheet by remember { mutableStateOf(false) }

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

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportReportSnapshot.MIME_PDF),
    ) { uri ->
        if (uri != null) {
            viewModel.saveActiveArtifactToUri(
                targetUri = uri,
                onSuccess = { onShowMessage("已保存到文件") },
                onError = onShowMessage,
            )
        }
    }
    val createXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportReportSnapshot.MIME_XLSX),
    ) { uri ->
        if (uri != null) {
            viewModel.saveActiveArtifactToUri(
                targetUri = uri,
                onSuccess = { onShowMessage("已保存到文件") },
                onError = onShowMessage,
            )
        }
    }

    val handleBack: () -> Unit = {
        if (state.step == ExportStep.PREVIEW) {
            viewModel.backToConfig()
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    val title = when (state.step) {
        ExportStep.CONFIG -> "导出复诊报告"
        ExportStep.PREVIEW -> when (state.activeArtifact?.snapshot?.format ?: state.format) {
            ExportFormat.PDF -> "报告预览"
            ExportFormat.EXCEL -> "表格预览"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.skyTop, palette.pageBackground),
                    ),
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .defaultMinSize(minHeight = 60.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = handleBack,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.ink,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "成员：${state.activeMember.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.teal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.step == ExportStep.PREVIEW && state.activeArtifact != null) {
                IconButton(
                    onClick = {
                        val artifact = state.activeArtifact ?: return@IconButton
                        try {
                            val chooser = viewModel.fileManager.buildShareChooserIntent(artifact)
                            context.startActivity(chooser)
                        } catch (_: ActivityNotFoundException) {
                            onShowMessage("未找到可分享的应用")
                        } catch (_: Exception) {
                            onShowMessage("无法打开系统分享，请重试")
                        }
                    },
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.IosShare,
                        contentDescription = "分享",
                        tint = palette.teal,
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val isCompactLayout = maxWidth < 340.dp || density.fontScale >= 1.3f
            val isNarrowAndBig = maxWidth < 340.dp && density.fontScale >= 1.3f

            if (state.step == ExportStep.CONFIG) {
                ConfigContent(
                    state = state,
                    palette = palette,
                    isCompactLayout = isCompactLayout,
                    isNarrowAndBig = isNarrowAndBig,
                    onSelectPreset = viewModel::selectPreset,
                    onOpenCustomDate = { showCustomDateSheet = true },
                    onSelectFormat = viewModel::selectFormat,
                    onToggleNotes = viewModel::setIncludeNotesAndTags,
                    onRetryLoad = viewModel::retryLoad,
                    onRetryGenerate = viewModel::generateAndPreview,
                    onAddRecordClick = onAddRecordClick,
                )
            } else {
                val artifact = state.activeArtifact
                if (artifact != null) {
                    PreviewContent(
                        artifact = artifact,
                        palette = palette,
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .border(0.dp, Color.Transparent),
        ) {
            val stackBottomButtons = maxWidth < 340.dp || density.fontScale >= 1.3f
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                HorizontalDivider(color = palette.line, thickness = 1.dp)
                if (state.step == ExportStep.CONFIG) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 12.dp),
                    ) {
                        Button(
                            onClick = viewModel::generateAndPreview,
                            enabled = state.canGenerate,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.teal,
                                contentColor = palette.onTeal,
                                disabledContainerColor = palette.teal.copy(alpha = 0.35f),
                                disabledContentColor = palette.onTeal.copy(alpha = 0.85f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                        ) {
                            if (state.generating) {
                                CircularProgressIndicator(
                                    color = palette.onTeal,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "正在生成…",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            } else {
                                Text(
                                    text = if (state.format == ExportFormat.PDF) "预览报告" else "预览表格",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    val artifact = state.activeArtifact
                    val isPdf = (artifact?.snapshot?.format ?: state.format) == ExportFormat.PDF
                    val onSaveClick: () -> Unit = {
                        val current = state.activeArtifact
                        if (current != null && !state.savingToFile) {
                            try {
                                when (current.snapshot.format) {
                                    ExportFormat.PDF -> createPdfLauncher.launch(current.snapshot.fileName)
                                    ExportFormat.EXCEL -> createXlsxLauncher.launch(current.snapshot.fileName)
                                }
                            } catch (_: ActivityNotFoundException) {
                                onShowMessage("当前设备不支持文件保存选择器")
                            }
                        }
                    }
                    val onPrintClick: () -> Unit = {
                        val current = state.activeArtifact
                        if (current != null && current.snapshot.format == ExportFormat.PDF) {
                            try {
                                viewModel.fileManager.startPdfPrint(context, current)
                            } catch (e: Exception) {
                                onShowMessage(e.message ?: "无法打开系统打印，请重试")
                            }
                        }
                    }

                    if (isPdf && stackBottomButtons) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SoftActionButton(
                                icon = Icons.Outlined.Print,
                                label = "打印",
                                palette = palette,
                                onClick = onPrintClick,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            PrimaryActionButton(
                                icon = Icons.Outlined.Download,
                                label = if (state.savingToFile) "正在保存…" else "保存到文件",
                                enabled = !state.savingToFile,
                                palette = palette,
                                onClick = onSaveClick,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isPdf) {
                                SoftActionButton(
                                    icon = Icons.Outlined.Print,
                                    label = "打印",
                                    palette = palette,
                                    onClick = onPrintClick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            PrimaryActionButton(
                                icon = Icons.Outlined.Download,
                                label = if (state.savingToFile) "正在保存…" else "保存到文件",
                                enabled = !state.savingToFile,
                                palette = palette,
                                onClick = onSaveClick,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomDateSheet) {
        CustomDateRangeBottomSheet(
            initialStart = state.startDate,
            initialEnd = state.endDate,
            today = state.timeContext.today,
            palette = palette,
            onDismiss = { showCustomDateSheet = false },
            onApply = { start, end ->
                val error = viewModel.applyCustomDateRange(start, end)
                if (error == null) {
                    showCustomDateSheet = false
                }
                error
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfigContent(
    state: ExportReportUiState,
    palette: TrendsPalette,
    isCompactLayout: Boolean,
    isNarrowAndBig: Boolean,
    onSelectPreset: (ExportPresetRange) -> Unit,
    onOpenCustomDate: () -> Unit,
    onSelectFormat: (ExportFormat) -> Unit,
    onToggleNotes: (Boolean) -> Unit,
    onRetryLoad: () -> Unit,
    onRetryGenerate: () -> Unit,
    onAddRecordClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = BlodySpacing.ScreenHorizontal)
            .padding(top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
    ) {
        BlodyCard {
            Text(
                text = "报告周期",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
            Spacer(Modifier.height(12.dp))

            PeriodPresetSelector(
                selected = state.selectedPreset,
                twoByTwo = isCompactLayout,
                palette = palette,
                onSelect = onSelectPreset,
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onOpenCustomDate)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isNarrowAndBig) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = palette.teal,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Text(
                    text = state.dateRangeText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.teal,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "自定义日期",
                    tint = palette.teal,
                    modifier = Modifier.size(20.dp),
                )
            }

            TextButton(
                onClick = onOpenCustomDate,
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = "自定义日期",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = palette.teal,
                )
            }

            Spacer(Modifier.height(4.dp))

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(palette.pad)
                            .padding(14.dp),
                    ) {
                        Text(
                            text = "正在读取记录…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondary,
                        )
                    }
                }
                state.loadError != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(palette.pad)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.loadError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onRetryLoad,
                            modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                        ) {
                            Text("重试", color = palette.teal, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                state.recordCount > 0 -> {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(palette.pad)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.ink,
                                    ),
                                ) {
                                    append("${state.recordedDaysCount}")
                                }
                                withStyle(
                                    SpanStyle(
                                        fontSize = 14.sp,
                                        color = palette.ink,
                                    ),
                                ) {
                                    append(" 天有记录")
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.ink,
                                    ),
                                ) {
                                    append("${state.recordCount}")
                                }
                                withStyle(
                                    SpanStyle(
                                        fontSize = 14.sp,
                                        color = palette.ink,
                                    ),
                                ) {
                                    append(" 次测量")
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                !state.hasAnyVisibleRecord -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = palette.teal,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "还没有血糖记录",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.ink,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "先记录血糖数据，再生成复诊报告",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondary,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(
                            onClick = onAddRecordClick,
                            modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                        ) {
                            Text(
                                text = "去记录血糖",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.teal,
                            )
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = palette.teal,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "这段时间没有记录",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.ink,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "请调整报告周期或补记血糖",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondary,
                            textAlign = TextAlign.Center,
                        )
                        when (state.selectedPreset) {
                            ExportPresetRange.DAYS_7, ExportPresetRange.DAYS_14 -> {
                                TextButton(
                                    onClick = { onSelectPreset(ExportPresetRange.DAYS_30) },
                                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                                ) {
                                    Text("查看近 30 天", color = palette.teal, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            ExportPresetRange.DAYS_30 -> {
                                TextButton(
                                    onClick = { onSelectPreset(ExportPresetRange.DAYS_90) },
                                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                                ) {
                                    Text("查看近 90 天", color = palette.teal, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            ExportPresetRange.DAYS_90, null -> {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    TextButton(
                                        onClick = onOpenCustomDate,
                                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                                    ) {
                                        Text("调整日期", color = palette.teal, fontWeight = FontWeight.SemiBold)
                                    }
                                    TextButton(
                                        onClick = onAddRecordClick,
                                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                                    ) {
                                        Text("去补记血糖", color = palette.teal, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        BlodyCard {
            Text(
                text = "文件格式",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
            Spacer(Modifier.height(12.dp))
            if (isCompactLayout) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormatOptionCard(
                        icon = Icons.Outlined.Description,
                        label = ExportFormat.PDF.label,
                        selected = state.format == ExportFormat.PDF,
                        palette = palette,
                        onClick = { onSelectFormat(ExportFormat.PDF) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FormatOptionCard(
                        icon = Icons.Outlined.TableChart,
                        label = ExportFormat.EXCEL.label,
                        selected = state.format == ExportFormat.EXCEL,
                        palette = palette,
                        onClick = { onSelectFormat(ExportFormat.EXCEL) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FormatOptionCard(
                        icon = Icons.Outlined.Description,
                        label = ExportFormat.PDF.label,
                        selected = state.format == ExportFormat.PDF,
                        palette = palette,
                        onClick = { onSelectFormat(ExportFormat.PDF) },
                        modifier = Modifier.weight(1f),
                    )
                    FormatOptionCard(
                        icon = Icons.Outlined.TableChart,
                        label = ExportFormat.EXCEL.label,
                        selected = state.format == ExportFormat.EXCEL,
                        palette = palette,
                        onClick = { onSelectFormat(ExportFormat.EXCEL) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (state.format == ExportFormat.PDF) {
                    "含指标汇总、趋势图和分时段血糖表，适合打印。"
                } else {
                    "含指标汇总和逐条测量明细，可在 Excel 中筛选。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
            )
        }

        BlodyCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .clickable(role = Role.Switch) { onToggleNotes(!state.includeNotesAndTags) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "包含备注和关联事件",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = palette.ink,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                )
                Switch(
                    checked = state.includeNotesAndTags,
                    onCheckedChange = onToggleNotes,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onTeal,
                        checkedTrackColor = palette.teal,
                        uncheckedThumbColor = palette.card,
                        uncheckedTrackColor = palette.line,
                        uncheckedBorderColor = palette.line,
                    ),
                )
            }
            Text(
                text = if (state.includeNotesAndTags) {
                    "将包含备注及饮食、用药、运动信息。"
                } else {
                    "仅导出测量数据和统计结果。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
            )
        }

        if (state.generationError != null) {
            BlodyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.generationError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRetryGenerate,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text("重试", color = palette.teal, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        PrivacyNoticeRow(
            text = "报告在本机生成。分享前请确认接收人。",
            palette = palette,
        )
    }
}

@Composable
private fun PeriodPresetSelector(
    selected: ExportPresetRange?,
    twoByTwo: Boolean,
    palette: TrendsPalette,
    onSelect: (ExportPresetRange) -> Unit,
) {
    val entries = ExportPresetRange.entries
    if (twoByTwo) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.pad)
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PresetPillButton(entries[0], selected == entries[0], palette, { onSelect(entries[0]) }, Modifier.weight(1f))
                PresetPillButton(entries[1], selected == entries[1], palette, { onSelect(entries[1]) }, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PresetPillButton(entries[2], selected == entries[2], palette, { onSelect(entries[2]) }, Modifier.weight(1f))
                PresetPillButton(entries[3], selected == entries[3], palette, { onSelect(entries[3]) }, Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(palette.pad)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            entries.forEach { preset ->
                PresetPillButton(
                    preset = preset,
                    isSelected = selected == preset,
                    palette = palette,
                    onClick = { onSelect(preset) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PresetPillButton(
    preset: ExportPresetRange,
    isSelected: Boolean,
    palette: TrendsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(RoundedCornerShape(28.dp))
            .background(if (isSelected) palette.teal else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (isSelected) palette.onTeal else palette.secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun FormatOptionCard(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    palette: TrendsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (selected) palette.active else palette.card
    val borderColor = if (selected) palette.teal else palette.line
    val contentColor = if (selected) palette.teal else palette.ink

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(15.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(15.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = contentColor,
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .border(
                        width = if (selected) 5.dp else 1.5.dp,
                        color = if (selected) palette.teal else palette.secondary,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun PreviewContent(
    artifact: com.blodyblood.app.export.GeneratedExportArtifact,
    palette: TrendsPalette,
) {
    val snapshot = artifact.snapshot
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = BlodySpacing.ScreenHorizontal)
            .padding(top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = snapshot.dateRangeText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = palette.secondary,
            )
            Text(
                text = "${snapshot.totalCount} 次",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = palette.secondary,
            )
        }

        if (snapshot.format == ExportFormat.PDF) {
            PdfFilePreviewSection(
                pdfFile = artifact.file,
                generationId = artifact.generationId,
                palette = palette,
            )
        } else {
            ExcelSnapshotPreviewSection(
                snapshot = snapshot,
                palette = palette,
            )
        }

        PrivacyNoticeRow(
            text = if (snapshot.includeNotesAndTags) {
                "包含备注和关联事件。分享前请确认接收人。"
            } else {
                "未包含备注和关联事件。分享前请确认接收人。"
            },
            palette = palette,
        )
    }
}

@Composable
private fun ExcelSnapshotPreviewSection(
    snapshot: ExportReportSnapshot,
    palette: TrendsPalette,
) {
    BlodyCard {
        Text(
            text = "指标汇总",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = palette.ink,
        )
        Spacer(Modifier.height(10.dp))

        SummaryKeyValueRow("血糖单位", snapshot.unit.symbol, palette)
        SummaryKeyValueRow("空腹 / 餐后目标", "${snapshot.fastingTargetText} · ${snapshot.postMealTargetText}", palette)
        SummaryKeyValueRow("生成时间", snapshot.generatedAtText, palette)
        SummaryKeyValueRow("平均血糖", "${snapshot.formattedAvg} ${snapshot.unit.symbol}（${snapshot.stabilityText}）", palette)
        val tirNote = if (snapshot.tirTargetMet) "达到 >80%" else "未达 >80%"
        SummaryKeyValueRow(
            "达标率",
            "${snapshot.tirPercentRounded}%（${snapshot.inRangeCount}/${snapshot.totalCount} 次，$tirNote）",
            palette,
        )
        val ehbaValue = if (snapshot.eHbA1cHint.isNotEmpty()) {
            "${snapshot.formattedEhba1c}（${snapshot.eHbA1cHint}）"
        } else {
            snapshot.formattedEhba1c
        }
        SummaryKeyValueRow("预估糖化", ehbaValue, palette)
        SummaryKeyValueRow(
            "波动范围 / SD",
            "${snapshot.formattedRange} ${snapshot.unit.symbol} · SD ${snapshot.formattedStdDev}",
            palette,
        )
        val periodSummary = snapshot.periodMeans.joinToString(" · ") { mean ->
            val v = mean.formattedAvg?.let { "$it ${snapshot.unit.symbol}" } ?: "无记录"
            "${mean.label} $v"
        }
        SummaryKeyValueRow("时段均值（餐后含加餐）", periodSummary, palette)

        Spacer(Modifier.height(6.dp))
        Text(
            text = ExportReportSnapshot.DISCLAIMER_COMBINED,
            style = MaterialTheme.typography.labelSmall,
            color = palette.secondary,
        )
    }

    val previewRows = remember(snapshot) { snapshot.recordsAsc.take(10) }
    BlodyCard {
        Text(
            text = "测量明细",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = palette.ink,
        )
        Spacer(Modifier.height(6.dp))
        val countHint = if (snapshot.totalCount > 10) {
            "前 10 条，共 ${snapshot.totalCount} 条（导出文件含全部记录）。左右滑动可查看各列。"
        } else {
            "共 ${snapshot.totalCount} 条。左右滑动可查看各列。"
        }
        Text(
            text = countHint,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondary,
        )
        Spacer(Modifier.height(12.dp))

        val columns = remember(snapshot.unit, snapshot.includeNotesAndTags) {
            buildList {
                add("日期" to 96.dp)
                add("时间" to 64.dp)
                add("时段" to 72.dp)
                add("血糖 (${snapshot.unit.symbol})" to 112.dp)
                add("状态" to 64.dp)
                if (snapshot.includeNotesAndTags) {
                    add("饮食" to 120.dp)
                    add("用药" to 120.dp)
                    add("运动" to 120.dp)
                    add("备注" to 180.dp)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .background(palette.active)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                columns.forEach { (title, width) ->
                    ExcelTableCell(
                        text = title,
                        width = width,
                        color = palette.teal,
                        bold = true,
                    )
                }
            }
            HorizontalDivider(color = palette.line, thickness = 1.dp)

            previewRows.forEach { item ->
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExcelTableCell(item.dateText, columns[0].second, palette.ink)
                    ExcelTableCell(item.timeText, columns[1].second, palette.ink)
                    ExcelTableCell(item.period.timeLabel, columns[2].second, palette.ink)
                    ExcelTableCell(item.formattedValue, columns[3].second, palette.ink, bold = true)
                    ExcelTableCell(item.status.label, columns[4].second, palette.ink)
                    if (snapshot.includeNotesAndTags) {
                        ExcelTableCell(item.diet.ifEmpty { "—" }, columns[5].second, palette.secondary)
                        ExcelTableCell(item.medication.ifEmpty { "—" }, columns[6].second, palette.secondary)
                        ExcelTableCell(item.exercise.ifEmpty { "—" }, columns[7].second, palette.secondary)
                        ExcelTableCell(item.note.ifEmpty { "—" }, columns[8].second, palette.secondary)
                    }
                }
                HorizontalDivider(color = palette.line, thickness = 0.7.dp)
            }
        }
    }
}

@Composable
private fun SummaryKeyValueRow(
    label: String,
    value: String,
    palette: TrendsPalette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Text(
            text = "$label：$value",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFeatureSettings = "tnum",
            ),
            color = palette.ink,
        )
    }
}

@Composable
private fun ExcelTableCell(
    text: String,
    width: Dp,
    color: Color,
    bold: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            fontFeatureSettings = "tnum",
        ),
        color = color,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 6.dp),
    )
}

@Composable
private fun PrivacyNoticeRow(
    text: String,
    palette: TrendsPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = palette.secondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondary,
        )
    }
}

@Composable
private fun SoftActionButton(
    icon: ImageVector,
    label: String,
    palette: TrendsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.active,
            contentColor = palette.teal,
        ),
        modifier = modifier.defaultMinSize(minHeight = 50.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun PrimaryActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    palette: TrendsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.teal,
            contentColor = palette.onTeal,
            disabledContainerColor = palette.teal.copy(alpha = 0.35f),
            disabledContentColor = palette.onTeal.copy(alpha = 0.85f),
        ),
        modifier = modifier.defaultMinSize(minHeight = 50.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateRangeBottomSheet(
    initialStart: LocalDate,
    initialEnd: LocalDate,
    today: LocalDate,
    palette: TrendsPalette,
    onDismiss: () -> Unit,
    onApply: (LocalDate, LocalDate) -> String?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftStart by remember(initialStart) { mutableStateOf(initialStart) }
    var draftEnd by remember(initialEnd) { mutableStateOf(initialEnd) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    val density = LocalDensity.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            val stackButtons = maxWidth < 300.dp || density.fontScale >= 1.3f
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "自定义日期",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
                Text(
                    text = "含开始和结束日期，最长 ${ExportReportSnapshot.MAX_RANGE_DAYS} 天",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )

                DateFieldBox(
                    label = "开始日期",
                    date = draftStart,
                    palette = palette,
                    onClick = { pickingStart = true },
                )

                DateFieldBox(
                    label = "结束日期",
                    date = draftEnd,
                    palette = palette,
                    onClick = { pickingStart = false },
                )

                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(4.dp))

                val handleApply: () -> Unit = {
                    val localErr = validateCustomDateRange(draftStart, draftEnd, today)
                    if (localErr != null) {
                        validationError = localErr
                    } else {
                        val applyErr = onApply(draftStart, draftEnd)
                        if (applyErr != null) {
                            validationError = applyErr
                        }
                    }
                }

                if (stackButtons) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = handleApply,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.teal,
                                contentColor = palette.onTeal,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                        ) {
                            Text("应用", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.active,
                                contentColor = palette.teal,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                        ) {
                            Text("取消", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.active,
                                contentColor = palette.teal,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp),
                        ) {
                            Text("取消", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = handleApply,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.teal,
                                contentColor = palette.onTeal,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp),
                        ) {
                            Text("应用", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    val activeTarget = pickingStart
    if (activeTarget != null) {
        val currentDate = if (activeTarget) draftStart else draftEnd
        val todayUtcMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayUtcMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingStart = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = pickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val picked = Instant.ofEpochMilli(selectedMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            if (activeTarget) {
                                draftStart = picked
                            } else {
                                draftEnd = picked
                            }
                            validationError = validateCustomDateRange(draftStart, draftEnd, today)
                        }
                        pickingStart = null
                    },
                ) {
                    Text("确定", color = palette.teal)
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = null }) {
                    Text("取消", color = palette.secondary)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun DateFieldBox(
    label: String,
    date: LocalDate,
    palette: TrendsPalette,
    onClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.ink,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.pad)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = date.format(ExportDateFormats.SLASH_FULL),
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                color = palette.ink,
            )
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = "选择$label",
                tint = palette.ink,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
