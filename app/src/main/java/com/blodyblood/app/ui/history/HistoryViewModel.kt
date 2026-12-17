package com.blodyblood.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

private data class HistoryDayContext(
    val today: LocalDate = LocalDate.now(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

private data class HistoryFilterState(
    val quickFilter: HistoryQuickFilter = HistoryQuickFilter.ALL,
    val searching: Boolean = false,
    val query: String = "",
    val advancedFilter: AdvancedFilter = AdvancedFilter(),
)

data class HistoryUiState(
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val today: LocalDate = LocalDate.now(),
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
    val totalCount: Int = 0,
    val quickFilter: HistoryQuickFilter = HistoryQuickFilter.ALL,
    val searching: Boolean = false,
    val query: String = "",
    val advancedFilter: AdvancedFilter = AdvancedFilter(),
    val advancedSummary: String = "",
    val allItems: List<RecordListItem> = emptyList(),
    val groups: List<RecordDateGroup> = emptyList(),
    val deleting: Boolean = false,
) {
    val hasActiveFilters: Boolean
        get() = quickFilter != HistoryQuickFilter.ALL || query.isNotBlank() || advancedFilter.isActive
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val dayContextFlow = MutableStateFlow(HistoryDayContext())
    private val filterStateFlow = MutableStateFlow(HistoryFilterState())
    private val deletingFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            var lastMemberId: Long? = null
            familyMemberRepository.activeMember
                .map { it.id }
                .distinctUntilChanged()
                .collect { memberId ->
                    if (lastMemberId != null && lastMemberId != memberId) {
                        filterStateFlow.value = HistoryFilterState()
                    }
                    lastMemberId = memberId
                }
        }
    }

    val uiState: StateFlow<HistoryUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                dayContextFlow,
                filterStateFlow,
                deletingFlow,
            ) { allRecords, settings, dayCtx, filterState, deleting ->
                buildHistoryUiState(member, allRecords, settings, dayCtx, filterState, deleting)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HistoryUiState(),
        )

    fun refreshDayContext() {
        val current = HistoryDayContext()
        if (current != dayContextFlow.value) {
            dayContextFlow.value = current
        }
    }

    fun selectQuickFilter(filter: HistoryQuickFilter) {
        filterStateFlow.value = filterStateFlow.value.copy(quickFilter = filter)
    }

    fun openSearch() {
        filterStateFlow.value = filterStateFlow.value.copy(searching = true)
    }

    fun updateQuery(query: String) {
        filterStateFlow.value = filterStateFlow.value.copy(query = query)
    }

    fun clearQuery() {
        filterStateFlow.value = filterStateFlow.value.copy(query = "")
    }

    fun cancelSearch() {
        filterStateFlow.value = filterStateFlow.value.copy(searching = false, query = "")
    }

    fun applyAdvancedFilter(filter: AdvancedFilter) {
        filterStateFlow.value = filterStateFlow.value.copy(
            advancedFilter = filter,
        )
    }

    fun clearAdvancedFilter() {
        filterStateFlow.value = filterStateFlow.value.copy(advancedFilter = AdvancedFilter())
    }

    fun clearAllFilters() {
        filterStateFlow.value = HistoryFilterState()
    }

    fun previewCount(draft: AdvancedFilterDraft): Int {
        val state = uiState.value
        val validated = validateAdvancedFilterDraft(draft, state.unit)
        val resolved = validated.resolvedFilter ?: return 0
        return state.allItems.count { item ->
            matchesHistoryFilters(
                item = item,
                quickFilter = state.quickFilter,
                query = state.query,
                advanced = resolved,
            )
        }
    }

    fun deleteRecord(
        id: Long,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (deletingFlow.value) return
        deletingFlow.value = true
        viewModelScope.launch {
            try {
                val existing = glucoseRepository.getById(id)
                if (existing == null) {
                    onError("记录不存在或已被删除")
                } else {
                    glucoseRepository.deleteById(id)
                    onSuccess()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError("删除失败，请重试")
            } finally {
                deletingFlow.value = false
            }
        }
    }

    private fun buildHistoryUiState(
        activeMember: FamilyMember,
        allRecords: List<GlucoseRecord>,
        settings: UserSettings,
        dayCtx: HistoryDayContext,
        filterState: HistoryFilterState,
        deleting: Boolean,
    ): HistoryUiState {
        val allItems = allRecords
            .map { it.toRecordListItem(settings, dayCtx.today, dayCtx.zoneId) }
            .sortedWith(
                compareByDescending<RecordListItem> { it.localDate }
                    .thenByDescending { it.measuredAt }
                    .thenByDescending { it.id },
            )

        val filtered = allItems.filter { item ->
            matchesHistoryFilters(
                item = item,
                quickFilter = filterState.quickFilter,
                query = filterState.query,
                advanced = filterState.advancedFilter,
            )
        }

        val groups = filtered
            .groupBy { it.localDate }
            .entries
            .sortedByDescending { it.key }
            .map { (date, items) ->
                RecordDateGroup(
                    date = date,
                    headerTitle = formatDateGroupHeader(date, dayCtx.today),
                    items = items,
                )
            }

        val summary = if (filterState.advancedFilter.isActive) {
            formatAdvancedFilterSummary(filterState.advancedFilter, settings.unit, dayCtx.today)
        } else {
            ""
        }

        return HistoryUiState(
            activeMember = activeMember,
            today = dayCtx.today,
            unit = settings.unit,
            totalCount = allItems.size,
            quickFilter = filterState.quickFilter,
            searching = filterState.searching,
            query = filterState.query,
            advancedFilter = filterState.advancedFilter,
            advancedSummary = summary,
            allItems = allItems,
            groups = groups,
            deleting = deleting,
        )
    }
}
