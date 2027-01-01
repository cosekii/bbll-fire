package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PIECE_BYTES = 512 * 1024
private val FILE = Random(7).nextBytes(3 * PIECE_BYTES + 123)

/**
 * Uses the production DefaultHttpDataSource over loopback HTTP: on 416 it throws when
 * position > size and opens an empty stream when position == size.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParallelRangeHttpTest {
    private class RangeServer(private val truncateFirst: Int = 0) : Dispatcher() {
        @Volatile private var calls = 0

        override fun dispatch(request: RecordedRequest): MockResponse {
            calls++
            val size = FILE.size
            val header = request.getHeader("Range").orEmpty()
            val from = header.substringAfter("bytes=").substringBefore("-").toLongOrNull() ?: 0L
            if (from >= size) {
                return MockResponse().setResponseCode(416)
                    .setHeader("Connection", "close")
                    .setHeader("Content-Range", "bytes */$size")
            }
            val end = minOf(size.toLong() - 1, from + PIECE_BYTES - 1)
            val full = (end - from + 1).toInt()
            val send = if (truncateFirst > 0 && calls == 1) truncateFirst else full
            return MockResponse().setResponseCode(206)
                .setHeader("Connection", "close")
                .setHeader("Content-Range", "bytes $from-$end/$size")
                .setBody(Buffer().write(FILE, from.toInt(), send))
        }
    }

    private fun openAndReadAll(server: MockWebServer, from: Long): Pair<Long, ByteArray> {
        val uri = server.url("/video").toString()
        val source = ParallelRangeDataSource.factory(
            listOf(uri),
            2,
            DefaultHttpDataSource.Factory()
        ).createDataSource()
        try {
            val length = source.open(
                DataSpec.Builder().setUri(Uri.parse(uri)).setPosition(from).build()
            )
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = source.read(buffer, 0, buffer.size)
                if (count == C.RESULT_END_OF_INPUT) break
                out.write(buffer, 0, count)
            }
            return length to out.toByteArray()
        } finally {
            source.close()
        }
    }

    @Test
    fun openPastEndReturnsZeroAndEofWithoutRetries() {
        val server = MockWebServer()
        server.dispatcher = RangeServer()
        server.start()
        try {
            val (length, bytes) = openAndReadAll(server, FILE.size + 500L)
            assertEquals(0L, length)
            assertEquals(0, bytes.size)
            assertEquals("past-end 416 must not be retried", 1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun openAtExactEndReturnsZeroAndEof() {
        val server = MockWebServer()
        server.dispatcher = RangeServer()
        server.start()
        try {
            val (length, bytes) = openAndReadAll(server, FILE.size.toLong())
            assertEquals(0L, length)
            assertEquals(0, bytes.size)
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun truncatedTransferResumesFromPublishedBytes() {
        val server = MockWebServer()
        server.dispatcher = RangeServer(truncateFirst = 100_000)
        server.start()
        try {
            val (length, bytes) = openAndReadAll(server, 0L)
            assertEquals(FILE.size.toLong(), length)
            assertArrayEquals(FILE, bytes)
        } finally {
            server.shutdown()
        }
    }
}
