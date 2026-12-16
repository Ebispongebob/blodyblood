package com.blodyblood.app.update

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<AppVersion> {

    val normalized: String
        get() = "$major.$minor.$patch"

    override fun compareTo(other: AppVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }
}

object AppVersionParser {

    fun parse(raw: String): AppVersion? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withoutPrefix = if (trimmed.startsWith('v') || trimmed.startsWith('V')) {
            trimmed.substring(1)
        } else {
            trimmed
        }
        if (withoutPrefix.isEmpty()) return null
        val parts = withoutPrefix.split('.')
        if (parts.size !in 2..3) return null
        val numbers = parts.map { part ->
            if (part.isEmpty() || !part.all { it in '0'..'9' }) return null
            part.toIntOrNull() ?: return null
        }
        return AppVersion(
            major = numbers[0],
            minor = numbers[1],
            patch = numbers.getOrElse(2) { 0 },
        )
    }

    fun isNewer(latestRaw: String, currentRaw: String): Boolean? {
        val latest = parse(latestRaw) ?: return null
        val current = parse(currentRaw) ?: return null
        return latest > current
    }
}

fun extractReleaseTagFromLocation(location: String): String? {
    val trimmed = location.trim()
    if (trimmed.isEmpty()) return null
    val pathOnly = trimmed.substringBefore('#').substringBefore('?')
    val marker = "/releases/tag/"
    val markerIndex = pathOnly.indexOf(marker)
    if (markerIndex < 0) return null
    val afterMarker = pathOnly.substring(markerIndex + marker.length).trimEnd('/')
    if (afterMarker.isEmpty()) return null
    val rawSegment = afterMarker.substringAfterLast('/')
    if (rawSegment.isEmpty()) return null
    val decoded = runCatching {
        URLDecoder.decode(rawSegment, StandardCharsets.UTF_8.name())
    }.getOrNull()?.trim() ?: return null
    return decoded.takeIf { it.isNotEmpty() }
}

fun buildReleaseApkDownloadUrl(tag: String, versionName: String): String {
    val encodedTag = URLEncoder.encode(tag, StandardCharsets.UTF_8.name()).replace("+", "%20")
    return "https://github.com/Ebispongebob/blodyblood/releases/download/$encodedTag/blodyblood-$versionName.apk"
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "未知"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / kb)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%.2f GB", bytes / gb)
    }
}
