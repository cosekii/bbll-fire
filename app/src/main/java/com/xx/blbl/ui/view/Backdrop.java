package com.xx.blbl.ui.view;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.PixelCopy;
import android.widget.FrameLayout;

import com.xx.blbl.platform.Look;

/** The page, blurred, behind a dialog. Android 11 has no live blur, so this is one still picture. */
public final class Backdrop {
    private static final int WIDTH = 160, HEIGHT = 90, RADIUS = 7, FADE_MS = 220;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Handler worker;

    private final Activity activity;
    private boolean shown;

    public Backdrop(Activity activity) {
        this.activity = activity;
    }

    /** Blurs both this and {@link AmbientBackground}; main thread only. */
    static Handler worker() {
        if (worker == null) {
            HandlerThread thread =
                    new HandlerThread("blur", android.os.Process.THREAD_PRIORITY_BACKGROUND);
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        return worker;
    }

    public void show(boolean show) {
        if (shown == show || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        shown = show;
        FrameLayout content = activity.findViewById(android.R.id.content);
        content.setForegroundGravity(android.view.Gravity.FILL);
        if (!show) {
            Drawable old = content.getForeground();
            if (!(old instanceof TransitionDrawable) || Look.reduceMotion) {
                content.setForeground(null);
                return;
            }
            ((TransitionDrawable) old).reverseTransition(FADE_MS);
            content.postDelayed(() -> {
                if (!shown && content.getForeground() == old) content.setForeground(null);
            }, FADE_MS);
            return;
        }
        Bitmap page = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(activity.getWindow(), page, result -> {
                if (result != PixelCopy.SUCCESS) return;
                int[] pixels = new int[WIDTH * HEIGHT];
                page.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
                AmbientBackground.blur(pixels, WIDTH, HEIGHT, RADIUS);
                Bitmap frosted = AmbientBackground.enlarge(pixels, WIDTH, HEIGHT, 1f);
                page.recycle();
                MAIN.post(() -> {
                    if (!shown || activity.isDestroyed()) return;
                    TransitionDrawable fade = new TransitionDrawable(new Drawable[] {
                        new ColorDrawable(0), new BitmapDrawable(activity.getResources(), frosted)
                    });
                    content.setForeground(fade);
                    fade.startTransition(Look.reduceMotion ? 0 : FADE_MS);
                });
            }, worker());
        } catch (IllegalArgumentException noSurface) {
            // The window is already going away; the dialog keeps its plain dimming.
        }
    }
}
