package ru.centertv.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Получает актуальную ссылку на поток. Для каналов с прямым CDN-адресом
 * возвращает его как есть, для Первого канала запрашивает подписанный
 * адрес у официального API 1tv.ru.
 */
class StreamResolver {

    suspend fun resolve(channel: Channel, fromIndex: Int = 0): ResolvedStream =
        withContext(Dispatchers.IO) {
            var lastError: Exception? = null

            for (index in fromIndex until channel.sources.size) {
                val source = channel.sources[index]
                try {
                    return@withContext when (source) {
                        is StreamSource.Direct ->
                            ResolvedStream(source.url, source.headers, index)
                        StreamSource.OneTv -> resolveOneTv(index)
                    }
                } catch (error: Exception) {
                    lastError = error
                }
            }

            throw lastError ?: IOException("Нет доступных источников для ${channel.name}")
        }

    private fun resolveOneTv(sourceIndex: Int): ResolvedStream {
        val connection = (URL(ONE_TV_PLAYLIST_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", "https://www.1tv.ru/live")
            setRequestProperty("Origin", "https://www.1tv.ru")
            setRequestProperty("Accept", "application/json")
        }

        try {
            if (connection.responseCode !in 200..299) {
                throw IOException("1tv API: HTTP ${connection.responseCode}")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            val url = firstUrl(json.optJSONArray("hls"))
                ?: firstUrl(json.optJSONArray("mpd"))
                ?: throw IOException("1tv API: пустой плейлист")

            return ResolvedStream(
                url = url,
                headers = mapOf(
                    "Referer" to "https://www.1tv.ru/live",
                    "Origin" to "https://www.1tv.ru"
                ),
                sourceIndex = sourceIndex
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun firstUrl(array: org.json.JSONArray?): String? {
        if (array == null) return null
        for (index in 0 until array.length()) {
            val value = array.optString(index)
            if (value.startsWith("http")) return value
        }
        return null
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Android TV) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0 Safari/537.36 CenterTV/1.0"

        private const val ONE_TV_PLAYLIST_API =
            "https://stream.1tv.ru/api/playlist/1tvch-v1_as_array.json"
    }
}
