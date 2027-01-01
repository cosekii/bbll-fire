package com.xx.blbl.network

import com.xx.blbl.model.search.SearchType
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.concurrent.thread
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a real connection adds: headers, refusals, packed answers and broken connections. */
class ConnectionTest {
    private val ok = """{"code":0}"""

    private fun MockWebServer.next(): RecordedRequest =
        checkNotNull(takeRequest(10, TimeUnit.SECONDS))

    private fun withServer(test: (MockWebServer, NetworkManager) -> Unit) = MockWebServer().use {
        test(it, NetworkManager(TestEnvironment(address = it.url("/").toString())))
    }

    @Test
    fun sendsTheHeadersOfABrowser() = withServer { server, manager ->
        server.enqueue(MockResponse().setBody(ok))
        manager.refreshUA()
        ask { manager.getHotVideos(1, 2, it) }
        val headers = server.next().headers
        assertEquals("https://www.bilibili.com", headers["Origin"])
        assertEquals("https://www.bilibili.com", headers["Referer"])
        assertEquals("new agent", headers["User-Agent"])
        assertEquals("SESSDATA=session; bili_jct=csrf", headers["Cookie"])
    }

    @Test
    fun reportsARefusalOfTheServer() = withServer { server, manager ->
        server.enqueue(MockResponse().setResponseCode(412).setBody("blocked"))
        val refused = refusal { manager.getHotVideos(1, 2, it) } as ApiFailure
        assertEquals("HTTP 412" to -412, refused.message to refused.code)
        server.enqueue(MockResponse().setBody("<html>"))
        assertTrue(refusal { manager.getHotVideos(1, 2, it) } is Exception)
    }

    /** Bilibili asks for a check without an error code. That is not an empty result. */
    @Test
    fun reportsAChallengeAsARefusal() = withServer { server, manager ->
        fun code(body: String): Int? {
            server.enqueue(MockResponse().setBody(body))
            val answer = ask { manager.searchByTypeWbi(SearchType.User, "a", 1, "", 0, 0, 0, it) }
            return ApiFailure.fromResponse(answer)?.code
        }
        val start = """{"code":0,"message":"OK","ttl":1,"data":{"""
        assertEquals(-352, code("""$start"v_voucher":"voucher_8c-a"}}"""))
        assertEquals(null, code("""$start"v_voucher":"v","result":[{"mid":"1"}]}}"""))
        assertEquals(null, code("""$start"numPages":0}}"""))
        val long = "x".repeat(5000)
        assertEquals(null, code("""$start"result":[{"uname":"$long"}]}}"""))
    }

    private fun deflated(text: String): Buffer {
        val bytes = ByteArrayOutputStream()
        DeflaterOutputStream(bytes, Deflater(6, true)).use { it.write(text.toByteArray()) }
        return Buffer().write(bytes.toByteArray())
    }

    @Test
    fun unpacksDeflatedDanmaku() = withServer { server, manager ->
        val xml = """<i><d p="1,1,25,1,0,0,user,1,0">恢复</d></i>"""
        for (header in listOf("Content-Encoding", "Accept-Encoding")) {
            server.enqueue(MockResponse().setHeader(header, "deflate").setBody(deflated(xml)))
            assertEquals("恢复", ask { manager.getDm(1, it) }?.single()?.content)
        }
        server.enqueue(MockResponse().setHeader("Content-Encoding", "deflate"))
        assertTrue(refusal { manager.getDm(1, it) } is Exception)
    }

    /** Reads one request without a body. */
    private fun Socket.readRequest() {
        val lines = getInputStream().bufferedReader()
        while (!lines.readLine().isNullOrEmpty()) Unit
    }

    @Test
    fun asksAgainWhenAKeptConnectionBreaks() = ServerSocket(0).use { server ->
        val whole = "HTTP/1.1 200 OK\r\nContent-Length: ${ok.length}\r\n\r\n$ok".toByteArray()
        val serving = thread {
            server.accept().use { kept ->
                kept.readRequest()
                kept.getOutputStream().write(whole)
                kept.readRequest()
                kept.getOutputStream().write(whole, 0, whole.size - 3)
                // The headers have to arrive before the connection is reset.
                Thread.sleep(200)
                kept.setSoLinger(true, 0)
            }
            server.accept().use {
                it.readRequest()
                it.getOutputStream().write(whole)
            }
        }
        val manager = NetworkManager(
            TestEnvironment(address = "http://localhost:${server.localPort}/")
        )
        repeat(2) { ask { manager.getHotVideos(1, 2, it) } }
        serving.join(10_000)
        assertFalse("the server got a third request", serving.isAlive)
    }

    @Test
    fun logsPlaybackWithoutSecrets() = withServer { server, manager ->
        val log = ByteArrayOutputStream()
        val console = System.out
        System.setOut(PrintStream(log, true, "UTF-8"))
        try {
            repeat(3) { server.enqueue(MockResponse().setBody(ok)) }
            ask { manager.getVideoPlayInfo(1, null, 3, 80, 16, 0, it) }
            ask { manager.getHotVideos(1, 2, it) }
            PlaybackLog.print("done")
        } finally {
            System.setOut(console)
        }
        val lines = log.toString("UTF-8").lines().filter { it.startsWith("BBLLDiag ") }
        val expected = "BBLLDiag api /x/player/playurl http=200 avid=1 cid=3 qn=80 fnval=16" +
            " fourk=0 referer=https://www.bilibili.com cookies=[SESSDATA, bili_jct] ua=agent"
        assertEquals(listOf(expected, "BBLLDiag done"), lines)
    }
}
