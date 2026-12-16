package ru.centertv.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

data class UpdateInfo(
    val version: String,
    val apkUrl: String,
    val notes: String,
    val sha256: String? = null
)

/**
 * Проверяет последний релиз в GitHub. Релизы публикует GitHub Actions
 * при пуше тега вида v1.0.1, APK прикладывается к релизу автоматически.
 */
object UpdateChecker {

    private const val LATEST_RELEASE =
        "https://api.github.com/repos/ZAPL-corp/CenterTV/releases/latest"

    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val connection = (URL(LATEST_RELEASE).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
            useCaches = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Cache-Control", "no-cache, no-store")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty("User-Agent", "CenterTV-UpdateChecker")
        }

        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val release = JSONObject(body)
            val version = release.optString("tag_name").trim().removePrefix("v")
            if (version.isEmpty() || !isNewer(version, currentVersion)) return@withContext null

            val assets = release.optJSONArray("assets") ?: return@withContext null
            var apkUrl: String? = null
            var sha256: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url")
                    val digest = asset.optString("digest")
                    if (digest.startsWith("sha256:", ignoreCase = true)) {
                        sha256 = digest.substringAfter(':').trim().lowercase()
                    }
                    break
                }
            }
            if (apkUrl.isNullOrEmpty()) return@withContext null

            UpdateInfo(
                version = version,
                apkUrl = apkUrl,
                notes = release.optString("body").ifEmpty { release.optString("name") },
                sha256 = sha256?.takeIf { it.isNotEmpty() }
            )
        } catch (error: IOException) {
            null
        } catch (error: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val remoteParts = remote.split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        val localParts = local.split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        if (remoteParts.isEmpty()) return false

        for (index in 0 until max(remoteParts.size, localParts.size)) {
            val remotePart = remoteParts.getOrElse(index) { 0 }
            val localPart = localParts.getOrElse(index) { 0 }
            if (remotePart != localPart) return remotePart > localPart
        }
        return false
    }
}
