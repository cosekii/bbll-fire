package com.xx.blbl.cast

import android.app.Instrumentation
import android.content.ContextWrapper
import android.media.AudioManager
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import com.xx.blbl.playback.AppTest
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.StandardProtocolFamily
import java.net.StandardSocketOptions
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.util.concurrent.CompletableFuture
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowInstrumentation

private const val SERVICE = "urn:schemas-upnp-org:service:"

/** A phone talks to the real receiver over the loopback interface. */
class CastReceiverTest : AppTest() {
    private val told = mutableListOf<String>()
    private var screensaver = false
    private var status = CastReceiver.Status("PLAYING", 61_000, 3_661_000)
    private val player = object : CastReceiver.Player {
        override fun castPlay(request: CastRequest) = tell("play ${request.aid} ${request.title}")

        override fun castUnsupported() = tell("unsupported")

        override fun phoneText(text: String) = tell("text $text")

        override fun castPause(pause: Boolean) = tell("pause $pause")

        override fun castSeek(positionMs: Long) = tell("seek $positionMs")

        override fun castStop() = tell("stop")

        override fun castStatus() = status

        override fun inScreensaver() = screensaver

        override fun queue(request: CastRequest) = tell("queue ${request.aid}")

        override fun remote(command: String, value: String) {
            value.takeIf { command == "speed" }?.toFloat()
            tell("$command [$value]")
        }

        override fun remoteState() = JSONObject().put("title", "t")
    }
    private lateinit var receiver: CastReceiver

    private fun tell(what: String) {
        assertTrue(Looper.getMainLooper().isCurrentThread)
        told += what
    }

    @Before
    fun start() {
        preferences.edit().putBoolean(CastReceiver.ENABLED, false)
            .putString(CastReceiver.NAME, "TV & <me>").commit()
        receiver = checkNotNull(CastReceiver.start(app, player))
    }

    @After
    fun stop() = receiver.close()

    private fun port(of: CastReceiver = receiver) = of.javaClass.declaredFields
        .first { it.type == ServerSocket::class.java }.apply { isAccessible = true }
        .let { (it.get(of) as ServerSocket).localPort }

    /** Runs the main thread until [work], on another thread, is done. */
    private fun <T> onPhone(work: () -> T): T {
        val result = CompletableFuture.supplyAsync(work)
        while (!result.isDone) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return result.get()
    }

    private fun send(text: String): String = onPhone {
        Socket(InetAddress.getLoopbackAddress(), port()).use { socket ->
            socket.soTimeout = 5000
            socket.getOutputStream().write(text.toByteArray())
            socket.getInputStream().readBytes().decodeToString()
        }
    }

    private fun request(
        method: String,
        path: String,
        body: String = "",
        vararg headers: String
    ): String {
        val head = listOf("$method $path HTTP/1.1", "content-length: ${body.toByteArray().size}")
        return send((head + headers).joinToString("\r\n") + "\r\n\r\n" + body)
    }

    private fun String.status() = substringAfter(' ').substringBefore("\r\n")

    private fun String.body() = substringAfter("\r\n\r\n")

    private fun post(path: String, body: String, vararg headers: String) =
        request("POST", path, body, *headers).let { it.status().take(3) + " " + it.body() }

    @Test
    fun servesItsDescription() {
        val page = request("GET", "/")
        assertEquals("200 OK", page.status())
        assertTrue("Content-Type: text/html; charset=\"utf-8\"\r\n" in page)
        assertEquals(app.assets.open("phone.html").readBytes().decodeToString(), page.body())
        val length = Regex("Content-Length: (\\d+)").find(page)?.groupValues?.get(1)
        assertEquals(page.body().toByteArray().size.toString(), length)

        val description = request("GET", "/description.xml").body()
        val uuid = preferences.getString("castUuid", "")
        val parts = listOf(
            "<friendlyName>TV &amp; &lt;me&gt;</friendlyName>", "<UDN>uuid:$uuid</UDN>",
            "<deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>",
            "<serviceType>${SERVICE}AVTransport:1</serviceType>",
            "<serviceId>urn:upnp-org:serviceId:RenderingControl</serviceId>",
            "<SCPDURL>/ConnectionManager.xml</SCPDURL>",
            "<controlURL>/AVTransport/control</controlURL>",
            "<eventSubURL>/AVTransport/event</eventSubURL>", ">DMR-1.50</dlna:X_DLNADOC>"
        )
        assertEquals(emptyList<String>(), parts.filter { it !in description })
        assertEquals("404 Not Found", request("GET", "/other").status())
        assertEquals("", request("GET", "/other").body())
        assertEquals("200 OK", request("OPTIONS", "/").status())
    }

    @Test
    fun describesItsServices() {
        val transport = request("GET", "/AVTransport.xml").body()
        val seek = "<action><name>Seek</name><argumentList>" +
            listOf("InstanceID", "Unit", "Target").joinToString("") {
                "<argument><name>$it</name><direction>in</direction><relatedStateVariable>" +
                    "A_ARG_TYPE_$it</relatedStateVariable></argument>"
            } + "</argumentList></action>"
        assertTrue(seek in transport)
        assertEquals(10, transport.split("<action>").size - 1)

        fun variable(name: String, type: String, more: String = "") =
            "<stateVariable sendEvents=\"no\"><name>A_ARG_TYPE_$name</name>" +
                "<dataType>$type</dataType>$more</stateVariable>"
        assertTrue(variable("InstanceID", "ui4") in transport)
        assertTrue(variable("RelCount", "i4") in transport)
        assertTrue(variable("Track", "ui4") + variable("TrackDuration", "string") in transport)
        assertTrue("<direction>out</direction>" in transport)
        val range = "<allowedValueRange><minimum>0</minimum><maximum>100</maximum>" +
            "<step>1</step></allowedValueRange>"
        val rendering = request("GET", "/RenderingControl.xml").body()
        assertTrue(variable("CurrentVolume", "ui2", range) in rendering)
        assertTrue(variable("CurrentMute", "boolean") in rendering)
        val connection = request("GET", "/ConnectionManager.xml").body()
        assertTrue("<name>GetProtocolInfo</name>" in connection)
        assertTrue(variable("Sink", "string") + variable("Source", "string") in connection)
    }

    private fun action(name: String, arguments: String = "", service: String = "AVTransport") =
        request(
            "POST",
            "/$service/control",
            "<s:Envelope xmlns:s=\"s\"><s:Body><u:$name xmlns:u=\"u\">$arguments</u:$name>" +
                "</s:Body></s:Envelope>",
            "SOAPAction: \"$SERVICE$service:1#$name\""
        )

    private fun result(name: String, arguments: String = "") = action(name, arguments).body()
        .substringAfter("<u:${name}Response xmlns:u=\"${SERVICE}AVTransport:1\">")
        .substringBefore("</u:${name}Response>")

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;")

    @Test
    fun playsWhatThePhoneApp() {
        val item =
            "<DIDL xmlns:dc=\"dc\"><item><dc:title>A &amp; B</dc:title><dc:longDescription>" +
                "${phoneExtension("""{"aid":1}""")}</dc:longDescription></item></DIDL>"
        val uri = "http://v/1.mp4?a=1&amp;b=2"
        val media = "<CurrentURI>$uri</CurrentURI>" +
            "<CurrentURIMetaData>${escape(item)}</CurrentURIMetaData>"
        assertEquals("", result("SetAVTransportURI", media))
        assertEquals(listOf("play 1 A & B"), told)
        val info = result("GetMediaInfo")
        assertTrue("<MediaDuration>01:01:01</MediaDuration><CurrentURI>$uri</CurrentURI>" in info)
        val metadata = escape(item).replace(">", "&gt;").replace("\"", "&quot;")
        assertTrue("<CurrentURIMetaData>$metadata</CurrentURIMetaData>" in info)

        val position = result("GetPositionInfo")
        assertTrue("<TrackDuration>01:01:01</TrackDuration>" in position)
        assertTrue("<TrackMetaData>$metadata</TrackMetaData><TrackURI>$uri</TrackURI>" in position)
        assertTrue("<RelTime>00:01:01</RelTime><AbsTime>00:01:01</AbsTime>" in position)
        val state = "<CurrentTransportState>PLAYING</CurrentTransportState>" +
            "<CurrentTransportStatus>OK</CurrentTransportStatus><CurrentSpeed>1</CurrentSpeed>"
        assertEquals(state, result("GetTransportInfo"))
        status = CastReceiver.Status("STOPPED", -5, -5)
        assertTrue("<TrackDuration>00:00:00</TrackDuration>" in result("GetPositionInfo"))
    }

    @Test
    fun refusesWhatItCannotPlay() {
        val address = "http://v/1.mp4?_nva_ext_=" + phoneExtension("""{"aid":2}""")
        result("SetAVTransportURI", "<CurrentURI>$address</CurrentURI>")
        val refused = action("SetAVTransportURI", "<CurrentURI>http://v/1.mp4</CurrentURI>")
        assertEquals("500 Internal Server Error", refused.status())
        assertTrue("<errorCode>716</errorCode>" in refused.body())
        assertEquals(listOf("play 2 ", "unsupported"), told)
        assertTrue(address in result("GetMediaInfo"))
        val malformed = request("POST", "/x", "<a><b", "SOAPAction: x#SetAVTransportURI")
        assertEquals("500 Internal Server Error", malformed.status())
    }

    @Test
    fun obeysTheTransport() {
        listOf("Play", "Pause", "Stop", "Unknown").forEach { assertEquals("", result(it)) }
        listOf("01:02:03", "90.5", "", "x").forEach {
            result("Seek", "<Target>$it</Target>")
        }
        assertEquals(
            listOf("pause false", "pause true", "stop", "seek 3723000", "seek 90500"),
            told
        )
    }

    @Test
    fun answersWhatNeverChanges() {
        val answers = mapOf(
            "GetMute" to "<CurrentMute>0</CurrentMute>",
            "GetProtocolInfo" to "<Source></Source><Sink>http-get:*:video/mp4:*</Sink>",
            "GetTransportSettings" to "<PlayMode>NORMAL</PlayMode>" +
                "<RecQualityMode>NOT_IMPLEMENTED</RecQualityMode>",
            "GetCurrentTransportActions" to "<Actions>Play,Pause,Stop,Seek</Actions>",
            "GetCurrentConnectionIDs" to "<ConnectionIDs>0</ConnectionIDs>"
        )
        answers.forEach { (name, answer) -> assertEquals(answer, result(name)) }
        val subscription = request("SUBSCRIBE", "/AVTransport/event")
        assertTrue(Regex("SID: uuid:[-0-9a-f]{36}\r\nTIMEOUT: Second-1800\r\n") in subscription)
    }

    @Test
    fun changesTheVolume() {
        val audio = app.getSystemService(AudioManager::class.java)
        shadowOf(audio).setStreamMaxVolume(20)
        result("SetVolume", "<DesiredVolume>52</DesiredVolume>")
        assertEquals(10, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals("<CurrentVolume>50</CurrentVolume>", result("GetVolume"))
        assertEquals("200 ", post("/remote", "volume 900"))
        assertEquals("<CurrentVolume>100</CurrentVolume>", result("GetVolume"))
        val state = JSONObject(request("GET", "/state").body())
        assertEquals("""{"title":"t","volume":100,"name":"TV & <me>"}""", state.toString())
        assertEquals(
            "",
            request("GET", "/state").substringBefore("Content-Type: application/json;")
                .substringAfter("200 OK\r\n")
        )
        assertTrue(post("/remote", "volume x").startsWith("400"))
        assertEquals("", action("SetVolume", "<DesiredVolume>x</DesiredVolume>"))
    }

    @Test
    fun takesSharedLinks() {
        val link = "【标题-哔哩哔哩】 https://www.bilibili.com/video/av20"
        assertEquals("200 正在电视上播放", post("/share", link))
        assertEquals("200 已加入电视的播放队列", post("/queue", link))
        screensaver = true
        val waiting = "200 电视在屏保，2 分钟内按遥控器的返回键就开始播放"
        assertEquals(waiting, post("/share", "av21"))
        assertEquals(waiting, post("/queue", "av22"))
        assertEquals("400 没有找到 B 站视频，请复制视频的分享链接再试", post("/share", "x"))
        assertEquals("200 已发到电视", post("/type", " 你好 "))
        assertEquals(listOf("play 20 标题", "queue 20", "play 21 ", "queue 22", "text 你好"), told)
    }

    @Test
    fun readsWhatShortcutsSend() {
        fun aid(text: String) = CastReceiver.shared(text)?.aid
        assertEquals(20L, aid("url=https%3A%2F%2Fwww.bilibili.com%2Fvideo%2Fav20"))
        assertEquals(20L, aid("""{"url":"https:\/\/www.bilibili.com\/video\/av20"}"""))
        assertEquals(20L, aid("%2f av20 100%"))
        assertEquals(null, aid("【标题】"))
        assertEquals("短标题", CastReceiver.shared("【短标题】av20")?.title)
        assertEquals("", CastReceiver.shared("av20")?.title)
    }

    /** Notes the keys instead of sending them. */
    @Implements(Instrumentation::class)
    class Keys : ShadowInstrumentation() {
        @Implementation
        fun sendKeyDownUpSync(key: Int) {
            pressed += key
        }

        companion object {
            val pressed = mutableListOf<Int>()
        }
    }

    @Test
    @Config(shadows = [Keys::class])
    fun worksAsARemote() {
        Keys.pressed.clear()
        listOf("speed 1.5", "next", "key BACK", "key DPAD_UP").forEach {
            assertEquals("200 ", post("/remote", it))
        }
        listOf("speed fast", "key HOME").forEach {
            assertEquals("400 电视不认识这个操作", post("/remote", it))
        }
        assertEquals(listOf("speed [1.5]", "next []"), told)
        assertEquals(listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_UP), Keys.pressed)
    }

    @Test
    fun otherWebSitesCannotControlIt() {
        val self = "Origin: http://127.0.0.1:${port()}"
        assertEquals("200 已发到电视", post("/type", "a", self))
        assertEquals("403 ", post("/type", "b", "Origin: https://evil.example"))
        assertEquals("403 ", post("/remote", "next", "origin: http://127.0.0.1"))
        assertEquals(listOf("text a"), told)
    }

    @Test
    fun hangsUpOnBadRequests() {
        val bad = listOf(
            "GET\r\n\r\n",
            "GET / HTTP/1.1\r\nContent-Length: -1\r\n\r\n",
            "GET / HTTP/1.1\r\nContent-Length: 524289\r\n\r\n",
            "GET / HTTP/1.1\r\nContent-Length: x\r\n\r\n",
            "GET / HTTP/1.1\r\nX: ${"x".repeat(17_000)}\r\n\r\n"
        )
        bad.forEach { assertEquals("", runCatching { send(it) }.getOrDefault("")) }
        val expecting = request("POST", "/type", "a", "Expect: 100-continue")
        assertTrue(expecting.startsWith("HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 200 OK\r\n"))
        assertEquals("200 OK", send("GET /description.xml HTTP/1.1\r\nX: \r\r\n\r\n").status())
    }

    @Test
    fun findsAFreePort() {
        val second = checkNotNull(CastReceiver.start(app, player))
        assertNotEquals(port(), port(second))
        second.address()?.let { address ->
            assertTrue(Regex("http://[0-9.]+:${port(second)}").matches(address))
        }
        // Linux frees the port only when the thread that waits for phones wakes up. Check that
        // thread instead of connecting to the port, which another program may also listen on.
        val server = second.javaClass.getDeclaredField("server")
            .apply { isAccessible = true }.get(second) as ServerSocket
        val thread = second.javaClass.getDeclaredField("acceptThread")
            .apply { isAccessible = true }.get(second) as Thread
        second.close()
        thread.join(5_000)
        assertTrue(server.isClosed)
        assertFalse("still open", thread.isAlive)
    }

    @Test
    fun startsOnATvWithoutWifi() {
        preferences.edit().putBoolean(CastReceiver.ENABLED, true).commit()
        // Android 5 and 6 throw this when the system has no Wi-Fi service.
        val wired = object : ContextWrapper(app) {
            override fun getApplicationContext() = this

            override fun getSystemService(name: String): Any? {
                if (name == WIFI_SERVICE) throw NullPointerException()
                return super.getSystemService(name)
            }
        }
        checkNotNull(CastReceiver.start(wired, player)).close()
    }

    @Test
    fun namesTheTv() {
        assertEquals("TV & <me>", CastReceiver.deviceName(app))
        preferences.edit().remove(CastReceiver.NAME).commit()
        assertEquals("火幕 · " + android.os.Build.MODEL, CastReceiver.deviceName(app))
        Settings.Global.putString(app.contentResolver, "device_name", "客厅")
        assertEquals("火幕 · 客厅", CastReceiver.deviceName(app))
    }

    /** The first physical network the receiver joins. */
    private fun network(): NetworkInterface = NetworkInterface.getNetworkInterfaces().toList()
        .first { link ->
            link.isUp && !link.isLoopback && !link.isPointToPoint && link.supportsMulticast() &&
                link.inetAddresses.toList().any { it.isSiteLocalAddress }
        }

    private fun DatagramChannel.receiveText(): String? {
        val end = System.nanoTime() + 300_000_000
        val buffer = ByteBuffer.allocate(4096)
        while (System.nanoTime() < end) {
            if (receive(buffer) != null) {
                buffer.flip()
                return String(buffer.array(), 0, buffer.limit())
            }
            Thread.sleep(5)
        }
        return null
    }

    @Test
    fun phonesFindIt() {
        val link = network()
        preferences.edit().putBoolean(CastReceiver.ENABLED, true).commit()
        val found = checkNotNull(CastReceiver.start(app, player))
        val uuid = "uuid:" + preferences.getString("castUuid", "")
        // An IPv4 channel with IP_MULTICAST_IF sends out [link] directly instead of letting a
        // dual-stack MulticastSocket fall back to system multicast routes (Tailscale 224.0.0/4).
        val answers = DatagramChannel.open(StandardProtocolFamily.INET).use { phone ->
            phone.bind(InetSocketAddress(0))
            phone.configureBlocking(false)
            phone.setOption(StandardSocketOptions.IP_MULTICAST_IF, link)
            phone.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 1)

            fun search(target: String): List<String> {
                val text = "M-SEARCH * HTTP/1.1\r\nST: $target\r\n\r\n".toByteArray()
                val group = InetSocketAddress("239.255.255.250", 1900)
                phone.send(ByteBuffer.wrap(text), group)
                return generateSequence { phone.receiveText() }.filter { uuid in it }.toList()
            }
            val end = System.nanoTime() + 5_000_000_000
            while (search(uuid).isEmpty()) check(System.nanoTime() < end) { "not found" }
            val all = search("ssdp:all")
            assertEquals(1, search("${SERVICE}avtransport:1").size)
            assertEquals(0, search("${SERVICE}Other:1").size)
            all
        }
        val targets = answers.map { it.substringAfter("ST: ").substringBefore("\r\n") }
        val services = listOf("AVTransport", "RenderingControl", "ConnectionManager")
        val expected = listOf(
            "upnp:rootdevice",
            uuid,
            "urn:schemas-upnp-org:device:MediaRenderer:1"
        ) + services.map { "$SERVICE$it:1" }
        assertEquals(expected, targets)
        val location = Regex("LOCATION: http://[0-9.]+:${port(found)}/description.xml\r\n")
        assertTrue(answers.all { location in it && "CACHE-CONTROL: max-age=1800\r\n" in it })
        assertTrue(
            "USN: $uuid\r\n" in answers[1] && "USN: $uuid::upnp:rootdevice\r\n" in answers[0]
        )
        found.close()
        assertFalse(told.any())
    }
}
