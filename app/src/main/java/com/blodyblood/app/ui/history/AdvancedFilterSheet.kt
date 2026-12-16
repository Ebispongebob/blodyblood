package com.blodyblood.app.ui.history

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.ui.theme.BlodySpacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DateFieldFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedFilterSheet(
    initialFilter: AdvancedFilter,
    unit: GlucoseUnit,
    today: LocalDate,
    previewCountProvider: (AdvancedFilterDraft) -> Int,
    onDismiss: () -> Unit,
    onApply: (AdvancedFilter) -> Unit,
) {
    val palette = rememberHistoryPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialFilter, unit) { mutableStateOf(initialFilter.toDraft(unit)) }

    val validated = remember(draft, unit) { validateAdvancedFilterDraft(draft, unit) }
    val previewCount = remember(draft, validated.isValid, previewCountProvider) {
        if (validated.isValid) previewCountProvider(draft) else 0
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "高级筛选",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
                TextButton(
                    onClick = { draft = AdvancedFilterDraft() },
                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                ) {
                    Text(
                        text = "重置",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = palette.teal,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "测量日期",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = palette.ink,
                modifier = Modifier.padding(bottom = 9.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DatePickerBox(
                    label = "开始日期",
                    date = draft.startDate,
                    defaultDate = today,
                    palette = palette,
                    onDateSelected = { draft = draft.copy(startDate = it) },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "至",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondary,
                )
                DatePickerBox(
                    label = "结束日期",
                    date = draft.endDate,
                    defaultDate = today,
                    palette = palette,
                    onDateSelected = { draft = draft.copy(endDate = it) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "血糖范围 · ${unit.symbol}",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = palette.ink,
                modifier = Modifier.padding(bottom = 9.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlucoseRangeInputBox(
                    value = draft.minValueText,
                    placeholder = "最低值",
                    unit = unit,
                    palette = palette,
                    onValueChange = { draft = draft.copy(minValueText = it) },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "至",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondary,
                )
                GlucoseRangeInputBox(
                    value = draft.maxValueText,
                    placeholder = "最高值",
                    unit = unit,
                    palette = palette,
                    onValueChange = { draft = draft.copy(maxValueText = it) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (validated.errorMessage != null) {
                Text(
                    text = validated.errorMessage,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = palette.red,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.pale,
                        contentColor = palette.secondary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                ) {
                    Text(
                        text = "取消",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                Button(
                    onClick = {
                        validated.resolvedFilter?.let(onApply)
                    },
                    enabled = validated.isValid,
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.teal,
                        contentColor = palette.onTeal,
                    ),
                    modifier = Modifier
                        .weight(2f)
                        .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                ) {
                    Text(
                        text = if (validated.isValid) "查看 $previewCount 条记录" else "查看结果",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun DatePickerBox(
    label: String,
    date: LocalDate?,
    defaultDate: LocalDate,
    palette: HistoryPalette,
    onDateSelected: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(13.dp)
    val displayText = date?.format(DateFieldFormatter) ?: "yyyy/mm/dd"

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(palette.pale)
            .border(1.dp, palette.line, shape)
            .clickable(role = Role.Button) {
                val init = date ?: defaultDate
                val dialog = DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        onDateSelected(LocalDate.of(year, month + 1, day))
                    },
                    init.year,
                    init.monthValue - 1,
                    init.dayOfMonth,
                )
                if (date != null) {
                    dialog.setButton(DatePickerDialog.BUTTON_NEUTRAL, "清除") { _, _ ->
                        onDateSelected(null)
                    }
                }
                dialog.show()
            }
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (date != null) "$label $displayText" else "$label 未选择"
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = displayText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontFeatureSettings = "tnum",
            ),
            color = if (date != null) palette.ink else palette.secondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Outlined.CalendarMonth,
            contentDescription = null,
            tint = palette.secondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun GlucoseRangeInputBox(
    value: String,
    placeholder: String,
    unit: GlucoseUnit,
    palette: HistoryPalette,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(13.dp)
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) palette.teal else palette.line
    val borderWidth = if (focused) 2.dp else 1.dp

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(palette.pale)
            .border(borderWidth, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = palette.secondary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                val filtered = raw.filter { ch ->
                    ch.isDigit() || (unit == GlucoseUnit.MMOL && ch == '.')
                }
                if (filtered.length <= 5) {
                    onValueChange(filtered)
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                color = palette.ink,
                fontFeatureSettings = "tnum",
            ),
            cursorBrush = SolidColor(palette.teal),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (unit == GlucoseUnit.MMOL) KeyboardType.Decimal else KeyboardType.Number,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = placeholder },
        )
    }
}
