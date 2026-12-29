package com.blodyblood.app.ui.reminders

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.model.RepeatMask
import com.blodyblood.app.reminder.ReminderPermissionHelper
import com.blodyblood.app.reminder.ReminderTimeCalculator
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.CardShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderEditorScreen(
    onBack: () -> Unit,
    onCompleted: (String) -> Unit,
    viewModel: ReminderEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberReminderPalette()
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPeriodMenu by remember { mutableStateOf(false) }
    var showNotificationRationale by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissionStatus()
        viewModel.save()
    }

    LaunchedEffect(state.completedMessage) {
        val message = state.completedMessage ?: return@LaunchedEffect
        onCompleted(message)
    }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeErrorMessage()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestBack: () -> Unit = {
        when {
            state.saving || state.deleting || state.completedMessage != null -> Unit
            state.hasUnsavedChanges -> showDiscardDialog = true
            else -> onBack()
        }
    }
    BackHandler { requestBack() }

    val triggerSave: () -> Unit = {
        focusManager.clearFocus()
        if (viewModel.validateForm()) {
            val needAskNotif = state.enabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !state.permissionStatus.runtimeNotificationGranted &&
                !state.notificationPermissionRequested
            if (needAskNotif) {
                showNotificationRationale = true
            } else {
                viewModel.save()
            }
        }
    }

    val openTimePicker = {
        TimePickerDialog(
            context,
            { _, hour, minute -> viewModel.onTimeSelected(hour, minute) },
            state.hour,
            state.minute,
            true,
        ).show()
    }

    Scaffold(
        containerColor = palette.pageBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(palette.skyTop, palette.pageBackground),
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = requestBack,
                    modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.primaryText,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = if (state.isEditMode) "编辑提醒" else "添加提醒",
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 21.sp),
                        color = palette.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${state.memberName} 的提醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = palette.cardBg,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                ) {
                    HorizontalDivider(color = palette.divider, thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 12.dp),
                    ) {
                        Button(
                            onClick = triggerSave,
                            enabled = state.isInteractive,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                        ) {
                            Text(
                                text = if (state.saving) "保存中…" else "保存提醒",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (state.loadFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(BlodySpacing.ScreenHorizontal),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "未找到该条提醒",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.secondaryText,
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(
                    start = BlodySpacing.ScreenHorizontal,
                    end = BlodySpacing.ScreenHorizontal,
                    top = 6.dp,
                    bottom = 20.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
        ) {
            val clockText = ReminderTimeCalculator.formatClock(state.hour, state.minute)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .clickable(
                        enabled = state.isInteractive,
                        role = Role.Button,
                        onClickLabel = "修改提醒时间",
                        onClick = openTimePicker,
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = "提醒时间 $clockText，点击修改"
                    },
                shape = CardShape,
                color = palette.timeCardBg,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "提醒时间",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.primaryText,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = clockText,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 36.sp,
                                lineHeight = 44.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = palette.primaryText,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            BlodyCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "提醒类型",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.primaryText,
                    )

                    val typeChoices = listOf(
                        ReminderType.GLUCOSE_TEST to "测糖",
                        ReminderType.MEDICATION to "用药",
                        ReminderType.INSULIN to "胰岛素",
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        typeChoices.forEach { (type, label) ->
                            val selected = state.type == type
                            val shape = RoundedCornerShape(14.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f, fill = true)
                                    .defaultMinSize(minWidth = 84.dp, minHeight = BlodySpacing.MinTouchTarget)
                                    .clip(shape)
                                    .background(if (selected) palette.pillSelectedBg else palette.pillUnselectedBg)
                                    .then(
                                        if (selected) {
                                            Modifier.border(1.5.dp, palette.pillSelectedBorder, shape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .selectable(
                                        selected = selected,
                                        enabled = state.isInteractive,
                                        role = Role.RadioButton,
                                        onClick = { viewModel.onTypeSelected(type) },
                                    )
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (selected) palette.pillSelectedText else palette.primaryText,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (state.type == ReminderType.GLUCOSE_TEST) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "测量时段",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                color = palette.primaryText,
                            )
                            Box(modifier = Modifier.fillMaxWidth()) {
                                val shape = RoundedCornerShape(12.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                                        .clip(shape)
                                        .background(palette.fieldBg)
                                        .border(
                                            width = 1.dp,
                                            color = if (state.periodError != null) palette.dangerText else palette.fieldBorder,
                                            shape = shape,
                                        )
                                        .clickable(
                                            enabled = state.isInteractive,
                                            role = Role.DropdownList,
                                            onClick = { showPeriodMenu = true },
                                        )
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = state.period?.timeLabel ?: "请选择测量时段",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (state.period != null) palette.primaryText else palette.secondaryText,
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = palette.secondaryText,
                                    )
                                }
                                DropdownMenu(
                                    expanded = showPeriodMenu,
                                    onDismissRequest = { showPeriodMenu = false },
                                ) {
                                    Period.optionsFor(state.initialPeriod).forEach { period ->
                                        DropdownMenuItem(
                                            text = { Text(period.timeLabel) },
                                            onClick = {
                                                showPeriodMenu = false
                                                viewModel.onPeriodSelected(period)
                                            },
                                        )
                                    }
                                }
                            }
                            state.periodError?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.dangerText,
                                )
                            }
                        }
                    } else {
                        EditorTextField(
                            label = "药品名称",
                            value = state.medicineName,
                            placeholder = "填写名称",
                            errorText = state.medicineNameError,
                            enabled = state.isInteractive,
                            palette = palette,
                            onValueChange = viewModel::onMedicineNameChange,
                        )
                        EditorTextField(
                            label = "剂量（选填）",
                            value = state.dose,
                            placeholder = "按原处方填写，含单位",
                            errorText = null,
                            enabled = state.isInteractive,
                            palette = palette,
                            onValueChange = viewModel::onDoseChange,
                        )
                    }

                    EditorTextField(
                        label = "提醒名称（选填）",
                        value = state.title,
                        placeholder = "默认使用时段或提醒类型",
                        errorText = null,
                        enabled = state.isInteractive,
                        palette = palette,
                        onValueChange = viewModel::onTitleChange,
                    )
                }
            }

            BlodyCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "重复",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryText,
                        )
                        Text(
                            text = RepeatMask.formatLabel(state.repeatMask),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                        )
                    }

                    WeekdaySelectorGrid(
                        repeatMask = state.repeatMask,
                        enabled = state.isInteractive,
                        palette = palette,
                        onToggleDay = viewModel::onToggleDay,
                    )

                    state.repeatError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.dangerText,
                        )
                    }
                }
            }

            BlodyCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EditorSwitchRow(
                        label = "铃声",
                        checked = state.soundEnabled,
                        enabled = state.isInteractive,
                        palette = palette,
                        onCheckedChange = viewModel::onSoundToggle,
                    )
                    EditorSwitchRow(
                        label = "振动",
                        checked = state.vibrateEnabled,
                        enabled = state.isInteractive,
                        palette = palette,
                        onCheckedChange = viewModel::onVibrateToggle,
                    )
                    EditorSwitchRow(
                        label = "启用提醒",
                        checked = state.enabled,
                        enabled = state.isInteractive,
                        palette = palette,
                        onCheckedChange = viewModel::onEnabledToggle,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "实际提示方式以系统通知设置为准。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                    )
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    ReminderPermissionHelper.notificationSettingsIntent(context),
                                )
                            }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "打开系统通知设置",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.primary,
                        )
                    }
                }
            }

            if (state.isEditMode) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(
                        onClick = { showDeleteDialog = true },
                        enabled = state.isInteractive,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = if (state.deleting) "删除中…" else "删除提醒",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.dangerText,
                        )
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(if (state.isEditMode) "放弃本次修改？" else "放弃本次添加？") },
            text = { Text(if (state.isEditMode) "已修改的内容不会保存。" else "已填写的内容不会保存。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                ) {
                    Text(if (state.isEditMode) "放弃修改" else "放弃")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("继续编辑")
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除这条提醒？") },
            text = { Text("删除后将取消后续调度，且无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                ) {
                    Text("删除", color = palette.dangerText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    if (showNotificationRationale) {
        AlertDialog(
            onDismissRequest = {
                showNotificationRationale = false
                viewModel.markNotificationPermissionRequested()
                viewModel.save()
            },
            title = { Text("开启通知提醒") },
            text = { Text("为了在到点时提醒你，需要开启通知权限。即使拒绝，仍会保存这条提醒。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationRationale = false
                        viewModel.markNotificationPermissionRequested()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.save()
                        }
                    },
                ) {
                    Text("继续")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotificationRationale = false
                        viewModel.markNotificationPermissionRequested()
                        viewModel.save()
                    },
                ) {
                    Text("暂不开启")
                }
            },
        )
    }
}

@Composable
private fun EditorTextField(
    label: String,
    value: String,
    placeholder: String,
    errorText: String?,
    enabled: Boolean,
    palette: ReminderPalette,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            color = palette.primaryText,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = true,
            isError = errorText != null,
            placeholder = { Text(placeholder) },
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.pillSelectedBorder,
                unfocusedBorderColor = palette.fieldBorder,
                errorBorderColor = palette.dangerText,
                focusedContainerColor = palette.fieldBg,
                unfocusedContainerColor = palette.fieldBg,
                focusedTextColor = palette.primaryText,
                unfocusedTextColor = palette.primaryText,
                focusedPlaceholderColor = palette.secondaryText,
                unfocusedPlaceholderColor = palette.secondaryText,
            ),
        )
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.dangerText,
            )
        }
    }
}

@Composable
private fun WeekdaySelectorGrid(
    repeatMask: Int,
    enabled: Boolean,
    palette: ReminderPalette,
    onToggleDay: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 310.dp || fontScale >= 1.3f) 4 else 7
        val indices = RepeatMask.ALL_BITS.indices.toList()

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            indices.chunked(columns).forEach { rowIndices ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rowIndices.forEach { idx ->
                        val bit = RepeatMask.ALL_BITS[idx]
                        val dayLabel = RepeatMask.SHORT_LABELS[idx]
                        val selected = (repeatMask and bit) != 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                                .toggleable(
                                    value = selected,
                                    enabled = enabled,
                                    role = Role.Checkbox,
                                    onValueChange = { onToggleDay(bit) },
                                )
                                .semantics {
                                    contentDescription = "周$dayLabel"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) scheme.primary else palette.pillUnselectedBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = if (selected) scheme.onPrimary else palette.secondaryText,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    repeat(columns - rowIndices.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    palette: ReminderPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = palette.primaryText,
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = scheme.onPrimary,
                checkedTrackColor = scheme.primary,
            ),
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = if (checked) "已开启" else "已关闭"
            },
        )
    }
}
