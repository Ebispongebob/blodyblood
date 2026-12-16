package com.blodyblood.app.update

import android.content.Intent

data class ReleaseInfo(
    val versionName: String,
    val tagName: String,
    val downloadUrl: String,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val currentVersion: String,
        val release: ReleaseInfo,
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
    ) : UpdateCheckResult

    data class Error(
        val message: String,
    ) : UpdateCheckResult
}

sealed interface ApkInstallCheckResult {
    data object NeedsUnknownSourcesPermission : ApkInstallCheckResult

    data class Ready(
        val intent: Intent,
    ) : ApkInstallCheckResult

    data class InvalidApk(
        val message: String,
    ) : ApkInstallCheckResult
}
