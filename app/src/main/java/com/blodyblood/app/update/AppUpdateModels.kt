package com.blodyblood.app.update

import android.content.Intent

data class ReleaseInfo(
    val versionName: String,
    val versionCode: Long?, // GitHub 资产没有 Android 版本号，下载后从签名包读取。
    val size: Long,
    val sha256: String,
    val ossDownloadEnabled: Boolean,
) {
    val githubUrl get() = buildReleaseApkDownloadUrl("v$versionName", versionName)
    val ossUrl get() = "$MIRROR/releases/v$versionName/blodyblood-$versionName.apk"
}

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
