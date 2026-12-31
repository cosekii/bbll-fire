package com.xx.blbl.network.chat

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.DeflaterOutputStream
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The live chat against a server that speaks the protocol of Bilibili. */
class LiveChatTest {
    private val server = MockWebServer()
    private val received = LinkedBlockingQueue<ByteString>()
    private val events = LinkedBlockingQueue<Any>()
    private val goodbyes = LinkedBlockingQueue<String>()
    private val opened = LinkedBlockingQueue<WebSocket>()
    private val chat = WebSocketEcho()

    @After
    fun stop() {
        chat.release()
        server.shutdown()
    }

    private fun <T : Any> LinkedBlockingQueue<T>.next(): T =
        checkNotNull(poll(10, TimeUnit.SECONDS)) { "nothing happened" }

    private fun connect(): WebSocket {
        val room = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = opened.put(webSocket)

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = received.put(bytes)

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                goodbyes.put("$code $reason")
                webSocket.close(code, null)
            }
        }
        server.enqueue(MockResponse().withWebSocketUpgrade(room))
        listen()
        chat.run(server.url("/sub").toString(), "token", 1234, 5678)
        return opened.next()
    }

    private fun listen() {
        chat.onDmListener = WebSocketEcho.DmListener {
            events.put(Triple(it.content, it.mode, it.color))
        }
        chat.onSuperChat =
            {
                events.put(
                    "sc:${it.id}:${it.price}:${it.user_info?.uname.orEmpty()}:${it.message.orEmpty()}"
                )
            }
        chat.onSuperChatDelete = { events.put("del:${it.joinToString(",")}") }
        chat.onLost = Runnable { events.put("lost") }
    }

    private fun packet(body: ByteString, version: Int, operation: Int): ByteString =
        Buffer().writeInt(body.size + 16).writeShort(16).writeShort(version)
            .writeInt(operation).writeInt(1).write(body).readByteString()

    private fun message(text: String) = packet(text.encodeUtf8(), 0, 5)

    private fun line(text: String, mode: Int = 1, color: Int = 7, name: String = "DANMU_MSG") =
        message("""{"cmd":"$name","info":[[0,$mode,25,$color],${Gson().toJson(text)},[1]]}""")

    private fun join(vararg parts: ByteString) =
        Buffer().apply { parts.forEach(::write) }.readByteString()

    private fun deflated(body: ByteString): ByteString {
        val bytes = ByteArrayOutputStream()
        DeflaterOutputStream(bytes).use { it.write(body.toByteArray()) }
        return bytes.toByteArray().toByteString()
    }

    private fun assertHeader(operation: Int, packet: ByteString) {
        val header = Buffer().write(packet)
        assertEquals(packet.size, header.readInt())
        val rest = listOf(header.readShort().toInt(), header.readShort().toInt())
        assertEquals(listOf(16, 1), rest)
        assertEquals(listOf(operation, 1), listOf(header.readInt(), header.readInt()))
    }

    @Test
    fun entersTheRoomAndKeepsTheConnection() {
        val room = connect()
        assertEquals("https://live.bilibili.com", server.takeRequest().getHeader("Origin"))
        val auth = received.next()
        assertHeader(7, auth)
        val expected = """{"roomid":1234,"uid":5678,"protover":3,"platform":"web","type":2,
            "key":"token"}"""
        val sent = JsonParser.parseString(auth.substring(16).utf8()) as JsonObject
        assertEquals(JsonParser.parseString(expected), sent)
        assertNull("no heartbeat before the answer", received.poll(300, TimeUnit.MILLISECONDS))
        room.send(packet("""{"code":0}""".encodeUtf8(), 1, 8))
        val beat = received.next()
        assertHeader(2, beat)
        assertEquals("[object Object]", beat.substring(16).utf8())
    }

    @Test
    fun readsWhatPeopleWrite() {
        val room = connect()
        room.send("text is ignored")
        room.send(line("恢复 \"a\"", 5, 255))
        assertEquals(Triple("恢复 \"a\"", 5, 255), events.next())
        val many = join(
            line("one"),
            message("""{"cmd":"SEND_GIFT"}"""),
            message("""{"cmd":"OTHER","about":"DANMU_MSG"}"""),
            message("""{"cmd":"DANMU_MSG","info":[]}"""),
            packet("....".encodeUtf8(), 1, 3),
            line("two", name = "DANMU_MSG:4:0:2:2:2:0")
        )
        room.send(packet(deflated(many), 2, 5))
        assertEquals("one", (events.next() as Triple<*, *, *>).first)
        assertEquals("two", (events.next() as Triple<*, *, *>).first)
        // Made by the reference encoder: two packets, "one" and "two".
        val brotli = "G30A+D0Ubwzl0uhSw/RGrRiTU7II3ZGxCH5Ek7sg5ZDioH1DOH25aZGjpipNNPZGp1lqdL" +
            "qkCMxWxchU0FSKkJU1JJKIdJUcwYlNEgxAo56bwK6C3aIPlDp6R3w8"
        room.send(packet(Base64.getDecoder().decode(brotli).toByteString(), 3, 5))
        assertEquals("one", (events.next() as Triple<*, *, *>).first)
        assertEquals("two", (events.next() as Triple<*, *, *>).first)
    }

    @Test
    fun readsPaidMessages() {
        val room = connect()
        val paid = """{"id":1,"price":30,"message":"加油","user_info":{"uname":"Ann"}}"""
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE","data":$paid}"""))
        assertEquals("sc:1:30:Ann:加油", events.poll(2, TimeUnit.SECONDS))
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE_DELETE","data":{"ids":[1]}}"""))
        assertEquals("del:1", events.poll(2, TimeUnit.SECONDS))
        room.send(line("after"))
        assertEquals("after", (events.poll(2, TimeUnit.SECONDS) as Triple<*, *, *>).first)
        assertNull("no golden line for a superchat", events.poll(300, TimeUnit.MILLISECONDS))
    }

    @Test
    fun superChatEdgesKeepTheConnection() {
        val room = connect()
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE","data":{"id":"77","price":50}}"""))
        assertEquals("sc:77:50::", events.poll(2, TimeUnit.SECONDS))
        val ids = """[12,"34",null,"bad"]"""
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE_DELETE","data":{"ids":$ids}}"""))
        assertEquals("del:12,34", events.poll(2, TimeUnit.SECONDS))
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE_DELETE","data":{}}"""))
        assertEquals("del:", events.poll(2, TimeUnit.SECONDS))
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE_OTHER","data":{"id":9}}"""))
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE"}"""))
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE","data":{"id":"bad"}}"""))
        room.send(line("still here"))
        assertEquals("still here", (events.poll(2, TimeUnit.SECONDS) as Triple<*, *, *>).first)
        assertNull(
            "nothing from malformed or unknown paid commands",
            events.poll(300, TimeUnit.MILLISECONDS)
        )
    }

    @Test
    fun sendsNoSuperChatAfterRelease() {
        val room = connect()
        chat.release()
        val paid = """{"id":5,"price":10,"message":"hi"}"""
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE","data":$paid}"""))
        room.send(message("""{"cmd":"SUPER_CHAT_MESSAGE_DELETE","data":{"ids":[5]}}"""))
        assertNull(events.poll(400, TimeUnit.MILLISECONDS))
    }

    @Test
    fun survivesBrokenFrames() {
        val room = connect()
        val good = line("good")
        val broken = listOf(
            ByteArray(16).toByteString(),
            good.substring(0, 20),
            good.substring(0, 5),
            packet(byteArrayOf(0x7f, 0, 0, 0).toByteString(), 3, 5),
            packet("junk".encodeUtf8(), 2, 5)
        )
        broken.forEach(room::send)
        room.send(good)
        assertEquals("good", (events.next() as Triple<*, *, *>).first)
    }

    @Test
    fun leavesTheRoom() {
        val room = connect()
        chat.release()
        chat.release()
        assertEquals("1000 Goodbye", goodbyes.next())
        room.send(line("late"))
        assertNull("not lost, and no more lines", events.poll(300, TimeUnit.MILLISECONDS))
    }

    @Test
    fun saysWhenTheConnectionEnds() {
        connect().close(1001, "bye")
        assertEquals("lost", events.next())
    }

    @Test
    fun saysWhenThereIsNoConnection() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        listen()
        chat.run(server.url("/sub").toString(), "token", 1, 0)
        assertEquals("lost", events.next())
        assertNull("only once", events.poll(200, TimeUnit.MILLISECONDS))
    }
}
