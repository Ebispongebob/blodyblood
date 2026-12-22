package com.blodyblood.app.ui.history

import com.blodyblood.app.data.model.MealTag
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.ui.components.StatusLabel
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.CardShape
import com.blodyblood.app.ui.theme.LocalBlodyColors

fun RecordTagType.iconVector(): ImageVector = when (this) {
    RecordTagType.DIET -> Icons.Outlined.Restaurant
    RecordTagType.MEDICATION -> Icons.Outlined.Medication
    RecordTagType.EXERCISE -> Icons.AutoMirrored.Outlined.DirectionsRun
}

@Composable
fun RecordDateGroupHeader(
    title: String,
    count: Int,
    palette: HistoryPalette,
    modifier: Modifier = Modifier,
    showTimelineRail: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showTimelineRail) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(palette.secondary.copy(alpha = 0.7f), CircleShape),
                )
            }
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = if (showTimelineRail) 8.dp else 3.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.ink,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = "$count 次",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.secondary,
            )
        }
    }
}

@Composable
fun RecordTimelineGroup(
    title: String,
    items: List<RecordListItem>,
    palette: HistoryPalette,
    onRecordClick: (RecordListItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        RecordDateGroupHeader(
            title = title,
            count = items.size,
            palette = palette,
            showTimelineRail = true,
        )
        items.forEachIndexed { index, item ->
            val isLast = index == items.lastIndex
            TimelineRecordItem(
                item = item,
                isLast = isLast,
                palette = palette,
                onClick = { onRecordClick(item) },
            )
        }
    }
}

@Composable
private fun TimelineRecordItem(
    item: RecordListItem,
    isLast: Boolean,
    palette: HistoryPalette,
    onClick: () -> Unit,
) {
    val blody = LocalBlodyColors.current
    val statusKind = item.status.toHistoryStatusKind()
    val statusColors = blody.statusPalette.colorsFor(statusKind)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        // Left vertical timeline rail + status node
        Box(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            // Top connector line
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(1.5.dp)
                    .fillMaxHeight(if (isLast) 0.5f else 1f)
                    .background(palette.line),
            )
            // Node halo + dot
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(statusColors.dot.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(statusColors.dot, CircleShape),
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp, top = 5.dp, bottom = 5.dp)
                .clip(CardShape)
                .clickable(role = Role.Button, onClick = onClick),
            shape = CardShape,
            color = palette.card,
            border = BorderStroke(1.dp, palette.cardBorder),
            tonalElevation = 0.dp,
            shadowElevation = if (blody.isDark) 0.dp else 1.dp,
        ) {
            RecordListRowContent(
                item = item,
                palette = palette,
                showLeadingDot = false,
            )
        }
    }
}

@Composable
fun RecordDayCard(
    items: List<RecordListItem>,
    palette: HistoryPalette,
    onRecordClick: (RecordListItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blody = LocalBlodyColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = palette.card,
        border = BorderStroke(1.dp, palette.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = if (blody.isDark) 0.dp else 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 15.dp),
                        thickness = 1.dp,
                        color = palette.line,
                    )
                }
                RecordListRow(
                    item = item,
                    palette = palette,
                    onClick = { onRecordClick(item) },
                )
            }
        }
    }
}

@Composable
fun RecordListRow(
    item: RecordListItem,
    palette: HistoryPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        RecordListRowContent(
            item = item,
            palette = palette,
            showLeadingDot = true,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordListRowContent(
    item: RecordListItem,
    palette: HistoryPalette,
    showLeadingDot: Boolean,
) {
    val statusKind = item.status.toHistoryStatusKind()
    val statusColors = LocalBlodyColors.current.statusPalette.colorsFor(statusKind)
    val tagNames = item.selectedTagTypes.joinToString("、") { it.label }
    val a11ySummary = buildString {
        append("${item.period.timeLabel} ${item.clockText}，")
        append("${item.formattedValue} ${item.unit.symbol}，${item.status.label}")
        if (item.roundingBoundaryNotice != null) append("，换算取整，按原值分级")
        if (tagNames.isNotEmpty()) append("，关联$tagNames")
        if (item.trimmedNote.isNotEmpty()) append("，备注：${item.trimmedNote}")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .padding(horizontal = 15.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = a11ySummary
            },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLeadingDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.Top)
                    .padding(top = 10.dp)
                    .size(8.dp)
                    .background(statusColors.dot, CircleShape),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            color = palette.ink,
                        ),
                    ) {
                        append(item.formattedValue)
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = palette.secondary,
                        ),
                    ) {
                        append(" ${item.unit.symbol}")
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                    lineHeight = 26.sp,
                ),
            )

            Text(
                text = "${item.period.timeLabel} · ${item.clockText}",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.secondary,
            )

            if (item.tags.isNotEmpty() || item.trimmedNote.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.mealTag == MealTag.CHEAT_MEAL) {
                        val dark = LocalBlodyColors.current.isDark
                        Text(
                            "放纵餐",
                            modifier = Modifier.background(Color(0xFFFF7052).copy(alpha = 0.14f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            color = if (dark) Color(0xFFFFA38E) else Color(0xFFAA371F),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    item.tags.forEach { (tagType, detail) ->
                        val chipText = detail.trim().ifEmpty { tagType.label }
                        RecordMetaChip(
                            icon = tagType.iconVector(),
                            text = chipText,
                            palette = palette,
                        )
                    }
                    if (item.trimmedNote.isNotEmpty()) {
                        RecordMetaChip(
                            icon = Icons.Outlined.Description,
                            text = item.trimmedNote,
                            palette = palette,
                        )
                    }
                }
            }

            if (item.roundingBoundaryNotice != null) {
                Row(
                    modifier = Modifier.padding(top = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = palette.teal,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "换算取整，按原值分级",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = palette.teal,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusLabel(kind = statusKind)
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RecordMetaChip(
    icon: ImageVector,
    text: String,
    palette: HistoryPalette,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.pale)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.secondary,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = palette.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
