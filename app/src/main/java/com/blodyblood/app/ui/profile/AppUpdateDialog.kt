package com.blodyblood.app.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.update.ReleaseInfo
import com.blodyblood.app.update.formatFileSize

@Composable
fun AppUpdateDialog(
    state: UpdateDialogState,
    palette: ProfilePalette,
    onDismiss: () -> Unit,
    onRetryCheck: () -> Unit,
    onStartDownload: (ReleaseInfo) -> Unit,
    onInstallClick: () -> Unit,
) {
    when (state) {
        UpdateDialogState.Checking -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                properties = DialogProperties(dismissOnClickOutside = false),
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "检查更新",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = palette.teal,
                        )
                        Text(
                            text = "正在检查更新…",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        is UpdateDialogState.UpToDate -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "已是最新版本",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Text(
                        text = "当前版本 ${state.currentVersion}，已是最新版本。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "知道了",
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }

        is UpdateDialogState.Available -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "发现新版本 ${state.release.versionName}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "当前版本：${state.currentVersion}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "最新版本：${state.release.versionName}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "安装包大小：${formatFileSize(state.release.assetSizeBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (state.release.releaseNotes.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 140.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                Text(
                                    text = state.release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondary,
                                )
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "稍后再说",
                            color = palette.secondary,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { onStartDownload(state.release) },
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "下载更新",
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }

        is UpdateDialogState.Downloading -> {
            val hasKnownTotal = state.totalBytes > 0L
            val progress = if (hasKnownTotal) {
                (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val percent = (progress * 100f).toInt().coerceIn(0, 100)

            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(
                    dismissOnClickOutside = false,
                    dismissOnBackPress = false,
                ),
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "正在下载更新",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (hasKnownTotal) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = palette.teal,
                                trackColor = palette.line,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${formatFileSize(state.downloadedBytes)} / ${formatFileSize(state.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = palette.teal,
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = palette.teal,
                                trackColor = palette.line,
                            )
                            Text(
                                text = if (state.downloadedBytes > 0L) {
                                    "已下载 ${formatFileSize(state.downloadedBytes)}"
                                } else {
                                    "正在下载更新包…"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "取消",
                            color = palette.secondary,
                        )
                    }
                },
            )
        }

        is UpdateDialogState.DownloadError -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "下载失败",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "关闭",
                            color = palette.secondary,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { onStartDownload(state.release) },
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "重试",
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }

        is UpdateDialogState.Downloaded -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "下载完成",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "新版本 ${state.release.versionName} 已下载完成，是否安装？",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (state.permissionHint) {
                            Text(
                                text = "请在系统设置中允许 BlodyBlood 安装未知应用，返回后再次点击安装更新",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.warn,
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "取消",
                            color = palette.secondary,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onInstallClick,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "安装更新",
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }

        is UpdateDialogState.CheckError -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = palette.card,
                titleContentColor = palette.ink,
                textContentColor = palette.secondary,
                title = {
                    Text(
                        text = "检查更新失败",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                text = {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "关闭",
                            color = palette.secondary,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onRetryCheck,
                        modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                    ) {
                        Text(
                            text = "重试",
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }
    }
}
