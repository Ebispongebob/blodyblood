package com.blodyblood.app.ui.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.backup.BackupCrypto
import com.blodyblood.app.backup.BackupCryptoException
import com.blodyblood.app.backup.BackupFormatException
import com.blodyblood.app.backup.BackupManager
import com.blodyblood.app.backup.RestoreCommitResult
import com.blodyblood.app.backup.RestoreVerificationPlan
import com.blodyblood.app.backup.SettingsRestoreBatch
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.domain.formatGlucose
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

enum class BackupStep {
    HOME,
    VERIFY,
}

sealed interface BackupResultDialog {
    data class ExportSuccess(
        val memberCount: Int,
        val recordCount: Int,
        val reminderCount: Int,
    ) : BackupResultDialog

    data class RestoreSuccess(
        val addedMembers: Int,
        val addedRecords: Int,
        val addedReminders: Int,
        val appliedSettings: Boolean,
    ) : BackupResultDialog

    data class PartialSettingsFailure(
        val addedMembers: Int,
        val addedRecords: Int,
        val addedReminders: Int,
        val pendingBatch: SettingsRestoreBatch,
        val retrying: Boolean = false,
        val retryError: String? = null,
    ) : BackupResultDialog
}

private data class BackupWorkState(
    val step: BackupStep = BackupStep.HOME,
    val busy: Boolean = false,
    val pendingRestoreUri: Uri? = null,
    val unlockError: String? = null,
    val unlocking: Boolean = false,
    val verificationPlan: RestoreVerificationPlan? = null,
    val restoreSettingsChecked: Boolean = false,
    val verifyNotice: String? = null,
    val homeError: String? = null,
    val resultDialog: BackupResultDialog? = null,
)

data class BackupPrivacyUiState(
    val step: BackupStep = BackupStep.HOME,
    val memberCount: Int = 1,
    val recordCount: Int = 0,
    val reminderCount: Int = 0,
    val busy: Boolean = false,
    val pendingRestoreUri: Uri? = null,
    val unlockError: String? = null,
    val unlocking: Boolean = false,
    val verificationPlan: RestoreVerificationPlan? = null,
    val restoreSettingsChecked: Boolean = false,
    val verifyNotice: String? = null,
    val homeError: String? = null,
    val resultDialog: BackupResultDialog? = null,
) {
    val backupCreatedAtText: String
        get() {
            val createdAt = verificationPlan?.payload?.createdAt ?: return ""
            return Instant.ofEpochMilli(createdAt)
                .atZone(ZoneId.systemDefault())
                .format(BACKUP_TIME_FORMATTER)
        }

    val backupSettingsDescription: String
        get() {
            val plan = verificationPlan ?: return ""
            val payload = plan.payload
            return if (payload.isLegacyV1) {
                val s = payload.legacySettings ?: return "单位：${payload.unit.symbol}"
                val fasting = "空腹 ${formatGlucose(s.fastingLower, s.unit)} – ${formatGlucose(s.fastingUpper, s.unit)} ${s.unit.symbol}"
                val postMeal = "餐后 ${formatGlucose(s.postMealLower, s.unit)} – ${formatGlucose(s.postMealUpper, s.unit)} ${s.unit.symbol}"
                "$fasting\n$postMeal"
            } else {
                "全局单位：${payload.unit.symbol}；勾选后将覆盖同名成员控糖目标并恢复单位，不勾选时仅新建成员带入备份目标。"
            }
        }
}

private val BACKUP_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.US)

@HiltViewModel
class BackupPrivacyViewModel @Inject constructor(
    familyMemberRepository: FamilyMemberRepository,
    glucoseRepository: GlucoseRepository,
    reminderRepository: ReminderRepository,
    private val backupManager: BackupManager,
) : ViewModel() {

    private val workFlow = MutableStateFlow(BackupWorkState())

    private var pendingExportPassword: CharArray? = null

    val uiState: StateFlow<BackupPrivacyUiState> = combine(
        familyMemberRepository.members,
        glucoseRepository.observeAll(),
        reminderRepository.observeAll(),
        workFlow,
    ) { members, records, reminders, work ->
        val scheduledCount = reminders.count { it.type != ReminderType.POST_MEAL_TIMER }
        BackupPrivacyUiState(
            step = work.step,
            memberCount = members.size.coerceAtLeast(1),
            recordCount = records.size,
            reminderCount = scheduledCount,
            busy = work.busy,
            pendingRestoreUri = work.pendingRestoreUri,
            unlockError = work.unlockError,
            unlocking = work.unlocking,
            verificationPlan = work.verificationPlan,
            restoreSettingsChecked = work.restoreSettingsChecked,
            verifyNotice = work.verifyNotice,
            homeError = work.homeError,
            resultDialog = work.resultDialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BackupPrivacyUiState(),
    )

    fun buildDefaultBackupFileName(): String = backupManager.buildDefaultFileName()

    fun stageExportPassword(password: CharArray): String {
        clearPendingExportPassword()
        pendingExportPassword = password.copyOf()
        workFlow.update { it.copy(homeError = null) }
        return backupManager.buildDefaultFileName()
    }

    fun onExportDestinationPicked(uri: Uri?) {
        val pwd = pendingExportPassword
        pendingExportPassword = null
        if (uri == null || pwd == null) {
            pwd?.fill('\u0000')
            return
        }
        if (workFlow.value.busy) {
            pwd.fill('\u0000')
            return
        }
        workFlow.update { it.copy(busy = true, homeError = null) }
        viewModelScope.launch {
            try {
                val summary = backupManager.exportEncryptedBackup(uri, pwd)
                workFlow.update {
                    it.copy(
                        busy = false,
                        homeError = null,
                        resultDialog = BackupResultDialog.ExportSuccess(
                            memberCount = summary.memberCount,
                            recordCount = summary.recordCount,
                            reminderCount = summary.reminderCount,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                workFlow.update {
                    it.copy(
                        busy = false,
                        homeError = "创建备份失败，请确认存储空间与权限后重试",
                    )
                }
            } finally {
                pwd.fill('\u0000')
            }
        }
    }

    fun onRestoreFilePicked(uri: Uri?) {
        if (uri == null) return
        workFlow.update {
            it.copy(
                pendingRestoreUri = uri,
                unlockError = null,
                unlocking = false,
                homeError = null,
            )
        }
    }

    fun dismissUnlockSheet() {
        if (workFlow.value.unlocking) return
        workFlow.update {
            it.copy(
                pendingRestoreUri = null,
                unlockError = null,
                unlocking = false,
            )
        }
    }

    fun unlockBackup(password: CharArray) {
        val uri = workFlow.value.pendingRestoreUri
        if (uri == null || workFlow.value.unlocking || workFlow.value.busy) {
            password.fill('\u0000')
            return
        }
        val pwdError = BackupCrypto.validatePassword(password)
        if (pwdError != null) {
            password.fill('\u0000')
            workFlow.update { it.copy(unlockError = pwdError) }
            return
        }
        val pwdCopy = password.copyOf()
        password.fill('\u0000')
        workFlow.update { it.copy(unlocking = true, unlockError = null) }
        viewModelScope.launch {
            try {
                val plan = backupManager.unlockAndPlanRestore(uri, pwdCopy)
                workFlow.update {
                    it.copy(
                        step = BackupStep.VERIFY,
                        pendingRestoreUri = null,
                        unlocking = false,
                        unlockError = null,
                        verificationPlan = plan,
                        restoreSettingsChecked = false,
                        verifyNotice = null,
                        homeError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupCryptoException) {
                workFlow.update {
                    it.copy(
                        unlocking = false,
                        unlockError = e.message ?: "无法解锁备份文件",
                    )
                }
            } catch (e: BackupFormatException) {
                workFlow.update {
                    it.copy(
                        unlocking = false,
                        unlockError = e.message ?: "备份文件内容无效",
                    )
                }
            } catch (_: Exception) {
                workFlow.update {
                    it.copy(
                        unlocking = false,
                        unlockError = "读取备份文件失败，请重新选择",
                    )
                }
            } finally {
                pwdCopy.fill('\u0000')
            }
        }
    }

    fun setRestoreSettingsChecked(checked: Boolean) {
        workFlow.update {
            if (it.busy) it else it.copy(restoreSettingsChecked = checked)
        }
    }

    fun cancelVerification() {
        if (workFlow.value.busy) return
        workFlow.update {
            it.copy(
                step = BackupStep.HOME,
                verificationPlan = null,
                restoreSettingsChecked = false,
                verifyNotice = null,
            )
        }
    }

    fun confirmRestore() {
        val current = workFlow.value
        val plan = current.verificationPlan ?: return
        if (current.busy) return
        workFlow.update { it.copy(busy = true, verifyNotice = null) }
        viewModelScope.launch {
            try {
                when (val result = backupManager.commitRestore(plan, current.restoreSettingsChecked)) {
                    is RestoreCommitResult.Succeeded -> {
                        workFlow.update {
                            it.copy(
                                step = BackupStep.HOME,
                                busy = false,
                                verificationPlan = null,
                                restoreSettingsChecked = false,
                                verifyNotice = null,
                                resultDialog = BackupResultDialog.RestoreSuccess(
                                    addedMembers = result.addedMembers,
                                    addedRecords = result.addedRecords,
                                    addedReminders = result.addedReminders,
                                    appliedSettings = result.appliedSettings,
                                ),
                            )
                        }
                    }
                    is RestoreCommitResult.DataChanged -> {
                        workFlow.update {
                            it.copy(
                                busy = false,
                                verificationPlan = result.updatedPlan,
                                verifyNotice = "本机数据已变化，核对统计已更新，请重新核对后再确认恢复。",
                            )
                        }
                    }
                    is RestoreCommitResult.PartialSettingsFailed -> {
                        workFlow.update {
                            it.copy(
                                step = BackupStep.HOME,
                                busy = false,
                                verificationPlan = null,
                                restoreSettingsChecked = false,
                                verifyNotice = null,
                                resultDialog = BackupResultDialog.PartialSettingsFailure(
                                    addedMembers = result.addedMembers,
                                    addedRecords = result.addedRecords,
                                    addedReminders = result.addedReminders,
                                    pendingBatch = result.pendingBatch,
                                ),
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupFormatException) {
                workFlow.update {
                    it.copy(
                        busy = false,
                        verifyNotice = e.message ?: "无法完成恢复，请检查成员数量后重试。",
                    )
                }
            } catch (_: Exception) {
                workFlow.update {
                    it.copy(
                        busy = false,
                        verifyNotice = "恢复失败，本机数据未发生更改，请重试。",
                    )
                }
            }
        }
    }

    fun retryApplySettings() {
        val dialog = workFlow.value.resultDialog as? BackupResultDialog.PartialSettingsFailure ?: return
        if (dialog.retrying) return
        workFlow.update {
            it.copy(resultDialog = dialog.copy(retrying = true, retryError = null))
        }
        viewModelScope.launch {
            try {
                backupManager.retryRestoreSettings(dialog.pendingBatch)
                workFlow.update {
                    it.copy(
                        resultDialog = BackupResultDialog.RestoreSuccess(
                            addedMembers = dialog.addedMembers,
                            addedRecords = dialog.addedRecords,
                            addedReminders = dialog.addedReminders,
                            appliedSettings = dialog.pendingBatch.unit != null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                workFlow.update {
                    it.copy(
                        resultDialog = dialog.copy(
                            retrying = false,
                            retryError = "设置恢复仍失败，请稍后重试",
                        ),
                    )
                }
            }
        }
    }

    fun dismissResultDialog() {
        workFlow.update { it.copy(resultDialog = null) }
    }

    fun clearHomeError() {
        workFlow.update { it.copy(homeError = null) }
    }

    private fun clearPendingExportPassword() {
        pendingExportPassword?.fill('\u0000')
        pendingExportPassword = null
    }

    override fun onCleared() {
        clearPendingExportPassword()
        super.onCleared()
    }
}
