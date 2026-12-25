package com.xx.blbl.ui.adapter;

import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.xx.blbl.R;
import com.xx.blbl.model.live.LiveRoomItem;
import com.xx.blbl.model.live.LiveRoomModule;
import com.xx.blbl.model.live.LiveRoomWrapper;
import com.xx.blbl.network.response.LiveListWrapper;
import com.xx.blbl.platform.RecyclerFocus;
import com.xx.blbl.platform.UiSupport;
import com.xx.blbl.ui.holder.LiveRoomLaneViewHolder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One row per line of rooms: a lane as one row would create all its rooms at once. */
public final class LiveLaneAdapter extends RecyclerView.Adapter<LiveRoomLaneViewHolder> {
    private static final int COLUMNS = 4;

    private static final class Row {
        /** Null for the lines after the first; {@link #hot} instead of the text of the first lane. */
        String title;
        boolean hot;
        List<?> rooms;
    }

    private final List<Row> rows = new ArrayList<>();
    private RecyclerView list;

    public void show(LiveListWrapper data) {
        // The focused card is about to go, and the focus would fall to the search button.
        boolean focused = list != null && list.hasFocus();
        rows.clear();
        if (!repeated(data)) add(null, true, data.getRecommend_room_list());
        if (data.getRoom_list() != null)
            for (LiveRoomWrapper lane : data.getRoom_list()) {
                LiveRoomModule module = lane.getModule_info();
                add(module == null ? null : module.getTitle(), false, lane.getList());
            }
        notifyDataSetChanged();
        if (focused) RecyclerFocus.request(list, 0);
    }

    /** Bilibili puts the hot rooms at the start of the recommended lane as well. */
    private static boolean repeated(LiveListWrapper data) {
        if (data.getRecommend_room_list() == null || data.getRoom_list() == null) return false;
        Set<Long> below = new HashSet<>();
        for (LiveRoomWrapper lane : data.getRoom_list())
            if (lane.getList() != null)
                for (LiveRoomItem room : lane.getList()) below.add(room.getRoomid());
        for (LiveRoomItem room : data.getRecommend_room_list())
            if (!below.contains(room.getRoomid())) return false;
        return true;
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView view) {
        list = view;
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView view) {
        list = null;
    }

    private void add(String title, boolean hot, List<?> rooms) {
        if (rooms == null) return;
        for (int from = 0; from < rooms.size(); from += COLUMNS) {
            Row row = new Row();
            row.title = from == 0 ? title : null;
            row.hot = hot && from == 0;
            row.rooms = rooms.subList(from, Math.min(from + COLUMNS, rooms.size()));
            rows.add(row);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @Override
    public void onBindViewHolder(@NonNull LiveRoomLaneViewHolder holder, int position) {
        Row row = rows.get(position);
        holder.bind(
                row.hot ? holder.itemView.getContext().getString(R.string.hot_live) : row.title,
                row.rooms);
    }

    @NonNull
    @Override
    public LiveRoomLaneViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new LiveRoomLaneViewHolder(
                UiSupport.inflate(parent, "parent", R.layout.cell_lane_scrollable, parent, false));
    }
}
