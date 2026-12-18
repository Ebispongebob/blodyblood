package com.blodyblood.app.ui.profile

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.update.ApkInstallCheckResult
import com.blodyblood.app.update.AppUpdateManager
import com.blodyblood.app.update.ReleaseInfo
import com.blodyblood.app.update.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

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

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {
    private val updateDialogFlow = MutableStateFlow<UpdateDialogState?>(null)
    val dialog = updateDialogFlow.asStateFlow()
    private var updateJob: Job? = null
    private var activeOperationId: Long = 0L

    fun checkOnStartup() {
        if (!appUpdateManager.claimStartupCheck()) return
        if (updateJob?.isActive != true && dialog.value == null) launchUpdateCheck(silent = true)
    }

    fun startUpdateCheck() {
        if (updateDialogFlow.value != null) return
        // 手动入口接管正在进行的静默检查，沿用同一请求。
        if (updateJob?.isActive == true) {
            updateDialogFlow.value = UpdateDialogState.Checking
            return
        }
        launchUpdateCheck()
    }

    fun retryUpdateCheck() {
        if (updateDialogFlow.value !is UpdateDialogState.CheckError) return
        launchUpdateCheck()
    }

    fun startDownload(release: ReleaseInfo) {
        val current = dialog.value
        if (current !is UpdateDialogState.Available && current !is UpdateDialogState.DownloadError) return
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
                    viewModelScope.launch {
                        if (activeOperationId == operationId && dialog.value is UpdateDialogState.Downloading) {
                            updateDialogFlow.value = UpdateDialogState.Downloading(release, downloaded, total)
                        }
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
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            val result = appUpdateManager.prepareInstall(current.apkFile, current.release)
            if (dialog.value !== current) return@launch
            handleInstallResult(current, result, onLaunchIntent)
        }
    }

    private fun handleInstallResult(
        current: UpdateDialogState.Downloaded,
        result: ApkInstallCheckResult,
        onLaunchIntent: (Intent) -> Boolean,
    ) {
        when (result) {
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

    private fun launchUpdateCheck(silent: Boolean = false) {
        updateJob?.cancel()
        val operationId = ++activeOperationId
        if (!silent) updateDialogFlow.value = UpdateDialogState.Checking
        updateJob = viewModelScope.launch {
            val result = appUpdateManager.checkForUpdate()
            if (activeOperationId != operationId) return@launch
            if (dialog.value == null && result !is UpdateCheckResult.UpdateAvailable) return@launch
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
}
