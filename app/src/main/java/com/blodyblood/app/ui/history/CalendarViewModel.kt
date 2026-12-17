package com.blodyblood.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.GlucoseStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

private data class CalendarDayContext(
    val today: LocalDate = LocalDate.now(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

private data class CalendarSelection(
    val displayedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
)

data class CalendarUiState(
    val today: LocalDate = LocalDate.now(),
    val displayedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedDateHeader: String = "",
    val monthDayStatuses: Map<LocalDate, List<GlucoseStatus>> = emptyMap(),
    val selectedDayRecords: List<RecordListItem> = emptyList(),
    val allItems: List<RecordListItem> = emptyList(),
    val deleting: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val dayContextFlow = MutableStateFlow(CalendarDayContext())
    private val selectionFlow = MutableStateFlow(CalendarSelection())
    private val deletingFlow = MutableStateFlow(false)

    val uiState: StateFlow<CalendarUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                dayContextFlow,
                selectionFlow,
                deletingFlow,
            ) { allRecords, settings, dayCtx, selection, deleting ->
                buildCalendarUiState(allRecords, settings, dayCtx, selection, deleting)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = CalendarUiState(),
        )

    fun refreshDayContext() {
        val current = CalendarDayContext()
        if (current != dayContextFlow.value) {
            dayContextFlow.value = current
        }
    }

    fun moveMonth(deltaMonths: Long) {
        val today = dayContextFlow.value.today
        val currentMonth = YearMonth.from(today)
        val nextMonth = selectionFlow.value.displayedMonth.plusMonths(deltaMonths)
        val nextSelected = if (nextMonth == currentMonth) today else nextMonth.atDay(1)
        selectionFlow.value = CalendarSelection(
            displayedMonth = nextMonth,
            selectedDate = nextSelected,
        )
    }

    fun selectDate(date: LocalDate) {
        selectionFlow.value = selectionFlow.value.copy(selectedDate = date)
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()
        dayContextFlow.value = CalendarDayContext(today = today, zoneId = zoneId)
        selectionFlow.value = CalendarSelection(
            displayedMonth = YearMonth.from(today),
            selectedDate = today,
        )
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

    private fun buildCalendarUiState(
        allRecords: List<GlucoseRecord>,
        settings: UserSettings,
        dayCtx: CalendarDayContext,
        selection: CalendarSelection,
        deleting: Boolean,
    ): CalendarUiState {
        val allItems = allRecords
            .map { it.toRecordListItem(settings, dayCtx.today, dayCtx.zoneId) }
            .sortedWith(
                compareByDescending<RecordListItem> { it.localDate }
                    .thenByDescending { it.measuredAt }
                    .thenByDescending { it.id },
            )

        val monthStart = selection.displayedMonth.atDay(1)
        val monthEnd = selection.displayedMonth.atEndOfMonth()

        val monthDayStatuses = allItems
            .filter { !it.localDate.isBefore(monthStart) && !it.localDate.isAfter(monthEnd) }
            .groupBy { it.localDate }
            .mapValues { (_, items) ->
                val present = items.map { it.status }.toSet()
                CalendarStatusOrder.filter { it in present }
            }

        val selectedDayRecords = allItems.filter { it.localDate == selection.selectedDate }

        return CalendarUiState(
            today = dayCtx.today,
            displayedMonth = selection.displayedMonth,
            selectedDate = selection.selectedDate,
            selectedDateHeader = formatDateGroupHeader(selection.selectedDate, dayCtx.today),
            monthDayStatuses = monthDayStatuses,
            selectedDayRecords = selectedDayRecords,
            allItems = allItems,
            deleting = deleting,
        )
    }
}
