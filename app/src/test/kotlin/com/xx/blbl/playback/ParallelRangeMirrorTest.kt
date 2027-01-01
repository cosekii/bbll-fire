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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PIECE = 512 * 1024
private val FILE = Random(1).nextBytes(3 * 1024 * 1024 + 123)
private val SMALL_FILE = Random(5).nextBytes(PIECE)
private val BYTES_A = Random(11).nextBytes(PIECE)
private val BYTES_B = Random(22).nextBytes(PIECE)

/**
 * Mirror mixing and Range header checks. Each test uses fresh host names because node costs and
 * bans are cached per host across the whole test JVM.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParallelRangeMirrorTest {
    private class FakeHttp(private val configure: (String, FakeHttp) -> Unit) :
        BaseDataSource(true),
        HttpDataSource {
        lateinit var spec: DataSpec
            private set
        var left = 0
        var sent = 0
        var status = 206
        var size = FILE.size
        var content: ByteArray = FILE
        var bodyStart = -1L
        var header: (() -> String)? = null
        var omitHeader = false
        var onRead: ((ByteArray, Int, Int) -> Int)? = null
        var onClose: (() -> Unit)? = null

        override fun open(dataSpec: DataSpec): Long {
            spec = dataSpec
            configure(dataSpec.uri.host.orEmpty(), this)
            if (status == 416) {
                left = 0
                return 0L
            }
            left = minOf(dataSpec.length, size - dataSpec.position).coerceAtLeast(0).toInt()
            return left.toLong()
        }

        override fun getResponseHeaders(): Map<String, List<String>> {
            if (status == 416) {
                return mapOf("Content-Range" to listOf(header?.invoke() ?: "bytes */$size"))
            }
            if (omitHeader) return emptyMap()
            val value =
                header?.invoke() ?: "bytes ${spec.position}-${spec.position + left - 1}/$size"
            return mapOf("Content-Range" to listOf(value))
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val custom = onRead
            if (custom != null) return custom.invoke(buffer, offset, length)
            if (left == 0) return C.RESULT_END_OF_INPUT
            val count = minOf(length, left, 100_000)
            val from = (if (bodyStart >= 0) bodyStart else spec.position).toInt() + sent
            content.copyInto(buffer, offset, from, from + count)
            sent += count
            left -= count
            return count
        }

        override fun getUri() = spec.uri

        override fun close() {
            onClose?.invoke()
        }

        override fun getResponseCode() = status

        override fun setRequestProperty(name: String, value: String) = Unit

        override fun clearRequestProperty(name: String) = Unit

        override fun clearAllRequestProperties() = Unit
    }

    private class Factory(private val configure: (String, FakeHttp) -> Unit) :
        HttpDataSource.Factory {
        override fun createDataSource(): HttpDataSource = FakeHttp(configure)

        override fun setDefaultRequestProperties(properties: Map<String, String>) = this
    }

    private fun source(
        hosts: List<String>,
        window: Int = 4,
        configure: (String, FakeHttp) -> Unit
    ): DataSource = ParallelRangeDataSource.factory(
        hosts.map { "https://$it/v" },
        window,
        Factory(configure)
    ).createDataSource()

    private fun spec(from: Int, length: Int?) =
        DataSpec(Uri.parse("https://asked/v"), from.toLong(), length?.toLong() ?: -1)

    private fun readAll(
        hosts: List<String>,
        from: Int = 0,
        length: Int? = null,
        configure: (String, FakeHttp) -> Unit
    ): ByteArray {
        val source = source(hosts, configure = configure)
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

    private fun slice(
        content: ByteArray,
        from: Int,
        to: Int,
        buf: ByteArray,
        off: Int,
        len: Int
    ): Int {
        if (from >= to) return C.RESULT_END_OF_INPUT
        val count = minOf(len, to - from)
        content.copyInto(buf, off, from, from + count)
        return count
    }

    @Test
    fun wrongRangeStartIsRejectedAndAnotherMirrorServes() {
        val id = System.nanoTime()
        val bad = "badstart-$id"
        val good = "goodstart-$id"
        val badBytes = AtomicInteger()
        val from = 600_000
        val length = 300_000
        val actual = readAll(listOf(bad, good), from, length) { host, http ->
            if (host == bad) {
                // A broken edge answers from byte 0 with a 206 header starting at 0.
                http.bodyStart = 0
                http.header = { "bytes 0-${http.left - 1}/${http.size}" }
                http.onRead = { buf, off, len ->
                    if (http.left == 0) {
                        C.RESULT_END_OF_INPUT
                    } else {
                        val count = minOf(len, http.left, 100_000)
                        FILE.copyInto(buf, off, http.sent, http.sent + count)
                        http.sent += count
                        http.left -= count
                        badBytes.addAndGet(count)
                        count
                    }
                }
            }
        }
        assertArrayEquals(FILE.copyOfRange(from, from + length), actual)
        assertEquals("bytes of a wrong-offset answer must not be read", 0, badBytes.get())
    }

    @Test
    fun malformedOrNonPartialRangeHeadersAreRejected() {
        val id = System.nanoTime()
        val cases = listOf<Pair<Int, String>>(
            206 to "bytes */${FILE.size}",
            206 to "bytes 50-10/${FILE.size}",
            200 to "bytes 0-99999/${FILE.size}",
            206 to "bytes 10-100009/${FILE.size}"
        )
        cases.forEachIndexed { index, (code, value) ->
            val host = "badheader-$index-$id"
            val opens = AtomicInteger()
            assertThrows(IOException::class.java) {
                readAll(listOf(host), 0, 100_000) { _, http ->
                    http.status = code
                    http.header = { value }
                    opens.incrementAndGet()
                }
            }
            assertEquals("case $index keeps MAX_FAILURES retries", 4, opens.get())
        }
        val zeroHost = "zero416-$id"
        assertThrows(IOException::class.java) {
            readAll(listOf(zeroHost), 0, 100_000) { _, http ->
                http.status = 416
                http.header = { "bytes */0" }
            }
        }
    }

    @Test
    fun openAtOrPastEndReturnsZeroAndReadsEof() {
        val id = System.nanoTime()
        val host = "eof416-$id"
        val configure: (String, FakeHttp) -> Unit = { _, http ->
            if (http.spec.position >= http.size) http.status = 416
        }
        val atEnd = source(listOf(host), configure = configure)
        try {
            assertEquals(0L, atEnd.open(spec(FILE.size, null)))
            assertEquals(C.RESULT_END_OF_INPUT, atEnd.read(ByteArray(16), 0, 16))
        } finally {
            atEnd.close()
        }
        val pastEnd = source(listOf(host), configure = configure)
        try {
            assertEquals(0L, pastEnd.open(spec(FILE.size + 500, null)))
            assertEquals(C.RESULT_END_OF_INPUT, pastEnd.read(ByteArray(16), 0, 16))
        } finally {
            pastEnd.close()
        }
    }

    @Test
    fun conflictingSlowMirrorCannotOverwritePublishedBytes() {
        val id = System.nanoTime()
        val hostA = "conflict-a-$id"
        val hostB = "conflict-b-$id"
        val aInRead2 = CountDownLatch(1)
        val releaseA = CountDownLatch(1)
        val aClosed = CountDownLatch(1)
        val bInRead2 = CountDownLatch(1)
        val releaseB = CountDownLatch(1)
        val boundary1 = 200_000
        val boundary2 = 300_000
        val boundaryB = 400_000

        val source = source(listOf(hostA, hostB)) { host, http ->
            http.size = PIECE
            if (host == hostA) {
                var parked = false
                http.onRead = { buf, off, len ->
                    val pos = http.sent
                    when {
                        pos < boundary1 -> {
                            val n = slice(BYTES_A, pos, boundary1, buf, off, len)
                            http.sent += n
                            n
                        }

                        pos < boundary2 -> {
                            if (!parked) {
                                parked = true
                                aInRead2.countDown()
                                releaseA.await(5, TimeUnit.SECONDS)
                            }
                            val n = slice(BYTES_A, pos, boundary2, buf, off, len)
                            http.sent += n
                            n
                        }

                        else -> C.RESULT_END_OF_INPUT
                    }
                }
                http.onClose = { aClosed.countDown() }
            } else if (host == hostB) {
                var parked = false
                http.onRead = { buf, off, len ->
                    val pos = boundary1 + http.sent
                    when {
                        pos < boundaryB -> {
                            val n = slice(BYTES_B, pos, boundaryB, buf, off, len)
                            http.sent += n
                            n
                        }

                        else -> {
                            if (!parked) {
                                parked = true
                                bInRead2.countDown()
                                releaseB.await(5, TimeUnit.SECONDS)
                            }
                            val n = slice(BYTES_B, pos, PIECE, buf, off, len)
                            http.sent += n
                            n
                        }
                    }
                }
            }
        }
        try {
            source.open(spec(0, null))
            val first = ByteArray(boundary1)
            val second = ByteArray(PIECE - boundary1)
            val reader = thread {
                var got = 0
                while (got < first.size) {
                    val n = source.read(first, got, first.size - got)
                    if (n < 0) break
                    got += n
                }
                var got2 = 0
                while (got2 < second.size) {
                    val n = source.read(second, got2, second.size - got2)
                    if (n < 0) break
                    got2 += n
                }
            }
            assertTrue(aInRead2.await(3, TimeUnit.SECONDS))
            assertTrue(bInRead2.await(5, TimeUnit.SECONDS))
            releaseA.countDown()
            assertTrue(aClosed.await(5, TimeUnit.SECONDS))
            releaseB.countDown()
            reader.join(5000)
            assertFalse("reader did not finish", reader.isAlive)
            assertArrayEquals(BYTES_A.copyOfRange(0, boundary1), first)
            val aTail = BYTES_A.copyOfRange(boundary1, PIECE)
            val bTail = BYTES_B.copyOfRange(boundary1, PIECE)
            assertTrue(
                "second part is a torn mix of two different mirrors",
                second.contentEquals(aTail) || second.contentEquals(bTail)
            )
        } finally {
            releaseA.countDown()
            releaseB.countDown()
            source.close()
        }
    }

    @Test
    fun hedgedMirrorsWithSameBytesOverlapCleanly() {
        val id = System.nanoTime()
        val hostA = "same-a-$id"
        val hostB = "same-b-$id"
        val bothEntered = CountDownLatch(2)
        val source = source(listOf(hostA, hostB), window = 2) { _, http ->
            http.size = PIECE
            http.content = SMALL_FILE
            var first = true
            http.onRead = { buf, off, len ->
                if (first) {
                    first = false
                    bothEntered.countDown()
                    bothEntered.await(3, TimeUnit.SECONDS)
                }
                if (http.left == 0) {
                    C.RESULT_END_OF_INPUT
                } else {
                    val count = minOf(len, http.left, 100_000)
                    SMALL_FILE.copyInto(
                        buf,
                        off,
                        http.spec.position.toInt() + http.sent,
                        http.spec.position.toInt() + http.sent + count
                    )
                    http.sent += count
                    http.left -= count
                    count
                }
            }
        }
        try {
            source.open(spec(0, null))
            val out = ByteArray(PIECE)
            var total = 0
            while (total < PIECE) {
                val n = source.read(out, total, PIECE - total)
                if (n == C.RESULT_END_OF_INPUT) break
                total += n
            }
            assertEquals(PIECE, total)
            assertArrayEquals(SMALL_FILE, out)
        } finally {
            source.close()
        }
    }
}
