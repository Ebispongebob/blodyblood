package com.blodyblood.app.ui.addrecord

import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.domain.GlucoseThresholds
import com.blodyblood.app.ui.components.BlodyCard
import com.blodyblood.app.ui.components.StatusChip
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.KeyReadingTextStyle
import com.blodyblood.app.ui.theme.LocalBlodyColors
import com.blodyblood.app.ui.theme.StatusKind
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class MorningLakePalette(
    val pageBackground: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val heroText: Color,
    val heroSubText: Color,
    val emptyPillBg: Color,
    val emptyPillText: Color,
    val errorPillBg: Color,
    val errorPillText: Color,
    val unselectedPillBg: Color,
    val unselectedPillText: Color,
    val selectedPeriodBg: Color,
    val selectedPeriodText: Color,
    val selectedTagBg: Color,
    val selectedTagBorder: Color,
    val selectedTagText: Color,
    val accentIcon: Color,
    val coral: Color,
    val divider: Color,
    val dockBg: Color,
    val keyBg: Color,
    val keyBorder: Color,
    val keyText: Color,
    val saveEnabledBg: Color,
    val saveEnabledText: Color,
    val saveDisabledBg: Color,
    val saveDisabledText: Color,
    val isDark: Boolean,
)

@Composable
internal fun rememberMorningLakePalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): MorningLakePalette {
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    return MorningLakePalette(
        pageBackground = scheme.background,
        cardBg = blody.card,
        cardBorder = blody.cardBorder,
        heroText = scheme.onSurface,
        heroSubText = scheme.onSurfaceVariant,
        emptyPillBg = blody.surfaceVariant,
        emptyPillText = scheme.onSurfaceVariant,
        errorPillBg = blody.statusPalette.critical.container,
        errorPillText = blody.statusPalette.critical.text,
        unselectedPillBg = blody.card,
        unselectedPillText = scheme.onSurface,
        selectedPeriodBg = scheme.primary,
        selectedPeriodText = scheme.onPrimary,
        selectedTagBg = scheme.primaryContainer,
        selectedTagBorder = scheme.primary,
        selectedTagText = scheme.primary,
        accentIcon = scheme.primary,
        coral = scheme.secondary,
        divider = scheme.outlineVariant,
        dockBg = blody.keypadContainer,
        keyBg = if (darkTheme) Color(0xFF232838) else Color(0xFFFFFFFF),
        keyBorder = scheme.outlineVariant,
        keyText = scheme.onSurface,
        saveEnabledBg = scheme.primary,
        saveEnabledText = scheme.onPrimary,
        saveDisabledBg = if (darkTheme) Color(0xFF232838) else Color(0xFFDDE0EC),
        saveDisabledText = scheme.onSurfaceVariant.copy(alpha = 0.6f),
        isDark = darkTheme,
    )
}

@Composable
internal fun MorningLakeTopBar(
    title: String = "记录血糖",
    subtitle: String? = null,
    canSave: Boolean,
    palette: MorningLakePalette,
    onBack: () -> Unit,
    showNumberPad: Boolean,
    onToggleNumberPad: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.cardBg)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.heroText,
                )
            }

            IconButton(
                onClick = onToggleNumberPad,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 48.dp),
            ) {
                Icon(
                    imageVector = if (showNumberPad) Icons.Outlined.KeyboardHide else Icons.Outlined.Keyboard,
                    contentDescription = if (showNumberPad) "收起数字键盘" else "展开数字键盘",
                    tint = palette.heroText,
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 94.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.heroText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.heroSubText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TextButton(
                onClick = onSave,
                enabled = canSave,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(48.dp),
            ) {
                Text(
                    text = "保存",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (canSave) {
                        palette.coral
                    } else {
                        palette.heroSubText.copy(alpha = 0.45f)
                    },
                )
            }
        }
        HorizontalDivider(thickness = 0.75.dp, color = palette.divider)
    }
}

@Composable
internal fun ReadingValue(
    state: AddRecordUiState,
    palette: MorningLakePalette,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val statusPalette = LocalBlodyColors.current.statusPalette
    val displayValue = if (state.isEmpty) "—" else state.input
    val displayColor = when (state.status) {
        GlucoseStatus.LOW -> statusPalette.low.text
        GlucoseStatus.HIGH -> statusPalette.high.text
        GlucoseStatus.CRITICAL -> statusPalette.critical.text
        else -> palette.heroText
    }

    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "当前血糖 ${state.input.ifEmpty { "未输入" }} ${state.unit.symbol}"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = displayValue,
            style = if (compact) KeyReadingTextStyle.copy(fontSize = 28.sp, lineHeight = 34.sp) else KeyReadingTextStyle,
            color = displayColor,
        )
        Text(
            text = state.unit.symbol,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
            color = palette.heroSubText,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MorningLakeReadingHero(
    state: AddRecordUiState,
    readingPinned: Boolean,
    palette: MorningLakePalette,
    onUnitSelected: (GlucoseUnit) -> Unit,
    onRulerValueChange: (Double) -> Unit,
) {
    val status = state.status
    val kind = status?.let { statusKind(it) }
    BlodyCard(
        modifier = Modifier
            .padding(horizontal = BlodySpacing.ScreenHorizontal)
            .padding(top = 12.dp),
        contentPadding = 16.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = "当前血糖 (${state.unit.symbol})",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.heroSubText,
            )

            UnitSegmentedToggle(
                selected = state.unit,
                enabled = state.isInteractive,
                palette = palette,
                onSelect = onUnitSelected,
            )
        }

        Spacer(Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!readingPinned) ReadingValue(state, palette)

            when {
                kind != null -> {
                    val label = if (kind == StatusKind.NORMAL) "正常范围" else kind.label
                    StatusChip(
                        kind = kind,
                        text = label,
                        useCheckIconForNormal = true,
                    )
                }
                state.isEmpty -> {
                    Text(
                        text = "待输入",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.emptyPillText,
                        modifier = Modifier
                            .background(palette.emptyPillBg, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                else -> {
                    val message = state.validationMessage.orEmpty()
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = palette.errorPillText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .background(palette.errorPillBg, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = state.targetRangeHint,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.heroSubText,
        )

        Spacer(Modifier.height(12.dp))

        GlucoseScaleRuler(
            currentValue = state.inputValue,
            unit = state.unit,
            enabled = state.isInteractive,
            palette = palette,
            onValueChange = onRulerValueChange,
        )
    }
}

@Composable
private fun UnitSegmentedToggle(
    selected: GlucoseUnit,
    enabled: Boolean,
    palette: MorningLakePalette,
    onSelect: (GlucoseUnit) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.dockBg)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GlucoseUnit.entries.forEach { unit ->
            val isSelected = unit == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) palette.cardBg else Color.Transparent)
                    .clickable(enabled = enabled, role = Role.Tab) { onSelect(unit) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = unit.symbol,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (isSelected) palette.heroText else palette.heroSubText,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun GlucoseScaleRuler(
    currentValue: Double?,
    unit: GlucoseUnit,
    enabled: Boolean,
    palette: MorningLakePalette,
    onValueChange: (Double) -> Unit,
) {
    val defaultVal = if (unit == GlucoseUnit.MMOL) 6.0 else 108.0
    val minVal = if (unit == GlucoseUnit.MMOL) GlucoseThresholds.VALID_MIN_MMOL else GlucoseThresholds.VALID_MIN_MGDL.toDouble()
    val maxVal = if (unit == GlucoseUnit.MMOL) GlucoseThresholds.VALID_MAX_MMOL else GlucoseThresholds.VALID_MAX_MGDL.toDouble()
    val step = if (unit == GlucoseUnit.MMOL) 0.1 else 1.0
    val majorStep = if (unit == GlucoseUnit.MMOL) 10 else 20 // in steps
    val midStep = if (unit == GlucoseUnit.MMOL) 5 else 10

    val centerValue = (currentValue ?: defaultVal).coerceIn(minVal, maxVal)
    val currentCenter by rememberUpdatedState(centerValue)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    val textMeasurer = rememberTextMeasurer()
    val labelStyle = remember(palette.heroSubText) {
        TextStyle(
            fontSize = 11.sp,
            color = palette.heroSubText,
            fontFeatureSettings = "tnum",
        )
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .semantics {
                contentDescription = "血糖刻度尺，左右拖动可调节血糖值"
            }
            .pointerInput(unit, enabled) {
                if (!enabled) return@pointerInput
                val pxPerStep = if (unit == GlucoseUnit.MMOL) 7.dp.toPx() else 4.dp.toPx()
                var dragAccumPx = 0f
                var dragValue = currentCenter
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAccumPx = 0f
                        dragValue = currentCenter
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumPx += dragAmount
                        val deltaSteps = (-dragAccumPx / pxPerStep).toInt()
                        if (deltaSteps != 0) {
                            dragAccumPx += deltaSteps * pxPerStep
                            dragValue = (dragValue + deltaSteps * step).coerceIn(minVal, maxVal)
                            currentOnValueChange(dragValue)
                        }
                    },
                )
            },
    ) {
        val centerX = size.width / 2f
        val pxPerStep = if (unit == GlucoseUnit.MMOL) 7.dp.toPx() else 4.dp.toPx()
        val halfVisibleSteps = (centerX / pxPerStep).toInt() + 2
        val currentStepIndex = (centerValue / step).roundToInt()
        val minStepIndex = (minVal / step).roundToInt()
        val maxStepIndex = (maxVal / step).roundToInt()

        val rulerBaselineY = 38.dp.toPx()
        val labelY = 44.dp.toPx()

        val startIdx = (currentStepIndex - halfVisibleSteps).coerceAtLeast(minStepIndex)
        val endIdx = (currentStepIndex + halfVisibleSteps).coerceAtMost(maxStepIndex)

        for (idx in startIdx..endIdx) {
            val x = centerX + (idx - currentStepIndex) * pxPerStep
            if (x < 0f || x > size.width) continue

            val distFromCenter = kotlin.math.abs(x - centerX) / (size.width / 2f)
            val edgeAlpha = (1f - distFromCenter * 0.7f).coerceIn(0.18f, 1f)

            val isMajor = idx % majorStep == 0
            val isMid = !isMajor && idx % midStep == 0

            val tickHeight = when {
                isMajor -> 22.dp.toPx()
                isMid -> 15.dp.toPx()
                else -> 9.dp.toPx()
            }
            val tickWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
            val tickColor = if (isMajor) {
                palette.heroSubText.copy(alpha = 0.75f * edgeAlpha)
            } else {
                palette.divider.copy(alpha = edgeAlpha)
            }

            drawLine(
                color = tickColor,
                start = Offset(x, rulerBaselineY - tickHeight),
                end = Offset(x, rulerBaselineY),
                strokeWidth = tickWidth,
                cap = StrokeCap.Round,
            )

            if (isMajor) {
                val labelText = if (unit == GlucoseUnit.MMOL) {
                    (idx / 10).toString()
                } else {
                    idx.toString()
                }
                val measured = textMeasurer.measure(labelText, labelStyle)
                val labelLeft = x - measured.size.width / 2f
                if (labelLeft >= 0f && labelLeft + measured.size.width <= size.width) {
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(labelLeft, labelY),
                        alpha = edgeAlpha,
                    )
                }
            }
        }

        // Active center Electric Indigo pin indicator
        val indicatorColor = palette.accentIcon
        drawLine(
            color = indicatorColor,
            start = Offset(centerX, 12.dp.toPx()),
            end = Offset(centerX, rulerBaselineY + 4.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawRoundRect(
            color = indicatorColor,
            topLeft = Offset(centerX - 6.dp.toPx(), 2.dp.toPx()),
            size = Size(12.dp.toPx(), 16.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
        )
    }
}

private fun statusKind(status: GlucoseStatus): StatusKind = when (status) {
    GlucoseStatus.LOW -> StatusKind.LOW
    GlucoseStatus.NORMAL -> StatusKind.NORMAL
    GlucoseStatus.HIGH -> StatusKind.HIGH
    GlucoseStatus.CRITICAL -> StatusKind.CRITICAL
}
