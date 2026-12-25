package com.xx.blbl.playback;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.HttpUtil;

import com.xx.blbl.network.PlaybackLog;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads one Bilibili media file as bounded ranges fetched in parallel from its mirror URLs.
 *
 * <p>The overseas CDNs answer 403 (Akamai) or 567 (Tencent) to a request without a bounded Range,
 * which is what Media3 sends for a progressive file. Node choice, resume and hedging follow
 * bili-lite.
 */
@OptIn(markerClass = UnstableApi.class)
public final class ParallelRangeDataSource extends BaseDataSource {
    static final int PIECE_BYTES = 512 * 1024;
    private static final int MAX_FAILURES = 4;
    private static final long HEDGE_MIN_MS = 250;
    private static final long HEDGE_MAX_MS = 900;
    private static final long NODE_BAN_MS = 5 * 60 * 1000;
    private static final ExecutorService POOL = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "bbll-range");
        thread.setDaemon(true);
        return thread;
    });
    private static final ConcurrentHashMap<String, Node> NODES = new ConcurrentHashMap<>();

    private final List<String> urls;
    private final int window;
    private final HttpDataSource.Factory http;

    private DataSpec spec;
    private boolean opened;
    private Map<String, List<String>> headers = Collections.emptyMap();
    private long total;
    private long end;
    private long nextStart;
    private int headOffset;
    private final ArrayDeque<Piece> pieces = new ArrayDeque<>();

    private long openedAt;
    private long delivered;
    private long stalledMs;
    private final Map<String, Long> bytesByHost = new ConcurrentHashMap<>();
    private volatile int hedges;
    private volatile int failures;

    public static DataSource.Factory factory(
            List<String> urls, int window, HttpDataSource.Factory http) {
        return () -> new ParallelRangeDataSource(urls, window, http);
    }

    private ParallelRangeDataSource(List<String> urls, int window, HttpDataSource.Factory http) {
        super(true);
        this.urls = urls;
        this.window = window;
        this.http = http;
    }

    @Override
    public long open(DataSpec spec) throws IOException {
        this.spec = spec;
        transferInitializing(spec);
        total = C.LENGTH_UNSET;
        openedAt = System.currentTimeMillis();
        end = spec.length == C.LENGTH_UNSET ? Long.MAX_VALUE : spec.position + spec.length;
        nextStart = spec.position;
        // The first piece reveals the file size, so later pieces never start past the end.
        enqueue();
        Piece first = pieces.peek();
        await(first);
        end = Math.min(end, total);
        nextStart = first.start + first.length;
        if (first.length == 0) pieces.clear();
        fillWindow();
        opened = true;
        transferStarted(spec);
        return end - spec.position;
    }

    @Override
    public int read(byte[] target, int offset, int length) throws IOException {
        if (length == 0) return 0;
        Piece head = pieces.peek();
        if (head == null) return C.RESULT_END_OF_INPUT;
        await(head);
        int count = Math.min(length, head.length - headOffset);
        System.arraycopy(head.bytes, headOffset, target, offset, count);
        headOffset += count;
        delivered += count;
        if (headOffset == head.length) {
            pieces.remove();
            headOffset = 0;
            fillWindow();
        }
        bytesTransferred(count);
        return count;
    }

    @Nullable
    @Override
    public Uri getUri() {
        return spec == null ? null : spec.uri;
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return headers;
    }

    @Override
    public void close() {
        // Marking a piece done stops its downloads.
        for (Piece piece : pieces) piece.done = true;
        pieces.clear();
        headOffset = 0;
        if (!opened) return;
        opened = false;
        PlaybackLog.print("range done from=" + spec.position + " bytes=" + delivered + " ms="
                + (System.currentTimeMillis() - openedAt) + " waitedMs=" + stalledMs + " hosts="
                + bytesByHost + " hedges=" + hedges + " failures=" + failures);
        delivered = stalledMs = 0;
        bytesByHost.clear();
        transferEnded();
    }

    private void fillWindow() {
        while (pieces.size() < window && nextStart < end) enqueue();
    }

    private void enqueue() {
        Piece piece = new Piece(nextStart, (int) Math.min(PIECE_BYTES, end - nextStart));
        nextStart += piece.length;
        pieces.add(piece);
        launch(piece);
    }

    private void launch(Piece piece) {
        String url = pickUrl(piece);
        piece.running++;
        piece.tried.add(url);
        POOL.execute(() -> fetch(piece, url));
    }

    /** Waits for a piece, asking a second mirror when the first is slower than usual. */
    private void await(Piece piece) throws IOException {
        long startedAt = System.currentTimeMillis();
        synchronized (piece) {
            while (!piece.done && piece.error == null) {
                long now = System.currentTimeMillis();
                long hedgeIn = piece.hedged || urls.size() < 2 ? 1000 : piece.hedgeAt - now;
                if (hedgeIn <= 0) {
                    piece.hedged = true;
                    hedges++;
                    launch(piece);
                    continue;
                }
                try {
                    piece.wait(hedgeIn);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
            }
            if (!piece.done) throw piece.error;
        }
        stalledMs += System.currentTimeMillis() - startedAt;
    }

    private void fetch(Piece piece, String url) {
        int offset;
        synchronized (piece) {
            offset = piece.filled;
            if (piece.done || offset == piece.length) {
                // The other mirror finished while this request waited for its thread.
                piece.done = true;
                piece.running--;
                piece.notifyAll();
                return;
            }
        }
        String host = Uri.parse(url).getHost();
        Node node = node(url);
        node.add(1);
        HttpDataSource source = http.createDataSource();
        long startedAt = System.currentTimeMillis();
        int received = 0;
        IOException failure = null;
        try {
            source.open(new DataSpec.Builder().setUri(url).setPosition(piece.start + offset)
                    .setLength(piece.requested - offset).build());
            Map<String, List<String>> response = source.getResponseHeaders();
            int length = acceptSize(piece, response);
            while (offset + received < length && !piece.done) {
                int count = source.read(
                        piece.bytes, offset + received, length - offset - received);
                if (count == C.RESULT_END_OF_INPUT) throw new IOException("Truncated range");
                received += count;
                synchronized (piece) {
                    piece.filled = Math.max(piece.filled, offset + received);
                }
            }
            if (offset + received == length) node.learn(received, System.currentTimeMillis() - startedAt);
        } catch (IOException error) {
            failure = error;
        } catch (RuntimeException error) {
            failure = new IOException(error);
        } finally {
            try {
                source.close();
            } catch (IOException ignored) {
                // The piece result is already decided.
            }
            node.add(-1);
        }
        synchronized (bytesByHost) {
            Long before = bytesByHost.get(host);
            bytesByHost.put(host, (before == null ? 0 : before) + received);
        }
        synchronized (piece) {
            piece.running--;
            if (piece.filled == piece.length) piece.done = true;
            else if (failure != null && !piece.done) {
                failures++;
                PlaybackLog.print("range error host=" + host + " start=" + piece.start + " received="
                        + received + " cause=" + failure);
                if (received == 0) node.ban();
                if (++piece.failures >= MAX_FAILURES) piece.error = failure;
                else if (piece.running == 0) launch(piece);
            }
            piece.notifyAll();
        }
    }

    /** Every mirror must describe the same file before its bytes are mixed into a piece. */
    private synchronized int acceptSize(Piece piece, Map<String, List<String>> response)
            throws IOException {
        Map<String, List<String>> fields = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, List<String>> entry : response.entrySet())
            if (entry.getKey() != null) fields.put(entry.getKey(), entry.getValue());
        List<String> range = fields.get("Content-Range");
        long size = HttpUtil.getDocumentSize(range == null ? null : range.get(0));
        if (size == C.LENGTH_UNSET) throw new IOException("Server ignored the range request");
        if (total == C.LENGTH_UNSET) {
            total = size;
            headers = response;
        } else if (total != size) throw new IOException("Mirrors disagree on file size");
        synchronized (piece) {
            piece.length = (int) Math.min(piece.requested, size - piece.start);
            return piece.length;
        }
    }

    /** Lowest expected time wins; a mirror already tried for this piece is the last choice. */
    private String pickUrl(Piece piece) {
        String best = null;
        double bestCost = Double.MAX_VALUE;
        for (String url : urls) {
            double cost = node(url).cost();
            if (piece.tried.contains(url)) cost += 1e9;
            if (best == null || cost < bestCost) {
                best = url;
                bestCost = cost;
            }
        }
        return best;
    }

    private static Node node(String url) {
        String host = String.valueOf(Uri.parse(url).getHost());
        Node node = NODES.get(host);
        if (node == null) {
            NODES.putIfAbsent(host, new Node());
            node = NODES.get(host);
        }
        return node;
    }

    private static final class Piece {
        final long start;
        final int requested;
        final byte[] bytes;
        final long hedgeAt = System.currentTimeMillis() + Node.hedgeDelay();
        final List<String> tried = new ArrayList<>();
        volatile int length;
        volatile boolean done;
        int filled;
        int running;
        int failures;
        boolean hedged;
        IOException error;

        Piece(long start, int requested) {
            this.start = start;
            this.requested = requested;
            this.length = requested;
            this.bytes = new byte[requested];
        }
    }

    /** Smoothed time for one full piece from a CDN host, shared by every stream. */
    private static final class Node {
        private static volatile double pieceMs = HEDGE_MAX_MS;
        private double ms;
        private int inflight;
        private long bannedUntil;

        synchronized void add(int change) {
            inflight += change;
        }

        synchronized void ban() {
            bannedUntil = System.currentTimeMillis() + NODE_BAN_MS;
        }

        synchronized void learn(int bytes, long elapsed) {
            if (bytes < PIECE_BYTES / 4) return;
            double full = (double) elapsed * PIECE_BYTES / bytes;
            ms = ms == 0 ? full : ms * 0.7 + full * 0.3;
            pieceMs = pieceMs * 0.7 + full * 0.3;
        }

        /** An idle unmeasured host costs nothing, so every mirror gets one early try. */
        synchronized double cost() {
            double cost = ms == 0 ? inflight * HEDGE_MAX_MS : ms * (1 + inflight);
            return bannedUntil > System.currentTimeMillis() ? cost + 1e6 : cost;
        }

        static long hedgeDelay() {
            return (long) Math.max(HEDGE_MIN_MS, Math.min(HEDGE_MAX_MS, pieceMs * 1.5));
        }
    }
}
