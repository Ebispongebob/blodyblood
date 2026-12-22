package com.blodyblood.app.ui.history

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.ui.components.StatusLabel
import com.blodyblood.app.ui.theme.BlodySpacing

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordDetailSheet(
    records: List<RecordListItem>,
    onDismiss: () -> Unit,
    onEdit: (RecordListItem) -> Unit,
    onConfirmDelete: (RecordListItem) -> Unit,
    deleting: Boolean = false,
) {
    if (records.isEmpty()) return
    val palette = rememberHistoryPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeItem by remember(records) {
        mutableStateOf(if (records.size == 1) records.first() else null)
    }
    var pendingDeleteItem by remember(records) { mutableStateOf<RecordListItem?>(null) }

    LaunchedEffect(records) {
        if (records.size == 1) {
            activeItem = records.first()
        } else if (activeItem != null) {
            activeItem = records.firstOrNull { it.id == activeItem?.id }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!deleting) onDismiss()
        },
        sheetState = sheetState,
        containerColor = palette.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            val current = activeItem
            if (current != null) {
                SingleRecordDetailContent(
                    item = current,
                    palette = palette,
                    deleting = deleting,
                    onClose = onDismiss,
                    onRequestDelete = { pendingDeleteItem = current },
                    onEdit = { onEdit(current) },
                )
            } else {
                ClusterPickerContent(
                    records = records,
                    palette = palette,
                    onClose = onDismiss,
                    onSelect = { activeItem = it },
                )
            }
        }
    }

    val deleteTarget = pendingDeleteItem
    if (deleteTarget != null) {
        DeleteConfirmDialog(
            item = deleteTarget,
            palette = palette,
            deleting = deleting,
            onCancel = { if (!deleting) pendingDeleteItem = null },
            onConfirm = {
                onConfirmDelete(deleteTarget)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingleRecordDetailContent(
    item: RecordListItem,
    palette: HistoryPalette,
    deleting: Boolean,
    onClose: () -> Unit,
    onRequestDelete: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "记录详情",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = palette.ink,
        )
        IconButton(
            onClick = onClose,
            enabled = !deleting,
            modifier = Modifier.size(BlodySpacing.MinTouchTarget),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "关闭",
                tint = palette.ink,
            )
        }
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = palette.ink,
                    ),
                ) {
                    append(item.formattedValue)
                }
                withStyle(
                    SpanStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.secondary,
                    ),
                ) {
                    append(" ${item.unit.symbol}")
                }
            },
            style = MaterialTheme.typography.headlineLarge.copy(
                fontFeatureSettings = "tnum",
            ),
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        StatusLabel(
            kind = item.status.toHistoryStatusKind(),
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }

    if (item.roundingBoundaryNotice != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp)
                .background(palette.pale, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = palette.teal,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            )
            Text(
                text = item.roundingBoundaryNotice,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = palette.secondary,
            )
        }
    }

    DetailInfoRow(label = "测量时间", value = item.detailTimeText, palette = palette)
    DetailInfoRow(label = "测量时段", value = item.period.timeLabel, palette = palette)
    DetailInfoRow(label = "时段目标", value = item.targetRangeWithUnit, palette = palette)
    item.mealTag?.let { DetailInfoRow(label = "餐食", value = it.label, palette = palette) }
    item.tags.forEach { (type, detail) ->
        DetailInfoRow(
            label = type.label,
            value = detail.trim().ifEmpty { "已记录" },
            palette = palette,
        )
    }
    DetailInfoRow(
        label = "备注",
        value = item.trimmedNote.ifEmpty { "无" },
        palette = palette,
    )

    Spacer(Modifier.height(20.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onRequestDelete,
            enabled = !deleting,
            shape = RoundedCornerShape(15.dp),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
        ) {
            Text(
                text = "删除记录",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = palette.red,
            )
        }
        Button(
            onClick = onEdit,
            enabled = !deleting,
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.teal,
                contentColor = palette.onTeal,
            ),
            modifier = Modifier
                .weight(1.6f)
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
        ) {
            Text(
                text = "编辑记录",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    palette: HistoryPalette,
) {
    HorizontalDivider(color = palette.line, thickness = 1.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = palette.secondary,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = palette.ink,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClusterPickerContent(
    records: List<RecordListItem>,
    palette: HistoryPalette,
    onClose: () -> Unit,
    onSelect: (RecordListItem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "相近时间共 ${records.size} 条记录",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(BlodySpacing.MinTouchTarget),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "关闭",
                tint = palette.ink,
            )
        }
    }

    records.forEachIndexed { index, item ->
        if (index > 0) {
            HorizontalDivider(color = palette.line, thickness = 1.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                .clickable(role = Role.Button) { onSelect(item) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "${item.formattedValue} ${item.unit.symbol}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.ink,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    StatusLabel(
                        kind = item.status.toHistoryStatusKind(),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
                Text(
                    text = "${item.period.timeLabel} · ${item.detailTimeText}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.secondary,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "查看详情",
                tint = palette.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DeleteConfirmDialog(
    item: RecordListItem,
    palette: HistoryPalette,
    deleting: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "删除这条记录？",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = buildAnnotatedString {
                        append("${item.detailTimeText} · ${item.period.timeLabel}\n")
                        withStyle(
                            SpanStyle(
                                fontWeight = FontWeight.Bold,
                                color = palette.ink,
                            ),
                        ) {
                            append("${item.formattedValue} ${item.unit.symbol}")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 23.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.secondary,
                )
                Text(
                    text = "关联事件和备注将一并删除，无法恢复。",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    ),
                    color = palette.secondary,
                )
            }
        },
        dismissButton = {
            Button(
                onClick = onCancel,
                enabled = !deleting,
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.pale,
                    contentColor = palette.secondary,
                ),
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !deleting,
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.redBg,
                    contentColor = palette.red,
                ),
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = if (deleting) "删除中…" else "确认删除",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        },
    )
}
