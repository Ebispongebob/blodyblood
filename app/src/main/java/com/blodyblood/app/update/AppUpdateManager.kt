package com.blodyblood.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun getCurrentVersionName(): String = runCatching {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        packageInfo.versionName.orEmpty()
    }.getOrDefault("")

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersionName = getCurrentVersionName()
        val currentVersion = AppVersionParser.parse(currentVersionName)
            ?: return@withContext UpdateCheckResult.Error(GENERIC_CHECK_ERROR)

        val activeConnection = AtomicReference<HttpURLConnection?>(null)
        val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) {
                activeConnection.getAndSet(null)?.disconnect()
            }
        }
        try {
            val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = API_READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", GITHUB_ACCEPT_HEADER)
                setRequestProperty("User-Agent", USER_AGENT)
            }
            activeConnection.set(connection)
            currentCoroutineContext().ensureActive()

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return@withContext UpdateCheckResult.Error(GENERIC_CHECK_ERROR)
            }

            val bodyText = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            currentCoroutineContext().ensureActive()

            val root = JSONObject(bodyText)
            val tagName = root.optString("tag_name").trim()
            val latestVersion = AppVersionParser.parse(tagName)
                ?: return@withContext UpdateCheckResult.Error(GENERIC_CHECK_ERROR)

            if (latestVersion <= currentVersion) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion = currentVersionName)
            }

            val release = parseReleaseFromJson(root, tagName, latestVersion)
                ?: return@withContext UpdateCheckResult.Error(GENERIC_CHECK_ERROR)

            UpdateCheckResult.UpdateAvailable(
                currentVersion = currentVersionName,
                release = release,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            UpdateCheckResult.Error(NETWORK_CHECK_ERROR)
        } catch (_: JSONException) {
            UpdateCheckResult.Error(GENERIC_CHECK_ERROR)
        } catch (_: Exception) {
            UpdateCheckResult.Error(GENERIC_CHECK_ERROR)
        } finally {
            completionHandle.dispose()
            activeConnection.getAndSet(null)?.disconnect()
        }
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.filesDir, UPDATES_SUBDIR).apply { mkdirs() }
        val safeVersion = release.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val targetFile = File(updatesDir, "blodyblood-$safeVersion.apk")
        val partFile = File(updatesDir, "blodyblood-$safeVersion.apk.part")
        if (partFile.exists()) {
            partFile.delete()
        }

        val activeConnection = AtomicReference<HttpURLConnection?>(null)
        val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) {
                activeConnection.getAndSet(null)?.disconnect()
            }
        }
        try {
            val connection = openDownloadConnection(release.downloadUrl, activeConnection)
            val contentLength = connection.contentLengthLong.takeIf { it > 0L } ?: -1L
            onProgress(0L, contentLength)

            var downloaded = 0L
            var lastReportedBytes = 0L
            var lastReportedTime = System.currentTimeMillis()
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (
                            downloaded - lastReportedBytes >= PROGRESS_BYTE_THRESHOLD ||
                            now - lastReportedTime >= PROGRESS_TIME_THRESHOLD_MS
                        ) {
                            lastReportedBytes = downloaded
                            lastReportedTime = now
                            onProgress(downloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }

            currentCoroutineContext().ensureActive()
            onProgress(downloaded, contentLength)

            if (downloaded <= 0L) {
                throw IOException("Empty download")
            }
            if (contentLength > 0L && (downloaded != contentLength || partFile.length() != contentLength)) {
                throw IOException("Incomplete download")
            }

            moveAtomically(partFile, targetFile)
            cleanupOldUpdates(updatesDir = updatesDir, keepFile = targetFile)
            targetFile
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        } finally {
            completionHandle.dispose()
            activeConnection.getAndSet(null)?.disconnect()
        }
    }

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun buildUnknownSourcesSettingsIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun prepareInstall(apkFile: File): ApkInstallCheckResult {
        if (!canRequestPackageInstalls()) {
            return ApkInstallCheckResult.NeedsUnknownSourcesPermission
        }
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            apkFile.delete()
            return ApkInstallCheckResult.InvalidApk(INVALID_APK_ERROR)
        }
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        }.getOrNull()

        if (archiveInfo == null || archiveInfo.packageName != context.packageName) {
            apkFile.delete()
            return ApkInstallCheckResult.InvalidApk(INVALID_APK_ERROR)
        }

        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return ApkInstallCheckResult.Ready(installIntent)
    }

    private suspend fun openDownloadConnection(
        initialUrl: String,
        activeConnection: AtomicReference<HttpURLConnection?>,
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (redirectCount in 0..MAX_REDIRECTS) {
            currentCoroutineContext().ensureActive()
            val url = URL(currentUrl)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
            activeConnection.getAndSet(connection)?.disconnect()
            currentCoroutineContext().ensureActive()

            val code = connection.responseCode
            if (code in 200..299) {
                return connection
            }
            if (code in REDIRECT_CODES && redirectCount < MAX_REDIRECTS) {
                val location = connection.getHeaderField("Location")
                    ?: throw IOException("Missing redirect location")
                currentUrl = URL(url, location).toString()
                connection.disconnect()
                activeConnection.compareAndSet(connection, null)
                continue
            }
            throw IOException("HTTP $code")
        }
        throw IOException("Too many redirects")
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun cleanupOldUpdates(updatesDir: File, keepFile: File) {
        val keepPath = runCatching { keepFile.canonicalPath }.getOrNull()
        updatesDir.listFiles()?.forEach { child ->
            val childPath = runCatching { child.canonicalPath }.getOrNull()
            if (childPath != null && childPath == keepPath) return@forEach
            child.deleteRecursively()
        }
    }

    private fun parseReleaseFromJson(
        root: JSONObject,
        tagName: String,
        parsedVersion: AppVersion,
    ): ReleaseInfo? {
        val releaseNotes = root.optString("body").trim()
        val assets = root.optJSONArray("assets") ?: return null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name").trim()
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val downloadUrl = asset.optString("browser_download_url").trim()
            if (!downloadUrl.startsWith("https://") && !downloadUrl.startsWith("http://")) continue
            val size = asset.optLong("size", -1L)
            return ReleaseInfo(
                versionName = parsedVersion.normalized,
                tagName = tagName,
                apkName = name,
                downloadUrl = downloadUrl,
                assetSizeBytes = size,
                releaseNotes = releaseNotes,
            )
        }
        return null
    }

    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/Ebispongebob/blodyblood/releases/latest"
        private const val GITHUB_ACCEPT_HEADER = "application/vnd.github+json"
        private const val USER_AGENT = "BlodyBlood-Android"
        private const val UPDATES_SUBDIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val API_READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_BYTE_THRESHOLD = 64 * 1024L
        private const val PROGRESS_TIME_THRESHOLD_MS = 100L
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private const val NETWORK_CHECK_ERROR = "网络连接失败，请检查网络后重试"
        private const val GENERIC_CHECK_ERROR = "检查更新失败，请稍后重试"
        private const val INVALID_APK_ERROR = "安装包校验失败或已损坏，请重新下载"
    }
}
