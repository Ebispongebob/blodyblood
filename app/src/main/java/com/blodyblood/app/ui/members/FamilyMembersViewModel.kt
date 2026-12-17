package com.blodyblood.app.ui.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.MemberDeleteResult
import com.blodyblood.app.data.repository.MemberMutationResult
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.domain.FamilyMemberLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FamilyMemberItemUi(
    val member: FamilyMember,
    val recordCount: Int,
    val reminderCount: Int,
    val isCurrent: Boolean,
)

sealed interface MemberDialogState {
    data class Add(
        val saving: Boolean = false,
        val errorMessage: String? = null,
    ) : MemberDialogState

    data class Edit(
        val member: FamilyMember,
        val saving: Boolean = false,
        val errorMessage: String? = null,
    ) : MemberDialogState

    data class DeleteConfirm(
        val item: FamilyMemberItemUi,
        val deleting: Boolean = false,
        val errorMessage: String? = null,
    ) : MemberDialogState
}

data class FamilyMembersUiState(
    val items: List<FamilyMemberItemUi> = emptyList(),
    val canAddMore: Boolean = true,
    val canDelete: Boolean = false,
    val dialog: MemberDialogState? = null,
)

@HiltViewModel
class FamilyMembersViewModel @Inject constructor(
    private val familyMemberRepository: FamilyMemberRepository,
    glucoseRepository: GlucoseRepository,
    reminderRepository: ReminderRepository,
) : ViewModel() {

    private val dialogFlow = MutableStateFlow<MemberDialogState?>(null)

    val uiState: StateFlow<FamilyMembersUiState> = combine(
        familyMemberRepository.members,
        familyMemberRepository.activeMember,
        glucoseRepository.observeCountsByMember(),
        reminderRepository.observeScheduledCountsByMember(),
        dialogFlow,
    ) { members, activeMember, recordCounts, reminderCounts, dialog ->
        val items = members.map { member ->
            FamilyMemberItemUi(
                member = member,
                recordCount = recordCounts[member.id] ?: 0,
                reminderCount = reminderCounts[member.id] ?: 0,
                isCurrent = member.id == activeMember.id,
            )
        }
        FamilyMembersUiState(
            items = items,
            canAddMore = members.size < FamilyMemberLimits.MAX_MEMBERS,
            canDelete = members.size > 1,
            dialog = dialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = FamilyMembersUiState(),
    )

    fun openAddDialog() {
        dialogFlow.value = MemberDialogState.Add()
    }

    fun openEditDialog(member: FamilyMember) {
        dialogFlow.value = MemberDialogState.Edit(member = member)
    }

    fun openDeleteDialog(item: FamilyMemberItemUi) {
        if (!uiState.value.canDelete) return
        dialogFlow.value = MemberDialogState.DeleteConfirm(item = item)
    }

    fun dismissDialog() {
        val current = dialogFlow.value
        val busy = when (current) {
            is MemberDialogState.Add -> current.saving
            is MemberDialogState.Edit -> current.saving
            is MemberDialogState.DeleteConfirm -> current.deleting
            null -> false
        }
        if (!busy) {
            dialogFlow.value = null
        }
    }

    fun clearDialogError() {
        dialogFlow.update { current ->
            when (current) {
                is MemberDialogState.Add -> current.copy(errorMessage = null)
                is MemberDialogState.Edit -> current.copy(errorMessage = null)
                is MemberDialogState.DeleteConfirm -> current.copy(errorMessage = null)
                null -> null
            }
        }
    }

    fun switchToMember(memberId: Long, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            val switched = runCatching { familyMemberRepository.switchActiveMember(memberId) }
                .getOrDefault(false)
            if (switched) {
                val target = uiState.value.items.firstOrNull { it.member.id == memberId }?.member?.name
                if (target != null) {
                    onMessage("已切换到「$target」")
                }
            }
        }
    }

    fun submitAdd(name: String, colorIndex: Int, onMessage: (String) -> Unit) {
        val current = dialogFlow.value as? MemberDialogState.Add ?: return
        if (current.saving) return
        dialogFlow.value = current.copy(saving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                when (val result = familyMemberRepository.addMember(name, colorIndex)) {
                    is MemberMutationResult.Success -> {
                        dialogFlow.value = null
                        onMessage("已添加并切换到「${result.member.name}」")
                    }
                    is MemberMutationResult.Error -> {
                        dialogFlow.value = MemberDialogState.Add(
                            saving = false,
                            errorMessage = result.message,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                dialogFlow.value = MemberDialogState.Add(
                    saving = false,
                    errorMessage = "添加失败，请重试",
                )
            }
        }
    }

    fun submitEdit(memberId: Long, name: String, colorIndex: Int, onMessage: (String) -> Unit) {
        val current = dialogFlow.value as? MemberDialogState.Edit ?: return
        if (current.saving) return
        dialogFlow.value = current.copy(saving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                when (val result = familyMemberRepository.updateMember(memberId, name, colorIndex)) {
                    is MemberMutationResult.Success -> {
                        dialogFlow.value = null
                        onMessage("成员信息已更新")
                    }
                    is MemberMutationResult.Error -> {
                        dialogFlow.value = current.copy(
                            saving = false,
                            errorMessage = result.message,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                dialogFlow.value = current.copy(
                    saving = false,
                    errorMessage = "更新失败，请重试",
                )
            }
        }
    }

    fun confirmDelete(onMessage: (String) -> Unit) {
        val current = dialogFlow.value as? MemberDialogState.DeleteConfirm ?: return
        if (current.deleting) return
        dialogFlow.value = current.copy(deleting = true, errorMessage = null)
        viewModelScope.launch {
            try {
                when (val result = familyMemberRepository.deleteMember(current.item.member.id)) {
                    is MemberDeleteResult.Success -> {
                        dialogFlow.value = null
                        onMessage("已删除「${current.item.member.name}」")
                    }
                    is MemberDeleteResult.Error -> {
                        dialogFlow.value = current.copy(
                            deleting = false,
                            errorMessage = result.message,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                dialogFlow.value = current.copy(
                    deleting = false,
                    errorMessage = "删除失败，请重试",
                )
            }
        }
    }
}
