package com.blodyblood.app.ui.reminders

import androidx.compose.material3.FilterChip
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.selection.toggleable
import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.model.RepeatMask
import com.blodyblood.app.data.repository.POST_MEAL_PERIODS
import com.blodyblood.app.data.repository.POST_MEAL_DURATION_MILLIS
import com.blodyblood.app.data.repository.PostMealTimerState
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.reminder.ReminderPermissionHelper
import com.blodyblood.app.reminder.ReminderPermissionStatus
import com.blodyblood.app.reminder.ReminderTimeCalculator
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.CardShape
import kotlinx.coroutines.delay
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onCreateReminder: () -> Unit,
    onEditReminder: (Long) -> Unit,
    onOpenAddRecord: (Period, Long, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberReminderPalette()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showMealPicker by remember { mutableStateOf(false) }
    var showCancelConfirm by remember(state.timerState.instanceId) { mutableStateOf(false) }
    var showPermissionSheet by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showNotificationRationale by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissionsAndSync()
        val action = pendingNotificationAction
        pendingNotificationAction = null
        action?.invoke()
    }

    val runWithNotificationPermissionCheck: (() -> Unit) -> Unit = { action ->
        val perm = state.permissionStatus
        val shouldRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !perm.runtimeNotificationGranted &&
            !state.notificationPermissionRequested
        if (shouldRequest) {
            pendingNotificationAction = action
            showNotificationRationale = true
        } else {
            action()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var tickCounter by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.timerState.status, state.timerState.instanceId) {
        if (state.timerState.status != PostMealTimerStatus.RUNNING) return@LaunchedEffect
        val bootCount = viewModel.currentBootCount()
        while (true) {
            val remaining = state.timerState.remainingMillis(
                nowWallMillis = System.currentTimeMillis(),
                nowElapsedRealtime = SystemClock.elapsedRealtime(),
                currentBootCount = bootCount,
            )
            tickCounter++
            if (remaining <= 0L) {
                viewModel.checkTimerDueIfNeeded()
                break
            }
            delay(1_000L)
        }
    }

    val nowWall = remember(tickCounter, state.timerState) { System.currentTimeMillis() }
    val nowElapsed = remember(tickCounter, state.timerState) { SystemClock.elapsedRealtime() }
    val bootCount = remember(state.timerState.instanceId) { viewModel.currentBootCount() }

    Scaffold(
        containerColor = palette.pageBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                RemindersTopBar(
                    memberName = state.activeMember.name,
                    palette = palette,
                    onBack = onBack,
                    onOpenSettings = {
                        viewModel.refreshPermissionsAndSync()
                        showPermissionSheet = true
                    },
                )
                SnackbarHost(snackbarHostState)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Button(
                    onClick = onCreateReminder,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "添加提醒",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = BlodySpacing.ScreenHorizontal,
                end = BlodySpacing.ScreenHorizontal,
                top = 8.dp,
                bottom = 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
        ) {
            item(key = "post_meal_timer") {
                PostMealTimerCard(
                    activeMemberName = state.activeMember.name,
                    timerState = state.timerState,
                    timerOwnerName = state.timerOwnerName,
                    isOwnedByActiveMember = state.isTimerOwnedByActiveMember,
                    nowWallMillis = nowWall,
                    nowElapsedRealtime = nowElapsed,
                    currentBootCount = bootCount,
                    busy = state.timerBusy,
                    palette = palette,
                    onStartClick = { showMealPicker = true },
                    onCancelClick = { showCancelConfirm = true },
                    onCompleteEarlyClick = {
                        viewModel.recordFromTimer(
                            instanceId = state.timerState.instanceId,
                            onOpenAddRecord = onOpenAddRecord,
                            onError = onShowMessage,
                        )
                    },
                    onDismissDueClick = {
                        viewModel.dismissDueTimer(state.timerState.instanceId, onMessage = onShowMessage)
                    },
                    onRecordDueClick = {
                        viewModel.recordFromTimer(
                            instanceId = state.timerState.instanceId,
                            onOpenAddRecord = onOpenAddRecord,
                            onError = onShowMessage,
                        )
                    },
                )
            }

            val showPermissionBanner = !state.permissionStatus.canPostNotifications ||
                state.permissionStatus.hasDisabledChannels ||
                (!state.permissionStatus.exactAlarmAllowed && (state.enabledCount > 0 || state.timerState.isActive))
            if (showPermissionBanner) {
                item(key = "permission_banner") {
                    PermissionWarningCard(
                        status = state.permissionStatus,
                        palette = palette,
                        onOpenSettings = {
                            viewModel.refreshPermissionsAndSync()
                            showPermissionSheet = true
                        },
                    )
                }
            }

            item(key = "section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 2.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "每日计划",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.primaryText,
                    )
                    Text(
                        text = "${state.enabledCount} 项开启",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.secondaryText,
                    )
                }
            }

            if (state.reminders.isEmpty()) {
                item(key = "empty_reminders") {
                    BlodyCard(contentPadding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = "还没有定时提醒",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "添加测糖、用药或胰岛素提醒。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondaryText,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = state.reminders,
                    key = { it.id },
                ) { reminder ->
                    ReminderRowCard(
                        reminder = reminder,
                        busy = reminder.id in state.busyReminderIds,
                        palette = palette,
                        onClick = { onEditReminder(reminder.id) },
                        onToggle = { enabled ->
                            if (enabled) {
                                runWithNotificationPermissionCheck {
                                    viewModel.toggleReminder(reminder, true, onShowMessage)
                                }
                            } else {
                                viewModel.toggleReminder(reminder, false, onShowMessage)
                            }
                        },
                    )
                }
            }
        }
    }

    if (showMealPicker) {
        MealPickerBottomSheet(
            palette = palette,
            onDismiss = { showMealPicker = false },
            onConfirm = { selectedPeriod, hours, cheatMeal ->
                val ownerId = state.activeMember.id
                showMealPicker = false
                runWithNotificationPermissionCheck {
                    viewModel.startPostMealTimer(selectedPeriod, hours, cheatMeal, ownerId, onShowMessage)
                }
            },
        )
    }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("取消本次计时？") },
            text = { Text("取消后将停止本次餐后倒计时，也不会再发送本次到点通知。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        viewModel.cancelPostMealTimer(state.timerState.instanceId, onShowMessage)
                    },
                ) {
                    Text("取消计时", color = palette.dangerText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) {
                    Text("继续计时")
                }
            },
        )
    }

    if (showNotificationRationale) {
        AlertDialog(
            onDismissRequest = {
                showNotificationRationale = false
                val action = pendingNotificationAction
                pendingNotificationAction = null
                viewModel.markNotificationPermissionRequested()
                action?.invoke()
            },
            title = { Text("开启通知提醒") },
            text = { Text("为了在测糖、用药和餐后计时到点时提醒你，需要开启通知权限。即使拒绝，仍可在应用内正常计时和保存提醒。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationRationale = false
                        viewModel.markNotificationPermissionRequested()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val action = pendingNotificationAction
                            pendingNotificationAction = null
                            action?.invoke()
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
                        val action = pendingNotificationAction
                        pendingNotificationAction = null
                        viewModel.markNotificationPermissionRequested()
                        action?.invoke()
                    },
                ) {
                    Text("暂不开启")
                }
            },
        )
    }

    if (showPermissionSheet) {
        ReminderPermissionBottomSheet(
            status = state.permissionStatus,
            palette = palette,
            onDismiss = { showPermissionSheet = false },
            onOpenNotificationSettings = {
                runCatching {
                    context.startActivity(ReminderPermissionHelper.notificationSettingsIntent(context))
                }.onFailure {
                    onShowMessage("无法打开系统通知设置")
                }
            },
            onOpenExactAlarmSettings = {
                runCatching {
                    context.startActivity(ReminderPermissionHelper.exactAlarmSettingsIntent(context))
                }.onFailure {
                    onShowMessage("无法打开系统精确闹钟设置")
                }
            },
        )
    }
}

@Composable
private fun RemindersTopBar(
    memberName: String,
    palette: ReminderPalette,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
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
            onClick = onBack,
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
                text = "测量与用药提醒",
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 21.sp),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$memberName 的提醒",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(BlodySpacing.MinTouchTarget),
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "提醒设置",
                tint = palette.primaryText,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostMealTimerCard(
    activeMemberName: String,
    timerState: PostMealTimerState,
    timerOwnerName: String?,
    isOwnedByActiveMember: Boolean,
    nowWallMillis: Long,
    nowElapsedRealtime: Long,
    currentBootCount: Int,
    busy: Boolean,
    palette: ReminderPalette,
    onStartClick: () -> Unit,
    onCancelClick: () -> Unit,
    onCompleteEarlyClick: () -> Unit,
    onDismissDueClick: () -> Unit,
    onRecordDueClick: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val otherMemberTimerActive = timerState.isActive && !isOwnedByActiveMember
    val ownerDisplayName = timerOwnerName ?: activeMemberName

    val remaining = if (timerState.status == PostMealTimerStatus.RUNNING) {
        timerState.remainingMillis(
            nowWallMillis = nowWallMillis,
            nowElapsedRealtime = nowElapsedRealtime,
            currentBootCount = currentBootCount,
        )
    } else {
        0L
    }
    val displayMillis = if (timerState.status == PostMealTimerStatus.IDLE) POST_MEAL_DURATION_MILLIS else remaining
    val ringProgress = (displayMillis.toFloat() / POST_MEAL_DURATION_MILLIS).coerceIn(0f, 1f)
    val ringText = ReminderTimeCalculator.formatCountdown(displayMillis)

    val title = when {
        otherMemberTimerActive && timerState.status == PostMealTimerStatus.DUE ->
            "${timerOwnerName ?: "其他成员"} 的餐后测量时间到了"
        otherMemberTimerActive ->
            "${timerOwnerName ?: "其他成员"} 的餐后计时进行中"
        timerState.status == PostMealTimerStatus.IDLE -> "餐后测糖倒计时"
        timerState.status == PostMealTimerStatus.RUNNING ->
            "$ownerDisplayName · ${timerState.period?.timeLabel.orEmpty()}计时中"
        else -> "$ownerDisplayName · ${timerState.period?.timeLabel.orEmpty()}时间到了"
    }
    val subtitle = when {
        otherMemberTimerActive ->
            "同时仅支持一个餐后计时，切换至「${timerOwnerName ?: "该成员"}」可查看或处理"
        timerState.status == PostMealTimerStatus.IDLE ->
            "吃第一口饭时点击计时（餐后 1 或 2 小时）"
        timerState.status == PostMealTimerStatus.RUNNING -> {
            val effectiveDue = timerState.effectiveDueWallMillis(
                nowWallMillis = nowWallMillis,
                nowElapsedRealtime = nowElapsedRealtime,
                currentBootCount = currentBootCount,
            )
            ReminderTimeCalculator.formatDueTimeHint(
                dueWallMillis = effectiveDue,
                nowWallMillis = nowWallMillis,
            )
        }
        else -> "可以记录这次测量了"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, palette.timerCardBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.timerCardStart, palette.timerCardEnd),
                    ),
                )
                .padding(16.dp),
        ) {
            val narrowOrBig = maxWidth < 310.dp || fontScale >= 1.3f

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!narrowOrBig) {
                        CountdownRingBadge(
                            progress = ringProgress,
                            text = ringText,
                            coral = palette.coral,
                            trackColor = palette.divider,
                            textColor = palette.primaryText,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.primaryText,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = palette.secondaryText,
                        )

                        if (timerState.status == PostMealTimerStatus.IDLE && !otherMemberTimerActive) {
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = onStartClick,
                                enabled = !busy,
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.coral,
                                    contentColor = palette.onCoral,
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "开始计时",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        }
                    }
                }

                if (timerState.isActive && isOwnedByActiveMember && timerState.cheatMeal) {
                    Text("已记为放纵餐", color = palette.secondaryText, style = MaterialTheme.typography.bodySmall)
                }
                if (otherMemberTimerActive) {
                    val statusHint = if (timerState.status == PostMealTimerStatus.DUE) {
                        "${timerState.period?.timeLabel.orEmpty()} · 已到测量时间"
                    } else {
                        "${timerState.period?.timeLabel.orEmpty()} · 剩余 ${ReminderTimeCalculator.formatCountdown(remaining)}"
                    }
                    Text(
                        text = statusHint,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.coral,
                    )
                } else when (timerState.status) {
                    PostMealTimerStatus.IDLE -> Unit
                    PostMealTimerStatus.RUNNING -> {
                        if (narrowOrBig) {
                            Text(
                                text = ringText,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = palette.coral,
                            )
                        }
                        TimerActionPair(
                            stacked = narrowOrBig,
                            secondaryLabel = "取消计时",
                            primaryLabel = "提前完成",
                            enabled = !busy,
                            palette = palette,
                            onSecondaryClick = onCancelClick,
                            onPrimaryClick = onCompleteEarlyClick,
                        )
                    }
                    PostMealTimerStatus.DUE -> {
                        TimerActionPair(
                            stacked = narrowOrBig,
                            secondaryLabel = "关闭",
                            primaryLabel = "记录血糖",
                            enabled = !busy,
                            palette = palette,
                            onSecondaryClick = onDismissDueClick,
                            onPrimaryClick = onRecordDueClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownRingBadge(
    progress: Float,
    text: String,
    coral: Color,
    trackColor: Color,
    textColor: Color,
) {
    Box(
        modifier = Modifier.size(92.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 6.5.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor.copy(alpha = 0.6f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = coral,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Timer,
                contentDescription = null,
                tint = coral,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (text.length > 5) 14.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = textColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TimerActionPair(
    stacked: Boolean,
    secondaryLabel: String,
    primaryLabel: String,
    enabled: Boolean,
    palette: ReminderPalette,
    onSecondaryClick: () -> Unit,
    onPrimaryClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onPrimaryClick,
                enabled = enabled,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            Button(
                onClick = onSecondaryClick,
                enabled = enabled,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.softButtonBg,
                    contentColor = palette.softButtonText,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onSecondaryClick,
                enabled = enabled,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.softButtonBg,
                    contentColor = palette.softButtonText,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
            Button(
                onClick = onPrimaryClick,
                enabled = enabled,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionWarningCard(
    status: ReminderPermissionStatus,
    palette: ReminderPalette,
    onOpenSettings: () -> Unit,
) {
    val title: String
    val body: String
    when {
        !status.canPostNotifications -> {
            title = "通知已关闭"
            body = "即使已开启计划，到点也无法收到通知。"
        }
        status.hasDisabledChannels -> {
            title = "部分提醒渠道已关闭"
            body = "系统通知中禁用了提醒渠道，到点可能不会弹出通知。"
        }
        else -> {
            title = "精确闹钟未开启"
            body = "未开启时将使用系统兼容调度，提醒可能略有延迟。"
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = palette.warnBannerBg,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Column(
                modifier = Modifier.padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.warnBannerText,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.warnBannerText,
                )
            }
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = "去设置",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.warnBannerText,
                )
            }
        }
    }
}

@Composable
private fun ReminderRowCard(
    reminder: Reminder,
    busy: Boolean,
    palette: ReminderPalette,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    val clockText = ReminderTimeCalculator.formatClock(reminder.hour, reminder.minute)
    val repeatText = RepeatMask.formatLabel(reminder.repeatMask)
    val titleText = reminder.title.ifBlank {
        ReminderTimeCalculator.defaultTitle(reminder.type, reminder.period)
    }
    val subtitleLine1 = "$titleText · $repeatText"
    val drugLine = if (reminder.type == ReminderType.MEDICATION || reminder.type == ReminderType.INSULIN) {
        listOfNotNull(
            reminder.medicineName?.takeIf { it.isNotBlank() },
            reminder.dose?.takeIf { it.isNotBlank() },
        ).joinToString(" · ").takeIf { it.isNotEmpty() }
    } else {
        null
    }

    val (icon, activeBg, activeTint) = reminderVisualMeta(reminder, palette)
    val badgeBg = if (reminder.enabled) activeBg else palette.offBadgeBg
    val badgeTint = if (reminder.enabled) activeTint else palette.offBadgeIcon
    val timeColor = if (reminder.enabled) palette.primaryText else palette.disabledTimeText

    BlodyCard(contentPadding = 0.dp) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val hideBadge = maxWidth < 300.dp && fontScale >= 1.3f

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CardShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "编辑提醒",
                            onClick = onClick,
                        )
                        .defaultMinSize(minHeight = 72.dp)
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!hideBadge) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(badgeBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = clockText,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = if (fontScale >= 1.3f) 22.sp else 26.sp,
                                lineHeight = if (fontScale >= 1.3f) 28.sp else 32.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = timeColor,
                        )
                        Text(
                            text = subtitleLine1,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                        )
                        if (drugLine != null) {
                            Text(
                                text = drugLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondaryText,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.defaultMinSize(
                        minWidth = BlodySpacing.MinTouchTarget,
                        minHeight = BlodySpacing.MinTouchTarget,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Switch(
                        checked = reminder.enabled,
                        enabled = !busy,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = scheme.onPrimary,
                            checkedTrackColor = scheme.primary,
                        ),
                        modifier = Modifier.semantics {
                            contentDescription = "${if (reminder.enabled) "关闭" else "开启"} $clockText $titleText"
                        },
                    )
                }
            }
        }
    }
}

private fun reminderVisualMeta(
    reminder: Reminder,
    palette: ReminderPalette,
): Triple<ImageVector, Color, Color> = when (reminder.type) {
    ReminderType.GLUCOSE_TEST -> {
        val icon = if (reminder.period == Period.BEDTIME) {
            Icons.Outlined.Bedtime
        } else {
            Icons.Outlined.WaterDrop
        }
        Triple(icon, palette.glucoseBadgeBg, palette.glucoseBadgeIcon)
    }
    ReminderType.MEDICATION -> Triple(
        Icons.Outlined.Medication,
        palette.medicationBadgeBg,
        palette.medicationBadgeIcon,
    )
    ReminderType.INSULIN -> Triple(
        Icons.Outlined.Vaccines,
        palette.insulinBadgeBg,
        palette.insulinBadgeIcon,
    )
    ReminderType.POST_MEAL_TIMER -> Triple(
        Icons.Outlined.Timer,
        palette.glucoseBadgeBg,
        palette.glucoseBadgeIcon,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MealPickerBottomSheet(
    palette: ReminderPalette,
    onDismiss: () -> Unit,
    onConfirm: (Period, Int, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val defaultMeal = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 11 -> Period.AFTER_BREAKFAST
            hour < 16 -> Period.AFTER_LUNCH
            else -> Period.AFTER_DINNER
        }
    }
    var selected by remember { mutableStateOf(defaultMeal) }
    var hours by remember { mutableStateOf(2) }
    var cheatMeal by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "这次是哪一餐？",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                color = palette.primaryText,
            )
            Text(
                text = "从吃第一口饭开始计时，$hours 小时后提醒测血糖。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                POST_MEAL_PERIODS.forEach { period ->
                    val isSelected = selected == period
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = true)
                            .defaultMinSize(minWidth = 88.dp, minHeight = BlodySpacing.MinTouchTarget)
                            .clip(shape)
                            .background(if (isSelected) palette.pillSelectedBg else palette.pillUnselectedBg)
                            .then(
                                if (isSelected) {
                                    Modifier.border(1.5.dp, palette.pillSelectedBorder, shape)
                                } else {
                                    Modifier
                                },
                            )
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { selected = period },
                            )
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = period.timeLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) palette.pillSelectedText else palette.primaryText,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (hour in 1..2) {
                    FilterChip(selected = hours == hour, onClick = { hours = hour },
                        label = { Text("餐后 $hour 小时") })
                }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(cheatMeal, role = Role.Checkbox) { cheatMeal = it },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(checked = cheatMeal, onCheckedChange = null)
                Text("记为放纵餐")
            }
            Button(
                onClick = { onConfirm(selected, hours, cheatMeal) },
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "开始 $hours 小时计时",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderPermissionBottomSheet(
    status: ReminderPermissionStatus,
    palette: ReminderPalette,
    onDismiss: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "提醒设置",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = palette.primaryText,
                )
                Text(
                    text = "实际铃声、振动与送达方式以系统设置为准。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText,
                )

                PermissionStatusRow(
                    title = "允许通知",
                    subtitle = when {
                        !status.canPostNotifications -> "已关闭，到点时无法收到通知。"
                        status.hasDisabledChannels -> "已开启，但以下提醒渠道已关闭：${status.disabledChannelNames.joinToString("、")}。"
                        else -> "已开启，到点时可正常收到通知。"
                    },
                    actionLabel = if (!status.canPostNotifications || status.hasDisabledChannels) "去开启" else "去设置",
                    palette = palette,
                    onAction = onOpenNotificationSettings,
                )

                HorizontalDivider(color = palette.divider)

                PermissionStatusRow(
                    title = "允许精确闹钟",
                    subtitle = if (status.exactAlarmAllowed) {
                        "已开启，到点将使用精确闹钟调度。"
                    } else {
                        "已关闭，提醒将使用兼容调度，可能略有延迟。"
                    },
                    actionLabel = if (status.exactAlarmAllowed) "去设置" else "去开启",
                    palette = palette,
                    onAction = onOpenExactAlarmSettings,
                )
            }

            Button(
                onClick = onDismiss,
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
                    text = "完成",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    palette: ReminderPalette,
    onAction: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText,
            )
        }
        TextButton(
            onClick = onAction,
            modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.primary,
            )
        }
    }
}
