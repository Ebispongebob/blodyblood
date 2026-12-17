package com.blodyblood.app.ui.profile

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.formatGlucose
import com.blodyblood.app.update.ApkInstallCheckResult
import com.blodyblood.app.update.AppUpdateManager
import com.blodyblood.app.update.ReleaseInfo
import com.blodyblood.app.update.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class ProfileTimeContext(
    val nowMillis: Long = System.currentTimeMillis(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

sealed interface UpdateDialogState {
    data object Checking : UpdateDialogState

    data class UpToDate(
        val currentVersion: String,
    ) : UpdateDialogState

    data class Available(
        val currentVersion: String,
        val release: ReleaseInfo,
    ) : UpdateDialogState

    data class Downloading(
        val release: ReleaseInfo,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
    ) : UpdateDialogState

    data class DownloadError(
        val release: ReleaseInfo,
        val message: String,
    ) : UpdateDialogState

    data class Downloaded(
        val release: ReleaseInfo,
        val apkFile: File,
        val permissionHint: Boolean = false,
    ) : UpdateDialogState

    data class CheckError(
        val message: String,
    ) : UpdateDialogState
}

data class ProfileUiState(
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val memberCount: Int = 1,
    val streakDays: Int = 0,
    val settings: UserSettings = UserSettings(),
    val fastingRangeNumbers: String = "4.4 – 7.0",
    val postMealRangeNumbers: String = "4.4 – 10.0",
    val unit: GlucoseUnit = GlucoseUnit.MMOL,
    val currentVersionName: String = "",
    val updateDialog: UpdateDialogState? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    familyMemberRepository: FamilyMemberRepository,
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    private val timeContextFlow = MutableStateFlow(ProfileTimeContext())
    private val updateDialogFlow = MutableStateFlow<UpdateDialogState?>(null)
    private val currentVersionName = appUpdateManager.getCurrentVersionName()

    private var updateJob: Job? = null
    private var activeOperationId: Long = 0L

    val uiState: StateFlow<ProfileUiState> = familyMemberRepository.activeMember
        .flatMapLatest { member ->
            combine(
                familyMemberRepository.members,
                glucoseRepository.observeByMember(member.id),
                settingsRepository.observeSettingsForMember(member.id),
                timeContextFlow,
                updateDialogFlow,
            ) { allMembers, records, settings, timeCtx, updateDialog ->
                val recordedDays = records
                    .asSequence()
                    .filter { it.measuredAt <= timeCtx.nowMillis }
                    .map { Instant.ofEpochMilli(it.measuredAt).atZone(timeCtx.zoneId).toLocalDate() }
                    .toSet()
                val today = Instant.ofEpochMilli(timeCtx.nowMillis).atZone(timeCtx.zoneId).toLocalDate()
                val streak = generateSequence(today) { it.minusDays(1) }
                    .takeWhile { it in recordedDays }
                    .count()

                val unit = settings.unit
                ProfileUiState(
                    activeMember = member,
                    memberCount = allMembers.size.coerceAtLeast(1),
                    streakDays = streak,
                    settings = settings,
                    fastingRangeNumbers = "${formatGlucose(settings.fastingLower, unit)} – ${formatGlucose(settings.fastingUpper, unit)}",
                    postMealRangeNumbers = "${formatGlucose(settings.postMealLower, unit)} – ${formatGlucose(settings.postMealUpper, unit)}",
                    unit = unit,
                    currentVersionName = currentVersionName,
                    updateDialog = updateDialog,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = ProfileUiState(currentVersionName = currentVersionName),
        )

    fun refreshTimeContext() {
        timeContextFlow.value = ProfileTimeContext()
    }

    fun updateUnit(unit: GlucoseUnit) {
        if (uiState.value.unit == unit) return
        viewModelScope.launch {
            runCatching { settingsRepository.updateUnit(unit) }
        }
    }

    fun startUpdateCheck() {
        if (updateDialogFlow.value != null) return
        launchUpdateCheck()
    }

    fun retryUpdateCheck() {
        if (updateDialogFlow.value !is UpdateDialogState.CheckError) return
        launchUpdateCheck()
    }

    fun startDownload(release: ReleaseInfo) {
        updateJob?.cancel()
        val operationId = ++activeOperationId
        updateDialogFlow.value = UpdateDialogState.Downloading(
            release = release,
            downloadedBytes = 0L,
            totalBytes = -1L,
        )
        updateJob = viewModelScope.launch {
            try {
                val apkFile = appUpdateManager.downloadApk(release) { downloaded, total ->
                    if (activeOperationId == operationId) {
                        updateDialogFlow.value = UpdateDialogState.Downloading(
                            release = release,
                            downloadedBytes = downloaded,
                            totalBytes = total,
                        )
                    }
                }
                if (activeOperationId != operationId) return@launch
                updateDialogFlow.value = UpdateDialogState.Downloaded(
                    release = release,
                    apkFile = apkFile,
                    permissionHint = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (activeOperationId == operationId) {
                    updateDialogFlow.value = UpdateDialogState.DownloadError(
                        release = release,
                        message = "更新包下载失败，请检查网络后重试",
                    )
                }
            }
        }
    }

    fun cancelAndDismissUpdateDialog() {
        activeOperationId++
        updateJob?.cancel()
        updateJob = null
        updateDialogFlow.value = null
    }

    fun onInstallUpdateClicked(onLaunchIntent: (Intent) -> Boolean) {
        val current = updateDialogFlow.value as? UpdateDialogState.Downloaded ?: return
        when (val result = appUpdateManager.prepareInstall(current.apkFile)) {
            ApkInstallCheckResult.NeedsUnknownSourcesPermission -> {
                updateDialogFlow.value = current.copy(permissionHint = true)
                onLaunchIntent(appUpdateManager.buildUnknownSourcesSettingsIntent())
            }
            is ApkInstallCheckResult.Ready -> {
                val launched = onLaunchIntent(result.intent)
                if (launched) {
                    updateDialogFlow.value = null
                } else {
                    updateDialogFlow.value = UpdateDialogState.DownloadError(
                        release = current.release,
                        message = "无法拉起系统安装界面，请稍后重试",
                    )
                }
            }
            is ApkInstallCheckResult.InvalidApk -> {
                updateDialogFlow.value = UpdateDialogState.DownloadError(
                    release = current.release,
                    message = result.message,
                )
            }
        }
    }

    private fun launchUpdateCheck() {
        updateJob?.cancel()
        val operationId = ++activeOperationId
        updateDialogFlow.value = UpdateDialogState.Checking
        updateJob = viewModelScope.launch {
            val result = appUpdateManager.checkForUpdate()
            if (activeOperationId != operationId) return@launch
            updateDialogFlow.value = when (result) {
                is UpdateCheckResult.UpToDate -> UpdateDialogState.UpToDate(result.currentVersion)
                is UpdateCheckResult.UpdateAvailable -> UpdateDialogState.Available(
                    currentVersion = result.currentVersion,
                    release = result.release,
                )
                is UpdateCheckResult.Error -> UpdateDialogState.CheckError(result.message)
            }
        }
    }

    override fun onCleared() {
        updateJob?.cancel()
        super.onCleared()
    }
}
