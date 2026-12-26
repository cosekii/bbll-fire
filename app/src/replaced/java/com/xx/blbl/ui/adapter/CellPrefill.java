package com.xx.blbl.ui.adapter;

import android.os.Looper;
import android.os.MessageQueue;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

/**
 * Inflates a grid's cells one at a time while the main thread is idle. Replacing a list cannot
 * reuse the cells on screen within the same layout, so a full screen must be waiting in the pool.
 */
public final class CellPrefill
        implements MessageQueue.IdleHandler, View.OnAttachStateChangeListener {
    private static final int TYPE = 0;
    private static final int SCREEN = 12;
    private final RecyclerView list;
    // One screen for the first layout and one for the replacement of cached data.
    private int left = 2 * SCREEN;

    private CellPrefill(RecyclerView list) {
        this.list = list;
    }

    /** Call after setAdapter and setLayoutManager; every normal cell must have view type 0. */
    public static void start(RecyclerView list) {
        list.getRecycledViewPool().setMaxRecycledViews(TYPE, 2 * SCREEN);
        CellPrefill prefill = new CellPrefill(list);
        list.addOnAttachStateChangeListener(prefill);
        if (list.isAttachedToWindow()) prefill.onViewAttachedToWindow(list);
    }

    @Override
    public boolean queueIdle() {
        RecyclerView.Adapter adapter = list.getAdapter();
        if (left == 0 || adapter == null || list.getLayoutManager() == null) return false;
        RecyclerView.RecycledViewPool pool = list.getRecycledViewPool();
        if (list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE
                || pool.getRecycledViewCount(TYPE) >= SCREEN) return true;
        pool.putRecycledView(adapter.createViewHolder(list, TYPE));
        left--;
        // Idle handlers run again only after another message.
        list.post(() -> {});
        return left > 0;
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        Looper.myQueue().removeIdleHandler(this);
        Looper.myQueue().addIdleHandler(this);
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        Looper.myQueue().removeIdleHandler(this);
    }
}
