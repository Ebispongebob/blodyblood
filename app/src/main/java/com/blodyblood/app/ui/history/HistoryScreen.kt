package com.blodyblood.app.ui.history

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.ui.members.MemberSwitcherPill
import com.blodyblood.app.ui.theme.BlodySpacing

@Composable
fun HistoryScreen(
    onCalendarClick: () -> Unit,
    onAddRecordClick: () -> Unit,
    onEditRecordClick: (Long) -> Unit,
    onRecordDeleted: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenMemberSwitcher: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = rememberHistoryPalette()
    val listState = rememberLazyListState()
    val chipRowState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var showFilterSheet by remember { mutableStateOf(false) }
    var selectedRecordId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.activeMember.id) {
        selectedRecordId = null
        showFilterSheet = false
    }

    val selectedRecord = remember(selectedRecordId, state.allItems) {
        selectedRecordId?.let { id -> state.allItems.firstOrNull { it.id == id } }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDayContext()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                viewModel.refreshDayContext()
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

    LaunchedEffect(state.quickFilter) {
        val idx = HistoryQuickFilter.entries.indexOf(state.quickFilter)
        if (idx >= 0) {
            chipRowState.animateScrollToItem(idx)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.skyTop, palette.pageBackground),
                    ),
                )
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            if (state.searching) {
                HistorySearchBar(
                    query = state.query,
                    hasAdvancedFilter = state.advancedFilter.isActive,
                    palette = palette,
                    onQueryChange = viewModel::updateQuery,
                    onClearQuery = viewModel::clearQuery,
                    onFilterClick = { showFilterSheet = true },
                    onCancel = viewModel::cancelSearch,
                )
            } else {
                HistoryTopBar(
                    activeMember = state.activeMember,
                    hasAdvancedFilter = state.advancedFilter.isActive,
                    palette = palette,
                    onOpenMemberSwitcher = onOpenMemberSwitcher,
                    onCalendarClick = onCalendarClick,
                    onSearchClick = viewModel::openSearch,
                    onFilterClick = { showFilterSheet = true },
                )
            }

            LazyRow(
                state = chipRowState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(HistoryQuickFilter.entries) { _, chip ->
                    val isSelected = state.quickFilter == chip
                    QuickFilterChip(
                        label = chip.label,
                        selected = isSelected,
                        palette = palette,
                        onClick = { viewModel.selectQuickFilter(chip) },
                    )
                }
            }

            if (state.advancedSummary.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.advancedSummary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.teal,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = viewModel::clearAdvancedFilter,
                        modifier = Modifier.size(BlodySpacing.MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "移除高级筛选",
                            tint = palette.teal,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(4.dp))
            }
        }

        if (state.groups.isEmpty()) {
            HistoryEmptyState(
                hasAnyData = state.totalCount > 0,
                palette = palette,
                onAddRecord = onAddRecordClick,
                onClearFilters = viewModel::clearAllFilters,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                state.groups.forEach { group ->
                    item(key = "group_${group.date}") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            RecordDateGroupHeader(
                                title = group.headerTitle,
                                count = group.items.size,
                                palette = palette,
                            )
                            RecordDayCard(
                                items = group.items,
                                palette = palette,
                                onRecordClick = { selectedRecordId = it.id },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        AdvancedFilterSheet(
            initialFilter = state.advancedFilter,
            unit = state.unit,
            today = state.today,
            previewCountProvider = viewModel::previewCount,
            onDismiss = { showFilterSheet = false },
            onApply = { applied ->
                viewModel.applyAdvancedFilter(applied)
                showFilterSheet = false
            },
        )
    }

    if (selectedRecord != null) {
        RecordDetailSheet(
            records = listOf(selectedRecord),
            deleting = state.deleting,
            onDismiss = { selectedRecordId = null },
            onEdit = { item ->
                selectedRecordId = null
                onEditRecordClick(item.id)
            },
            onConfirmDelete = { item ->
                viewModel.deleteRecord(
                    id = item.id,
                    onSuccess = {
                        selectedRecordId = null
                        onRecordDeleted()
                    },
                    onError = { msg ->
                        onShowMessage(msg)
                    },
                )
            },
        )
    }
}

@Composable
private fun HistoryTopBar(
    activeMember: FamilyMember,
    hasAdvancedFilter: Boolean,
    palette: HistoryPalette,
    onOpenMemberSwitcher: () -> Unit,
    onCalendarClick: () -> Unit,
    onSearchClick: () -> Unit,
    onFilterClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "历史记录",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                ),
                color = palette.ink,
                maxLines = 1,
            )
            MemberSwitcherPill(
                member = activeMember,
                onClick = onOpenMemberSwitcher,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onCalendarClick,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = "血糖日历",
                    tint = palette.ink,
                )
            }
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "搜索",
                    tint = palette.ink,
                )
            }
            FilterActionButton(
                hasActiveFilter = hasAdvancedFilter,
                palette = palette,
                onClick = onFilterClick,
            )
        }
    }
}

@Composable
private fun HistorySearchBar(
    query: String,
    hasAdvancedFilter: Boolean,
    palette: HistoryPalette,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onFilterClick: () -> Unit,
    onCancel: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val fieldShape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 46.dp)
                .clip(fieldShape)
                .background(palette.card)
                .border(1.dp, palette.line, fieldShape)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = palette.secondary,
                modifier = Modifier.size(20.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "搜备注、事件或时段",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = palette.secondary,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        color = palette.ink,
                    ),
                    cursorBrush = SolidColor(palette.teal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = "搜索历史记录" },
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClearQuery,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "清空搜索词",
                        tint = palette.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        FilterActionButton(
            hasActiveFilter = hasAdvancedFilter,
            palette = palette,
            onClick = onFilterClick,
        )

        TextButton(
            onClick = onCancel,
            modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
        ) {
            Text(
                text = "取消",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = palette.teal,
            )
        }
    }
}

@Composable
private fun FilterActionButton(
    hasActiveFilter: Boolean,
    palette: HistoryPalette,
    onClick: () -> Unit,
) {
    Box(modifier = Modifier.size(BlodySpacing.MinTouchTarget)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = if (hasActiveFilter) "高级筛选（已启用）" else "高级筛选",
                tint = palette.ink,
            )
        }
        if (hasActiveFilter) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(8.dp)
                    .background(palette.teal, CircleShape),
            )
        }
    }
}

@Composable
private fun QuickFilterChip(
    label: String,
    selected: Boolean,
    palette: HistoryPalette,
    onClick: () -> Unit,
) {
    val bg = if (selected) palette.teal else palette.card
    val fg = if (selected) palette.onTeal else palette.ink
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun HistoryEmptyState(
    hasAnyData: Boolean,
    palette: HistoryPalette,
    onAddRecord: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Icon(
            imageVector = if (hasAnyData) Icons.Outlined.Search else Icons.AutoMirrored.Outlined.ReceiptLong,
            contentDescription = null,
            tint = palette.teal,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (hasAnyData) "没有符合条件的记录" else "还没有血糖记录",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = palette.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = if (hasAnyData) onClearFilters else onAddRecord,
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.active,
                contentColor = palette.teal,
            ),
            modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
        ) {
            Text(
                text = if (hasAnyData) "清除全部条件" else "记录血糖",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
