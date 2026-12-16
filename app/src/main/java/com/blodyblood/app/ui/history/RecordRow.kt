package com.blodyblood.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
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

@Composable
fun RecordDayCard(
    items: List<RecordListItem>,
    palette: HistoryPalette,
    onRecordClick: (RecordListItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordListRow(
    item: RecordListItem,
    palette: HistoryPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = a11ySummary
            },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Top)
                .padding(top = 10.dp)
                .size(8.dp)
                .background(statusColors.dot, CircleShape),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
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
                    lineHeight = 28.sp,
                ),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${item.period.timeLabel} · ${item.clockText}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.secondary,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                if (item.selectedTagTypes.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    ) {
                        item.selectedTagTypes.forEach { tagType ->
                            Icon(
                                imageVector = tagType.iconVector(),
                                contentDescription = null,
                                tint = palette.teal,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            if (item.roundingBoundaryNotice != null) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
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

            if (item.trimmedNote.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = palette.teal,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = item.trimmedNote,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = palette.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
