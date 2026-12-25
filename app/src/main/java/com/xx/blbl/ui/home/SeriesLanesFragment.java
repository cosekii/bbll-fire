package com.xx.blbl.ui.home;

import android.os.Bundle;
import android.text.TextUtils;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.view.View;

import com.xx.blbl.AppController;
import com.xx.blbl.model.lane.LaneInfoModel;
import com.xx.blbl.model.lane.LaneItemModel;
import com.xx.blbl.model.series.SeriesModel;
import com.xx.blbl.network.NetworkManager;
import com.xx.blbl.network.response.BaseResponse;
import com.xx.blbl.network.response.GetLaneWrapper;
import com.xx.blbl.network.response.MyFollowingResponseWrapper;
import com.xx.blbl.ui.adapter.LaneItemAdapter;
import com.xx.blbl.ui.adapter.PagedListAdapter;
import com.xx.blbl.ui.adapter.SeriesLaneAdapter;
import com.xx.blbl.ui.holder.SeriesLaneViewHolder;
import com.xx.blbl.ui.screen.PagedListFragment;
import com.xx.blbl.ui.screen.ScreenResult;

import kotlin.Lazy;
import kotlin.LazyKt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SeriesLanesFragment extends PagedListFragment<LaneInfoModel> {
    public SeriesLaneAdapter O0;
    public final Lazy<NetworkManager> f9605P0 = LazyKt.lazy(AppController::network);
    public final int f9606Q0 = 20;
    private static final int POSTER_PAGE = 30;
    public long f9607R0;
    public int f9608S0 = 1;
    /** Season id to poster, for the lane of followed series. */
    private final Map<Long, String> posters = new HashMap<>();

    @Override
    public String cacheKey() {
        return "laneCacheList" + f9608S0;
    }

    @Override
    public void renderCachedData(Object value) {
        if (!(value instanceof List) || O0 == null || !O0.items.isEmpty()) return;
        for (LaneItemModel item : followed((List<LaneInfoModel>) value))
            posters.put(item.getSeason_id(), item.getCover());
        O0.replaceItems(SeriesLaneAdapter.rows((List) value));
    }

    @Override
    public PagedListAdapter createAdapter() {
        return O0 = new SeriesLaneAdapter();
    }

    @Override
    public LinearLayoutManager createLayoutManager() {
        return new LinearLayoutManager(requireContext()) {
            @Override
            public View onFocusSearchFailed(
                    View focused,
                    int direction,
                    RecyclerView.Recycler recycler,
                    RecyclerView.State state) {
                if (direction == View.FOCUS_DOWN) retryFailedPage();
                return super.onFocusSearchFailed(focused, direction, recycler, state);
            }
        };
    }

    @Override
    public void loadPage(int page) {
        if (page == 1) {
            f9607R0 = 0;
            loadCachedData();
        }
        this.loadingPage = true;
        f9605P0.getValue()
                .getLane(
                        f9608S0,
                        page == 1 ? 0 : 1,
                        f9607R0,
                        ScreenResult.bind(
                                this,
                                (BaseResponse<GetLaneWrapper> response) -> {
                                    setLoading(false);
                                    this.loadingPage = false;
                                    if (response != null && response.getData() != null)
                                        f9607R0 = response.getData().getNext_cursor();
                                    if (f9608S0 == 1 && page == 1) loadTimeline();
                                    GetLaneWrapper data =
                                            response == null ? null : response.getData();
                                    List<LaneInfoModel> modules =
                                            data == null ? null : data.getModules();
                                    if (modules == null || modules.isEmpty()) {
                                        setHasMore(false);
                                        if (page == 1 && O0.items.isEmpty()) showEmptyState();
                                        return;
                                    }
                                    ArrayList<LaneInfoModel> valid = new ArrayList<>();
                                    for (LaneInfoModel module : modules)
                                        if (module.getItems() != null
                                                && !module.getItems().isEmpty()) valid.add(module);
                                    showContent();
                                    if (page == 1) {
                                        showPosters(followed(valid));
                                        O0.replaceItems(SeriesLaneAdapter.rows(valid));
                                        setHasMore(true);
                                        cacheData(valid);
                                        if (!followed(valid).isEmpty()) loadPosters(valid, 1);
                                    } else O0.appendItems(SeriesLaneAdapter.rows(valid));
                                    if (modules.size() < f9606Q0) setHasMore(false);
                                },
                                error -> {
                                    this.loadingPage = false;
                                    this.pageNumber = Math.max(1, page - 1);
                                    if (page == 1) firstPageFailed();
                                    setLoading(false);
                                }));
    }

    private static List<LaneItemModel> followed(List<LaneInfoModel> lanes) {
        List<LaneItemModel> items = new ArrayList<>();
        for (LaneInfoModel lane : lanes)
            if ("follow".equals(lane.getStyle()) && lane.getItems() != null)
                items.addAll(lane.getItems());
        return items;
    }

    /** False when no cover changed. */
    private boolean showPosters(List<LaneItemModel> items) {
        boolean changed = false;
        for (LaneItemModel item : items) {
            String poster = posters.get(item.getSeason_id());
            if (TextUtils.isEmpty(poster) || poster.equals(item.getCover())) continue;
            item.setCover(poster);
            changed = true;
        }
        return changed;
    }

    /** The lane itself only has landscape stills; the user's list of followed series has posters. */
    private void loadPosters(List<LaneInfoModel> lanes, int page) {
        f9605P0.getValue()
                .getMyFollowingSeries(
                        f9608S0,
                        page,
                        POSTER_PAGE,
                        AppController.state().userId,
                        ScreenResult.bind(
                                this,
                                (BaseResponse<MyFollowingResponseWrapper> response) -> {
                                    MyFollowingResponseWrapper data =
                                            response == null ? null : response.getData();
                                    if (data == null || data.getList() == null) return;
                                    Set<Long> missing = new HashSet<>();
                                    for (LaneItemModel item : followed(lanes))
                                        missing.add(item.getSeason_id());
                                    for (SeriesModel series : data.getList()) {
                                        posters.put(series.getSeason_id(), series.getCover());
                                        missing.remove(series.getSeason_id());
                                    }
                                    if (showPosters(followed(lanes))) {
                                        redrawFollowed();
                                        cacheData(new ArrayList<>(lanes));
                                    }
                                    if (!missing.isEmpty()
                                            && data.getList().size() == POSTER_PAGE
                                            && page < 5) loadPosters(lanes, page + 1);
                                },
                                error -> {}));
    }

    /** Redraws the cards in place, because a rebound row would lose the focus. */
    private void redrawFollowed() {
        for (int row = 0; row < O0.items.size(); row++) {
            if (!"follow".equals(((LaneInfoModel) O0.items.get(row)).getStyle())) continue;
            RecyclerView.ViewHolder holder = recyclerView.findViewHolderForAdapterPosition(row);
            if (holder instanceof SeriesLaneViewHolder) {
                LaneItemAdapter cards = ((SeriesLaneViewHolder) holder).d;
                cards.notifyItemRangeChanged(0, cards.getItemCount(), "cover");
            } else O0.notifyItemChanged(row);
        }
    }

    private void loadTimeline() {
        f9605P0.getValue()
                .getSeriesTimeLine(
                        ScreenResult.bind(
                                this,
                                response -> {
                                    java.util.List<
                                                    com.xx.blbl.model.series.timeline
                                                            .TimeLineADayModel>
                                            days = response == null ? null : response.getResult();
                                    if (days == null || days.size() < 10 || O0 == null) return;
                                    int today = 6;
                                    for (int index = 0; index < days.size(); index++) {
                                        com.xx.blbl.model.series.timeline.TimeLineADayModel day =
                                                days.get(index);
                                        if (day.getEpisodes() != null)
                                            for (com.xx.blbl.model.series.timeline
                                                            .SeriesTimeLineModel
                                                    episode : day.getEpisodes())
                                                episode.setDayOfWeek(day.getDay_of_week());
                                        if (day.is_today() == 1) today = index;
                                    }
                                    ArrayList<com.xx.blbl.model.series.timeline.SeriesTimeLineModel>
                                            recent = new ArrayList<>();
                                    for (int index = today;
                                            index >= Math.max(0, today - 3);
                                            index--)
                                        if (days.get(index).getEpisodes() != null)
                                            recent.addAll(days.get(index).getEpisodes());
                                    com.xx.blbl.model.series.timeline.TimeLineADayModel aggregate =
                                            new com.xx.blbl.model.series.timeline
                                                    .TimeLineADayModel();
                                    aggregate.setEpisodes(recent);
                                    ArrayList<com.xx.blbl.model.series.timeline.TimeLineADayModel>
                                            timeline = new ArrayList<>();
                                    timeline.add(aggregate);
                                    timeline.addAll(days);
                                    LaneInfoModel lane = new LaneInfoModel();
                                    lane.setTimelineDay(timeline);
                                    if (O0.items.size() >= 1) {
                                        // Below all rows of the first lane.
                                        int at = 1;
                                        while (at < O0.items.size()
                                                && android.text.TextUtils.isEmpty(
                                                        ((LaneInfoModel) O0.items.get(at)).getTitle()))
                                            at++;
                                        O0.items.add(at, lane);
                                        O0.notifyItemInserted(at);
                                    }
                                },
                                error -> {}));
    }

    /** The lanes bring the page margin themselves, so that they scroll to the screen edge. */
    @Override
    public void bindScreen(android.view.View view) {
        super.bindScreen(view);
        recyclerView.setPadding(0, 0, 0, recyclerView.getPaddingBottom());
    }

    @Override
    public void onMessageEvent(String event) {
        if (isHidden()) return;
        if ("clickTab0".equals(event)
                || "signIn".equals(event)
                // Also sent on each start without an account.
                || ("signOut".equals(event) && O0 != null && !followed(O0.items).isEmpty())
                || ("clickTopTab2".equals(event) && f9608S0 == 1)
                || ("clickTopTab3".equals(event) && f9608S0 == 2)) refresh();
        else if ("backPressed".equals(event)) scrollToTop();
    }

    @Override
    public void initializeScreen(Bundle state) {
        super.initializeScreen(state);
        if (getArguments() != null) f9608S0 = getArguments().getInt("type");
    }
}
