package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import com.xx.blbl.network.PlaybackLog
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

private const val PIECE_BYTES = 512 * 1024
private const val READ_BUFFER_BYTES = 64 * 1024
private const val MAX_FAILURES = 4
private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)", RegexOption.IGNORE_CASE)
private const val HEDGE_MIN_MS = 250.0
private const val HEDGE_MAX_MS = 900.0
private const val NODE_BAN_MS = 5 * 60 * 1000

/**
 * Reads one Bilibili media file as bounded ranges fetched in parallel from its mirror URLs.
 *
 * The overseas CDNs answer 403 (Akamai) or 567 (Tencent) to a request without a bounded Range,
 * which is what Media3 sends for a progressive file. Node choice, resume and hedging follow
 * bili-lite.
 */
@OptIn(UnstableApi::class)
class ParallelRangeDataSource private constructor(
    private val urls: List<String>,
    private val window: Int,
    private val http: HttpDataSource.Factory
) : BaseDataSource(true) {
    private var spec: DataSpec? = null
    private var opened = false
    private var headers: Map<String, List<String>> = emptyMap()
    private var total = C.LENGTH_UNSET.toLong()
    private var end = 0L
    private var nextStart = 0L
    private var headOffset = 0
    private val pieces = ArrayDeque<Piece>()

    // For the log.
    private var openedAt = 0L
    private var delivered = 0L
    private var stalledMs = 0L
    private val bytesByHost = HashMap<String, Long>()

    @Volatile private var hedges = 0

    @Volatile private var failures = 0

    override fun open(spec: DataSpec): Long {
        this.spec = spec
        transferInitializing(spec)
        total = C.LENGTH_UNSET.toLong()
        openedAt = System.currentTimeMillis()
        hedges = 0
        failures = 0
        val length = spec.length
        end = if (length == total) Long.MAX_VALUE else spec.position + length
        nextStart = spec.position
        // The first piece reveals the file size, so later pieces never start past the end.
        val first = enqueue()
        await(first) { first.headReady }
        end = minOf(end, total).coerceAtLeast(spec.position)
        nextStart = first.start + first.length
        if (first.length == 0) pieces.clear()
        opened = true
        transferStarted(spec)
        return end - spec.position
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val head = pieces.firstOrNull() ?: return C.RESULT_END_OF_INPUT
        val count = head.lock.withLock {
            await(head) {
                head.done || head.filled >= head.length || head.filled - headOffset >= length
            }
            minOf(length, head.length - headOffset, head.filled - headOffset).also {
                if (it > 0) head.bytes.copyInto(target, offset, headOffset, headOffset + it)
            }
        }
        if (count <= 0) return C.RESULT_END_OF_INPUT
        headOffset += count
        delivered += count
        if (headOffset == head.length && pieces.firstOrNull() === head) {
            pieces.removeFirst()
            headOffset = 0
            fillWindow()
        }
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = spec?.uri

    override fun getResponseHeaders() = headers

    override fun close() {
        // Marking a piece done and closing its sources stops its downloads at once.
        pieces.forEach { piece ->
            val sources = piece.lock.withLock {
                piece.done = true
                piece.changed.signalAll()
                piece.connections.mapNotNull { conn ->
                    conn.cancelled = true
                    conn.source
                }
            }
            sources.forEach(::closeQuietly)
        }
        pieces.clear()
        headOffset = 0
        if (!opened) return
        opened = false
        val hosts = synchronized(bytesByHost) { "$bytesByHost".also { bytesByHost.clear() } }
        PlaybackLog.print(
            "range done from=${spec?.position} bytes=$delivered " +
                "ms=${System.currentTimeMillis() - openedAt} waitedMs=$stalledMs hosts=$hosts " +
                "hedges=$hedges failures=$failures"
        )
        delivered = 0
        stalledMs = 0
        transferEnded()
    }

    private fun fillWindow() {
        while (pieces.size < window && nextStart < end) enqueue()
    }

    private fun enqueue(): Piece {
        val piece = Piece(nextStart, minOf(PIECE_BYTES.toLong(), end - nextStart).toInt())
        nextStart += piece.length
        pieces += piece
        piece.lock.withLock { launch(piece) }
        return piece
    }

    /** Called with the lock of the piece. */
    private fun launch(piece: Piece) {
        // Lowest expected time wins; a mirror already tried for this piece is the last choice.
        val url = urls.minBy { node(it).cost() + if (it in piece.tried) 1e9 else 0.0 }
        val conn = Connection()
        piece.connections.add(conn)
        piece.tried += url
        POOL.execute { fetch(piece, url, conn) }
    }

    /** Waits until [ready], asking a second mirror only when progress has stopped. */
    private fun await(piece: Piece, ready: () -> Boolean) {
        val startedAt = System.currentTimeMillis()
        piece.lock.withLock {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            while (!ready()) {
                piece.error?.let { throw it }
                try {
                    if (piece.hedged || urls.size < 2) {
                        piece.changed.await()
                    } else {
                        // Two mirrors sharing one slow link halve the unique bytes delivered.
                        val hedgeAt = maxOf(startedAt, piece.lastProgressAt) + Node.hedgeDelay()
                        val hedgeIn = hedgeAt - System.currentTimeMillis()
                        if (hedgeIn > 0) {
                            piece.changed.await(hedgeIn, TimeUnit.MILLISECONDS)
                        } else {
                            piece.hedged = true
                            hedges++
                            launch(piece)
                        }
                    }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException()
                }
            }
        }
        stalledMs += System.currentTimeMillis() - startedAt
    }

    private fun fetch(piece: Piece, url: String, conn: Connection) {
        val source = http.createDataSource()
        val offset = piece.lock.withLock {
            conn.source = source
            if (piece.done || piece.filled == piece.length || conn.cancelled) {
                // The piece finished or this request was replaced while it waited for its thread.
                if (piece.filled == piece.length) piece.done = true
                piece.connections.remove(conn)
                piece.changed.signalAll()
                closeQuietly(source)
                return
            }
            piece.filled
        }
        val host = hostOf(url)
        val node = node(url)
        node.add(1)
        val startedAt = System.currentTimeMillis()
        var received = 0
        var failure: IOException? = null
        try {
            val (response, code) = try {
                source.open(
                    DataSpec.Builder().setUri(url).setPosition(piece.start + offset)
                        .setLength((piece.bytes.size - offset).toLong()).build()
                )
                Pair(source.responseHeaders, source.responseCode)
            } catch (error: HttpDataSource.InvalidResponseCodeException) {
                // DefaultHttpDataSource throws on 416 except at position == size.
                if (error.responseCode != 416) throw error
                Pair(error.headerFields, error.responseCode)
            }
            val length = acceptSize(piece, response, piece.start + offset, code)
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (offset + received < length) {
                if (piece.lock.withLock { conn.cancelled || piece.done }) break
                val at = offset + received
                val count = source.read(buffer, 0, minOf(buffer.size, length - at))
                if (count == C.RESULT_END_OF_INPUT) throw IOException("Truncated range")
                received += count
                val losers = ArrayList<HttpDataSource>()
                piece.lock.withLock {
                    if (!conn.cancelled && !piece.done) {
                        // Never overwrite bytes another mirror already published.
                        val skip = (piece.filled - at).coerceIn(0, count)
                        var i = 0
                        while (i < skip) {
                            if (piece.bytes[at + i] != buffer[i]) {
                                throw IOException(
                                    "Mirrors disagree on bytes at ${piece.start + at + i}"
                                )
                            }
                            i++
                        }
                        if (skip < count) {
                            buffer.copyInto(piece.bytes, at + skip, skip, count)
                        }
                        if (at + count > piece.filled) {
                            piece.filled = at + count
                            piece.lastProgressAt = System.currentTimeMillis()
                            // First to move the frontier keeps the link; stop other downloads.
                            piece.connections.forEach { other ->
                                if (other !== conn && !other.cancelled) {
                                    other.cancelled = true
                                    other.source?.let { losers.add(it) }
                                }
                            }
                        }
                    }
                    piece.changed.signalAll()
                }
                losers.forEach(::closeQuietly)
            }
            if (offset + received == length) {
                node.learn(received, System.currentTimeMillis() - startedAt)
            }
        } catch (error: IOException) {
            failure = error
        } catch (error: RuntimeException) {
            failure = IOException(error)
        } finally {
            synchronized(bytesByHost) { bytesByHost[host] = (bytesByHost[host] ?: 0) + received }
            val losers = ArrayList<HttpDataSource>()
            piece.lock.withLock {
                piece.connections.remove(conn)
                if (piece.filled == piece.length) {
                    piece.done = true
                    piece.connections.forEach { other ->
                        other.cancelled = true
                        other.source?.let { losers.add(it) }
                    }
                } else if (failure != null && !conn.cancelled && !piece.done) {
                    failures++
                    PlaybackLog.print(
                        "range error host=$host start=${piece.start} " +
                            "received=$received cause=$failure"
                    )
                    if (received == 0) node.ban()
                    if (++piece.failures >= MAX_FAILURES) {
                        piece.error = failure
                    } else if (piece.connections.none { !it.cancelled }) {
                        launch(piece)
                    }
                }
                piece.changed.signalAll()
            }
            closeQuietly(source)
            losers.forEach(::closeQuietly)
            node.add(-1)
        }
    }

    private fun closeQuietly(source: HttpDataSource) {
        try {
            source.close()
        } catch (_: Exception) {
            // HttpURLConnection.close races a blocking read and throws unchecked exceptions too.
        }
    }

    private class Connection {
        var source: HttpDataSource? = null
        var cancelled = false
    }

    /** Every mirror must answer the asked offset of the same file before its bytes are used. */
    @Synchronized
    private fun acceptSize(
        piece: Piece,
        response: Map<String, List<String>>,
        from: Long,
        code: Int
    ): Int {
        // The key of the status line is null.
        val entry = response.entries.find { "Content-Range".equals(it.key, ignoreCase = true) }
        val range = entry?.value?.firstOrNull()
        val size = HttpUtil.getDocumentSize(range)
        if (size == C.LENGTH_UNSET.toLong()) throw IOException("Server ignored the range request")
        val length = if (code == 416 && from >= size && size > 0) {
            // At the exact end of the file HttpURLConnection answers 416 with only the size.
            0
        } else {
            val match = range?.let { CONTENT_RANGE.matchEntire(it.trim()) }
            val start = match?.groupValues?.get(1)?.toLongOrNull()
            val end = match?.groupValues?.get(2)?.toLongOrNull()
            if (code != 206 || start != from || end == null || end < from) {
                throw IOException("Unexpected Content-Range $range for $from")
            }
            minOf(piece.bytes.size.toLong(), size - piece.start).toInt().coerceAtLeast(0)
        }
        if (total == C.LENGTH_UNSET.toLong()) {
            total = size
            headers = response
        } else if (total != size) {
            throw IOException("Mirrors disagree on file size")
        }
        return piece.lock.withLock {
            piece.length = length
            piece.headReady = true
            piece.changed.signalAll()
            piece.length
        }
    }

    private class Piece(val start: Long, size: Int) {
        val bytes = ByteArray(size)
        val lock = ReentrantLock()
        val changed = lock.newCondition()

        @Volatile var length = size

        @Volatile var done = false

        // Guarded by the lock.
        val connections = mutableSetOf<Connection>()
        var lastProgressAt = System.currentTimeMillis()
        var headReady = false
        val tried = mutableListOf<String>()
        var filled = 0
        var failures = 0
        var hedged = false
        var error: IOException? = null
    }

    /** Smoothed time for one full piece from a CDN host, shared by every stream. */
    private class Node {
        private var ms = 0.0
        private var inFlight = 0
        private var bannedUntil = 0L

        @Synchronized
        fun add(change: Int) {
            inFlight += change
        }

        @Synchronized
        fun ban() {
            bannedUntil = System.currentTimeMillis() + NODE_BAN_MS
        }

        @Synchronized
        fun learn(bytes: Int, elapsedMs: Long) {
            if (bytes < PIECE_BYTES / 4) return
            val full = elapsedMs.toDouble() * PIECE_BYTES / bytes
            ms = if (ms == 0.0) full else ms * 0.7 + full * 0.3
            pieceMs = pieceMs * 0.7 + full * 0.3
        }

        /** An idle unmeasured host costs nothing, so every mirror gets one early try. */
        @Synchronized
        fun cost(): Double {
            val cost = if (ms == 0.0) inFlight * HEDGE_MAX_MS else ms * (1 + inFlight)
            return if (bannedUntil > System.currentTimeMillis()) cost + 1e6 else cost
        }

        companion object {
            /** Over all hosts. */
            @Volatile private var pieceMs = HEDGE_MAX_MS

            fun hedgeDelay() = (pieceMs * 1.5).coerceIn(HEDGE_MIN_MS, HEDGE_MAX_MS).toLong()
        }
    }

    companion object {
        private val POOL = Executors.newCachedThreadPool { task ->
            Thread(task, "bbll-range").apply { isDaemon = true }
        }
        private val NODES = ConcurrentHashMap<String, Node>()

        private fun hostOf(url: String) = url.toUri().host.toString()

        private fun node(url: String) = NODES.getOrPut(hostOf(url)) { Node() }

        /** [window] is the number of pieces to fetch at a time. */
        fun factory(urls: List<String>, window: Int, http: HttpDataSource.Factory) =
            DataSource.Factory { ParallelRangeDataSource(urls, window, http) }
    }
}
