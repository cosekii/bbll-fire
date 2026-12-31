package com.xx.blbl.network.chat

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.xx.blbl.model.dm.DmModel
import com.xx.blbl.model.live.ChatAuthModel
import com.xx.blbl.network.response.SuperChatModel
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.InflaterInputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.Buffer
import okio.BufferedSource
import okio.ByteString
import okio.buffer
import okio.source
import org.brotli.dec.BrotliInputStream

private const val AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36" +
    " (KHTML, like Gecko) Chrome/116.0.0.0 Safari/537.36"
private const val HEADER_SIZE = 16
private const val HEARTBEAT = 2
private const val MESSAGE = 5
private const val ENTER = 7
private const val ENTERED = 8
private const val PAID = "SUPER_CHAT_MESSAGE"
private const val DELETE = "SUPER_CHAT_MESSAGE_DELETE"

/** One connection to the chat of a live room. The listeners are called on its own threads. */
class WebSocketEcho : WebSocketListener() {
    fun interface DmListener {
        fun onDm(line: DmModel)
    }

    @Volatile
    var onDmListener: DmListener? = null

    @Volatile
    var onSuperChat: ((SuperChatModel) -> Unit)? = null

    @Volatile
    var onSuperChatDelete: ((List<Long>) -> Unit)? = null

    /** Called when the connection ends without [release]. */
    @Volatile
    var onLost: Runnable? = null

    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.SECONDS).build()
    private val heartbeats = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "BBLL-live-heartbeat").apply { isDaemon = true }
    }
    private val auth = ChatAuthModel()
    private var socket: WebSocket? = null

    @Volatile
    private var released = false

    fun run(url: String, token: String, room: Long, user: Long) {
        auth.key = token
        auth.roomid = room
        auth.uid = user
        val request = Request.Builder().url(url).header("User-Agent", AGENT)
            .header("Origin", "https://live.bilibili.com").build()
        socket = client.newWebSocket(request, this)
    }

    fun release() {
        released = true
        heartbeats.shutdownNow()
        socket?.close(1000, "Goodbye")
        client.dispatcher.executorService.shutdown()
    }

    override fun onOpen(webSocket: WebSocket, response: Response) {
        webSocket.send(packet(ENTER, Gson().toJson(auth)))
    }

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
        if (released) return
        attempt { read(webSocket, Buffer().write(bytes)) }
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        webSocket.close(1000, null)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost()

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        t.printStackTrace()
        lost()
    }

    private fun lost() {
        heartbeats.shutdownNow()
        if (!released) onLost?.run()
    }

    private fun packet(operation: Int, text: String): ByteString {
        val body = text.toByteArray()
        return Buffer().writeInt(HEADER_SIZE + body.size).writeShort(HEADER_SIZE).writeShort(1)
            .writeInt(operation).writeInt(1).write(body).readByteString()
    }

    /** One frame holds many packets, and a compressed packet holds many more. */
    private fun read(webSocket: WebSocket, frame: BufferedSource) {
        while (frame.request(HEADER_SIZE.toLong())) {
            val size = frame.readInt()
            val header = frame.readShort()
            val version = frame.readShort().toInt()
            val operation = frame.readInt()
            if (header < HEADER_SIZE || size < header) throw IOException("bad packet size $size")
            frame.skip(header - 12L)
            val body = Buffer().apply { write(frame, (size - header).toLong()) }
            when {
                operation == ENTERED -> heartbeats.scheduleWithFixedDelay(
                    { webSocket.send(packet(HEARTBEAT, "[object Object]")) },
                    100,
                    30_000,
                    TimeUnit.MILLISECONDS
                )

                operation != MESSAGE -> Unit

                version == 3 ->
                    read(webSocket, BrotliInputStream(body.inputStream()).source().buffer())

                version == 2 ->
                    read(webSocket, InflaterInputStream(body.inputStream()).source().buffer())

                else -> attempt { message(body.readUtf8()) }
            }
        }
    }

    private fun message(json: String) {
        if ("DANMU_MSG" !in json && PAID !in json) return
        val message = Gson().fromJson(json, JsonObject::class.java)
        val name = message["cmd"].asString
        when {
            // Some rooms add numbers to the name: DANMU_MSG:4:0:2:2:2:0
            name.startsWith("DANMU_MSG") ->
                if (!released) onDmListener?.onDm(written(message.getAsJsonArray("info")))

            name == PAID -> {
                val data = message.getAsJsonObject("data") ?: return
                val item = Gson().fromJson(data, SuperChatModel::class.java)
                if (!released) onSuperChat?.invoke(item)
            }

            name == DELETE -> {
                val ids = message.getAsJsonObject("data")?.getAsJsonArray("ids")
                    ?.mapNotNull { runCatching { it.asLong }.getOrNull() }.orEmpty()
                if (!released) onSuperChatDelete?.invoke(ids)
            }
        }
    }

    private fun written(info: JsonArray) = DmModel().apply {
        val style = info[0].asJsonArray
        mode = style[1].asInt
        color = style[3].asInt
        content = info[1].asString
    }

    /** What is broken must not end the connection. */
    private fun attempt(action: () -> Unit) = try {
        action()
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
