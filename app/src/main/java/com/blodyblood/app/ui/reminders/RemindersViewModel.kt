package com.blodyblood.app.ui.reminders

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.PostMealTimerState
import com.blodyblood.app.data.repository.PostMealTimerStatus
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.reminder.ReminderAlarmScheduler
import com.blodyblood.app.reminder.ReminderDeliveryStore
import com.blodyblood.app.reminder.ReminderNotificationHelper
import com.blodyblood.app.reminder.ReminderPermissionHelper
import com.blodyblood.app.reminder.ReminderPermissionStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RemindersUiState(
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val timerState: PostMealTimerState = PostMealTimerState(),
    val timerOwnerName: String? = null,
    val isTimerOwnedByActiveMember: Boolean = true,
    val reminders: List<Reminder> = emptyList(),
    val enabledCount: Int = 0,
    val permissionStatus: ReminderPermissionStatus = ReminderPermissionStatus(
        runtimeNotificationGranted = true,
        appNotificationsEnabled = true,
        disabledChannelNames = emptyList(),
        exactAlarmAllowed = true,
        requiresNotificationRuntimePermission = false,
        requiresExactAlarmSetting = false,
    ),
    val notificationPermissionRequested: Boolean = false,
    val busyReminderIds: Set<Long> = emptySet(),
    val timerBusy: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RemindersViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderRepository: ReminderRepository,
    private val familyMemberRepository: FamilyMemberRepository,
    private val postMealTimerRepository: PostMealTimerRepository,
    private val scheduler: ReminderAlarmScheduler,
    private val deliveryStore: ReminderDeliveryStore,
) : ViewModel() {

    private val permissionStatusFlow = MutableStateFlow(ReminderPermissionHelper.inspect(context))
    private val busyReminderIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    private val timerBusyFlow = MutableStateFlow(false)

    val uiState: StateFlow<RemindersUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                reminderRepository.observeByMember(member.id),
                familyMemberRepository.members,
                postMealTimerRepository.state,
                permissionStatusFlow,
                combine(
                    postMealTimerRepository.notificationPermissionRequested,
                    busyReminderIdsFlow,
                    timerBusyFlow,
                ) { permRequested, busyIds, timerBusy -> Triple(permRequested, busyIds, timerBusy) },
            ) { allReminders, allMembers, timerState, permStatus, (permRequested, busyIds, timerBusy) ->
                val scheduled = allReminders.filter { it.type != ReminderType.POST_MEAL_TIMER }
                val ownerName = if (timerState.isActive) {
                    allMembers.firstOrNull { it.id == timerState.memberId }?.name
                } else {
                    null
                }
                val ownedByActive = !timerState.isActive || timerState.memberId == member.id
                RemindersUiState(
                    activeMember = member,
                    timerState = timerState,
                    timerOwnerName = ownerName,
                    isTimerOwnedByActiveMember = ownedByActive,
                    reminders = scheduled,
                    enabledCount = scheduled.count { it.enabled },
                    permissionStatus = permStatus,
                    notificationPermissionRequested = permRequested,
                    busyReminderIds = busyIds,
                    timerBusy = timerBusy,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = RemindersUiState(permissionStatus = permissionStatusFlow.value),
        )

    fun currentBootCount(): Int = postMealTimerRepository.currentBootCount()

    fun refreshPermissionsAndSync() {
        val status = ReminderPermissionHelper.inspect(context)
        permissionStatusFlow.value = status
        viewModelScope.launch {
            checkTimerDueIfNeeded()
        }
    }

    fun markNotificationPermissionRequested() {
        viewModelScope.launch {
            postMealTimerRepository.markNotificationPermissionRequested()
        }
    }

    fun checkTimerDueIfNeeded() {
        viewModelScope.launch {
            val current = postMealTimerRepository.currentState()
            if (current.status != PostMealTimerStatus.RUNNING || current.period == null) return@launch
            val remaining = current.remainingMillis(
                nowWallMillis = System.currentTimeMillis(),
                nowElapsedRealtime = SystemClock.elapsedRealtime(),
                currentBootCount = postMealTimerRepository.currentBootCount(),
            )
            if (remaining <= 0L) {
                val firstDue = postMealTimerRepository.markDue(
                    instanceId = current.instanceId,
                    notified = true,
                )
                if (firstDue) {
                    val memberName = runCatching { familyMemberRepository.getById(current.memberId)?.name }.getOrNull()
                    ReminderNotificationHelper.showPostMealDue(
                        context = context,
                        period = current.period,
                        instanceId = current.instanceId,
                        memberId = current.memberId,
                        memberName = memberName,
                    )
                }
            }
        }
    }

    fun startPostMealTimer(
        period: Period,
        onMessage: (String) -> Unit,
    ) {
        if (timerBusyFlow.value) return
        timerBusyFlow.value = true
        viewModelScope.launch {
            try {
                val activeMember = familyMemberRepository.getActiveMember()
                val existingTimer = postMealTimerRepository.currentState()
                if (existingTimer.isActive && existingTimer.memberId != activeMember.id) {
                    val ownerName = runCatching { familyMemberRepository.getById(existingTimer.memberId)?.name }
                        .getOrNull() ?: "其他成员"
                    onMessage("${ownerName} 的餐后计时进行中，请先处理后再开启新计时")
                    return@launch
                }
                scheduler.cancelPostMealTimer()
                val started = postMealTimerRepository.start(period, activeMember.id)
                val scheduleResult = scheduler.schedulePostMealTimer(started)
                val perm = ReminderPermissionHelper.inspect(context)
                permissionStatusFlow.value = perm

                val msg = when {
                    !scheduleResult.scheduled -> "已开始本地计时，但系统调度失败，请留意计时卡片"
                    !perm.canPostNotifications -> "已开始${period.timeLabel} 2 小时计时，通知已关闭，到点无法收到通知"
                    !scheduleResult.exact -> "已开始${period.timeLabel} 2 小时计时，未开启精确闹钟，提醒可能略有延迟"
                    else -> "已开始${period.timeLabel} 2 小时计时"
                }
                onMessage(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onMessage("开始计时失败，请重试")
            } finally {
                timerBusyFlow.value = false
            }
        }
    }

    fun cancelPostMealTimer(onMessage: (String) -> Unit) {
        if (timerBusyFlow.value) return
        timerBusyFlow.value = true
        viewModelScope.launch {
            try {
                val current = postMealTimerRepository.currentState()
                scheduler.cancelPostMealTimer()
                if (current.isActive) {
                    postMealTimerRepository.clear(current.instanceId)
                }
                onMessage("已取消本次计时")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onMessage("取消失败，请重试")
            } finally {
                timerBusyFlow.value = false
            }
        }
    }

    fun completePostMealTimerEarly(
        onOpenAddRecord: (Period) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (timerBusyFlow.value) return
        timerBusyFlow.value = true
        viewModelScope.launch {
            try {
                val current = postMealTimerRepository.currentState()
                val period = current.period ?: return@launch
                scheduler.cancelPostMealTimer()
                postMealTimerRepository.clear(current.instanceId)
                onOpenAddRecord(period)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onError("操作失败，请重试")
            } finally {
                timerBusyFlow.value = false
            }
        }
    }

    fun dismissDueTimer(onMessage: (String) -> Unit) {
        if (timerBusyFlow.value) return
        timerBusyFlow.value = true
        viewModelScope.launch {
            try {
                val current = postMealTimerRepository.currentState()
                ReminderNotificationHelper.cancelPostMealNotification(context)
                if (current.isActive) {
                    postMealTimerRepository.clear(current.instanceId)
                }
                onMessage("已关闭本次餐后提醒")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onMessage("关闭失败，请重试")
            } finally {
                timerBusyFlow.value = false
            }
        }
    }

    fun recordFromDueTimer(
        onOpenAddRecord: (Period) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (timerBusyFlow.value) return
        timerBusyFlow.value = true
        viewModelScope.launch {
            try {
                val current = postMealTimerRepository.currentState()
                val period = current.period ?: return@launch
                ReminderNotificationHelper.cancelPostMealNotification(context)
                postMealTimerRepository.clear(current.instanceId)
                onOpenAddRecord(period)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onError("操作失败，请重试")
            } finally {
                timerBusyFlow.value = false
            }
        }
    }

    fun toggleReminder(
        reminder: Reminder,
        enabled: Boolean,
        onMessage: (String) -> Unit,
    ) {
        if (reminder.id in busyReminderIdsFlow.value) return
        busyReminderIdsFlow.value = busyReminderIdsFlow.value + reminder.id
        viewModelScope.launch {
            try {
                val updated = reminder.copy(enabled = enabled)
                reminderRepository.update(updated)
                if (enabled) {
                    val result = scheduler.scheduleReminder(updated)
                    val perm = ReminderPermissionHelper.inspect(context)
                    permissionStatusFlow.value = perm
                    when {
                        !result.scheduled -> onMessage("提醒已开启，但系统调度失败，请检查系统设置")
                        !perm.canPostNotifications -> onMessage("提醒已开启，但通知已关闭，到点无法收到通知")
                        !result.exact -> onMessage("提醒已开启，未开启精确闹钟，提醒可能略有延迟")
                    }
                } else {
                    scheduler.cancelReminder(updated.id)
                    deliveryStore.remove(updated.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onMessage("更新提醒状态失败，请重试")
            } finally {
                busyReminderIdsFlow.value = busyReminderIdsFlow.value - reminder.id
            }
        }
    }
}
