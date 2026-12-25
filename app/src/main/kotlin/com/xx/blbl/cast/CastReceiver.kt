package com.xx.blbl.cast

import android.app.Instrumentation
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.edit
import com.xx.blbl.AppController
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.net.BindException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.json.JSONObject

internal const val TAG = "BBLLCast"
internal const val OK = "200 OK"
private const val HTTP_PORT = 38589
private const val MAX_HEAD = 16 * 1024
private const val MAX_BODY = 512 * 1024
private const val SCREENSAVER = "电视在屏保，2 分钟内按遥控器的返回键就开始播放"
private val PHONE_PATHS = listOf("/share", "/queue", "/type", "/remote")
private val KEYS =
    listOf("DPAD_UP", "DPAD_DOWN", "DPAD_LEFT", "DPAD_RIGHT", "DPAD_CENTER", "BACK", "MENU")
private val TITLE = Regex("【(.{1,200}?)(?:-哔哩哔哩)?】")

internal class Answer(
    val text: String,
    val type: String = "text/xml",
    val status: String = OK,
    val extra: String = ""
)

/** The value of a header in an HTTP or SSDP [head], or an empty text. */
internal fun header(head: String, name: String) =
    head.lineSequence().firstOrNull { it.startsWith("$name:", ignoreCase = true) }
        ?.substringAfter(':')?.trim().orEmpty()

/**
 * A DLNA media renderer for the cast button of the Bilibili phone app, and a web page for phones.
 * The TV plays the video itself, with its own login.
 *
 * shortcut: no pairing, so anyone on the same Wi-Fi can control the player; add a code shown on
 * the TV before using this on networks shared with strangers.
 */
class CastReceiver private constructor(private val context: Context, private val player: Player) {
    /** All methods run on the main thread, except [inScreensaver]. */
    interface Player {
        fun castPlay(request: CastRequest)

        fun castUnsupported()

        /** Text typed on a phone: goes to the focused field, or starts a search. */
        fun phoneText(text: String)

        fun castPause(pause: Boolean)

        fun castSeek(positionMs: Long)

        fun castStop()

        fun castStatus(): Status

        /** The video waits for the back key of the remote control. */
        fun inScreensaver(): Boolean

        /** Plays after the current video, or now when nothing plays. */
        fun queue(request: CastRequest)

        /** A button of the phone page; throws IllegalArgumentException for a bad value. */
        fun remote(command: String, value: String)

        /** What the phone page shows. */
        fun remoteState(): JSONObject
    }

    class Status(val state: String, positionMs: Long, durationMs: Long) {
        val positionMs = positionMs.coerceAtLeast(0)
        val durationMs = durationMs.coerceAtLeast(0)
    }

    private val name = deviceName(context)
    private val uuid = preferences.getString("castUuid", "").orEmpty().ifEmpty {
        UUID.randomUUID().toString().also { preferences.edit { putString("castUuid", it) } }
    }
    private val control = CastControl(context, player)
    private val clients = ThreadPoolExecutor(0, 8, 30, TimeUnit.SECONDS, SynchronousQueue())
    private val server = ServerSocket()
    private val discovery: CastDiscovery?

    init {
        server.reuseAddress = true
        try {
            // Fixed, so that a saved phone shortcut keeps working.
            server.bind(InetSocketAddress(HTTP_PORT))
        } catch (taken: BindException) {
            server.bind(InetSocketAddress(0))
        }
        Thread(::accept, "cast-http").start()
        val enabled = preferences.getBoolean(ENABLED, true)
        discovery =
            if (enabled) CastDiscovery(context, "uuid:$uuid", server.localPort) else null
        discovery?.start()
    }

    /** Address of the page for phones, or null without a network. */
    fun address(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().asSequence()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.let { "http://${it.hostAddress}:${server.localPort}" }
    } catch (failure: IOException) {
        Log.w(TAG, "No address", failure)
        null
    }

    fun close() {
        closeQuietly(server)
        clients.shutdown()
        discovery?.close()
    }

    private fun closeQuietly(resource: Closeable) {
        try {
            resource.close()
        } catch (ignored: IOException) {
            Log.d(TAG, "Not closed", ignored)
        }
    }

    private fun accept() {
        while (true) {
            val client = try {
                server.accept()
            } catch (closed: IOException) {
                return
            }
            try {
                clients.execute { serve(client) }
            } catch (busy: RejectedExecutionException) {
                closeQuietly(client)
            }
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.use(::exchange)
        } catch (failure: Exception) {
            Log.w(TAG, "Request failed: $failure")
        }
    }

    private fun exchange(client: Socket) {
        client.soTimeout = 10_000
        val input = client.getInputStream().buffered()
        val output = client.getOutputStream()
        val head = readHead(input)
        val request = head.lineSequence().first().split(' ')
        if (request.size < 2) return
        val size = header(head, "Content-Length").ifEmpty { "0" }.toInt()
        if (size !in 0..MAX_BODY) throw IOException("Body of $size bytes")
        if (header(head, "Expect").equals("100-continue", ignoreCase = true)) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
        }
        val body = ByteArray(size)
        DataInputStream(input).readFully(body)
        val self = "http://${client.localAddress.hostAddress}:${client.localPort}"
        val answer = answer(request[0], request[1], head, String(body), self)
        val data = answer.text.toByteArray()
        val answerHead = "HTTP/1.1 ${answer.status}\r\n" +
            "Content-Type: ${answer.type}; charset=\"utf-8\"\r\n" +
            "Content-Length: ${data.size}\r\nConnection: close\r\n${answer.extra}\r\n"
        output.write(answerHead.toByteArray())
        output.write(data)
    }

    private fun readHead(input: InputStream): String {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val next = input.read()
            if (next < 0 || head.length > MAX_HEAD) throw IOException("Bad request head")
            head.append(next.toChar())
        }
        return head.toString()
    }

    private fun answer(method: String, path: String, head: String, body: String, self: String) =
        when {
            method == "GET" -> document(path)

            method == "POST" && path in PHONE_PATHS -> {
                // Other web sites open on the phone must not control the TV.
                val origin = header(head, "Origin")
                if (origin.isEmpty() || origin == self) {
                    fromPhone(path, body)
                } else {
                    Answer("", "text/plain", "403 Forbidden")
                }
            }

            method == "POST" -> {
                val action = header(head, "SOAPAction").replace("\"", "")
                control.answer(action.substringBefore('#', ""), action.substringAfter('#'), body)
            }

            // shortcut: no state events are sent, add them if a phone does not poll.
            method == "SUBSCRIBE" ->
                Answer("", extra = "SID: uuid:${UUID.randomUUID()}\r\nTIMEOUT: Second-1800\r\n")

            else -> Answer("")
        }

    private fun document(path: String): Answer {
        val actions = SERVICES[path.removeSurrounding("/", ".xml")]
        return when {
            path == "/" -> Answer(
                context.assets.open("phone.html").use { String(it.readBytes()) },
                "text/html"
            )

            path == "/state" -> {
                val state = control.onMain(player::remoteState)
                    .put("volume", control.volume).put("name", name)
                Answer(state.toString(), "application/json")
            }

            path == "/description.xml" -> Answer(Scpd.device(name, uuid))

            actions != null -> Answer(Scpd.service(actions))

            else -> Answer("", status = "404 Not Found")
        }
    }

    private fun fromPhone(path: String, text: String): Answer {
        val reply = when (path) {
            "/remote" -> if (remote(text.trim())) "" else null

            "/type" -> {
                control.post { player.phoneText(text.trim()) }
                "已发到电视"
            }

            else -> shared(text)?.let { play(it, later = path == "/queue") }
        }
        if (reply != null) return Answer(reply, "text/plain")
        val problem = if (path == "/remote") {
            "电视不认识这个操作"
        } else {
            "没有找到 B 站视频，请复制视频的分享链接再试"
        }
        return Answer(problem, "text/plain", "400 Bad Request")
    }

    private fun play(request: CastRequest, later: Boolean): String {
        control.post { if (later) player.queue(request) else player.castPlay(request) }
        return when {
            player.inScreensaver() -> SCREENSAVER
            later -> "已加入电视的播放队列"
            else -> "正在电视上播放"
        }
    }

    /** Whether the TV knows the command and accepts its value. */
    private fun remote(text: String): Boolean {
        val command = text.substringBefore(' ')
        val value = text.substringAfter(' ', "").trim()
        try {
            when (command) {
                "volume" -> control.volume = value.toInt()

                "key" -> {
                    if (value !in KEYS) return false
                    // Reaches dialogs too, and only ever this app's own windows.
                    Instrumentation()
                        .sendKeyDownUpSync(KeyEvent.keyCodeFromString("KEYCODE_$value"))
                }

                else -> control.onMain { player.remote(command, value) }
            }
            return true
        } catch (refused: ExecutionException) {
            Log.w(TAG, "Remote $command refused: $refused")
        } catch (refused: IllegalArgumentException) {
            Log.w(TAG, "Remote $command refused: $refused")
        } catch (refused: SecurityException) {
            Log.w(TAG, "Remote $command refused: $refused")
        }
        return false
    }

    companion object {
        const val ENABLED = "castEnabled"
        const val NAME = "castName"
        private val preferences get() = AppController.instance().getSharedPreferences("BLBL", 0)

        /** Starts the receiver, or returns null when it cannot listen. */
        @JvmStatic
        fun start(context: Context, player: Player): CastReceiver? = try {
            CastReceiver(context.applicationContext, player)
        } catch (failure: IOException) {
            Log.w(TAG, "Cannot start", failure)
            null
        }

        @JvmStatic
        fun deviceName(context: Context): String {
            val chosen = preferences.getString(NAME, "")
            if (!chosen.isNullOrEmpty()) return chosen
            val system = if (Build.VERSION.SDK_INT < 25) {
                null
            } else {
                Settings.Global.getString(context.contentResolver, "device_name")
            }
            return "火幕 · " + if (system.isNullOrEmpty()) Build.MODEL else system
        }

        /** Finds the video in what a phone sent; asks the network for short links. */
        @JvmStatic
        fun shared(sent: String): CastRequest? {
            // Shortcuts may send plain text, a form or JSON.
            var text = sent.replace("\\/", "/")
            if (text.contains("%2F", ignoreCase = true)) {
                try {
                    text = URLDecoder.decode(text, "UTF-8")
                } catch (notEncoded: IllegalArgumentException) {
                    Log.d(TAG, "Not URL encoded")
                }
            }
            val request = CastRequest.fromShare(text)
            Log.i(TAG, "Shared $request")
            // The phone app shares "【title-哔哩哔哩】 https://b23.tv/…".
            TITLE.find(text)?.let { request?.title = it.groupValues[1] }
            return request
        }
    }
}
