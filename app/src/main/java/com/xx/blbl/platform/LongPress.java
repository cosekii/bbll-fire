package com.xx.blbl.platform;

import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import com.xx.blbl.R;

/** Long press on a list row, wherever the row puts its focus target. */
public final class LongPress {
    public interface Listener {
        boolean onLongPress(int position);
    }

    private LongPress() {}

    public static void onRows(RecyclerView recycler, Listener listener) {
        recycler.addOnChildAttachStateChangeListener(
                new RecyclerView.OnChildAttachStateChangeListener() {
                    @Override
                    public void onChildViewAttachedToWindow(View row) {
                        View target = row.findViewById(R.id.click_view);
                        (target == null ? row : target)
                                .setOnLongClickListener(
                                        view -> {
                                            int position = recycler.getChildAdapterPosition(row);
                                            return position >= 0 && listener.onLongPress(position);
                                        });
                    }

                    @Override
                    public void onChildViewDetachedFromWindow(View row) {}
                });
    }
}
