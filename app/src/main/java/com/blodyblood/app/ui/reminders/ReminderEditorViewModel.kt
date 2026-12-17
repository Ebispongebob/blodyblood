package com.blodyblood.app.ui.reminders

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.Reminder
import com.blodyblood.app.data.model.ReminderSound
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.model.RepeatMask
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.preselectPeriod
import com.blodyblood.app.reminder.ReminderAlarmScheduler
import com.blodyblood.app.reminder.ReminderDeliveryStore
import com.blodyblood.app.reminder.ReminderPermissionHelper
import com.blodyblood.app.reminder.ReminderPermissionStatus
import com.blodyblood.app.reminder.ReminderTimeCalculator
import com.blodyblood.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class ReminderEditorUiState(
    val isEditMode: Boolean = false,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
    val memberId: Long = FamilyMemberLimits.DEFAULT_MEMBER_ID,
    val memberName: String = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
    val originalReminder: Reminder? = null,
    val hour: Int = 7,
    val minute: Int = 30,
    val type: ReminderType = ReminderType.GLUCOSE_TEST,
    val period: Period? = Period.FASTING,
    val medicineName: String = "",
    val dose: String = "",
    val title: String = "",
    val repeatMask: Int = RepeatMask.EVERY_DAY,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val enabled: Boolean = true,
    val initialHour: Int = 7,
    val initialMinute: Int = 30,
    val initialType: ReminderType = ReminderType.GLUCOSE_TEST,
    val initialPeriod: Period? = Period.FASTING,
    val initialMedicineName: String = "",
    val initialDose: String = "",
    val initialTitle: String = "",
    val initialRepeatMask: Int = RepeatMask.EVERY_DAY,
    val initialSoundEnabled: Boolean = true,
    val initialVibrateEnabled: Boolean = true,
    val initialEnabled: Boolean = true,
    val medicineNameError: String? = null,
    val periodError: String? = null,
    val repeatError: String? = null,
    val permissionStatus: ReminderPermissionStatus = ReminderPermissionStatus(
        runtimeNotificationGranted = true,
        appNotificationsEnabled = true,
        disabledChannelNames = emptyList(),
        exactAlarmAllowed = true,
        requiresNotificationRuntimePermission = false,
        requiresExactAlarmSetting = false,
    ),
    val notificationPermissionRequested: Boolean = false,
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val completedMessage: String? = null,
    val errorMessage: String? = null,
) {
    val isInteractive: Boolean
        get() = !loading && !loadFailed && !saving && !deleting && completedMessage == null

    val hasUnsavedChanges: Boolean
        get() {
            if (loading || loadFailed) return false
            return hour != initialHour ||
                minute != initialMinute ||
                type != initialType ||
                period != initialPeriod ||
                medicineName.trim() != initialMedicineName.trim() ||
                dose.trim() != initialDose.trim() ||
                title.trim() != initialTitle.trim() ||
                repeatMask != initialRepeatMask ||
                soundEnabled != initialSoundEnabled ||
                vibrateEnabled != initialVibrateEnabled ||
                enabled != initialEnabled
        }
}

@HiltViewModel
class ReminderEditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val reminderRepository: ReminderRepository,
    private val familyMemberRepository: FamilyMemberRepository,
    private val postMealTimerRepository: PostMealTimerRepository,
    private val scheduler: ReminderAlarmScheduler,
    private val deliveryStore: ReminderDeliveryStore,
) : ViewModel() {

    private val editReminderId: Long? = savedStateHandle
        .get<Long>(Routes.REMINDER_EDIT_ARG)
        ?.takeIf { it > 0L }
    private val isEditMode: Boolean = editReminderId != null

    private val initialCal = Calendar.getInstance()
    private val defaultHour = initialCal.get(Calendar.HOUR_OF_DAY)
    private val defaultMinute = initialCal.get(Calendar.MINUTE)
    private val defaultPeriod = preselectPeriod(defaultHour, defaultMinute)

    private val _uiState = MutableStateFlow(
        ReminderEditorUiState(
            isEditMode = isEditMode,
            loading = isEditMode,
            hour = defaultHour,
            minute = defaultMinute,
            period = defaultPeriod,
            initialHour = defaultHour,
            initialMinute = defaultMinute,
            initialPeriod = defaultPeriod,
            permissionStatus = ReminderPermissionHelper.inspect(context),
        ),
    )
    val uiState: StateFlow<ReminderEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val permRequested = postMealTimerRepository.notificationPermissionRequested.first()
            _uiState.update { it.copy(notificationPermissionRequested = permRequested) }

            if (isEditMode && editReminderId != null) {
                val existing = runCatching { reminderRepository.getById(editReminderId) }.getOrNull()
                if (existing == null || existing.type == ReminderType.POST_MEAL_TIMER) {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            loadFailed = true,
                            errorMessage = "未找到该条提醒",
                        )
                    }
                } else {
                    val owner = runCatching { familyMemberRepository.getById(existing.memberId) }.getOrNull()
                    val ownerName = owner?.name ?: FamilyMemberLimits.DEFAULT_MEMBER_NAME
                    val medName = existing.medicineName.orEmpty()
                    val doseStr = existing.dose.orEmpty()
                    val sound = existing.soundEnabled
                    _uiState.update {
                        it.copy(
                            loading = false,
                            loadFailed = false,
                            memberId = existing.memberId,
                            memberName = ownerName,
                            originalReminder = existing,
                            hour = existing.hour,
                            minute = existing.minute,
                            type = existing.type,
                            period = existing.period,
                            medicineName = medName,
                            dose = doseStr,
                            title = existing.title,
                            repeatMask = existing.repeatMask,
                            soundEnabled = sound,
                            vibrateEnabled = existing.vibrate,
                            enabled = existing.enabled,
                            initialHour = existing.hour,
                            initialMinute = existing.minute,
                            initialType = existing.type,
                            initialPeriod = existing.period,
                            initialMedicineName = medName,
                            initialDose = doseStr,
                            initialTitle = existing.title,
                            initialRepeatMask = existing.repeatMask,
                            initialSoundEnabled = sound,
                            initialVibrateEnabled = existing.vibrate,
                            initialEnabled = existing.enabled,
                        )
                    }
                }
            } else {
                val active = runCatching { familyMemberRepository.getActiveMember() }.getOrNull()
                if (active != null) {
                    _uiState.update {
                        it.copy(
                            memberId = active.id,
                            memberName = active.name,
                        )
                    }
                }
            }
        }
    }

    fun refreshPermissionStatus() {
        _uiState.update { it.copy(permissionStatus = ReminderPermissionHelper.inspect(context)) }
    }

    fun markNotificationPermissionRequested() {
        viewModelScope.launch {
            postMealTimerRepository.markNotificationPermissionRequested()
            _uiState.update { it.copy(notificationPermissionRequested = true) }
        }
    }

    fun onTimeSelected(hour: Int, minute: Int) {
        if (hour !in 0..23 || minute !in 0..59) return
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(hour = hour, minute = minute)
        }
    }

    fun onTypeSelected(type: ReminderType) {
        if (type == ReminderType.POST_MEAL_TIMER) return
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            val nextPeriod = if (type == ReminderType.GLUCOSE_TEST) {
                state.period ?: preselectPeriod(state.hour, state.minute)
            } else {
                state.period
            }
            state.copy(
                type = type,
                period = nextPeriod,
                medicineNameError = null,
                periodError = null,
            )
        }
    }

    fun onPeriodSelected(period: Period) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(period = period, periodError = null)
        }
    }

    fun onMedicineNameChange(value: String) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(medicineName = value, medicineNameError = null)
        }
    }

    fun onDoseChange(value: String) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(dose = value)
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(title = value)
        }
    }

    fun onToggleDay(dayBit: Int) {
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            val currentlySelected = (state.repeatMask and dayBit) != 0
            val nextMask = if (currentlySelected) {
                state.repeatMask and dayBit.inv()
            } else {
                state.repeatMask or dayBit
            }
            if ((nextMask and RepeatMask.EVERY_DAY) == 0) {
                return@update state.copy(repeatError = "至少选择一天")
            }
            state.copy(repeatMask = nextMask and RepeatMask.EVERY_DAY, repeatError = null)
        }
    }

    fun onSoundToggle(enabled: Boolean) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(soundEnabled = enabled)
        }
    }

    fun onVibrateToggle(enabled: Boolean) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(vibrateEnabled = enabled)
        }
    }

    fun onEnabledToggle(enabled: Boolean) {
        _uiState.update { state ->
            if (!state.isInteractive) state else state.copy(enabled = enabled)
        }
    }

    fun validateForm(): Boolean {
        val state = _uiState.value
        if (!state.isInteractive) return false
        var valid = true
        var medError: String? = null
        var periodErr: String? = null
        var repeatErr: String? = null

        if (state.type == ReminderType.MEDICATION || state.type == ReminderType.INSULIN) {
            if (state.medicineName.trim().isEmpty()) {
                medError = "请填写药品名称"
                valid = false
            }
        } else if (state.type == ReminderType.GLUCOSE_TEST) {
            if (state.period == null) {
                periodErr = "请选择测量时段"
                valid = false
            }
        }

        if ((state.repeatMask and RepeatMask.EVERY_DAY) == 0) {
            repeatErr = "至少选择一天"
            valid = false
        }

        if (!valid) {
            _uiState.update {
                it.copy(
                    medicineNameError = medError,
                    periodError = periodErr,
                    repeatError = repeatErr,
                )
            }
        }
        return valid
    }

    fun save() {
        if (!validateForm()) return
        var snapshotToSave: ReminderEditorUiState? = null
        _uiState.update { state ->
            if (!state.isInteractive) return@update state
            snapshotToSave = state
            state.copy(saving = true, errorMessage = null)
        }
        val state = snapshotToSave ?: return

        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val isDrug = state.type == ReminderType.MEDICATION || state.type == ReminderType.INSULIN
                val cleanPeriod = if (state.type == ReminderType.GLUCOSE_TEST) state.period else null
                val cleanMedicine = if (isDrug) state.medicineName.trim() else null
                val cleanDose = if (isDrug) state.dose.trim().takeIf { it.isNotEmpty() } else null
                val cleanTitle = state.title.trim().ifEmpty {
                    ReminderTimeCalculator.defaultTitle(state.type, cleanPeriod)
                }
                val ringtoneUri = ReminderSound.toUri(state.soundEnabled)

                val savedReminder: Reminder
                if (state.isEditMode) {
                    val original = state.originalReminder
                    if (original == null || reminderRepository.getById(original.id) == null) {
                        _uiState.update {
                            it.copy(
                                saving = false,
                                loadFailed = true,
                                errorMessage = "该条提醒不存在或已被删除",
                            )
                        }
                        return@launch
                    }
                    savedReminder = original.copy(
                        type = state.type,
                        title = cleanTitle,
                        hour = state.hour,
                        minute = state.minute,
                        repeatMask = state.repeatMask and RepeatMask.EVERY_DAY,
                        enabled = state.enabled,
                        dose = cleanDose,
                        ringtoneUri = ringtoneUri,
                        vibrate = state.vibrateEnabled,
                        medicineName = cleanMedicine,
                        period = cleanPeriod,
                    )
                    reminderRepository.update(savedReminder)
                } else {
                    val newReminder = Reminder(
                        memberId = state.memberId,
                        type = state.type,
                        title = cleanTitle,
                        hour = state.hour,
                        minute = state.minute,
                        repeatMask = state.repeatMask and RepeatMask.EVERY_DAY,
                        enabled = state.enabled,
                        dose = cleanDose,
                        ringtoneUri = ringtoneUri,
                        vibrate = state.vibrateEnabled,
                        createdAt = now,
                        medicineName = cleanMedicine,
                        period = cleanPeriod,
                    )
                    val newId = reminderRepository.add(newReminder)
                    savedReminder = newReminder.copy(id = newId)
                }

                val perm = ReminderPermissionHelper.inspect(context)
                val baseMsg = if (state.isEditMode) "提醒已更新" else "提醒已保存"
                val finalMessage = if (savedReminder.enabled) {
                    if (state.isEditMode) {
                        deliveryStore.remove(savedReminder.id)
                    }
                    val scheduleResult = scheduler.scheduleReminder(savedReminder)
                    when {
                        !scheduleResult.scheduled -> "$baseMsg，但系统调度失败，请检查系统设置"
                        !perm.canPostNotifications -> "$baseMsg，通知已关闭，到点无法收到通知"
                        !scheduleResult.exact -> "$baseMsg，未开启精确闹钟，提醒可能略有延迟"
                        else -> baseMsg
                    }
                } else {
                    scheduler.cancelReminder(savedReminder.id)
                    deliveryStore.remove(savedReminder.id)
                    baseMsg
                }

                _uiState.update {
                    it.copy(
                        saving = false,
                        permissionStatus = perm,
                        completedMessage = finalMessage,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        saving = false,
                        errorMessage = "保存失败，请重试",
                    )
                }
            }
        }
    }

    fun delete() {
        val original = _uiState.value.originalReminder ?: return
        if (!_uiState.value.isInteractive) return
        _uiState.update { it.copy(deleting = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                reminderRepository.deleteById(original.id)
                scheduler.cancelReminder(original.id)
                deliveryStore.remove(original.id)
                _uiState.update { it.copy(deleting = false, completedMessage = "提醒已删除") }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        deleting = false,
                        errorMessage = "删除失败，请重试",
                    )
                }
            }
        }
    }

    fun consumeErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
