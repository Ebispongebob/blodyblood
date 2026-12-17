package com.blodyblood.app.ui.profile

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.backup.BackupCrypto
import com.blodyblood.app.ui.theme.BlodySpacing

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackupPrivacyScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: BackupPrivacyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberProfilePalette()

    var showCreatePasswordSheet by remember { mutableStateOf(false) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        viewModel.onExportDestinationPicked(uri)
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        viewModel.onRestoreFilePicked(uri)
    }

    val handleBack: () -> Unit = {
        if (!state.busy && !state.unlocking) {
            if (state.step == BackupStep.VERIFY) {
                viewModel.cancelVerification()
            } else {
                onBack()
            }
        }
    }

    BackHandler(onBack = handleBack)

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
                .padding(horizontal = 8.dp, vertical = 10.dp),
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
            Text(
                text = if (state.step == BackupStep.VERIFY) "恢复前核对" else "数据备份与隐私",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
        }

        if (state.step == BackupStep.HOME) {
            BackupHomeContent(
                state = state,
                palette = palette,
                onCreateBackupClick = {
                    viewModel.clearHomeError()
                    showCreatePasswordSheet = true
                },
                onSelectBackupFileClick = {
                    viewModel.clearHomeError()
                    try {
                        openDocumentLauncher.launch(arrayOf("application/json", "*/*"))
                    } catch (_: ActivityNotFoundException) {
                        onShowMessage("当前设备未找到系统文件选择器")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else {
            BackupVerifyContent(
                state = state,
                palette = palette,
                onToggleRestoreSettings = viewModel::setRestoreSettingsChecked,
                onConfirmRestore = viewModel::confirmRestore,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }

    if (showCreatePasswordSheet) {
        CreateBackupPasswordSheet(
            palette = palette,
            onDismiss = { showCreatePasswordSheet = false },
            onConfirmPassword = { passwordChars ->
                showCreatePasswordSheet = false
                val defaultName = viewModel.stageExportPassword(passwordChars)
                passwordChars.fill('\u0000')
                try {
                    createDocumentLauncher.launch(defaultName)
                } catch (_: ActivityNotFoundException) {
                    viewModel.onExportDestinationPicked(null)
                    onShowMessage("当前设备未找到系统文件保存界面")
                }
            },
        )
    }

    if (state.pendingRestoreUri != null) {
        UnlockBackupPasswordSheet(
            unlocking = state.unlocking,
            errorMessage = state.unlockError,
            palette = palette,
            onDismiss = viewModel::dismissUnlockSheet,
            onUnlock = viewModel::unlockBackup,
        )
    }

    when (val dialog = state.resultDialog) {
        is BackupResultDialog.ExportSuccess -> {
            AlertDialog(
                onDismissRequest = viewModel::dismissResultDialog,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "加密备份已保存",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Text(
                        text = "已保存全部 ${dialog.memberCount} 位家庭成员的 ${dialog.recordCount} 条血糖记录、${dialog.reminderCount} 条定时提醒以及控糖目标和单位。请妥善保管备份密码。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = viewModel::dismissResultDialog,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text("知道了", color = palette.teal, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }
        is BackupResultDialog.RestoreSuccess -> {
            AlertDialog(
                onDismissRequest = viewModel::dismissResultDialog,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "恢复完成",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    val memberPart = if (dialog.addedMembers > 0) "新增 ${dialog.addedMembers} 位成员、" else ""
                    val settingsNote = if (dialog.appliedSettings) {
                        "已恢复备份中的控糖目标和单位。"
                    } else {
                        "已保留现有成员控糖目标与全局单位。"
                    }
                    val reminderNote = if (dialog.addedReminders > 0) {
                        "新增的定时提醒默认关闭，可在提醒页核对后开启。"
                    } else {
                        ""
                    }
                    Text(
                        text = "${memberPart}新增 ${dialog.addedRecords} 条血糖记录、${dialog.addedReminders} 条定时提醒。$settingsNote$reminderNote",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = viewModel::dismissResultDialog,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text("知道了", color = palette.teal, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }
        is BackupResultDialog.PartialSettingsFailure -> {
            AlertDialog(
                onDismissRequest = { if (!dialog.retrying) viewModel.dismissResultDialog() },
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "部分恢复完成",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val memberPart = if (dialog.addedMembers > 0) " ${dialog.addedMembers} 位成员、" else ""
                        Text(
                            text = "已导入${memberPart}${dialog.addedRecords} 条血糖记录、${dialog.addedReminders} 条定时提醒，但控糖目标与单位未能完全恢复。可立即重试恢复设置，不会重复导入记录。",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (!dialog.retryError.isNullOrBlank()) {
                            Text(
                                text = dialog.retryError,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.red,
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = viewModel::dismissResultDialog,
                        enabled = !dialog.retrying,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text("稍后处理", color = palette.secondary)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = viewModel::retryApplySettings,
                        enabled = !dialog.retrying,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = if (dialog.retrying) "正在重试…" else "重试恢复设置",
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupHomeContent(
    state: BackupPrivacyUiState,
    palette: ProfilePalette,
    onCreateBackupClick: () -> Unit,
    onSelectBackupFileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = BlodySpacing.ScreenHorizontal)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = palette.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "创建加密备份",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.ink,
                    )
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.teal,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "将备份全部家庭成员（共 ${state.memberCount} 位成员、${state.recordCount} 条记录、${state.reminderCount} 条提醒），包含各自控糖目标、单位、备注与关联事件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.pale)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatKeyValueRow(
                        label = "家庭成员",
                        value = "${state.memberCount} 位",
                        palette = palette,
                    )
                    StatKeyValueRow(
                        label = "血糖记录",
                        value = "${state.recordCount} 条",
                        palette = palette,
                    )
                    StatKeyValueRow(
                        label = "定时提醒",
                        value = "${state.reminderCount} 条",
                        palette = palette,
                    )
                }
                Button(
                    onClick = onCreateBackupClick,
                    enabled = !state.busy,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.teal,
                        contentColor = palette.onTeal,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp),
                ) {
                    if (state.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = palette.onTeal,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "创建备份",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = palette.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "从备份恢复",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
                Text(
                    text = "选择本应用生成的加密备份。核对内容并确认后才会导入记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )
                Button(
                    onClick = onSelectBackupFileClick,
                    enabled = !state.busy && !state.unlocking,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.active,
                        contentColor = palette.teal,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "选择备份文件",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }

        if (!state.homeError.isNullOrBlank()) {
            Text(
                text = state.homeError,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.red,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = palette.secondary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(17.dp),
            )
            Text(
                text = "复诊报告不能用于恢复数据。请使用加密备份文件。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupVerifyContent(
    state: BackupPrivacyUiState,
    palette: ProfilePalette,
    onToggleRestoreSettings: (Boolean) -> Unit,
    onConfirmRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = state.verificationPlan ?: return
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BlodySpacing.ScreenHorizontal)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.verifyNotice.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.warnBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        text = state.verifyNotice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.warn,
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "备份内容",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.ink,
                    )
                    Text(
                        text = "创建于 ${state.backupCreatedAtText}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.secondary,
                    )
                    if (plan.payload.isLegacyV1 && !plan.targetMemberNameForV1.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.active)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "旧版单人备份将恢复到当前成员：${plan.targetMemberNameForV1}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = palette.teal,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.pale)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!plan.payload.isLegacyV1) {
                            StatKeyValueRow(
                                label = "家庭成员",
                                value = "共 ${plan.totalMembersInBackup} 位（将新增 ${plan.newMembers.size} 位）",
                                palette = palette,
                            )
                        }
                        StatKeyValueRow(
                            label = "血糖记录",
                            value = "${plan.totalRecordsInBackup} 条",
                            palette = palette,
                        )
                        StatKeyValueRow(
                            label = "其中已存在",
                            value = "${plan.existingRecordsCount} 条",
                            palette = palette,
                        )
                        StatKeyValueRow(
                            label = "将新增",
                            value = "${plan.newRecords.size} 条",
                            palette = palette,
                        )
                        StatKeyValueRow(
                            label = "将新增定时提醒",
                            value = "${plan.newReminders.size} 条",
                            palette = palette,
                        )
                    }
                    Text(
                        text = "保留本机已有记录。新增的提醒默认关闭，核对后可手动开启。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondary,
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "同时恢复控糖目标与单位",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = palette.ink,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        Switch(
                            checked = state.restoreSettingsChecked,
                            onCheckedChange = onToggleRestoreSettings,
                            enabled = !state.busy,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onTeal,
                                checkedTrackColor = palette.teal,
                                uncheckedThumbColor = palette.disabledThumb,
                                uncheckedTrackColor = palette.disabledTrack,
                                uncheckedBorderColor = palette.disabledTrack,
                            ),
                            modifier = Modifier.semantics {
                                contentDescription = "同时恢复控糖目标与单位"
                            },
                        )
                    }
                    Text(
                        text = state.backupSettingsDescription,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.secondary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = palette.secondary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(17.dp),
                )
                Text(
                    text = "确认前可返回取消，不会更改本机数据。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = palette.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                HorizontalDivider(color = palette.line, thickness = 1.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = onConfirmRestore,
                        enabled = !state.busy,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.teal,
                            contentColor = palette.onTeal,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp),
                    ) {
                        if (state.busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = palette.onTeal,
                            )
                        } else {
                            Text(
                                text = "确认恢复",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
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
private fun StatKeyValueRow(
    label: String,
    value: String,
    palette: ProfilePalette,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.ink,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = palette.teal,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateBackupPasswordSheet(
    palette: ProfilePalette,
    onDismiss: () -> Unit,
    onConfirmPassword: (CharArray) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "设置备份密码",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
            Text(
                text = "请妥善保管密码，遗失后无法恢复备份。密码需 8–128 个字符，不可全为空白。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
            )

            PasswordInputField(
                label = "备份密码",
                contentDesc = "输入备份密码",
                value = password,
                enabled = true,
                palette = palette,
                onValueChange = {
                    password = it
                    errorMessage = null
                },
            )

            PasswordInputField(
                label = "再次输入密码",
                contentDesc = "再次输入备份密码",
                value = confirmPassword,
                enabled = true,
                palette = palette,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                },
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.red,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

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
                    onClick = {
                        val pwdChars = password.toCharArray()
                        val err = BackupCrypto.validatePassword(pwdChars)
                        if (err != null) {
                            pwdChars.fill('\u0000')
                            errorMessage = err
                            return@Button
                        }
                        if (password != confirmPassword) {
                            pwdChars.fill('\u0000')
                            errorMessage = "两次输入的密码不一致"
                            return@Button
                        }
                        password = ""
                        confirmPassword = ""
                        onConfirmPassword(pwdChars)
                    },
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.teal,
                        contentColor = palette.onTeal,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 50.dp),
                ) {
                    Text("选择位置", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnlockBackupPasswordSheet(
    unlocking: Boolean,
    errorMessage: String?,
    palette: ProfilePalette,
    onDismiss: () -> Unit,
    onUnlock: (CharArray) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var password by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "解锁备份",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
            Text(
                text = "输入创建该备份时设置的密码，解锁并核对内容后才会导入。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
            )

            PasswordInputField(
                label = "备份密码",
                contentDesc = "输入解锁密码",
                value = password,
                enabled = !unlocking,
                palette = palette,
                onValueChange = {
                    password = it
                    localError = null
                },
            )

            val shownError = localError ?: errorMessage
            if (!shownError.isNullOrBlank()) {
                Text(
                    text = shownError,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.red,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onDismiss,
                    enabled = !unlocking,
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
                    onClick = {
                        val pwdChars = password.toCharArray()
                        val err = BackupCrypto.validatePassword(pwdChars)
                        if (err != null) {
                            pwdChars.fill('\u0000')
                            localError = err
                            return@Button
                        }
                        password = ""
                        onUnlock(pwdChars)
                    },
                    enabled = !unlocking,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.teal,
                        contentColor = palette.onTeal,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 50.dp),
                ) {
                    if (unlocking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = palette.onTeal,
                        )
                    } else {
                        Text("查看内容", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordInputField(
    label: String,
    contentDesc: String,
    value: String,
    enabled: Boolean,
    palette: ProfilePalette,
    onValueChange: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val borderColor = if (focused) palette.teal else palette.line
    val borderWidth = if (focused) 2.dp else 1.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .clip(shape)
                .background(palette.pale)
                .border(borderWidth, borderColor, shape)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "请输入 8–128 位密码",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = palette.ink,
                ),
                cursorBrush = SolidColor(palette.teal),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = contentDesc },
            )
        }
    }
}
