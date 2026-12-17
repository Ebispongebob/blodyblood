package com.blodyblood.app.ui.members

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.MemberMutationResult
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.normalizeAvatarColorIndex
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MemberSwitcherUiState(
    val members: List<FamilyMember> = emptyList(),
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val addDialogSaving: Boolean = false,
    val addDialogError: String? = null,
)

@HiltViewModel
class MemberSwitcherViewModel @Inject constructor(
    private val familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val addSavingFlow = MutableStateFlow(false)
    private val addErrorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<MemberSwitcherUiState> = combine(
        familyMemberRepository.members,
        familyMemberRepository.activeMember,
        addSavingFlow,
        addErrorFlow,
    ) { members, activeMember, saving, error ->
        MemberSwitcherUiState(
            members = members,
            activeMember = activeMember,
            addDialogSaving = saving,
            addDialogError = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MemberSwitcherUiState(),
    )

    fun switchMember(memberId: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { familyMemberRepository.switchActiveMember(memberId) }
            onDone()
        }
    }

    fun clearAddError() {
        addErrorFlow.value = null
    }

    fun addMember(
        name: String,
        colorIndex: Int,
        onSuccess: (FamilyMember) -> Unit,
    ) {
        if (addSavingFlow.value) return
        addSavingFlow.value = true
        addErrorFlow.value = null
        viewModelScope.launch {
            try {
                when (val result = familyMemberRepository.addMember(name, colorIndex)) {
                    is MemberMutationResult.Success -> {
                        addSavingFlow.value = false
                        addErrorFlow.value = null
                        onSuccess(result.member)
                    }
                    is MemberMutationResult.Error -> {
                        addSavingFlow.value = false
                        addErrorFlow.value = result.message
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                addSavingFlow.value = false
                addErrorFlow.value = "添加失败，请重试"
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberSwitcherBottomSheet(
    members: List<FamilyMember>,
    activeMemberId: Long,
    onSelectMember: (FamilyMember) -> Unit,
    onAddMemberClick: () -> Unit,
    onManageMembersClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val darkTheme = isSystemInDarkTheme()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = "切换成员",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                members.forEach { member ->
                    val isCurrent = member.id == activeMemberId
                    val rowBg = if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (darkTheme) 0.45f else 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(rowBg)
                            .clickable(role = Role.Button) { onSelectMember(member) }
                            .semantics { selected = isCurrent }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MemberAvatarCircle(
                            name = member.name,
                            colorIndex = member.avatarColorIndex,
                            size = 36.dp,
                            darkTheme = darkTheme,
                        )
                        Text(
                            text = member.name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isCurrent) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "当前",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onManageMembersClick,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = "管理成员",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onAddMemberClick,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = "添加成员",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberEditDialog(
    title: String,
    initialName: String,
    initialColorIndex: Int,
    saving: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (name: String, colorIndex: Int) -> Unit,
) {
    var nameText by remember(initialName) { mutableStateOf(initialName) }
    var selectedColor by remember(initialColorIndex) {
        mutableIntStateOf(normalizeAvatarColorIndex(initialColorIndex))
    }
    val darkTheme = isSystemInDarkTheme()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = {
                        nameText = it
                        if (errorMessage != null) onClearError()
                    },
                    label = { Text("姓名") },
                    singleLine = true,
                    enabled = !saving,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        { Text(text = msg, color = MaterialTheme.colorScheme.error) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "头像颜色",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MemberAvatarPalette.forEach { option ->
                            val isSelected = selectedColor == option.index
                            val color = option.bgColor(darkTheme)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                width = 2.5.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .clickable(enabled = !saving, role = Role.RadioButton) {
                                        selectedColor = option.index
                                    }
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = "头像颜色 ${option.label}"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(nameText, selectedColor) },
                enabled = !saving,
            ) {
                Text(if (saving) "保存中…" else "保存")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !saving,
            ) {
                Text("取消")
            }
        },
    )
}
