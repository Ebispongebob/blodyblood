package com.blodyblood.app.ui.addrecord

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.RecordTagType
import com.blodyblood.app.ui.theme.BlodySpacing
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddRecordScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: AddRecordViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberMorningLakePalette()
    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var noteExpanded by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeErrorMessage()
    }

    val requestBack: () -> Unit = {
        when {
            state.saving || state.saved -> Unit
            state.hasUnsavedChanges -> showDiscardDialog = true
            else -> onBack()
        }
    }
    BackHandler { requestBack() }

    Scaffold(
        containerColor = palette.pageBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MorningLakeTopBar(
                title = if (state.isEditMode) "${state.memberName} · 编辑记录" else "为 ${state.memberName} 记录",
                canSave = state.canSave,
                palette = palette,
                onBack = requestBack,
                onSave = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    viewModel.save()
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            MorningLakeBottomDock(
                palette = palette,
                enabled = state.canSave,
                saving = state.saving,
                saveLabel = if (state.isEditMode) "保存修改" else "保存记录",
                unit = state.unit,
                keysEnabled = state.isInteractive,
                showNumberPad = !imeVisible,
                onDigit = viewModel::onDigit,
                onDecimal = viewModel::onDecimal,
                onBackspace = viewModel::onBackspace,
                onSave = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    viewModel.save()
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState),
        ) {
            MorningLakeReadingHero(
                state = state,
                palette = palette,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BlodySpacing.ScreenHorizontal)
                    .padding(top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PeriodAndTimeSection(
                    selected = state.period,
                    measuredAtMillis = state.measuredAtMillis,
                    enabled = state.isInteractive,
                    palette = palette,
                    onSelectPeriod = viewModel::onPeriodSelected,
                    onChangeMeasuredAt = viewModel::onMeasuredAtChange,
                )

                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = palette.divider,
                )

                AssociatedTagSection(
                    tagDetails = state.tagDetails,
                    enabled = state.isInteractive,
                    palette = palette,
                    onToggle = viewModel::onTagToggled,
                    onDetailChange = viewModel::onTagDetailChange,
                )

                NoteEntrySection(
                    note = state.note,
                    expanded = noteExpanded,
                    enabled = state.isInteractive,
                    palette = palette,
                    onExpand = { noteExpanded = true },
                    onCollapse = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        noteExpanded = false
                    },
                    onNoteChange = viewModel::onNoteChange,
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(if (state.isEditMode) "放弃本次修改？" else "放弃本次录入？") },
            text = { Text(if (state.isEditMode) "已修改的内容不会保存。" else "已填写的内容不会保存。") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    onBack()
                }) { Text(if (state.isEditMode) "放弃修改" else "放弃") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("继续编辑") }
            },
        )
    }
}

@Composable
private fun PeriodAndTimeSection(
    selected: Period,
    measuredAtMillis: Long,
    enabled: Boolean,
    palette: MorningLakePalette,
    onSelectPeriod: (Period) -> Unit,
    onChangeMeasuredAt: (Long) -> Unit,
) {
    val context = LocalContext.current
    val openDateTimePicker = {
        val picked = Calendar.getInstance().apply { timeInMillis = measuredAtMillis }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val updated = (picked.clone() as Calendar).apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onChangeMeasuredAt(updated.timeInMillis)
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        val withTime = (updated.clone() as Calendar).apply {
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                        }
                        onChangeMeasuredAt(withTime.timeInMillis)
                    },
                    updated.get(Calendar.HOUR_OF_DAY),
                    updated.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            picked.get(Calendar.YEAR),
            picked.get(Calendar.MONTH),
            picked.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "测量时段",
                style = MaterialTheme.typography.titleMedium,
                color = palette.heroText,
            )

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled, role = Role.Button, onClick = openDateTimePicker)
                    .padding(horizontal = 6.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "测量时间 ${formatMeasuredAt(measuredAtMillis)}，点击修改"
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = palette.heroSubText,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = formatMeasuredAt(measuredAtMillis),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.heroSubText,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.heroSubText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val selectedLabelStyle = MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
        val maxSelectedPillWidth = remember(selectedLabelStyle, density) {
            val maxTextPx = Period.entries.maxOf { period ->
                textMeasurer.measure(
                    text = period.timeLabel,
                    style = selectedLabelStyle,
                    maxLines = 1,
                    softWrap = false,
                ).size.width
            }
            with(density) { maxTextPx.toDp() } + 31.dp
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val spacing = 8.dp
            val fourColCellWidth = (maxWidth - spacing * 3) / 4f
            val columns = if (fourColCellWidth >= maxSelectedPillWidth) 4 else 2

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Period.entries.chunked(columns).forEach { rowPeriods ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                    ) {
                        rowPeriods.forEach { period ->
                            PeriodPill(
                                period = period,
                                selected = period == selected,
                                enabled = enabled,
                                palette = palette,
                                onClick = { onSelectPeriod(period) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodPill(
    period: Period,
    selected: Boolean,
    enabled: Boolean,
    palette: MorningLakePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val bgColor = if (selected) palette.selectedPeriodBg else palette.unselectedPillBg
    val textColor = if (selected) palette.selectedPeriodText else palette.unselectedPillText

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(bgColor)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = period.timeLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatMeasuredAt(millis: Long): String {
    val target = Calendar.getInstance().apply { timeInMillis = millis }
    val now = Calendar.getInstance()
    val time = String.format(
        Locale.getDefault(),
        "%02d:%02d",
        target.get(Calendar.HOUR_OF_DAY),
        target.get(Calendar.MINUTE),
    )
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(target, now) -> "今天 $time"
        sameDay(target, yesterday) -> "昨天 $time"
        target.get(Calendar.YEAR) == now.get(Calendar.YEAR) ->
            "${target.get(Calendar.MONTH) + 1}月${target.get(Calendar.DAY_OF_MONTH)}日 $time"
        else ->
            "${target.get(Calendar.YEAR)}年${target.get(Calendar.MONTH) + 1}月${target.get(Calendar.DAY_OF_MONTH)}日 $time"
    }
}

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

@Composable
private fun AssociatedTagSection(
    tagDetails: Map<RecordTagType, String>,
    enabled: Boolean,
    palette: MorningLakePalette,
    onToggle: (RecordTagType) -> Unit,
    onDetailChange: (RecordTagType, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "关联记录",
                style = MaterialTheme.typography.titleMedium,
                color = palette.heroText,
            )
            Text(
                text = "选填",
                style = MaterialTheme.typography.labelMedium,
                color = palette.heroSubText,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RecordTagType.entries.forEach { type ->
                TagChip(
                    type = type,
                    selected = tagDetails.containsKey(type),
                    enabled = enabled,
                    palette = palette,
                    onClick = { onToggle(type) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        RecordTagType.entries.forEach { type ->
            val selected = tagDetails.containsKey(type)
            AnimatedVisibility(
                visible = selected,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                OutlinedTextField(
                    value = tagDetails[type].orEmpty(),
                    onValueChange = { onDetailChange(type, it) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    singleLine = true,
                    label = { Text("${type.label}详情") },
                    placeholder = { Text(type.presetHint) },
                    leadingIcon = {
                        Icon(
                            imageVector = type.icon,
                            contentDescription = null,
                            tint = palette.accentIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.selectedTagBorder,
                        unfocusedBorderColor = palette.divider,
                        focusedContainerColor = palette.pageBackground,
                        unfocusedContainerColor = palette.unselectedPillBg.copy(alpha = 0.6f),
                        focusedTextColor = palette.heroText,
                        unfocusedTextColor = palette.heroText,
                        focusedLabelColor = palette.accentIcon,
                        unfocusedLabelColor = palette.heroSubText,
                        focusedPlaceholderColor = palette.heroSubText,
                        unfocusedPlaceholderColor = palette.heroSubText,
                    ),
                )
            }
        }
    }
}

private val RecordTagType.icon: ImageVector
    get() = when (this) {
        RecordTagType.DIET -> Icons.Outlined.Restaurant
        RecordTagType.MEDICATION -> Icons.Outlined.Medication
        RecordTagType.EXERCISE -> Icons.AutoMirrored.Outlined.DirectionsRun
    }

@Composable
private fun TagChip(
    type: RecordTagType,
    selected: Boolean,
    enabled: Boolean,
    palette: MorningLakePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val bgColor = if (selected) palette.selectedTagBg else palette.unselectedPillBg
    val textColor = if (selected) palette.selectedTagText else palette.unselectedPillText
    val iconColor = if (selected) palette.selectedTagBorder else palette.accentIcon

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(bgColor)
            .then(
                if (selected) Modifier.border(1.dp, palette.selectedTagBorder, shape) else Modifier,
            )
            .toggleable(
                value = selected,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = type.icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = type.label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoteEntrySection(
    note: String,
    expanded: Boolean,
    enabled: Boolean,
    palette: MorningLakePalette,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onNoteChange: (String) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }

    if (!expanded) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onExpand)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                tint = palette.accentIcon,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = note.ifBlank { "添加备注..." },
                style = MaterialTheme.typography.bodyLarge,
                color = if (note.isBlank()) palette.heroSubText else palette.heroText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.heroSubText,
                modifier = Modifier.size(20.dp),
            )
        }
    } else {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                enabled = enabled,
                placeholder = { Text("添加备注...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = palette.accentIcon,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    TextButton(onClick = onCollapse) {
                        Text(
                            text = "完成",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accentIcon,
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                minLines = 1,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onCollapse() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.selectedTagBorder,
                    unfocusedBorderColor = palette.divider,
                    focusedContainerColor = palette.pageBackground,
                    unfocusedContainerColor = palette.unselectedPillBg.copy(alpha = 0.6f),
                    focusedTextColor = palette.heroText,
                    unfocusedTextColor = palette.heroText,
                    focusedPlaceholderColor = palette.heroSubText,
                    unfocusedPlaceholderColor = palette.heroSubText,
                ),
            )
        }
    }
}

@Composable
private fun MorningLakeBottomDock(
    palette: MorningLakePalette,
    enabled: Boolean,
    saving: Boolean,
    saveLabel: String,
    unit: GlucoseUnit,
    keysEnabled: Boolean,
    showNumberPad: Boolean,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    onSave: () -> Unit,
) {
    val dockShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(palette.dockBg)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showNumberPad) {
            MorningLakeNumberPad(
                unit = unit,
                enabled = keysEnabled,
                palette = palette,
                onDigit = onDigit,
                onDecimal = onDecimal,
                onBackspace = onBackspace,
            )
        }

        Button(
            onClick = onSave,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.saveEnabledBg,
                contentColor = palette.saveEnabledText,
                disabledContainerColor = palette.saveDisabledBg,
                disabledContentColor = palette.saveDisabledText,
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
        ) {
            Text(
                text = if (saving) "保存中..." else saveLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun MorningLakeNumberPad(
    unit: GlucoseUnit,
    enabled: Boolean,
    palette: MorningLakePalette,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
) {
    val keyShape = RoundedCornerShape(14.dp)
    val disabledText = palette.keyText.copy(alpha = 0.38f)
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { digit ->
                    NumPadKey(
                        label = digit,
                        enabled = enabled,
                        onClick = { onDigit(digit[0]) },
                        modifier = Modifier.weight(1f),
                        shape = keyShape,
                        container = palette.keyBg,
                        borderColor = palette.keyBorder,
                        contentColor = if (enabled) palette.keyText else disabledText,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (unit == GlucoseUnit.MMOL) {
                NumPadKey(
                    label = ".",
                    enabled = enabled,
                    onClick = onDecimal,
                    modifier = Modifier.weight(1f),
                    shape = keyShape,
                    container = Color.Transparent,
                    borderColor = null,
                    contentColor = if (enabled) palette.keyText else disabledText,
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            NumPadKey(
                label = "0",
                enabled = enabled,
                onClick = { onDigit('0') },
                modifier = Modifier.weight(1f),
                shape = keyShape,
                container = palette.keyBg,
                borderColor = palette.keyBorder,
                contentColor = if (enabled) palette.keyText else disabledText,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(keyShape)
                    .semantics {
                        contentDescription = "退格删除"
                        role = Role.Button
                    }
                    .clickable(enabled = enabled, role = Role.Button, onClick = onBackspace),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = null,
                    tint = if (enabled) palette.keyText else disabledText,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

@Composable
private fun NumPadKey(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape,
    container: Color,
    borderColor: Color?,
    contentColor: Color,
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(container)
            .then(
                if (borderColor != null) Modifier.border(0.75.dp, borderColor, shape) else Modifier,
            )
            .semantics {
                role = Role.Button
                contentDescription = if (label == ".") "小数点" else "数字 $label"
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = contentColor,
        )
    }
}
