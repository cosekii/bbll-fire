package com.xx.blbl.ui.view.exoplayer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import androidx.media3.ui.TimeBar;

import com.bumptech.glide.Glide;
import com.xx.blbl.network.PlaybackLog;
import com.xx.blbl.platform.ImageLoader;
import com.xx.blbl.platform.Look;
import com.xx.blbl.platform.PublicHttp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The frame under the knob while the time bar is being moved, from Bilibili's preview sheets. */
public final class SeekPreviewView extends View implements TimeBar.OnScrubListener {
    private static final int HEIGHT = 234, GAP = 20;

    private static final class Sheets {
        int columns, rows;
        int[] starts;
        String[] urls;
    }

    // One thread, gone after ten idle seconds. It alone touches the decoder.
    private final ThreadPoolExecutor worker =
            new ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
    private BitmapRegionDecoder decoder;
    private String decoderUrl;

    private final Paint picture = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private RoundTimeBar controllerBar, bar;
    private View[] covered;
    private volatile long cid;
    private volatile int wanted = -1;
    private Sheets sheets;
    private Bitmap frame;
    private long position;

    SeekPreviewView(Context context) {
        super(context);
        setVisibility(GONE);
        paint.setTextSize(Look.px(28));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFontFeatureSettings("tnum");
    }

    /** Over the controller's bar, the preview takes the place of the covered views. */
    void attach(RoundTimeBar bar, View... covered) {
        controllerBar = bar;
        this.covered = covered;
        bar.addListener(this);
    }

    public void load(long aid, long cid) {
        if (cid == this.cid) return;
        this.cid = cid;
        sheets = null;
        end();
        worker.execute(() -> {
            try {
                JSONObject data = new JSONObject(PublicHttp.get(
                        "https://api.bilibili.com/x/player/videoshot?index=1&aid=" + aid
                                + "&cid=" + cid)).getJSONObject("data");
                Sheets found = new Sheets();
                found.columns = data.getInt("img_x_len");
                found.rows = data.getInt("img_y_len");
                JSONArray starts = data.getJSONArray("index"), urls = data.getJSONArray("image");
                found.starts = new int[starts.length()];
                for (int i = 0; i < found.starts.length; i++) found.starts[i] = starts.getInt(i);
                found.urls = new String[urls.length()];
                for (int i = 0; i < found.urls.length; i++) found.urls[i] = urls.getString(i);
                if (found.columns <= 0 || found.rows <= 0) return;
                post(() -> {
                    if (cid != this.cid) return;
                    sheets = found;
                    if (controllerBar.isShown()) prepare();
                });
            } catch (Exception error) {
                PlaybackLog.print("seek preview unavailable: " + error);
            }
        });
    }

    /** starts[0] is padding: picture i begins at starts[i + 1]. Negative when there is none. */
    static int frame(int[] starts, long seconds) {
        int found = java.util.Arrays.binarySearch(
                starts, (int) Math.max(0, Math.min(Integer.MAX_VALUE, seconds)));
        int last = found >= 0 ? found : -found - 2;
        return Math.min(Math.max(last, 1), starts.length - 1) - 1;
    }

    @Override
    public void onScrubStart(TimeBar bar, long at) {
        onScrubMove(bar, at);
    }

    @Override
    public void onScrubMove(TimeBar bar, long at) {
        this.bar = (RoundTimeBar) bar;
        position = at;
        invalidate();
        Sheets from = sheets;
        if (from == null) return;
        int index = frame(from.starts, at / 1000);
        if (index < 0 || index == wanted) return;
        wanted = index;
        worker.execute(() -> decode(from, index));
    }

    @Override
    public void onScrubStop(TimeBar bar, long at, boolean canceled) {
        end();
    }

    void end() {
        wanted = -1;
        frame = null;
        picture.setShader(null);
        setVisibility(GONE);
        setAlpha(1);
        for (View view : covered) view.setAlpha(1);
    }

    /** Fetches the sheet around the current position, so the first press already has a picture. */
    void prepare() {
        Sheets from = sheets;
        if (from == null) return;
        int index = frame(from.starts, controllerBar.position() / 1000);
        if (index >= 0) worker.execute(() -> open(from, index));
    }

    private boolean open(Sheets from, int index) {
        int sheet = index / (from.columns * from.rows);
        if (sheet >= from.urls.length) return false;
        String url = from.urls[sheet];
        if (url.equals(decoderUrl)) return true;
        try {
            File file = Glide.with(getContext().getApplicationContext()).downloadOnly()
                    .load(ImageLoader.sheetRequest(url)).submit().get(15, TimeUnit.SECONDS);
            BitmapRegionDecoder opened = BitmapRegionDecoder.newInstance(file.getPath(), false);
            if (decoder != null) decoder.recycle();
            decoder = opened;
            decoderUrl = url;
            return true;
        } catch (Exception error) {
            PlaybackLog.print("seek preview unavailable: " + error);
            return false;
        }
    }

    private void decode(Sheets from, int index) {
        int perSheet = from.columns * from.rows;
        if (index != wanted || !open(from, index)) return;
        try {
            // The answer gives the cell size too, but as 0 for some series.
            int width = decoder.getWidth() / from.columns;
            int height = decoder.getHeight() / from.rows;
            int left = index % perSheet % from.columns * width;
            int top = index % perSheet / from.columns * height;
            Rect cell = new Rect(left, top, left + width, top + height);
            // A whole sheet is 50 MB in memory; one cell is a quarter of one.
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap decoded = decoder.decodeRegion(cell, options);
            post(() -> show(from, decoded));
        } catch (Exception error) {
            PlaybackLog.print("seek preview unavailable: " + error);
        }
    }

    private void show(Sheets from, Bitmap decoded) {
        if (wanted < 0 || from != sheets || decoded == null) return;
        frame = decoded;
        picture.setShader(
                new BitmapShader(decoded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        setVisibility(VISIBLE);
        if (bar == controllerBar) for (View view : covered) view.setAlpha(0);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (frame == null) return;
        View panel = (View) bar.getParent();
        float height = Look.px(HEIGHT), width = height * frame.getWidth() / frame.getHeight();
        float left = panel.getLeft() + bar.getLeft();
        // The skip bar keeps its labels, so the picture goes above them.
        boolean skipping = bar != controllerBar;
        float bottom = panel.getTop() + panel.getTranslationY() - Look.px(GAP)
                + (skipping ? panel.getPaddingTop() : bar.getTop());
        box.left = Math.max(left, Math.min(
                left + bar.x(position) - width / 2, left + bar.getWidth() - width));
        box.set(box.left, bottom - height, box.left + width, bottom);
        Matrix place = new Matrix();
        place.setRectToRect(
                new RectF(0, 0, frame.getWidth(), frame.getHeight()), box, Matrix.ScaleToFit.FILL);
        picture.getShader().setLocalMatrix(place);
        canvas.drawRoundRect(box, Look.radius, Look.radius, picture);
        if (skipping) return;
        String time = PlayerUiLogic.formatSeconds(position / 1000);
        float half = paint.measureText(time) / 2 + Look.px(16), middle = box.centerX();
        float base = bottom - Look.px(24);
        paint.setColor(0xB3000000);
        canvas.drawRoundRect(middle - half, base - Look.px(32), middle + half,
                base + Look.px(12), Look.px(22), Look.px(22), paint);
        paint.setColor(Color.WHITE);
        canvas.drawText(time, middle, base, paint);
    }
}
