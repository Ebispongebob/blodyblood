package com.blodyblood.app.update

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONObject
import java.io.StringReader

internal const val MIRROR = "https://apk.gaminghot.site"
internal const val GITHUB_LATEST = "https://api.github.com/repos/Ebispongebob/blodyblood/releases/latest"

private fun version(raw: String): String {
    require(AppVersionParser.parse(raw)?.normalized == raw)
    return raw
}

private fun digest(raw: String): String {
    require(raw.matches(Regex("[0-9a-fA-F]{64}")))
    return raw.lowercase()
}

internal fun parseManifest(json: String): ReleaseInfo {
    val fields = mutableMapOf<String, String>()
    JsonReader(StringReader(json)).use { reader ->
        reader.beginObject()
        while (reader.hasNext()) {
            val key = reader.nextName()
            require(key !in fields)
            fields[key] = when (key) {
                "versionCode", "size" -> {
                    require(reader.peek() == JsonToken.NUMBER)
                    reader.nextString()
                }
                "ossDownloadEnabled" -> reader.nextBoolean().toString()
                "versionName", "sha256", "apkUrl", "githubUrl" -> {
                    require(reader.peek() == JsonToken.STRING)
                    reader.nextString()
                }
                else -> {
                    reader.skipValue()
                    continue
                }
            }
        }
        reader.endObject()
        require(reader.peek() == JsonToken.END_DOCUMENT)
    }
    val release = ReleaseInfo(
        version(fields.getValue("versionName")),
        fields.getValue("versionCode").toLong().also { require(it in 1..Int.MAX_VALUE.toLong()) },
        fields.getValue("size").toLong().also { require(it > 0) },
        digest(fields.getValue("sha256")),
        fields["ossDownloadEnabled"] != "false",
    )
    require(fields["apkUrl"] == release.ossUrl)
    require("githubUrl" !in fields || fields["githubUrl"] == release.githubUrl)
    return release
}

internal fun parseGitHubRelease(json: String): ReleaseInfo {
    val data = JSONObject(json)
    require(data.get("draft") == false && data.get("prerelease") == false)
    val tag = data.getString("tag_name")
    require(tag.startsWith('v'))
    val name = version(tag.drop(1))
    val assets = data.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
        .single { it.getString("name") == "blodyblood-$name.apk" }
    val size = apk.get("size")
    require(size is Long || size is Int)
    val hash = apk.getString("digest")
    require(hash.startsWith("sha256:"))
    val release = ReleaseInfo(name, null, (size as Number).toLong(), digest(hash.drop(7)), false)
    require(release.size > 0 && apk.getString("browser_download_url") == release.githubUrl)
    return release
}
