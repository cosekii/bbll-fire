package com.xx.blbl.ui.view.exoplayer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import com.xx.blbl.network.PlaybackLog;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * Danmaku density over the progress bar. Bilibili's own curve (bvc.bilivideo.com/pbp/data) answers
 * 404 since at least December 2026.
 */
public final class HeatBarView extends View {
    private static final int BUCKETS = 100, MIN_COMMENTS = 50, MAX_XML = 8 << 20;
    private static final Pattern COMMENT = Pattern.compile("<d p=\"([0-9.]+),");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float[] levels;

    public HeatBarView(Context context, AttributeSet attributes) {
        super(context, attributes);
        paint.setColor(0x80BDA4FA);
    }

    public void setLevels(float[] levels) {
        this.levels = levels;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (levels == null) return;
        float left = getPaddingLeft(), width = getWidth() - left - getPaddingRight();
        float bottom = getHeight(), step = width / (levels.length - 1);
        path.rewind();
        path.moveTo(left, bottom);
        for (int i = 0; i < levels.length; i++)
            path.lineTo(left + i * step, bottom * (1 - levels[i]));
        path.lineTo(left + width, bottom);
        path.close();
        canvas.drawPath(path, paint);
    }

    /** Seconds of every comment in the public pool; blocks on the network. Null when unavailable. */
    public static float[] load(long cid) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection)
                    new URL("https://api.bilibili.com/x/v1/dm/list.so?oid=" + cid).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("Referer", "https://www.bilibili.com/");
            connection.setRequestProperty("User-Agent", "Mozilla/5.0");
            // The server sends raw deflate whatever the client accepts.
            InputStream body = connection.getInputStream();
            if ("deflate".equalsIgnoreCase(connection.getContentEncoding()))
                body = new InflaterInputStream(body, new Inflater(true));
            java.io.ByteArrayOutputStream xml = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            for (int count; (count = body.read(buffer)) > 0 && xml.size() < MAX_XML; )
                xml.write(buffer, 0, count);
            return times(xml.toString("UTF-8"));
        } catch (java.io.IOException error) {
            PlaybackLog.print("heat bar unavailable: " + error);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static float[] times(String xml) {
        Matcher matcher = COMMENT.matcher(xml);
        int count = 0;
        while (matcher.find()) count++;
        float[] times = new float[count];
        matcher.reset();
        for (int i = 0; matcher.find(); i++) times[i] = Float.parseFloat(matcher.group(1));
        return times;
    }

    /** Smoothed density scaled to 0..1, or null when too few comments say anything. */
    static float[] levels(float[] seconds, long durationMs) {
        if (seconds == null || seconds.length < MIN_COMMENTS || durationMs <= 0) return null;
        float[] counts = new float[BUCKETS];
        for (float second : seconds) {
            int bucket = (int) (second * 1000 * BUCKETS / durationMs);
            if (bucket >= 0 && bucket < BUCKETS) counts[bucket]++;
        }
        float[] levels = new float[BUCKETS];
        float max = 0;
        for (int i = 0; i < BUCKETS; i++) {
            levels[i] = counts[Math.max(0, i - 1)] + 2 * counts[i]
                    + counts[Math.min(BUCKETS - 1, i + 1)];
            max = Math.max(max, levels[i]);
        }
        if (max == 0) return null;
        for (int i = 0; i < BUCKETS; i++) levels[i] /= max;
        return levels;
    }
}
