package com.xx.blbl.ui.view;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import com.xx.blbl.R;
import com.xx.blbl.platform.Look;

/** The page background: the focused card's cover, blurred and darkened. */
public final class AmbientBackground implements ViewTreeObserver.OnGlobalFocusChangeListener {
    private static final int WIDTH = 160, HEIGHT = 90, RADIUS = 14, SETTLE_MS = 350, FADE_MS = 400, SCALE = 6;
    /** Brightness left of the cover for 标准, 高 and 低; the text on it stays readable. */
    private static final float[] LEVELS = {.34f, .5f, .2f};

    private final ImageView target;
    private ImageView cover;
    private Drawable shown;
    private int latest;
    private final Runnable update = this::update;

    public AmbientBackground(ImageView target) {
        this.target = target;
        target.setBackground(null);
        target.setScaleType(ImageView.ScaleType.FIT_XY);
        shown = Look.background < LEVELS.length
                ? new BitmapDrawable(target.getResources(), untilFirstCover())
                : new ColorDrawable(0);
        target.setImageDrawable(shown);
    }

    @Override
    public void onGlobalFocusChanged(View old, View focused) {
        if (focused == null || focused.findViewById(R.id.cover) == null) return;
        cover = focused.findViewById(R.id.imageView);
        target.removeCallbacks(update);
        target.postDelayed(update, SETTLE_MS);
    }

    private void update() {
        ImageView from = cover;
        cover = null;
        if (from == null || !from.isShown() || Look.background >= LEVELS.length
                || !(from.getDrawable() instanceof BitmapDrawable)) return;
        Bitmap picture = ((BitmapDrawable) from.getDrawable()).getBitmap();
        if (picture == null || picture.isRecycled()) return;
        int request = ++latest;
        float level = LEVELS[Look.background];
        Backdrop.worker().post(() -> {
            int[] pixels = shrink(picture);
            if (pixels == null) return;
            blur(pixels, WIDTH, HEIGHT, RADIUS);
            Bitmap blurred = enlarge(pixels, WIDTH, HEIGHT, level);
            target.post(() -> {
                if (request == latest) show(blurred);
            });
        });
    }

    /** Null when Glide took the picture back meanwhile; the next focus change tries again. */
    private static int[] shrink(Bitmap picture) {
        try {
            // Glide may hand out a hardware bitmap, whose pixels only a copy can read.
            Bitmap readable = picture.copy(Bitmap.Config.ARGB_8888, false);
            if (readable == null) return null;
            int[] pixels = new int[WIDTH * HEIGHT];
            Bitmap small = Bitmap.createScaledBitmap(readable, WIDTH, HEIGHT, true);
            small.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
            if (small != readable) small.recycle();
            readable.recycle();
            return pixels;
        } catch (IllegalStateException recycled) {
            return null;
        }
    }

    private void show(Bitmap blurred) {
        Drawable next = new BitmapDrawable(target.getResources(), blurred);
        if (Look.reduceMotion) target.setImageDrawable(next);
        else {
            TransitionDrawable fade = new TransitionDrawable(new Drawable[] {shown, next});
            target.setImageDrawable(fade);
            fade.startTransition(FADE_MS);
            // A finished transition still draws the old picture under the new one in every frame.
            target.postDelayed(() -> {
                if (shown == next) target.setImageDrawable(next);
            }, FADE_MS);
        }
        shown = next;
    }

    /** A picture of the gradient: computing it for the whole screen takes the TV's GPU 10 ms a frame. */
    private Bitmap untilFirstCover() {
        Drawable gradient = androidx.core.content.ContextCompat.getDrawable(
                target.getContext(), R.drawable.tv_ambient);
        Bitmap picture = Bitmap.createBitmap(WIDTH * SCALE, HEIGHT * SCALE, Bitmap.Config.ARGB_8888);
        gradient.setBounds(0, 0, picture.getWidth(), picture.getHeight());
        gradient.draw(new Canvas(picture));
        return picture;
    }

    /** Six times larger and darkened; a dark blur in 8 bits shows bands unless the rounding is random. */
    static Bitmap enlarge(int[] pixels, int width, int height, float level) {
        int w = width * SCALE, h = height * SCALE, noise = 1;
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            float fy = Math.min((float) y / SCALE, height - 1);
            int top = (int) fy * width, bottom = Math.min((int) fy + 1, height - 1) * width;
            fy -= (int) fy;
            for (int x = 0; x < w; x++) {
                float fx = Math.min((float) x / SCALE, width - 1);
                int left = (int) fx, right = Math.min(left + 1, width - 1);
                fx -= left;
                int a = pixels[top + left], b = pixels[top + right];
                int c = pixels[bottom + left], d = pixels[bottom + right];
                noise ^= noise << 13;
                noise ^= noise >>> 17;
                noise ^= noise << 5;
                float round = (noise & 1023) / 1024f;
                int color = 0xFF;
                for (int shift = 16; shift >= 0; shift -= 8) {
                    float upper = (a >> shift & 255) * (1 - fx) + (b >> shift & 255) * fx;
                    float lower = (c >> shift & 255) * (1 - fx) + (d >> shift & 255) * fx;
                    color = color << 8
                            | Math.min(255, (int) ((upper * (1 - fy) + lower * fy) * level + round));
                }
                out[y * w + x] = color;
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Three box passes each way look like a Gaussian; edges repeat. */
    static void blur(int[] pixels, int width, int height, int radius) {
        int[] line = new int[Math.max(width, height)];
        for (int pass = 0; pass < 3; pass++) {
            for (int y = 0; y < height; y++) boxLine(pixels, y * width, 1, width, radius, line);
            for (int x = 0; x < width; x++) boxLine(pixels, x, width, height, radius, line);
        }
    }

    private static void boxLine(
            int[] pixels, int start, int step, int length, int radius, int[] line) {
        for (int i = 0; i < length; i++) line[i] = pixels[start + i * step];
        int red = 0, green = 0, blue = 0, size = 2 * radius + 1;
        for (int i = -radius; i <= radius; i++) {
            int p = line[Math.max(0, Math.min(i, length - 1))];
            red += p >> 16 & 255;
            green += p >> 8 & 255;
            blue += p & 255;
        }
        for (int i = 0; i < length; i++) {
            pixels[start + i * step] =
                    0xFF000000 | red / size << 16 | green / size << 8 | blue / size;
            int in = line[Math.min(i + radius + 1, length - 1)], out = line[Math.max(i - radius, 0)];
            red += (in >> 16 & 255) - (out >> 16 & 255);
            green += (in >> 8 & 255) - (out >> 8 & 255);
            blue += (in & 255) - (out & 255);
        }
    }
}
