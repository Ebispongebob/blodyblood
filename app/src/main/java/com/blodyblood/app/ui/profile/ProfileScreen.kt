package com.blodyblood.app.ui.profile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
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
import com.blodyblood.app.R
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.members.MemberAvatarCircle
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.CardShape
import com.blodyblood.app.ui.theme.LocalBlodyColors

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
    val blody = LocalBlodyColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val density = LocalDensity.current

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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "个人中心",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
            IconButton(
                onClick = onOpenTargets,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "控糖目标与设置",
                    tint = palette.ink,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BlodySpacing.ScreenHorizontal)
                .padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(BlodySpacing.CardSpacing),
        ) {
            // Member profile card
            BlodyCard(
                modifier = Modifier
                    .clip(CardShape)
                    .clickable(role = Role.Button, onClick = onOpenMemberSwitcher)
                    .semantics {
                        contentDescription = "当前成员 ${state.activeMember.name}，连续记录 ${state.streakDays} 天，点击切换成员"
                    },
                contentPadding = 16.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MemberAvatarCircle(
                        name = state.activeMember.name,
                        colorIndex = state.activeMember.avatarColorIndex,
                        size = 56.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.coralBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = palette.coral,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "连续记录 ${state.streakDays} 天",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = palette.coral,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = palette.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Dual-column targets + unit toggle card
            BlodyCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onOpenTargets)
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TrackChanges,
                            contentDescription = null,
                            tint = palette.ink,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "控糖目标",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.ink,
                        )
                    }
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

                Spacer(Modifier.height(12.dp))

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackTargets = maxWidth < 300.dp || density.fontScale >= 1.35f
                    if (stackTargets) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TargetMetricBox(
                                label = "空腹目标",
                                rangeNumbers = state.fastingRangeNumbers,
                                unitSymbol = state.unit.symbol,
                                valueColor = palette.teal,
                                palette = palette,
                                onClick = onOpenTargets,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            TargetMetricBox(
                                label = "餐后目标",
                                rangeNumbers = state.postMealRangeNumbers,
                                unitSymbol = state.unit.symbol,
                                valueColor = palette.coral,
                                palette = palette,
                                onClick = onOpenTargets,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TargetMetricBox(
                                label = "空腹目标",
                                rangeNumbers = state.fastingRangeNumbers,
                                unitSymbol = state.unit.symbol,
                                valueColor = palette.teal,
                                palette = palette,
                                onClick = onOpenTargets,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            TargetMetricBox(
                                label = "餐后目标",
                                rangeNumbers = state.postMealRangeNumbers,
                                unitSymbol = state.unit.symbol,
                                valueColor = palette.coral,
                                palette = palette,
                                onClick = onOpenTargets,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WaterDrop,
                            contentDescription = null,
                            tint = palette.ink,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "血糖单位",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = palette.ink,
                        )
                    }

                    ProfileUnitToggle(
                        selected = state.unit,
                        palette = palette,
                        onSelect = viewModel::updateUnit,
                    )
                }
            }

            // Settings menu card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CardShape,
                color = palette.card,
                border = BorderStroke(1.dp, palette.cardBorder),
                tonalElevation = 0.dp,
                shadowElevation = if (blody.isDark) 0.dp else 1.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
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
                        icon = Icons.Outlined.Group,
                        title = "家庭成员管理",
                        trailingText = "${state.memberCount} 人",
                        palette = palette,
                        onClick = onOpenFamilyMembers,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    ProfileMenuRow(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "数据备份与隐私",
                        palette = palette,
                        onClick = onOpenBackup,
                    )
                    HorizontalDivider(color = palette.line, thickness = 1.dp)
                    ProfileMenuRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = "检查更新",
                        trailingText = "v${state.currentVersionName}",
                        palette = palette,
                        enabled = state.updateDialog == null,
                        onClick = viewModel::startUpdateCheck,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = palette.secondary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(15.dp),
                )
                Text(
                    text = "记录保存在本机。更换设备前，请先创建备份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )
            }

            Image(
                painter = painterResource(R.drawable.brand_logo),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 152.dp, height = 182.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
            )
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

@Composable
private fun TargetMetricBox(
    label: String,
    rangeNumbers: String,
    unitSymbol: String,
    valueColor: Color,
    palette: ProfilePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.pale)
            .border(1.dp, palette.line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondary,
        )
        Text(
            text = rangeNumbers,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
            maxLines = 1,
        )
        Text(
            text = unitSymbol,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondary,
        )
    }
}

@Composable
private fun ProfileUnitToggle(
    selected: GlucoseUnit,
    palette: ProfilePalette,
    onSelect: (GlucoseUnit) -> Unit,
) {
    val outerShape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(outerShape)
            .background(palette.pale)
            .border(1.dp, palette.line, outerShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GlucoseUnit.entries.forEach { unit ->
            val isSelected = unit == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isSelected) palette.teal else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(unit) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = unit.symbol,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (isSelected) palette.onTeal else palette.secondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    palette: ProfilePalette,
    onClick: () -> Unit,
    trailingText: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.ink,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!trailingText.isNullOrEmpty()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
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
