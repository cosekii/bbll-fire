package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.xx.blbl.network.PlaybackLog
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LIFECYCLE_PIECE = 512 * 1024
private val LIFECYCLE_FILE = Random(7).nextBytes(LIFECYCLE_PIECE + 4096)

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParallelRangeDataSourceLifecycleTest {
    private class FakeSource(private val owner: ParallelRangeDataSourceLifecycleTest) :
        BaseDataSource(true),
        HttpDataSource {
        private lateinit var spec: DataSpec
        private var sent = 0
        private val closedLatch = CountDownLatch(1)
        val closeCalls = AtomicInteger(0)

        @Volatile var closed = false

        override fun open(dataSpec: DataSpec): Long {
            spec = dataSpec
            owner.hostOpens.computeIfAbsent(dataSpec.uri.host.orEmpty()) { AtomicInteger(0) }
                .incrementAndGet()
            owner.created += this
            return minOf(dataSpec.length, LIFECYCLE_FILE.size - dataSpec.position)
        }

        override fun getResponseHeaders(): Map<String, List<String>> {
            val end = spec.position + spec.length - 1
            return HashMap<String, List<String>>().apply {
                putAll(Collections.singletonMap(null, listOf("HTTP/1.1 206")))
                put("content-range", listOf("bytes ${spec.position}-$end/${LIFECYCLE_FILE.size}"))
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (closed) throw IOException("socket closed")
            while (true) {
                val left = owner.failFirst.get()
                if (left <= 0) break
                if (owner.failFirst.compareAndSet(left, left - 1)) throw IOException("boom")
            }
            val host = spec.uri.host.orEmpty()
            if (host.startsWith("hold")) {
                owner.startedReading.countDown()
                owner.holdReadsStarted.countDown()
                closedLatch.await(5, TimeUnit.SECONDS)
                throw IOException("socket closed")
            }
            if (host.startsWith("trickle")) {
                Thread.sleep(80)
                if (closed) throw IOException("socket closed")
            }
            val remaining = (minOf(spec.length, LIFECYCLE_FILE.size - spec.position)).toInt() - sent
            if (remaining <= 0) return C.RESULT_END_OF_INPUT
            val cap = if (host.startsWith("trickle")) 8192 else 100_000
            val count = minOf(length, remaining, cap)
            val at = spec.position.toInt() + sent
            LIFECYCLE_FILE.copyInto(buffer, offset, at, at + count)
            sent += count
            return count
        }

        override fun getUri(): Uri = spec.uri

        override fun getResponseCode() = 206

        override fun setRequestProperty(name: String, value: String) = Unit

        override fun clearRequestProperty(name: String) = Unit

        override fun clearAllRequestProperties() = Unit

        override fun close() {
            closed = true
            closeCalls.incrementAndGet()
            closedLatch.countDown()
            if (owner.closeThrowsOnce.compareAndSet(true, false)) {
                throw IllegalStateException("Unbalanced enter/exit")
            }
        }
    }

    private val created = CopyOnWriteArrayList<FakeSource>()
    private val hostOpens = ConcurrentHashMap<String, AtomicInteger>()
    private val failFirst = AtomicInteger(0)
    private val startedReading = CountDownLatch(1)
    private val holdReadsStarted = CountDownLatch(2)
    private val closeThrowsOnce = AtomicBoolean(false)

    private val http = object : HttpDataSource.Factory {
        override fun createDataSource() = FakeSource(this@ParallelRangeDataSourceLifecycleTest)

        override fun setDefaultRequestProperties(properties: Map<String, String>) = this
    }

    private fun source(urls: List<String>, window: Int) =
        ParallelRangeDataSource.factory(urls.map { "https://$it/v" }, window, http)
            .createDataSource()

    private fun spec(length: Int? = null) =
        DataSpec(Uri.parse("https://asked/v"), 0, length?.toLong() ?: -1)

    @Test
    fun doesNotHedgeWhileThePieceIsMakingProgress() {
        val id = System.nanoTime().toString()
        val slowHost = "trickle$id"
        val spareHost = "spare$id"
        val source = source(listOf(slowHost, spareHost), 1)
        try {
            source.open(spec(200_000))
            val target = 160_000
            val buffer = ByteArray(target)
            var total = 0
            while (total < target) {
                val n = source.read(buffer, total, target - total)
                if (n <= 0) break
                total += n
            }
            assertEquals(target, total)
            assertEquals(LIFECYCLE_FILE.copyOfRange(0, target).toList(), buffer.toList())
            val spare = hostOpens[spareHost]?.get() ?: 0
            assertEquals("a progressing stream needs no second mirror", 0, spare)
        } finally {
            source.close()
        }
    }

    @Test
    fun closeClosesUnderlyingHttpConnectionsOfBackgroundFetches() {
        val host = "hold${System.nanoTime()}"
        val source = source(listOf(host), 2)
        try {
            source.open(spec())
            assertTrue(startedReading.await(2, TimeUnit.SECONDS))
            source.close()
            val mine = created.filter { it.uri?.host == host }
            assertTrue(mine.isNotEmpty())
            assertTrue(mine.all { it.closeCalls.get() > 0 })
        } finally {
            source.close()
        }
    }

    @Test
    fun closeIgnoresARuntimeExceptionFromOneSourceAndClosesTheOthers() {
        val id = System.nanoTime().toString()
        val source = source(listOf("hold$id", "holdb$id"), 1)
        var worker: Thread? = null
        try {
            source.open(spec())
            closeThrowsOnce.set(true)
            worker = thread {
                try {
                    source.read(ByteArray(1024), 0, 1024)
                } catch (_: IOException) {
                    // The piece is closed underneath the reader.
                }
            }
            assertTrue(holdReadsStarted.await(4, TimeUnit.SECONDS))
            source.close()
            worker.join(2000)
            val mine = created.filter { it.uri?.host.orEmpty().startsWith("hold") }
            assertTrue(mine.size >= 2)
            assertTrue(mine.all { it.closeCalls.get() > 0 })
        } finally {
            source.close()
            worker?.join(2000)
        }
    }

    @Test
    fun hedgeClosesTheStalledMirrorWithoutCountingAFailure() {
        val id = System.nanoTime().toString()
        val holdHost = "hold$id"
        val spareHost = "spare$id"
        val logs = CopyOnWriteArrayList<String>()
        PlaybackLog.keep = { logs.add(it) }
        val source = source(listOf(holdHost, spareHost), 1)
        try {
            source.open(spec(200_000))
            val buffer = ByteArray(200_000)
            var total = 0
            while (total < buffer.size) {
                val n = source.read(buffer, total, buffer.size - total)
                if (n <= 0) break
                total += n
            }
            assertEquals(200_000, total)
            assertEquals(LIFECYCLE_FILE.copyOfRange(0, 200_000).toList(), buffer.toList())
            source.close()
            val holdSources = created.filter { it.uri?.host == holdHost }
            assertTrue(holdSources.isNotEmpty())
            assertTrue(holdSources.all { it.closed })
            assertTrue(logs.none { it.startsWith("range error") })
            val done = logs.filter { it.startsWith("range done") }
            assertEquals(1, done.size)
            assertTrue(done.first(), "hedges=1" in done.first())
            assertTrue(done.first(), "failures=0" in done.first())
        } finally {
            source.close()
            PlaybackLog.keep = null
        }
    }

    @Test
    fun rangeDoneReportsCountsForThatSessionOnly() {
        val logs = CopyOnWriteArrayList<String>()
        PlaybackLog.keep = { logs.add(it) }
        try {
            val host = "flaky${System.nanoTime()}"
            failFirst.set(4)
            val source = source(listOf(host), 1)
            try {
                source.open(spec())
                try {
                    source.read(ByteArray(64), 0, 64)
                } catch (_: IOException) {
                    // Four failures end the first session.
                }
                source.close()
                val firstDone = logs.filter { it.startsWith("range done") }
                assertEquals(1, firstDone.size)
                assertTrue(firstDone.first(), "failures=4" in firstDone.first())

                failFirst.set(0)
                logs.clear()
                source.open(spec())
                val buffer = ByteArray(4096)
                assertEquals(4096, source.read(buffer, 0, buffer.size))
                source.close()
                val secondDone = logs.filter { it.startsWith("range done") }
                assertEquals(1, secondDone.size)
                assertTrue(secondDone.first(), "hedges=0" in secondDone.first())
                assertTrue(secondDone.first(), "failures=0" in secondDone.first())
            } finally {
                source.close()
            }
        } finally {
            PlaybackLog.keep = null
        }
    }
}
