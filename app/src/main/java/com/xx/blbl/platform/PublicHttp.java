package com.xx.blbl.platform;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/** GET for public data. Sends no cookie, so nothing here can carry the account. */
public final class PublicHttp {
    private static final int MAX_BODY = 8 << 20;

    private PublicHttp() {}

    /** Blocks on the network. */
    public static String get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            if (url.startsWith("https://api.bilibili.com/"))
                connection.setRequestProperty("Referer", "https://www.bilibili.com/");
            connection.setRequestProperty("User-Agent", "Mozilla/5.0");
            // The danmaku server sends raw deflate whatever the client accepts.
            InputStream body = connection.getInputStream();
            if ("deflate".equalsIgnoreCase(connection.getContentEncoding()))
                body = new InflaterInputStream(body, new Inflater(true));
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            for (int count; (count = body.read(buffer)) > 0 && text.size() < MAX_BODY; )
                text.write(buffer, 0, count);
            return text.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }
}
