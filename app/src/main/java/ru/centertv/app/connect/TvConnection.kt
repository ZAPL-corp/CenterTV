package ru.centertv.app.connect

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import ru.centertv.app.BuildConfig
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList

data class RemoteTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artwork: String?,
    val extension: String = "mp3"
)

class TvConnection(private val context: Context) {

    interface Listener {
        fun onTvState(state: State) {}
        fun onPaired(phoneName: String) {}
        fun onDisconnected() {}
        fun onPlaylist(tracks: List<RemoteTrack>, index: Int) {}
        fun onTrackFile(trackId: String, file: File) {}
        fun onVideo(url: String) {}
    }

    data class State(
        val listening: Boolean,
        val paired: Boolean,
        val ip: String,
        val port: Int,
        val token: String,
        val phoneName: String?
    )

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()

    @Volatile
    private var server: ServerSocket? = null

    @Volatile
    private var client: Socket? = null

    @Volatile
    private var output: OutputStream? = null

    @Volatile
    private var paired = false

    @Volatile
    private var phoneName: String? = null

    @Volatile
    private var closed = false

    @Volatile
    private var lastSeen = 0L

    @Volatile
    var ip: String = ""
        private set

    @Volatile
    var port: Int = 0
        private set

    @Volatile
    var token: String = ""
        private set

    @Volatile
    var tracks: List<RemoteTrack> = emptyList()
        private set

    @Volatile
    var currentIndex: Int = -1
        private set

    @Volatile
    var lastVideoUrl: String = ""
        private set

    fun state(): State = State(server != null, paired, ip, port, token, phoneName)

    fun addListener(listener: Listener) {
        if (!listeners.contains(listener)) listeners.add(listener)
        listener.onTvState(state())
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun start() {
        if (server != null) return
        closed = false
        if (token.isEmpty()) token = newToken()
        ip = localIpv4()
        Thread({ runServer() }, "centertv-server").apply { isDaemon = true }.start()
    }

    fun stop() {
        closed = true
        try {
            server?.close()
        } catch (ignored: Exception) {
        }
        server = null
        dropClient(false)
        notifyState()
    }

    fun requestTrack(trackId: String) {
        sendJson(JSONObject().put("t", "need").put("id", trackId))
    }

    fun sendState(mode: String, trackId: String? = null, title: String? = null, playing: Boolean = false) {
        val json = JSONObject()
            .put("t", "state")
            .put("mode", mode)
            .put("playing", playing)
        if (!trackId.isNullOrEmpty()) json.put("id", trackId)
        if (!title.isNullOrEmpty()) json.put("title", title)
        sendJson(json)
    }

    fun setPlaylist(list: List<RemoteTrack>, index: Int) {
        tracks = list
        currentIndex = index
    }

    private fun runServer() {
        var socketServer: ServerSocket? = null
        for (candidate in intArrayOf(47821, 47822, 47823, 47900)) {
            try {
                socketServer = ServerSocket(candidate)
                break
            } catch (ignored: Exception) {
            }
        }
        if (socketServer == null) {
            try {
                socketServer = ServerSocket(0)
            } catch (error: Exception) {
                notifyState()
                return
            }
        }

        server = socketServer
        port = socketServer.localPort
        notifyState()

        while (!closed) {
            try {
                val incoming = socketServer.accept()
                Thread({ handleClient(incoming) }, "centertv-client").apply {
                    isDaemon = true
                }.start()
            } catch (ignored: Exception) {
                if (closed) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val previous = client
        if (previous != null && previous !== socket) {
            try {
                previous.close()
            } catch (ignored: Exception) {
            }
        }

        client = socket
        output = try {
            BufferedOutputStream(socket.getOutputStream())
        } catch (error: Exception) {
            null
        }
        lastSeen = System.currentTimeMillis()
        paired = false
        phoneName = null

        val input = try {
            BufferedInputStream(socket.getInputStream())
        } catch (error: Exception) {
            dropClient(false)
            return
        }

        var alive = true
        Thread({
            var lastPing = 0L
            while (alive && !socket.isClosed) {
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastSeen > 15000L) {
                        socket.close()
                        break
                    }
                    if (now - lastPing > 3000L) {
                        lastPing = now
                        sendJson(JSONObject().put("t", "ping"))
                    }
                    Thread.sleep(1000L)
                } catch (ignored: Exception) {
                    break
                }
            }
        }, "centertv-heartbeat").apply { isDaemon = true }.start()

        try {
            while (!closed && !socket.isClosed) {
                val line = readLine(input) ?: break
                lastSeen = System.currentTimeMillis()
                handleMessage(line, input, socket)
            }
        } catch (ignored: Exception) {
        }

        alive = false
        if (client === socket) {
            dropClient(paired)
        }
    }

    private fun handleMessage(line: String, input: InputStream, socket: Socket) {
        val json = try {
            JSONObject(line)
        } catch (ignored: Exception) {
            return
        }

        when (json.optString("t")) {
            "pair" -> handlePair(json)
            "ping" -> sendJson(JSONObject().put("t", "pong"))
            "pong" -> Unit
            "playlist" -> handlePlaylist(json)
            "audio" -> handleAudio(json, input)
            "play_video" -> {
                val url = json.optString("url")
                if (url.isNotEmpty()) {
                    lastVideoUrl = url
                    main.post { listeners.toList().forEach { it.onVideo(url) } }
                }
            }
            "stop" -> main.post { listeners.toList().forEach { it.onVideo("") } }
            "bye" -> {
                try {
                    socket.close()
                } catch (ignored: Exception) {
                }
            }
        }
    }

    private fun handlePair(json: JSONObject) {
        if (json.optString("token") != token) {
            sendJson(
                JSONObject()
                    .put("t", "pair_error")
                    .put("message", "Неверный код подключения")
            )
            return
        }

        paired = true
        phoneName = json.optString("name").ifEmpty { "Смартфон" }
        sendJson(
            JSONObject()
                .put("t", "paired")
                .put("name", "CenterTV")
                .put("version", BuildConfig.VERSION_NAME)
        )
        val name = phoneName ?: "Смартфон"
        main.post {
            listeners.toList().forEach { it.onPaired(name) }
            notifyStateNow()
        }
    }

    private fun handlePlaylist(json: JSONObject) {
        val array = json.optJSONArray("tracks") ?: JSONArray()
        val list = ArrayList<RemoteTrack>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val art = if (item.has("art") && !item.isNull("art")) item.optString("art") else null
            list.add(
                RemoteTrack(
                    id = item.optString("id"),
                    title = item.optString("title").ifEmpty { "Без названия" },
                    artist = item.optString("artist"),
                    durationMs = item.optLong("duration", 0L),
                    artwork = art,
                    extension = safeExtension(item.optString("ext"))
                )
            )
        }
        val index = json.optInt("index", 0).coerceIn(0, (list.size - 1).coerceAtLeast(0))
        tracks = list
        currentIndex = index
        main.post { listeners.toList().forEach { it.onPlaylist(list, index) } }
    }

    private fun handleAudio(json: JSONObject, input: InputStream) {
        val id = json.optString("id")
        val size = json.optLong("size", -1L)
        if (id.isEmpty() || size < 0L || size > MAX_AUDIO_BYTES) return

        val dir = File(context.cacheDir, "remote_music")
        if (!dir.exists()) dir.mkdirs()
        val safe = safeName(id)
        val extension = tracks.firstOrNull { it.id == id }?.extension ?: "mp3"
        val target = File(dir, "$safe.$extension")
        val temp = File(dir, "$safe.part")

        try {
            temp.outputStream().use { fileOut ->
                copyExact(input, fileOut, size)
            }
            if (target.exists()) target.delete()
            if (temp.renameTo(target)) {
                main.post { listeners.toList().forEach { it.onTrackFile(id, target) } }
            }
        } catch (ignored: Exception) {
            temp.delete()
        }
    }

    private fun sendJson(json: JSONObject) {
        val stream = output ?: return
        val bytes = (json.toString() + "\n").toByteArray(Charsets.UTF_8)
        synchronized(this) {
            try {
                stream.write(bytes)
                stream.flush()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun dropClient(notifyLost: Boolean) {
        val wasPaired = paired
        paired = false
        phoneName = null
        val socket = client
        client = null
        output = null
        try {
            socket?.close()
        } catch (ignored: Exception) {
        }
        if (wasPaired || notifyLost) {
            main.post { listeners.toList().forEach { it.onDisconnected() } }
        }
        notifyState()
    }

    private fun notifyState() {
        main.post { notifyStateNow() }
    }

    private fun notifyStateNow() {
        val snapshot = state()
        listeners.toList().forEach { it.onTvState(snapshot) }
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream(256)
        while (true) {
            val value = input.read()
            if (value == -1) return if (buffer.size() == 0) null else buffer.toString("UTF-8")
            if (value == '\n'.code) return buffer.toString("UTF-8")
            if (value != '\r'.code) buffer.write(value)
            if (buffer.size() > 16_000_000) throw IllegalStateException("Строка слишком длинная")
        }
    }

    private fun copyExact(input: InputStream, output: OutputStream, size: Long) {
        val buffer = ByteArray(64 * 1024)
        var remaining = size
        while (remaining > 0L) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) throw java.io.EOFException()
            output.write(buffer, 0, read)
            remaining -= read
            lastSeen = System.currentTimeMillis()
        }
    }

    private fun safeName(value: String): String =
        value.replace(Regex("[^A-Za-z0-9_-]"), "_").take(60).ifEmpty { "track" }

    private fun safeExtension(value: String): String {
        val clean = value.toLowerCase().replace(Regex("[^a-z0-9]"), "")
        return if (clean.length in 2..5) clean else "mp3"
    }

    private fun newToken(): String {
        val random = java.security.SecureRandom()
        return (100000 + random.nextInt(900000)).toString()
    }

    private fun localIpv4(): String {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            var fallback: String? = null
            for (network in interfaces) {
                if (!network.isUp || network.isLoopback) continue
                val name = network.name.lowercase()
                for (address in Collections.list(network.inetAddresses)) {
                    if (address !is Inet4Address || address.isLoopbackAddress) continue
                    val host = address.hostAddress ?: continue
                    if (!isPrivate(host)) continue
                    if (name.contains("wlan") || name.contains("eth") ||
                        name.contains("ap") || name.contains("wifi")
                    ) {
                        return host
                    }
                    if (fallback == null) fallback = host
                }
            }
            fallback ?: "127.0.0.1"
        } catch (ignored: Exception) {
            "127.0.0.1"
        }
    }

    private fun isPrivate(host: String): Boolean {
        if (host.startsWith("192.168.") || host.startsWith("10.")) return true
        if (host.startsWith("172.")) {
            val second = host.split(".").getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }
        return host.startsWith("169.254.")
    }

    private companion object {
        const val MAX_AUDIO_BYTES = 300L * 1024L * 1024L
    }
}

object TvConnectionHolder {

    @Volatile
    private var instance: TvConnection? = null

    fun get(context: Context): TvConnection {
        val current = instance
        if (current != null) return current
        return synchronized(this) {
            val existing = instance
            if (existing != null) {
                existing
            } else {
                TvConnection(context.applicationContext).also { instance = it }
            }
        }
    }
}
