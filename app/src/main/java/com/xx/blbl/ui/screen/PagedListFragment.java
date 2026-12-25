package com.xx.blbl.ui.screen;

import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.xx.blbl.platform.Toasts;
import com.xx.blbl.R;
import com.xx.blbl.AppController;
import com.xx.blbl.model.video.VideoModel;
import com.xx.blbl.network.ApiFailure;
import com.xx.blbl.network.NetResultCallback;
import com.xx.blbl.network.response.BaseBaseResponse;
import com.xx.blbl.platform.LongPress;
import com.xx.blbl.platform.RecyclerFocus;
import com.xx.blbl.platform.RequestMessages;
import com.xx.blbl.ui.adapter.CellPrefill;
import com.xx.blbl.ui.adapter.PagedListAdapter;
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager;

import java.util.ArrayList;

/** Original paginated list application behavior using public RecyclerView APIs. */
public abstract class PagedListFragment<MODEL> extends BaseScreenFragment {
    public RecyclerView recyclerView;
    public LinearLayoutManager listLayout;
    public PagedListAdapter listAdapter;
    public int visibleItemCount;
    public boolean loadingPage;
    public int pageNumber = 1;
    public boolean hasMorePages = true;
    public final int prefetchDistance = 12;
    private int contentRequestGeneration;
    private boolean refreshPending;
    private boolean deferHomeLoad() {
        return this instanceof com.xx.blbl.ui.home.RecommendedVideosFragment
                || this instanceof com.xx.blbl.ui.home.PopularVideosFragment
                || this instanceof com.xx.blbl.ui.home.SeriesLanesFragment;
    }

    @Override public void screenResumed() {
        super.screenResumed();
        if (refreshPending) refresh();
    }
    protected final int beginPageRequest(int page) {
        if (page == 1) contentRequestGeneration++;
        return contentRequestGeneration;
    }
    protected final boolean isCurrentPageRequest(int token) { return token == contentRequestGeneration; }
    public final void refreshFromTop() {
        if (listAdapter != null) listAdapter.resetPositionOnNextUpdate();
        refresh();
    }

    @Override
    public void screenHiddenChanged(boolean hidden) {
        if (!hidden && this.listAdapter != null) this.listAdapter.restoreFocus();
    }

    @Override
    public final int layoutResource() {
        return R.layout.fragment_base_list;
    }

    @Override
    public void reloadContent() {
        refresh();
    }

    @Override
    public void bindScreen(View view) {
        this.recyclerView = view.findViewById(R.id.recyclerView);
        this.listAdapter = createAdapter();
        if (this.recyclerView != null) this.recyclerView.setAdapter(this.listAdapter);
        this.listLayout = createLayoutManager();
        if (this.listLayout instanceof GridLayoutManager) {
            GridLayoutManager grid = (GridLayoutManager) this.listLayout;
            grid.setSpanSizeLookup(
                    new GridLayoutManager.SpanSizeLookup() {
                        @Override
                        public int getSpanSize(int position) {
                            return PagedListFragment.this.listAdapter != null
                                            && position
                                                    == PagedListFragment.this.listAdapter.items
                                                            .size()
                                    ? grid.getSpanCount()
                                    : 1;
                        }
                    });
        }
        if (this.recyclerView != null) {
            this.recyclerView.setLayoutManager(this.listLayout);
            // Fading a row in draws it into a layer of its own, up to 100 ms of GPU time.
            this.recyclerView.setItemAnimator(null);
            if (this instanceof com.xx.blbl.ui.home.RecommendedVideosFragment
                    || this instanceof com.xx.blbl.ui.home.PopularVideosFragment) {
                this.recyclerView.setItemViewCacheSize(8);
                this.recyclerView.setHasFixedSize(true);
            }
            if (this.listLayout instanceof GridLayoutManager) CellPrefill.start(this.recyclerView);
            LongPress.onRows(this.recyclerView, this::confirmRemoval);
            this.recyclerView.addOnScrollListener(
                    new RecyclerView.OnScrollListener() {
                        @Override
                        public void onScrolled(RecyclerView recycler, int dx, int dy) {
                            LinearLayoutManager layout = PagedListFragment.this.listLayout;
                            if (layout == null) return;
                            PagedListFragment.this.visibleItemCount = layout.getItemCount();
                            int lastVisible = layout.findLastVisibleItemPosition();
                            if (PagedListFragment.this.loadingPage
                                    || PagedListFragment.this.visibleItemCount
                                            > lastVisible + PagedListFragment.this.prefetchDistance
                                    || !PagedListFragment.this.hasMorePages) return;
                            loadNextPage();
                        }
                    });
        }
        refresh();
    }

    /** Path and form fields that remove this item from the user's own list, or null if they can't. */
    protected String[] removalRequest(MODEL item) {
        return null;
    }

    @SuppressWarnings("unchecked")
    private boolean confirmRemoval(int position) {
        Object item = listAdapter == null ? null : listAdapter.itemAt(position);
        String[] request = item == null ? null : removalRequest((MODEL) item);
        if (request == null) return false;
        new AlertDialog.Builder(requireContext())
                .setTitle("从列表移除这一条？")
                .setNegativeButton("取消", null)
                .setPositiveButton("移除", (dialog, which) -> remove(item, request))
                .show();
        return true;
    }

    // shortcut: later pages shift by one, so the next page skips one item until a refresh;
    // reload the loaded pages here if people delete many in one go.
    private void remove(Object item, String[] request) {
        final View requestingView = screenView;
        AppController.network()
                .postForm(
                        request,
                        new NetResultCallback<BaseBaseResponse>() {
                            @Override
                            public void onResponse(BaseBaseResponse response) {
                                finish(ApiFailure.fromResponse(response));
                            }

                            @Override
                            public void onFailure(Throwable error) {
                                finish(error);
                            }

                            private void finish(Throwable error) {
                                runOnMain(
                                        () -> {
                                            if (!isAdded() || screenView != requestingView) return;
                                            if (error == null) dropItem(item);
                                            Toasts.makeText(
                                                            requireContext(),
                                                            error == null
                                                                    ? "已移除"
                                                                    : RequestMessages.error(
                                                                            requireContext(),
                                                                            error),
                                                            Toast.LENGTH_SHORT)
                                                    .show();
                                        });
                            }
                        });
    }

    private void dropItem(Object item) {
        int position = listAdapter == null ? -1 : listAdapter.items.indexOf(item);
        if (position < 0) return;
        ArrayList<Object> left = new ArrayList<>(listAdapter.items);
        left.remove(position);
        if (item instanceof VideoModel) listAdapter.replaceItems(left);
        else {
            listAdapter.items.remove(position);
            listAdapter.notifyItemRemoved(position);
        }
        cacheData(left);
        if (left.isEmpty()) showEmptyState();
        else RecyclerFocus.request(recyclerView, Math.min(position, left.size() - 1));
    }

    public abstract PagedListAdapter createAdapter();

    public int spanCount() {
        return 4;
    }

    public LinearLayoutManager createLayoutManager() {
        return new WrapContentGirdLayoutManager(requireContext(), spanCount()) {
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

    private void loadNextPage() {
        if (listAdapter != null) listAdapter.setLoadFailed(false);
        loadPage(++pageNumber);
    }

    /** DOWN on the last row: nothing scrolls there, so nothing else would load the page again. */
    protected final void retryFailedPage() {
        if (hasMorePages && !loadingPage && listAdapter != null && listAdapter.loadFailed())
            loadNextPage();
    }

    public final void showLoadFailed() {
        if (listAdapter != null) listAdapter.setLoadFailed(true);
    }

    public final void refresh() {
        if (deferHomeLoad() && !isResumed()) {
            refreshPending = true;
            return;
        }
        refreshPending = false;
        this.pageNumber = 1;
        if (listAdapter != null) listAdapter.setLoadFailed(false);
        loadPage(1);
    }

    public abstract void loadPage(int page);

    public final void scrollToTop() {
        if (this.recyclerView != null) this.recyclerView.scrollToPosition(0);
    }

    public final void returnToTopNavigation() {
        if (recyclerView == null || listLayout == null) return;
        recyclerView.stopScroll();
        com.xx.blbl.platform.RecyclerFocus.cancel(recyclerView);
        if (listAdapter != null) listAdapter.clearRememberedFocus();
        listLayout.scrollToPositionWithOffset(0, 0);
    }

    public final void setHasMore(boolean hasMore) {
        if (this.listAdapter != null) this.listAdapter.setHasLoadMoreRow(hasMore);
        this.hasMorePages = hasMore;
    }

    @Override
    public void releaseScreenView() {
        contentRequestGeneration++;
        refreshPending = false;
        super.releaseScreenView();
        if (this.listAdapter != null) {
            this.listAdapter.cancelPendingUpdates();
            this.listAdapter.lastFocusedItem = null;
            int count = this.listAdapter.items.size();
            this.listAdapter.items.clear();
            this.listAdapter.notifyItemRangeRemoved(0, count);
        }
        this.listAdapter = null;
        this.listLayout = null;
        this.recyclerView = null;
    }
}
