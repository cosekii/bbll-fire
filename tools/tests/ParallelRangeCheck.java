import android.net.Uri;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultHttpDataSource;

import com.xx.blbl.playback.ParallelRangeDataSource;

import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Checks ParallelRangeDataSource against local servers that behave like the Bilibili CDNs.
 * Runs on a device through app_process; tools/check_parallel_range.sh builds and starts it.
 */
public final class ParallelRangeCheck {
    static final int PIECE = 512 * 1024;
    static final byte[] FILE = new byte[3 * 1024 * 1024 + 123];

    enum Mode { GOOD, REJECT, SLOW, TRUNCATE_ONCE, OTHER_FILE, IGNORE_RANGE }

    /** Each server uses its own loopback address, because node statistics are kept per host. */
    static String serve(String address, Mode mode) throws IOException {
        ServerSocket server = new ServerSocket(0, 50, InetAddress.getByName(address));
        Set<Long> cut = Collections.synchronizedSet(new HashSet<>());
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Socket socket = server.accept();
                    new Thread(() -> answer(socket, mode, cut)).start();
                } catch (IOException error) {
                    return;
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
        return "http://" + address + ":" + server.getLocalPort() + "/v";
    }

    static void answer(Socket socket, Mode mode, Set<Long> cut) {
        try (Socket s = socket) {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
            String range = null, line;
            while ((line = in.readLine()) != null && !line.isEmpty())
                if (line.toLowerCase(Locale.US).startsWith("range:")) range = line.substring(13);
            OutputStream out = s.getOutputStream();
            // Akamai rejects a missing or open-ended range.
            if (mode == Mode.REJECT || range == null || range.endsWith("-")) {
                out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes());
                return;
            }
            String[] ends = range.split("-");
            int from = Integer.parseInt(ends[0]);
            if (from >= FILE.length) {
                out.write(("HTTP/1.1 416 Bad\r\nContent-Range: bytes */" + FILE.length
                        + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes());
                return;
            }
            int to = Math.min(Integer.parseInt(ends[1]), FILE.length - 1), size = to - from + 1;
            if (mode == Mode.SLOW) Thread.sleep(3000);
            String head = mode == Mode.IGNORE_RANGE ? "HTTP/1.1 200 OK\r\n"
                    : "HTTP/1.1 206 Partial\r\nContent-Range: bytes " + from + "-" + to + "/"
                            + (FILE.length + (mode == Mode.OTHER_FILE ? 1 : 0)) + "\r\n";
            out.write((head + "Content-Length: " + size + "\r\nConnection: close\r\n\r\n").getBytes());
            if (mode == Mode.TRUNCATE_ONCE && cut.add((long) from / PIECE)) size /= 2;
            out.write(FILE, from, size);
        } catch (Exception ignored) {
            // The client closes losing requests early.
        }
    }

    static byte[] read(long position, long length, String... urls) throws IOException {
        DataSource source = ParallelRangeDataSource.factory(Arrays.asList(urls), 4,
                new DefaultHttpDataSource.Factory()).createDataSource();
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try {
            long size = source.open(new DataSpec(Uri.parse(urls[0]), position, length));
            byte[] buffer = new byte[70000];
            int count;
            while ((count = source.read(buffer, 0, buffer.length)) != -1)
                result.write(buffer, 0, count);
            if (size != result.size()) throw new AssertionError(size + " != " + result.size());
        } finally {
            source.close();
        }
        return result.toByteArray();
    }

    static void same(String name, byte[] actual, int from, int to) {
        if (!Arrays.equals(Arrays.copyOfRange(FILE, from, to), actual))
            throw new AssertionError(name + ": wrong bytes, length " + actual.length);
        System.out.println("PASS " + name);
    }

    static void fails(String name, String url) {
        try {
            read(0, -1, url);
        } catch (IOException expected) {
            System.out.println("PASS " + name + ": " + expected.getMessage());
            return;
        }
        throw new AssertionError(name + ": expected an error");
    }

    public static void main(String[] args) throws Exception {
        new Random(1).nextBytes(FILE);
        int end = FILE.length;
        String good = serve("127.0.0.2", Mode.GOOD);
        same("whole file, unset length", read(0, -1, good), 0, end);
        same("seek near the end", read(end - 1000, -1, good), end - 1000, end);
        same("open at the end", read(end, -1, good), end, end);
        same("bounded request", read(600000, 700000, good), 600000, 1300000);
        same("rejecting mirror", read(0, -1, serve("127.0.0.3", Mode.REJECT), good), 0, end);
        same("resume after truncation", read(0, -1, serve("127.0.0.4", Mode.TRUNCATE_ONCE)), 0, end);
        same("mirror with another size", read(0, -1,
                serve("127.0.0.9", Mode.GOOD), serve("127.0.0.5", Mode.OTHER_FILE)), 0, end);
        long startedAt = System.currentTimeMillis();
        same("slow mirror", read(0, 500000, serve("127.0.0.6", Mode.SLOW), good), 0, 500000);
        if (System.currentTimeMillis() - startedAt > 2500) throw new AssertionError("no hedge");
        fails("every mirror rejects", serve("127.0.0.7", Mode.REJECT));
        fails("range ignored", serve("127.0.0.8", Mode.IGNORE_RANGE));
        System.out.println("ALL PASS");
        System.exit(0);
    }
}
