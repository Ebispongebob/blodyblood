package com.blodyblood.app.ui.addrecord

import com.blodyblood.app.data.model.MealTag
import com.blodyblood.app.ui.theme.LocalBlodyColors
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DinnerDining
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LunchDining
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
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
import androidx.compose.runtime.saveable.rememberSaveable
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
    var keypadExpanded by rememberSaveable { mutableStateOf(true) }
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
                title = if (state.isEditMode) "编辑血糖记录" else "记录血糖",
                subtitle = state.memberName,
                canSave = state.canSave,
                palette = palette,
                onBack = requestBack,
                showNumberPad = keypadExpanded && !imeVisible,
                onToggleNumberPad = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    keypadExpanded = imeVisible || !keypadExpanded
                },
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
                showNumberPad = keypadExpanded && !imeVisible,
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            val pinReading = keypadExpanded && !imeVisible && maxHeight < 240.dp * LocalDensity.current.fontScale
            Column(Modifier.fillMaxSize()) {
                if (pinReading) {
                    ReadingValue(
                        state = state,
                        palette = palette,
                        compact = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.cardBg)
                            .padding(horizontal = BlodySpacing.ScreenHorizontal, vertical = 4.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(bottom = BlodySpacing.CardSpacing),
                ) {
                    MorningLakeReadingHero(
                        state = state,
                        readingPinned = pinReading,
                        palette = palette,
                        onUnitSelected = viewModel::onUnitSelected,
                        onRulerValueChange = viewModel::onRulerValueChange,
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = BlodySpacing.ScreenHorizontal)
                            .padding(top = 14.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PeriodSection(
                            periods = Period.optionsFor(state.initialPeriod),
                            selected = state.period,
                            enabled = state.isInteractive,
                            palette = palette,
                            onSelectPeriod = viewModel::onPeriodSelected,
                        )

                        MeasuredTimeCard(
                            measuredAtMillis = state.measuredAtMillis,
                            enabled = state.isInteractive,
                            palette = palette,
                            onChangeMeasuredAt = viewModel::onMeasuredAtChange,
                        )

                        AssociatedTagSection(
                            tagDetails = state.tagDetails,
                            mealTag = state.mealTag,
                            onMealTagClick = viewModel::onMealTagClick,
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
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = palette.cardBg,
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
private fun PeriodSection(
    periods: List<Period>,
    selected: Period,
    enabled: Boolean,
    palette: MorningLakePalette,
    onSelectPeriod: (Period) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = palette.heroText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "测量时段",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.heroText,
            )
        }

        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val selectedLabelStyle = MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        val maxSelectedPillWidth = remember(periods, selectedLabelStyle, density) {
            val maxTextPx = periods.maxOf { period ->
                textMeasurer.measure(
                    text = period.timeLabel,
                    style = selectedLabelStyle,
                    maxLines = 1,
                    softWrap = false,
                ).size.width
            }
            with(density) { maxTextPx.toDp() } + 30.dp
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val spacing = 8.dp
            val fourColCellWidth = (maxWidth - spacing * 3) / 4f
            val columns = if (fourColCellWidth >= maxSelectedPillWidth) 4 else 2

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                periods.chunked(columns).forEach { rowPeriods ->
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

private val Period.iconVector: ImageVector
    get() = when (this) {
        Period.FASTING -> Icons.Outlined.WbTwilight
        Period.AFTER_BREAKFAST -> Icons.Outlined.FreeBreakfast
        Period.BEFORE_LUNCH -> Icons.Outlined.WbSunny
        Period.AFTER_LUNCH -> Icons.Outlined.LunchDining
        Period.AFTERNOON_SNACK -> Icons.Outlined.LocalCafe
        Period.BEFORE_DINNER -> Icons.Outlined.Restaurant
        Period.AFTER_DINNER -> Icons.Outlined.DinnerDining
        Period.EVENING_SNACK -> Icons.Outlined.Cookie
        Period.BEDTIME -> Icons.Outlined.Bedtime
        Period.DAWN -> Icons.Outlined.NightsStay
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
    val shape = RoundedCornerShape(12.dp)
    val bgColor = if (selected) palette.selectedPeriodBg else palette.unselectedPillBg
    val textColor = if (selected) palette.selectedPeriodText else palette.unselectedPillText

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(bgColor)
            .then(
                if (!selected) Modifier.border(1.dp, palette.cardBorder, shape) else Modifier,
            )
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.Check else period.iconVector,
                contentDescription = null,
                tint = if (selected) textColor else palette.accentIcon,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = period.timeLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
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

@Composable
private fun MeasuredTimeCard(
    measuredAtMillis: Long,
    enabled: Boolean,
    palette: MorningLakePalette,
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

    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = openDateTimePicker)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "测量时间 ${formatMeasuredAt(measuredAtMillis)}，点击修改"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = palette.heroSubText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "测量时间",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.heroText,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = formatMeasuredAt(measuredAtMillis),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Medium,
                ),
                color = palette.heroText,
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
@OptIn(ExperimentalLayoutApi::class)
private fun AssociatedTagSection(
    mealTag: MealTag?,
    onMealTagClick: (MealTag) -> Unit,
    tagDetails: Map<RecordTagType, String>,
    enabled: Boolean,
    palette: MorningLakePalette,
    onToggle: (RecordTagType) -> Unit,
    onDetailChange: (RecordTagType, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("关联记录", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.heroText)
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

        AnimatedVisibility(visible = RecordTagType.DIET in tagDetails) {
            val dark = LocalBlodyColors.current.isDark
            val border = if (dark) Color(0xFF262C3D) else Color(0xFFE5E7F0)
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier.fillMaxWidth().background(if (dark) Color(0xFF181C26) else Color(0xFFF4F5FA), shape)
                    .border(1.dp, border, shape).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MealTag.entries.forEach { tag ->
                        val selected = tag == mealTag
                        val accent = if (tag == MealTag.CHEAT_MEAL) {
                            if (dark) Color(0xFFFF7E5F) else Color(0xFFFF7052)
                        } else if (dark) Color(0xFF6C63FF) else Color(0xFF5B52F0)
                        val pill = RoundedCornerShape(50)
                        Row(
                            Modifier.clip(pill).background(if (selected) accent else palette.cardBg)
                                .border(1.dp, if (selected) accent else border, pill)
                                .toggleable(selected, enabled, Role.Checkbox) { onMealTagClick(tag) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (selected) Icon(Icons.Filled.Check, null, Modifier.size(15.dp), tint = Color.White)
                            Text(tag.label, fontSize = 12.sp, color = if (selected) Color.White else palette.heroText)
                        }
                    }
                }
                Text("仅用于归因分析，趋势页可临时排除", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        unfocusedBorderColor = palette.cardBorder,
                        focusedContainerColor = palette.cardBg,
                        unfocusedContainerColor = palette.cardBg,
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
    val shape = RoundedCornerShape(50)
    val bgColor = if (selected) palette.selectedTagBg else palette.cardBg
    val borderColor = if (selected) palette.selectedTagBorder else palette.cardBorder
    val textColor = if (selected) palette.selectedTagText else palette.heroText
    val iconColor = if (selected) palette.selectedTagBorder else palette.coral

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .toggleable(
                value = selected,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            )
            .padding(horizontal = 3.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = type.icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = type.label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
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
    val shape = RoundedCornerShape(14.dp)

    if (!expanded) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
                .clip(shape)
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onExpand)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                tint = palette.heroSubText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = note.ifBlank { "添加备注...（如：晚餐后快走20分钟）" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (note.isBlank()) palette.heroSubText else palette.heroText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            enabled = enabled,
            placeholder = { Text("添加备注...（如：晚餐后快走20分钟）") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = palette.accentIcon,
                    modifier = Modifier.size(18.dp),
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
            shape = shape,
            minLines = 1,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCollapse() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.selectedTagBorder,
                unfocusedBorderColor = palette.cardBorder,
                focusedContainerColor = palette.cardBg,
                unfocusedContainerColor = palette.cardBg,
                focusedTextColor = palette.heroText,
                unfocusedTextColor = palette.heroText,
                focusedPlaceholderColor = palette.heroSubText,
                unfocusedPlaceholderColor = palette.heroSubText,
            ),
        )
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.dockBg)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        HorizontalDivider(thickness = 0.75.dp, color = palette.divider)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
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
    val keyShape = RoundedCornerShape(12.dp)
    val disabledText = palette.keyText.copy(alpha = 0.38f)
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                    borderColor = Color.Transparent,
                    contentColor = if (enabled) palette.keyText else disabledText,
                    contentDescription = "小数点",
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
                    .height(BlodySpacing.MinTouchTarget)
                    .clip(keyShape)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onBackspace)
                    .semantics { contentDescription = "退格删除" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = null,
                    tint = if (enabled) palette.keyText else disabledText,
                    modifier = Modifier.size(22.dp),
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
    borderColor: Color,
    contentColor: Color,
    contentDescription: String = label,
) {
    Box(
        modifier = modifier
            .height(BlodySpacing.MinTouchTarget)
            .clip(shape)
            .background(container)
            .then(
                if (borderColor != Color.Transparent) Modifier.border(0.75.dp, borderColor, shape) else Modifier,
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = contentColor,
        )
    }
}
