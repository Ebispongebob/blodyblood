package com.blodyblood.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.blodyblood.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val startupCheckClaimed = AtomicBoolean()
    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()

    fun claimStartupCheck(): Boolean = startupCheckClaimed.compareAndSet(false, true)

    fun getCurrentVersionName(): String = BuildConfig.VERSION_NAME

    suspend fun checkForUpdate(): UpdateCheckResult = checkMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val current = getCurrentVersionName()
                val release = try {
                    val manifest = parseManifest(readMetadata("$MIRROR/latest.json"))
                    val comparison = requireNotNull(AppVersionParser.parse(manifest.versionName))
                        .compareTo(requireNotNull(AppVersionParser.parse(current)))
                    val code = requireNotNull(manifest.versionCode)
                    require(comparison == code.compareTo(BuildConfig.VERSION_CODE.toLong()))
                    manifest
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    parseGitHubRelease(readMetadata(GITHUB_LATEST))
                }
                if (AppVersionParser.isNewer(release.versionName, current) == true) {
                    UpdateCheckResult.UpdateAvailable(current, release)
                } else {
                    UpdateCheckResult.UpToDate(current)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                UpdateCheckResult.Error(NETWORK_CHECK_ERROR)
            } catch (_: Exception) {
                UpdateCheckResult.Error(GENERIC_CHECK_ERROR)
            }
        }
    }

    private suspend fun readMetadata(url: String): String = request(url) { input ->
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            require(bytes.size() + count <= 512 * 1024)
            bytes.write(buffer, 0, count)
        }
        bytes.toString("UTF-8")
    }

    private suspend fun <T> request(
        url: String,
        apk: Boolean = false,
        githubRedirect: Boolean = false,
        read: suspend (InputStream) -> T,
    ): T {
        currentCoroutineContext().ensureActive()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = if (apk) DOWNLOAD_READ_TIMEOUT_MS else CHECK_READ_TIMEOUT_MS
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val redirect: URI
        try {
            currentCoroutineContext().ensureActive()
            val code = connection.responseCode
            if (code == 200) return connection.inputStream.use { read(it) }
            if (!githubRedirect || code !in REDIRECT_CODES) throw IOException("HTTP $code")
            redirect = URI(requireNotNull(connection.getHeaderField("Location")))
            require(redirect.scheme == "https" && redirect.rawAuthority == "release-assets.githubusercontent.com")
            require(redirect.rawPath.matches(Regex("/github-production-release-asset/1498908813/[a-fA-F0-9-]+")))
            require(redirect.fragment == null)
        } finally {
            connection.disconnect()
        }
        return request(redirect.toString(), apk = true, read = read)
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = downloadMutex.withLock {
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, UPDATES_SUBDIR).apply { mkdirs() }
            val target = File(dir, "blodyblood-${release.versionName}.apk")
            val part = File(dir, "${target.nameWithoutExtension}.part.apk")
            val sources = buildList {
                if (release.ossDownloadEnabled) add(release.ossUrl)
                add(release.githubUrl)
            }
            for (url in sources) {
                currentCoroutineContext().ensureActive()
                try {
                    onProgress(0, release.size)
                    request(url, apk = true, githubRedirect = url == release.githubUrl) { input ->
                        saveApk(input, part, release.size, onProgress)
                    }
                    require(validApk(part, release))
                } catch (e: CancellationException) {
                    part.delete()
                    throw e
                } catch (e: Exception) {
                    part.delete()
                    currentCoroutineContext().ensureActive()
                    if (url == release.githubUrl) throw e
                    continue
                }
                try {
                    currentCoroutineContext().ensureActive()
                    moveAtomically(part, target)
                    cleanupOldUpdates(dir, target)
                    onProgress(release.size, release.size)
                    return@withContext target
                } finally {
                    part.delete()
                }
            }
            error("无可用下载源")
        }
    }

    private suspend fun saveApk(
        input: InputStream,
        part: File,
        size: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        part.outputStream().use { output ->
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
            var total = 0L
            var last = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= size)
                output.write(buffer, 0, count)
                if (total - last >= PROGRESS_BYTE_THRESHOLD) {
                    onProgress(total, size)
                    last = total
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.currentSigners() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        signingInfo?.apkContentsSigners.orEmpty().toSet()
    } else {
        signatures.orEmpty().toSet()
    }

    @Suppress("DEPRECATION")
    private suspend fun validApk(file: File, release: ReleaseInfo): Boolean {
        if (!file.isFile || file.length() != release.size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != release.sha256) return false
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else PackageManager.GET_SIGNATURES
        val manager = context.packageManager
        val archive = manager.getPackageArchiveInfo(file.absolutePath, flags) ?: return false
        val installed = manager.getPackageInfo(context.packageName, flags)
        val code = PackageInfoCompat.getLongVersionCode(archive)
        val signers = installed.currentSigners()
        return archive.packageName == context.packageName && archive.versionName == release.versionName &&
            AppVersionParser.isNewer(release.versionName, installed.versionName.orEmpty()) == true &&
            code > PackageInfoCompat.getLongVersionCode(installed) &&
            (release.versionCode == null || code == release.versionCode) &&
            signers.isNotEmpty() && archive.currentSigners() == signers
    }

    fun buildUnknownSourcesSettingsIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun prepareInstall(apkFile: File, release: ReleaseInfo): ApkInstallCheckResult = withContext(Dispatchers.IO) {
        val valid = try {
            validApk(apkFile, release)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!valid) {
            apkFile.delete()
            return@withContext ApkInstallCheckResult.InvalidApk(INVALID_APK_ERROR)
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            return@withContext ApkInstallCheckResult.NeedsUnknownSourcesPermission
        }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ApkInstallCheckResult.Ready(installIntent)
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

    companion object {
        private const val USER_AGENT = "BlodyBlood-Android"
        private const val UPDATES_SUBDIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val CHECK_READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_BYTE_THRESHOLD = 64 * 1024L
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private const val NETWORK_CHECK_ERROR = "网络连接失败，请检查网络后重试"
        private const val GENERIC_CHECK_ERROR = "检查更新失败，请稍后重试"
        private const val INVALID_APK_ERROR = "安装包校验失败或已损坏，请重新下载"
    }
}
