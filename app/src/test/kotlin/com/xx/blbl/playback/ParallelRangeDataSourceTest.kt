package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PIECE = 512 * 1024
private val FILE = Random(1).nextBytes(3 * 1024 * 1024 + 123)

/** The name of the mirror says how it behaves. Its times are kept per host, so each is used once. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParallelRangeDataSourceTest {
    private class Request(val host: String, val from: Long, val length: Long)

    private val requests = CopyOnWriteArrayList<Request>()
    private val bodyGate = CountDownLatch(1)
    private val prefixSent = CountDownLatch(4)

    private inner class Mirror :
        BaseDataSource(true),
        HttpDataSource {
        private var spec = DataSpec(Uri.EMPTY)
        private var left = 0
        private var sent = 0

        private fun like(name: String) = name in spec.uri.host.orEmpty()

        override fun open(dataSpec: DataSpec): Long {
            val first = requests.none { it.host == dataSpec.uri.host }
            spec = dataSpec
            requests += Request(dataSpec.uri.host.orEmpty(), dataSpec.position, dataSpec.length)
            // The CDNs answer like this to a range without an end.
            if (like("rejects") || dataSpec.length == C.LENGTH_UNSET.toLong()) {
                throw IOException("HTTP 403")
            }
            check(!like("breaks")) { "broken" }
            left = minOf(dataSpec.length, FILE.size - dataSpec.position).toInt()
            if (like("truncates") && first) left /= 2
            return left.toLong()
        }

        override fun getResponseHeaders(): Map<String, List<String>> {
            if (like("ignores")) return emptyMap()
            val size = FILE.size + if (like("other")) 1 else 0
            val end = spec.position + spec.length - 1
            // Java's HTTP client keeps the status line under null.
            return HashMap<String, List<String>>().apply {
                putAll(Collections.singletonMap(null, listOf("HTTP/1.1 206")))
                put("content-range", listOf("bytes ${spec.position}-$end/$size"))
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (like("slow")) Thread.sleep(3000)
            if (like("held")) bodyGate.await(2, TimeUnit.SECONDS)
            if (like("trickle") && sent >= 20_000) {
                bodyGate.await(2, TimeUnit.SECONDS)
            }
            val queued = like("hedgequeue") && spec.position >= PIECE
            if (queued && sent >= 20_000) bodyGate.await(3, TimeUnit.SECONDS)
            if (left == 0) return C.RESULT_END_OF_INPUT
            val cap = if (like("trickle") || queued) 20_000 else 100_000
            val count = minOf(length, left, cap)
            FILE.copyInto(
                buffer,
                offset,
                spec.position.toInt() + sent,
                spec.position.toInt() + sent + count
            )
            sent += count
            left -= count
            if (queued && sent == 20_000) prefixSent.countDown()
            return count
        }

        override fun getUri() = spec.uri

        override fun close() = Unit

        override fun getResponseCode() = 206

        override fun setRequestProperty(name: String, value: String) = Unit

        override fun clearRequestProperty(name: String) = Unit

        override fun clearAllRequestProperties() = Unit
    }

    private val http = object : HttpDataSource.Factory {
        override fun createDataSource() = Mirror()

        override fun setDefaultRequestProperties(properties: Map<String, String>) = this
    }

    private fun source(vararg hosts: String): DataSource =
        ParallelRangeDataSource.factory(hosts.map { "https://$it/v" }, 4, http).createDataSource()

    private fun spec(from: Int, length: Int?) =
        DataSpec(Uri.parse("https://asked/v"), from.toLong(), length?.toLong() ?: -1)

    private fun read(vararg hosts: String, from: Int = 0, length: Int? = null): ByteArray {
        val source = source(*hosts)
        val result = ByteArrayOutputStream()
        try {
            val size = source.open(spec(from, length))
            val buffer = ByteArray(70_000)
            while (true) {
                val count = source.read(buffer, 0, buffer.size)
                if (count == C.RESULT_END_OF_INPUT) break
                result.write(buffer, 0, count)
            }
            assertEquals(size, result.size().toLong())
        } finally {
            source.close()
        }
        return result.toByteArray()
    }

    private fun assertFile(actual: ByteArray, from: Int = 0, to: Int = FILE.size) =
        assertArrayEquals(FILE.copyOfRange(from, to), actual)

    private fun error(host: String): String? =
        assertThrows(IOException::class.java) { read(host) }.message

    @Test
    fun readsTheFileInBoundedPieces() {
        assertFile(read("good1"))
        assertEquals(List(7) { it * PIECE.toLong() }, requests.map { it.from }.sorted())
        assertTrue(requests.all { it.length in 1..PIECE })
        assertEquals("nothing past the end", 123L, requests.maxByOrNull { it.from }?.length)
    }

    @Test
    fun readsParts() {
        val end = FILE.size
        assertFile(read("good2", from = end - 1000), end - 1000)
        assertEquals(0, read("good2", from = end).size)
        assertFile(read("good2", from = 600_000, length = 700_000), 600_000, 1_300_000)
        assertFile(read("good2", from = end - 10, length = 500), end - 10)
    }

    @Test
    fun asksForAFewPiecesAhead() {
        val source = source("good3")
        assertNull(source.uri)
        source.open(spec(0, null))
        assertEquals("https://asked/v", source.uri.toString())
        assertEquals(setOf(null, "content-range"), source.responseHeaders.keys)
        assertEquals(0, source.read(ByteArray(1), 0, 0))
        source.read(ByteArray(PIECE), 0, PIECE)
        repeat(100) { if (requests.size < 5) Thread.sleep(10) }
        assertEquals(5, requests.size)
        source.close()
        source.close()
    }

    @Test
    fun goesOnWithAnotherMirror() {
        assertFile(read("rejects1", "good4"))
        assertFile(read("breaks1", "good5"))
        assertFile(read("good6", "other1"))
        requests.clear()
        assertFile(read("rejects1", "good4"))
        assertTrue("a refusal keeps a host out", requests.none { it.host == "rejects1" })
    }

    @Test
    fun goesOnWhereAnAnswerBrokeOff() {
        assertFile(read("truncates1"))
        assertEquals(1, requests.count { it.from == PIECE / 2L && it.length == PIECE / 2L })
    }

    @Test
    fun asksASecondMirrorWhenTheFirstIsSlow() {
        val startedAt = System.currentTimeMillis()
        assertFile(read("slow1", "good7", length = 500_000), 0, 500_000)
        assertTrue(System.currentTimeMillis() - startedAt < 2500)
        assertEquals(listOf("slow1", "good7"), requests.map { it.host })
    }

    @Test
    fun queuedPieceDoesNotHedgeImmediatelyWhenAwaited() {
        val source = source("hedgequeue1", "hedgequeue2")
        var worker: Thread? = null
        try {
            source.open(spec(0, null))
            val buffer = ByteArray(PIECE)
            var first = 0
            while (first < PIECE) {
                val count = source.read(buffer, first, PIECE - first)
                if (count <= 0) break
                first += count
            }
            assertEquals(PIECE, first)
            // Finishing piece 0 enqueued pieces 1..4; each stalled after a 20 KB prefix.
            assertTrue(prefixSent.await(2, TimeUnit.SECONDS))
            assertEquals(4, requests.count { it.from >= PIECE })
            // Past the largest hedge delay (900 ms), measured from enqueue.
            Thread.sleep(1000)

            var pieceOne = -1
            worker = thread { pieceOne = source.read(buffer, 0, PIECE) }
            val deadline = System.currentTimeMillis() + 120
            while (System.currentTimeMillis() < deadline) {
                val later = requests.count { it.from >= PIECE }
                assertEquals("no hedge before hedge delay of waiting", 4, later)
                Thread.sleep(10)
            }
            bodyGate.countDown()
            worker?.join(5000)
            assertEquals(PIECE, pieceOne)
            assertArrayEquals(FILE.copyOfRange(PIECE, PIECE * 2), buffer)
        } finally {
            bodyGate.countDown()
            source.close()
            worker?.join(5000)
        }
    }

    @Test
    fun givesUpAfterFourFailures() {
        assertEquals("HTTP 403", error("rejects2"))
        assertEquals(4, requests.size)
        assertEquals("Server ignored the range request", error("ignores1"))
        assertEquals("java.lang.IllegalStateException: broken", error("breaks2"))
    }

    @Test
    fun stopsWhenThePlayerDoes() {
        val source = source("slow2")
        Thread.currentThread().interrupt()
        assertThrows(IOException::class.java) { source.open(spec(0, null)) }
        assertTrue(Thread.interrupted())
        source.close()
    }

    @Test
    fun opensBeforeTheFirstPieceFinishes() {
        val source = source("held1")
        val opened = CountDownLatch(1)
        try {
            val worker = thread {
                source.open(spec(0, null))
                opened.countDown()
            }
            assertTrue(opened.await(1, TimeUnit.SECONDS))
            worker.join(1000)
        } finally {
            bodyGate.countDown()
            source.close()
        }
    }

    @Test
    fun readReturnsBufferedPrefixBeforeTheWholePiece() {
        val source = source("trickle1")
        val firstRead = CountDownLatch(1)
        val head = ByteArray(16_384)
        var count = -1
        var total = -1L
        var rest: ByteArray? = null
        val worker = thread {
            total = source.open(spec(0, null))
            count = source.read(head, 0, head.size)
            firstRead.countDown()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(70_000)
            while (true) {
                val n = source.read(buffer, 0, buffer.size)
                if (n == C.RESULT_END_OF_INPUT) break
                out.write(buffer, 0, n)
            }
            rest = out.toByteArray()
        }
        try {
            assertTrue(firstRead.await(1, TimeUnit.SECONDS))
            assertEquals(16_384, count)
            assertArrayEquals(FILE.copyOfRange(0, head.size), head)
            bodyGate.countDown()
            worker.join(5000)
            assertTrue(!worker.isAlive)
            val tail = rest ?: throw AssertionError("reader did not finish")
            assertEquals(total, head.size + tail.size.toLong())
            assertArrayEquals(FILE, head + tail)
        } finally {
            bodyGate.countDown()
            source.close()
        }
    }
}
