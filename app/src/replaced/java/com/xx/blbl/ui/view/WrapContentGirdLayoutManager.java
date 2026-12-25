package com.xx.blbl.ui.view;

import android.content.Context;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.xx.blbl.ui.adapter.PagedListAdapter;

/** Original spelling retained for XML and source compatibility. */
public class WrapContentGirdLayoutManager extends GridLayoutManager {
    public WrapContentGirdLayoutManager(Context context, int spanCount) {
        super(context, spanCount);
    }

    public WrapContentGirdLayoutManager(
            Context context, int spanCount, int orientation, boolean reverseLayout) {
        super(context, spanCount, orientation, reverseLayout);
    }

    public WrapContentGirdLayoutManager(
            Context context, AttributeSet attributes, int defStyleAttr, int defStyleRes) {
        super(context, attributes, defStyleAttr, defStyleRes);
    }

    /**
     * Runs on DOWN from the last row, where focus then stays. Nothing scrolls there, so a page that
     * failed to load would not be asked for again.
     */
    public Runnable downAtEnd;

    private PagedListAdapter loadMoreAdapter;

    @Override
    public View onInterceptFocusSearch(View focused, int direction) {
        if (direction != View.FOCUS_DOWN || downAtEnd == null) return null;
        View item = findContainingItemView(focused);
        int last = (loadMoreAdapter == null ? getItemCount() : loadMoreAdapter.items.size()) - 1;
        if (item == null || last < 0 || getPosition(item) < 0 || row(getPosition(item)) < row(last))
            return null;
        downAtEnd.run();
        // Brings the load-more row, and what it says, into view.
        ((RecyclerView) item.getParent()).smoothScrollToPosition(getItemCount() - 1);
        return focused;
    }

    private int row(int position) {
        return getSpanSizeLookup().getSpanGroupIndex(position, getSpanCount());
    }

    /** The load-more row takes the whole width. */
    public void widenLoadMoreRow(PagedListAdapter adapter) {
        loadMoreAdapter = adapter;
        setSpanSizeLookup(
                new SpanSizeLookup() {
                    @Override
                    public int getSpanSize(int position) {
                        return position == adapter.items.size() ? getSpanCount() : 1;
                    }
                });
    }

    @Override
    public boolean supportsPredictiveItemAnimations() {
        return false;
    }

    @Override
    public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
        try {
            super.onLayoutChildren(recycler, state);
        } catch (IndexOutOfBoundsException failure) {
            failure.printStackTrace();
            Log.e("LayoutManager", String.valueOf(failure.getMessage()));
        }
    }
}
