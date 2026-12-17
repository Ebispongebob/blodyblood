package com.blodyblood.app.ui.members

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.ui.profile.rememberProfilePalette
import com.blodyblood.app.ui.theme.BlodySpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyMembersScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: FamilyMembersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberProfilePalette()
    val darkTheme = isSystemInDarkTheme()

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
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.ink,
                )
            }
            Text(
                text = "家庭成员",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.ink,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BlodySpacing.ScreenHorizontal)
                .padding(top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.items.forEach { item ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(
                            enabled = !item.isCurrent,
                            role = Role.Button,
                            onClick = { viewModel.switchToMember(item.member.id, onShowMessage) },
                        ),
                    shape = RoundedCornerShape(20.dp),
                    color = palette.card,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 72.dp)
                            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MemberAvatarCircle(
                            name = item.member.name,
                            colorIndex = item.member.avatarColorIndex,
                            size = 42.dp,
                            darkTheme = darkTheme,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = item.member.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = palette.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                                if (item.isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(palette.active)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "当前成员",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = palette.teal,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${item.recordCount} 条记录 · ${item.reminderCount} 条提醒",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = palette.secondary,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { viewModel.openEditDialog(item.member) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics {
                                        contentDescription = "编辑 ${item.member.name}"
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "编辑 ${item.member.name}",
                                    tint = palette.teal,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (state.canDelete) {
                                        viewModel.openDeleteDialog(item)
                                    } else {
                                        onShowMessage("至少保留一位家庭成员")
                                    }
                                },
                                enabled = state.canDelete,
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics {
                                        contentDescription = "删除 ${item.member.name}"
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "删除 ${item.member.name}",
                                    tint = if (state.canDelete) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        palette.secondary.copy(alpha = 0.35f)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 12.dp),
        ) {
            Button(
                onClick = {
                    if (state.canAddMore) {
                        viewModel.openAddDialog()
                    } else {
                        onShowMessage("最多支持添加 20 位家庭成员")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "添加成员",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }

    when (val dialog = state.dialog) {
        is MemberDialogState.Add -> {
            val nextDefaultColor = state.items.size % MemberAvatarPalette.size
            MemberEditDialog(
                title = "添加成员",
                initialName = "",
                initialColorIndex = nextDefaultColor,
                saving = dialog.saving,
                errorMessage = dialog.errorMessage,
                onClearError = viewModel::clearDialogError,
                onDismiss = viewModel::dismissDialog,
                onSave = { name, colorIndex ->
                    viewModel.submitAdd(name, colorIndex, onShowMessage)
                },
            )
        }
        is MemberDialogState.Edit -> {
            MemberEditDialog(
                title = "编辑成员",
                initialName = dialog.member.name,
                initialColorIndex = dialog.member.avatarColorIndex,
                saving = dialog.saving,
                errorMessage = dialog.errorMessage,
                onClearError = viewModel::clearDialogError,
                onDismiss = viewModel::dismissDialog,
                onSave = { name, colorIndex ->
                    viewModel.submitEdit(dialog.member.id, name, colorIndex, onShowMessage)
                },
            )
        }
        is MemberDialogState.DeleteConfirm -> {
            AlertDialog(
                onDismissRequest = { if (!dialog.deleting) viewModel.dismissDialog() },
                title = {
                    Text(
                        text = "删除「${dialog.item.member.name}」？",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "将同时删除该成员的 ${dialog.item.recordCount} 条血糖记录和 ${dialog.item.reminderCount} 条提醒，且无法恢复。",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (dialog.item.isCurrent) {
                            Text(
                                text = "删除后将自动切换到其他家庭成员。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "如需保留历史数据，建议先在「数据备份与隐私」中导出加密备份。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        dialog.errorMessage?.let { err ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmDelete(onShowMessage) },
                        enabled = !dialog.deleting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(if (dialog.deleting) "删除中…" else "删除")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = viewModel::dismissDialog,
                        enabled = !dialog.deleting,
                    ) {
                        Text("取消")
                    }
                },
            )
        }
        null -> Unit
    }
}
