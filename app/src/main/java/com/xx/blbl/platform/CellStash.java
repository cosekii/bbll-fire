package com.xx.blbl.platform;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.SparseArray;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import androidx.core.content.res.ResourcesCompat;

import com.xx.blbl.R;

import java.util.ArrayDeque;

/**
 * Cells inflated ahead of time on a background thread. One costs the main thread 4 to 10 ms, and a
 * page needs up to 40 of them in its first frame.
 */
public final class CellStash {
    /** Layout and how many to keep: two screens of cards, and the rows that hold them. */
    private static final int[][] STOCK = {
        {R.layout.cell_video, 24}, {R.layout.cell_movie, 24}, {R.layout.cell_lane_scrollable, 6},
        {R.layout.cell_user, 24}
    };
    private static CellStash current;

    private final Activity activity;
    private final LayoutInflater inflater;
    private final HandlerThread thread = new HandlerThread("cells");
    private final Handler worker;
    private final SparseArray<ArrayDeque<View>> ready = new SparseArray<>();

    private CellStash(Activity activity) {
        this.activity = activity;
        // Without the activity's own factory, which is not safe to share between threads.
        inflater = LayoutInflater.from(activity.getApplicationContext()).cloneInContext(activity);
        for (int[] kind : STOCK) ready.put(kind[0], new ArrayDeque<>());
        thread.start();
        worker = new Handler(thread.getLooper());
        for (int[] kind : STOCK) worker.post(() -> fill(kind[0], kind[1]));
    }

    /** Call once the activity has its theme; main thread only, like the other two. */
    public static void start(Activity activity) {
        // AndroidX sets up its fonts without a lock; on Android 5 and 6 the thread would crash it.
        ResourcesCompat.getFont(activity, R.font.tv_text);
        current = new CellStash(activity);
    }

    public static void stop(Activity activity) {
        if (current == null || current.activity != activity) return;
        current.thread.quit();
        current = null;
    }

    /** Null when none is ready. The list replaces the layout parameters with its own kind. */
    static View take(Context context, int layout) {
        CellStash stash = current;
        if (stash == null || stash.activity != context) return null;
        ArrayDeque<View> views = stash.ready.get(layout);
        if (views == null) return null;
        for (int[] kind : STOCK)
            if (kind[0] == layout) stash.worker.post(() -> stash.fill(layout, kind[1]));
        synchronized (views) {
            return views.poll();
        }
    }

    private void fill(int layout, int count) {
        ArrayDeque<View> views = ready.get(layout);
        while (!activity.isDestroyed()) {
            synchronized (views) {
                if (views.size() >= count) return;
            }
            View cell;
            try {
                cell = inflater.inflate(layout, new FrameLayout(activity), false);
            } catch (RuntimeException unsafeHere) {
                return; // The list inflates its own, as before.
            }
            synchronized (views) {
                views.add(cell);
            }
        }
    }
}
