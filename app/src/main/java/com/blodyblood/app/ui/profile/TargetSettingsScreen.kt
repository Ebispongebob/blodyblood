package com.blodyblood.app.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.domain.TargetField
import com.blodyblood.app.ui.theme.BlodySpacing

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TargetSettingsScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: TargetSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberProfilePalette()
    var showDiscardDialog by remember { mutableStateOf(false) }

    val focusRequesters = remember {
        TargetField.entries.associateWith { FocusRequester() }
    }
    val errorBringIntoView = remember { BringIntoViewRequester() }

    val handleBack: () -> Unit = {
        if (!state.saving) {
            if (state.hasUnsavedChanges) {
                showDiscardDialog = true
            } else {
                onBack()
            }
        }
    }

    BackHandler(onBack = handleBack)

    LaunchedEffect(state.errorPulse) {
        if (state.errorPulse > 0 && state.errorMessage != null) {
            state.errorField?.let { field ->
                runCatching { focusRequesters[field]?.requestFocus() }
            }
            runCatching { errorBringIntoView.bringIntoView() }
        }
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "控糖目标",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
                Text(
                    text = "${state.memberName} 的控糖目标",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.teal,
                )
            }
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
                        text = "血糖单位",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.ink,
                    )
                    UnitSegmentedSwitch(
                        selected = state.unit,
                        enabled = !state.loading && !state.saving,
                        palette = palette,
                        onSelect = viewModel::selectUnit,
                    )
                    Text(
                        text = "切换单位只改变显示方式，原始读数会保留。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondary,
                    )
                }
            }

            val fastingErrorMsg = if (
                state.errorField == TargetField.FASTING_LOWER || state.errorField == TargetField.FASTING_UPPER
            ) {
                state.errorMessage
            } else {
                null
            }
            TargetRangeEditCard(
                title = "空腹目标",
                unit = state.unit,
                lowerValue = state.fastingLower.text,
                upperValue = state.fastingUpper.text,
                lowerError = state.errorField == TargetField.FASTING_LOWER,
                upperError = state.errorField == TargetField.FASTING_UPPER,
                errorMessage = fastingErrorMsg,
                lowerFocusRequester = focusRequesters.getValue(TargetField.FASTING_LOWER),
                upperFocusRequester = focusRequesters.getValue(TargetField.FASTING_UPPER),
                enabled = !state.loading && !state.saving,
                description = "适用于空腹、睡前、凌晨及历史餐前记录。",
                palette = palette,
                onLowerChange = { viewModel.onFieldChange(TargetField.FASTING_LOWER, it) },
                onUpperChange = { viewModel.onFieldChange(TargetField.FASTING_UPPER, it) },
            )

            val postMealErrorMsg = if (
                state.errorField == TargetField.POST_MEAL_LOWER || state.errorField == TargetField.POST_MEAL_UPPER
            ) {
                state.errorMessage
            } else {
                null
            }
            TargetRangeEditCard(
                title = "餐后目标",
                unit = state.unit,
                lowerValue = state.postMealLower.text,
                upperValue = state.postMealUpper.text,
                lowerError = state.errorField == TargetField.POST_MEAL_LOWER,
                upperError = state.errorField == TargetField.POST_MEAL_UPPER,
                errorMessage = postMealErrorMsg,
                lowerFocusRequester = focusRequesters.getValue(TargetField.POST_MEAL_LOWER),
                upperFocusRequester = focusRequesters.getValue(TargetField.POST_MEAL_UPPER),
                enabled = !state.loading && !state.saving,
                description = "适用于早餐后、午餐后、下午加餐、晚餐后和晚上加餐。",
                palette = palette,
                onLowerChange = { viewModel.onFieldChange(TargetField.POST_MEAL_LOWER, it) },
                onUpperChange = { viewModel.onFieldChange(TargetField.POST_MEAL_UPPER, it) },
            )

            if (state.errorField == null && !state.errorMessage.isNullOrBlank()) {
                Text(
                    text = state.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.red,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(errorBringIntoView)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "具体控糖目标请遵医嘱",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(vertical = 8.dp),
                )
                TextButton(
                    onClick = viewModel::restoreDefaults,
                    enabled = !state.loading && !state.saving,
                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                ) {
                    Text(
                        text = "恢复默认值",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = palette.teal,
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = palette.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            ) {
                HorizontalDivider(color = palette.line, thickness = 1.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = { viewModel.save(onSaved = onSaved) },
                        enabled = !state.loading && !state.saving,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.teal,
                            contentColor = palette.onTeal,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp),
                    ) {
                        if (state.saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = palette.onTeal,
                            )
                        } else {
                            Text(
                                text = "保存设置",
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

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = palette.card,
            titleContentColor = palette.ink,
            textContentColor = palette.secondary,
            title = {
                Text(
                    text = "放弃未保存的更改？",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            },
            text = {
                Text(
                    text = "保留当前生效的目标和单位。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                ) {
                    Text(
                        text = "继续编辑",
                        color = palette.teal,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
                ) {
                    Text(
                        text = "放弃更改",
                        color = palette.red,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }
}

@Composable
private fun UnitSegmentedSwitch(
    selected: GlucoseUnit,
    enabled: Boolean,
    palette: ProfilePalette,
    onSelect: (GlucoseUnit) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.pale)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        GlucoseUnit.entries.forEach { unit ->
            val isSelected = unit == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) palette.teal else Color.Transparent)
                    .selectable(
                        selected = isSelected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(unit) },
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = unit.symbol,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isSelected) palette.onTeal else palette.ink,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetRangeEditCard(
    title: String,
    unit: GlucoseUnit,
    lowerValue: String,
    upperValue: String,
    lowerError: Boolean,
    upperError: Boolean,
    errorMessage: String?,
    lowerFocusRequester: FocusRequester,
    upperFocusRequester: FocusRequester,
    enabled: Boolean,
    description: String,
    palette: ProfilePalette,
    onLowerChange: (String) -> Unit,
    onUpperChange: (String) -> Unit,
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
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.ink,
                )
                Text(
                    text = unit.symbol,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                TargetNumberField(
                    label = "下限",
                    contentDesc = "${title}下限",
                    value = lowerValue,
                    unit = unit,
                    isError = lowerError,
                    enabled = enabled,
                    focusRequester = lowerFocusRequester,
                    palette = palette,
                    onValueChange = onLowerChange,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier.height(52.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "–",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.secondary,
                    )
                }
                TargetNumberField(
                    label = "上限",
                    contentDesc = "${title}上限",
                    value = upperValue,
                    unit = unit,
                    isError = upperError,
                    enabled = enabled,
                    focusRequester = upperFocusRequester,
                    palette = palette,
                    onValueChange = onUpperChange,
                    modifier = Modifier.weight(1f),
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.red,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondary,
            )
        }
    }
}

@Composable
private fun TargetNumberField(
    label: String,
    contentDesc: String,
    value: String,
    unit: GlucoseUnit,
    isError: Boolean,
    enabled: Boolean,
    focusRequester: FocusRequester,
    palette: ProfilePalette,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = when {
        isError -> palette.red
        focused -> palette.teal
        else -> palette.line
    }
    val borderWidth = if (isError || focused) 2.dp else 1.dp
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier,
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
                .clickable(enabled = enabled) { runCatching { focusRequester.requestFocus() } }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    fontFeatureSettings = "tnum",
                ),
                cursorBrush = SolidColor(palette.teal),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (unit == GlucoseUnit.MMOL) KeyboardType.Decimal else KeyboardType.Number,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = contentDesc },
            )
        }
    }
}
