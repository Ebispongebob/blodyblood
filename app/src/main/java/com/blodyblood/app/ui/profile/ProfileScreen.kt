package com.blodyblood.app.ui.profile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.ui.members.MemberAvatarCircle
import com.blodyblood.app.ui.theme.BlodySpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onOpenTargets: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenFamilyMembers: () -> Unit,
    onOpenMemberSwitcher: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberProfilePalette()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.skyTop, palette.pageBackground),
                    ),
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Text(
                text = "个人中心",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BlodySpacing.ScreenHorizontal)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(palette.skyTop, palette.active),
                        ),
                    )
                    .clickable(role = Role.Button, onClick = onOpenMemberSwitcher)
                    .semantics {
                        contentDescription = "当前成员 ${state.activeMember.name}，累计记录 ${state.recordedDaysCount} 天，点击切换成员"
                    }
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MemberAvatarCircle(
                    name = state.activeMember.name,
                    colorIndex = state.activeMember.avatarColorIndex,
                    size = 56.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = state.activeMember.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "累计记录 ${state.recordedDaysCount} 天",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.teal,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.card.copy(alpha = 0.9f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button, onClick = onOpenMemberSwitcher),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = palette.teal,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "切换",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = palette.teal,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClick = onOpenTargets)
                    .semantics {
                        contentDescription =
                            "控糖目标，空腹 ${state.fastingRangeNumbers} ${state.unit.symbol}，" +
                                "餐后 ${state.postMealRangeNumbers} ${state.unit.symbol}，" +
                                "血糖单位 ${state.unit.symbol}，点击调整"
                    },
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "控糖目标",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.ink,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "调整",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = palette.teal,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.teal,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    TargetSummaryRow(
                        icon = Icons.Outlined.WbTwilight,
                        label = "空腹目标",
                        valueNumbers = state.fastingRangeNumbers,
                        unitSymbol = state.unit.symbol,
                        palette = palette,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    TargetSummaryRow(
                        icon = Icons.Outlined.Restaurant,
                        label = "餐后目标",
                        valueNumbers = state.postMealRangeNumbers,
                        unitSymbol = state.unit.symbol,
                        palette = palette,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    UnitSummaryRow(
                        icon = Icons.Outlined.Straighten,
                        label = "血糖单位",
                        unitSymbol = state.unit.symbol,
                        palette = palette,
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
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    ProfileMenuRow(
                        icon = Icons.Outlined.Group,
                        title = "家庭成员管理",
                        trailingText = "${state.memberCount} 人",
                        palette = palette,
                        onClick = onOpenFamilyMembers,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    ProfileMenuRow(
                        icon = Icons.Outlined.IosShare,
                        title = "导出复诊报告（PDF/Excel）",
                        palette = palette,
                        onClick = onOpenExport,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    ProfileMenuRow(
                        icon = Icons.Outlined.NotificationsNone,
                        title = "测量与用药提醒",
                        palette = palette,
                        onClick = onOpenReminders,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    ProfileMenuRow(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "数据备份与隐私",
                        palette = palette,
                        onClick = onOpenBackup,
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
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = palette.secondary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp),
                )
                Text(
                    text = "记录保存在本机。更换设备前，请先创建备份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(
                        enabled = state.updateDialog == null,
                        role = Role.Button,
                        onClick = viewModel::startUpdateCheck,
                    ),
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = palette.teal,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "检查更新",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.ink,
                        )
                        Text(
                            text = "当前版本 ${state.currentVersionName}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = palette.secondary,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = palette.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }

    state.updateDialog?.let { dialogState ->
        AppUpdateDialog(
            state = dialogState,
            palette = palette,
            onDismiss = viewModel::cancelAndDismissUpdateDialog,
            onRetryCheck = viewModel::retryUpdateCheck,
            onStartDownload = viewModel::startDownload,
            onInstallClick = {
                viewModel.onInstallUpdateClicked { intent ->
                    runCatching {
                        context.startActivity(intent)
                        true
                    }.getOrDefault(false)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetSummaryRow(
    icon: ImageVector,
    label: String,
    valueNumbers: String,
    unitSymbol: String,
    palette: ProfilePalette,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(end = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.teal,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.ink,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = valueNumbers,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.teal,
            )
            Text(
                text = unitSymbol,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
                modifier = Modifier.align(Alignment.Bottom),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitSummaryRow(
    icon: ImageVector,
    label: String,
    unitSymbol: String,
    palette: ProfilePalette,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(end = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.teal,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.ink,
            )
        }
        Text(
            text = unitSymbol,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium,
            ),
            color = palette.ink,
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    palette: ProfilePalette,
    onClick: () -> Unit,
    trailingText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.teal,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrEmpty()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = palette.secondary,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.secondary,
            modifier = Modifier.size(20.dp),
        )
    }
}
