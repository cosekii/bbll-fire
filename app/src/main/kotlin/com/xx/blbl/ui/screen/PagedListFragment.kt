package com.xx.blbl.ui.screen

import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.LongPress
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.ui.adapter.CellPrefill
import com.xx.blbl.ui.adapter.PagedListAdapter
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.card.offerActions
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.home.RecommendedVideosFragment
import com.xx.blbl.ui.home.SeriesLanesFragment
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

/** So many pages in a row may bring nothing that shows. A blocked word can be in every title. */
private const val HIDDEN_PAGES = 5

/** The next page is asked for this many items before the end. */
private const val PREFETCH = 12

/** While moving down: a DOWN key held passes up to 18 rows of four a second. */
private const val MOVING_PREFETCH = 36

/** A list that loads page after page, and drops a row on a long press where the page allows it. */
abstract class PagedListFragment<MODEL> : BaseScreenFragment() {
    var recyclerView: RecyclerView? = null

    var listLayout: LinearLayoutManager? = null

    var listAdapter: PagedListAdapter? = null

    var loadingPage = false

    /** The page asked for last; 0 when only DOWN on the last row may ask for the first one. */
    var pageNumber = 1
    private var hasMorePages = true

    /** Rows removed since the last page. The server moves later ones up into pages already here. */
    private var removed = 0
    private var pageSize = 1

    /** How many pages were asked for again because of that. */
    private var repeated = 0

    /** The number of the page for a server that counts pages. */
    protected val serverPage get() = pageNumber - repeated

    private var hiddenPages = 0
    private var requestGeneration = 0
    private var listEpoch = applicationState().accountEpoch
    private var refreshPending = false
    private var firstPageMissing = false
    private var answered = false

    abstract fun createAdapter(): PagedListAdapter

    abstract fun loadPage(page: Int)

    open fun spanCount() = 4

    open fun createLayoutManager(): LinearLayoutManager =
        WrapContentGirdLayoutManager(requireContext(), spanCount())

    /** Path and form fields that remove [item] from the user's own list, or null if they can't. */
    protected open fun removalRequest(item: MODEL): Array<String>? = null

    /** Follow event this list drops unfollowed rows for, or null if it is not a follow list. */
    protected open fun followChangeEvent(): String? = null

    /** False when this page shows someone else's list or only fans. */
    protected open fun followChangeApplies() = true

    /** Id of a row for [followChangeEvent]. */
    protected open fun followRowId(item: MODEL): Any? = null

    /** Id read from the second part of the event, or null to ignore the event. */
    protected open fun followEventId(part: String): Any? = part.takeIf { it.isNotEmpty() }

    /** The [items] that may show. */
    protected open fun wanted(items: List<MODEL>) = items

    /** For a list that is not the user's own. False when there is nothing to ask. */
    protected open fun askOnLongPress(item: MODEL) = offerActions(requireContext(), item)

    /** Tells an item from the others in its list, also when the server sends it again. */
    protected open fun itemKey(item: MODEL): Any? = removalRequest(item)?.toList()

    protected fun beginPageRequest(page: Int): Int {
        if (page == 1) requestGeneration++
        return requestGeneration
    }

    protected fun isCurrentPageRequest(token: Int) = token == requestGeneration

    /** Asks for a page, and drops the answer when the list was loaded anew in the meantime. */
    protected fun <T : Any> load(
        page: Int,
        request: (NetResultCallback<BaseResponse<T>>) -> Unit,
        failed: (Throwable?) -> Unit = {},
        show: (T?) -> Unit
    ) {
        val token = beginPageRequest(page)
        if (page == 1) loadCachedData()
        loadingPage = true

        fun ifCurrent(action: () -> Unit) {
            if (!isCurrentPageRequest(token)) return
            loadingPage = false
            setLoading(false)
            action()
        }
        val shown = ScreenResult.Action<BaseResponse<T>> { ifCurrent { show(it.data) } }
        val missed = ScreenResult.Action<Throwable?> { error ->
            ifCurrent {
                pageNumber = maxOf(1, page - 1)
                if (page == 1) firstPageFailed()
                failed(error)
            }
        }
        request(ScreenResult.bind(this, shown, missed))
    }

    /** Shows what a page brought; [more] tells whether another one may follow. */
    protected fun showItems(page: Int, items: List<MODEL>?, more: Boolean) {
        val adapter = listAdapter ?: return
        val all = items.orEmpty()
        val found = wanted(all)
        if (page == 1) hiddenPages = 0
        hiddenPages = if (found.isEmpty() && all.isNotEmpty()) hiddenPages + 1 else 0
        if (page > 1) {
            adapter.appendItems(if (repeated > 0) newOnes(found, adapter.items) else found)
        } else {
            val chosen = if (answered) null else focusedKey(adapter)
            answered = true
            removed = 0
            repeated = 0
            pageSize = maxOf(1, all.size)
            adapter.replaceItems(found)
            val position = if (chosen == null) -1 else found.indexOfFirst { itemKey(it) == chosen }
            if (position >= 0) recyclerView?.let { RecyclerFocus.request(it, position) }
            if (found.isEmpty()) showEmptyState() else cacheData(ArrayList(found))
        }
        if (found.isNotEmpty()) showContent()
        setHasMore(more && hiddenPages < HIDDEN_PAGES)
        // Too little may show to scroll, and scrolling asks for the next page.
        val fewer = repeated > 0 || found.size < all.size
        if (fewer) recyclerView?.post { listLayout?.let { loadAhead(it) } }
    }

    /** Of the card that the user went to in the saved list. [VideosAdapter] follows it itself. */
    @Suppress("UNCHECKED_CAST")
    private fun focusedKey(adapter: PagedListAdapter): Any? {
        if (adapter is VideosAdapter) return null
        val position = recyclerView?.run { focusedChild?.let(::getChildAdapterPosition) }
        return position?.let(adapter::itemAt)?.let { itemKey(it as MODEL) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun newOnes(found: List<MODEL>, shown: List<Any?>): List<MODEL> {
        val known = shown.mapNotNull { itemKey(it as MODEL) }.toSet()
        return found.filter { itemKey(it) !in known }
    }

    /** After the user blocked something. */
    @Suppress("UNCHECKED_CAST")
    protected fun dropUnwanted() {
        val adapter = listAdapter ?: return
        val left = wanted(adapter.items as List<MODEL>)
        if (left.size == adapter.items.size) return
        adapter.replaceItems(left)
        if (left.isEmpty()) showEmptyState()
        recyclerView?.post { listLayout?.let { loadAhead(it) } }
    }

    /** A slow disk must not replace the answer of the server. */
    override fun renderCachedData(value: Any) {
        val adapter = listAdapter ?: return
        if (value !is List<*> || adapter.items.isNotEmpty() || answered) return
        @Suppress("UNCHECKED_CAST")
        adapter.replaceItems(wanted(value as List<MODEL>))
    }

    override fun layoutResource() = R.layout.fragment_base_list

    override fun reloadContent() = refresh()

    /** Drops the rows, paging state and requests of an account that is no longer in use. */
    private fun accountChanged(): Boolean {
        val epoch = applicationState().accountEpoch
        if (epoch == listEpoch) return false
        listEpoch = epoch
        requestGeneration++
        loadingPage = false
        answered = false
        firstPageMissing = false
        pageNumber = 1
        pendingFollows.clear()
        listAdapter?.replaceItems(emptyList())
        return true
    }

    override fun screenResumed() {
        super.screenResumed()
        if (accountChanged() || refreshPending) refresh()
        if (!isHidden) applyFollows(returning = false)
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (!hidden && accountChanged()) refresh()
        if (!hidden && applyFollows(returning = true)) return
        if (!hidden) listAdapter?.restoreFocus()
    }

    /** The latest follow state per row id while this page cannot show it yet. */
    private val pendingFollows = mutableMapOf<Any, Boolean>()

    override fun onMessageEvent(event: String) {
        val name = followChangeEvent() ?: return
        val parts = event.split('|')
        if (parts.size != 3 || parts[0] != name || !followChangeApplies()) return
        val id = followEventId(parts[1]) ?: return
        val followed = when (parts[2]) {
            "1" -> true
            "0" -> false
            else -> return
        }
        pendingFollows[id] = followed
        if (!isHidden && isResumed) applyFollows(returning = false)
    }

    /** Drops the unfollowed rows on return, or reloads once when a new row is not listed yet. */
    @Suppress("UNCHECKED_CAST")
    private fun applyFollows(returning: Boolean): Boolean {
        if (pendingFollows.isEmpty()) return false
        val changes = HashMap(pendingFollows)
        pendingFollows.clear()
        val adapter = listAdapter ?: return false
        val listed = adapter.items.mapNotNull { it as? MODEL }
        if (changes.any { (id, followed) -> followed && listed.none { followRowId(it) == id } }) {
            refresh()
            return false
        }
        val gone = listed.filter { changes[followRowId(it)] == false }
        if (gone.isEmpty()) return false
        val list = recyclerView
        val root = generateSequence<Fragment>(this) { it.parentFragment }.last().view
        val anchor =
            if (returning) root?.getTag(R.id.container) as? View else list?.focusedChild
        val oldPos =
            anchor?.let { list?.findContainingViewHolder(it)?.bindingAdapterPosition } ?: -1
        gone.forEach(::dropItem)
        if (oldPos >= 0) {
            if (returning) root?.setTag(R.id.container, null)
            adapter.lastFocusedItem = null
            list?.let { RecyclerFocus.request(it, minOf(oldPos, adapter.items.lastIndex)) }
        }
        return true
    }

    override fun bindScreen(view: View) {
        val adapter = createAdapter()
        listAdapter = adapter
        val layout = createLayoutManager()
        listLayout = layout
        if (layout is WrapContentGirdLayoutManager) {
            layout.widenLoadMoreRow(adapter)
            layout.downAtEnd = Runnable { retryFailedPage() }
        }
        recyclerView = view.findViewById<RecyclerView>(R.id.recyclerView).also { list ->
            // The bare list has no focus highlight; it can take focus once it has cards.
            list.isFocusable = false
            adapter.registerAdapterDataObserver(
                object : RecyclerView.AdapterDataObserver() {
                    override fun onChanged() = sync()

                    override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = sync()

                    override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = sync()

                    private fun sync() {
                        list.isFocusable = adapter.items.isNotEmpty()
                    }
                }
            )
            list.adapter = adapter
            list.layoutManager = layout
            // Fading a row in draws it into a layer of its own, up to 100 ms of GPU time.
            list.itemAnimator = null
            if (this is RecommendedVideosFragment || this is PopularVideosFragment) {
                list.setItemViewCacheSize(8)
                list.setHasFixedSize(true)
            }
            if (layout is GridLayoutManager) CellPrefill.start(list)
            LongPress.onRows(list, ::longPressed)
            list.addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recycler: RecyclerView, dx: Int, dy: Int) =
                        loadAhead(layout, movingDown = dy > 0)
                }
            )
        }
        refresh()
    }

    private fun loadAhead(layout: LinearLayoutManager, movingDown: Boolean = false) {
        if (refreshPending) return // The first page comes first.
        // A server that refuses pages should not be asked for one at every row.
        val calm = !movingDown || listAdapter?.loadFailed() == true
        val ahead = if (calm) PREFETCH else MOVING_PREFETCH
        val nearEnd = layout.itemCount <= layout.findLastVisibleItemPosition() + ahead
        if (nearEnd && hasMorePages && !loadingPage && pageNumber != 0) loadNextPage()
    }

    private fun longPressed(position: Int): Boolean {
        val item = listAdapter?.itemAt(position) ?: return false

        @Suppress("UNCHECKED_CAST")
        val request = removalRequest(item as MODEL) ?: return askOnLongPress(item)
        AlertDialog.Builder(requireContext())
            .setTitle("从列表移除这一条？")
            .setNegativeButton("取消", null)
            .setPositiveButton("移除") { _, _ -> remove(item, request) }
            .show()
        return true
    }

    // shortcut: a page that is on its way while the server removes a row may skip one item until
    // a refresh; ask for that page again if people run into it.
    private fun remove(item: Any, request: Array<String>) {
        val asking = screenView
        AppController.network().postForm(
            request,
            object : NetResultCallback<BaseBaseResponse> {
                override fun onResponse(value: BaseBaseResponse?) =
                    finish(ApiFailure.fromResponse(value))

                override fun onFailure(error: Throwable?) = finish(error)

                private fun finish(error: Throwable?) = runOnMain {
                    if (!isAdded || screenView !== asking) return@runOnMain
                    if (error == null) dropItem(item)
                    val context = requireContext()
                    val text = error?.let { RequestMessages.error(context, it) } ?: "已移除"
                    Toasts.makeText(context, text, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    protected fun dropItem(item: Any) {
        val adapter = listAdapter ?: return
        val position = adapter.items.indexOf(item)
        if (position < 0) return
        // By now the user may have moved on.
        val focused = recyclerView?.run { focusedChild?.let(::getChildAdapterPosition) }
        removed++
        val left = ArrayList<Any?>(adapter.items).apply { removeAt(position) }
        if (item is VideoModel) {
            adapter.replaceItems(left)
        } else {
            adapter.items.removeAt(position)
            adapter.notifyItemRemoved(position)
        }
        cacheData(left)
        if (left.isEmpty()) {
            showEmptyState()
        } else if (focused == position) {
            recyclerView?.let { RecyclerFocus.request(it, minOf(position, left.size - 1)) }
        }
    }

    private fun loadNextPage() {
        listAdapter?.setLoadFailed(false)
        pageNumber++
        if (removed > 0 && pageNumber > 1) repeated += (removed + pageSize - 1) / pageSize
        removed = 0
        loadPage(pageNumber)
    }

    /** DOWN on the last row: nothing scrolls there, so nothing else would load the page again. */
    protected fun retryFailedPage() {
        if (hasMorePages && !loadingPage && listAdapter?.loadFailed() == true) loadNextPage()
    }

    fun showLoadFailed() {
        listAdapter?.setLoadFailed(true)
    }

    /**
     * Keeps what the cache already shows. DOWN on the last row asks for the first page again;
     * scrolling does not, or a server that limits requests would get one for every row.
     */
    protected fun firstPageFailed() {
        if (listAdapter?.items.isNullOrEmpty()) {
            firstPageMissing = true
            showNetworkError()
        } else {
            pageNumber = 0
            setHasMore(true)
        }
    }

    /** Offline, the request can fail before the cache has been read. */
    override fun cachedDataRendered() {
        if (!firstPageMissing || listAdapter?.items.isNullOrEmpty()) return
        firstPageMissing = false
        showContent()
        firstPageFailed()
        showLoadFailed()
    }

    fun refresh() {
        accountChanged()
        val onHome = this is RecommendedVideosFragment || this is PopularVideosFragment ||
            this is SeriesLanesFragment
        // The home pages beside the one on screen wait until they are opened.
        refreshPending = onHome && !isResumed
        if (refreshPending) return
        firstPageMissing = false
        pageNumber = 1
        listAdapter?.setLoadFailed(false)
        loadPage(1)
    }

    fun refreshFromTop() {
        listAdapter?.resetPositionOnNextUpdate()
        refresh()
    }

    fun scrollToTop() {
        recyclerView?.scrollToPosition(0)
    }

    fun returnToTopNavigation() {
        val list = recyclerView ?: return
        list.stopScroll()
        RecyclerFocus.cancel(list)
        listAdapter?.clearRememberedFocus()
        listLayout?.scrollToPositionWithOffset(0, 0)
    }

    fun setHasMore(hasMore: Boolean) {
        listAdapter?.setHasLoadMoreRow(hasMore)
        hasMorePages = hasMore
    }

    override fun releaseScreenView() {
        requestGeneration++
        refreshPending = false
        answered = false
        super.releaseScreenView()
        listAdapter?.run {
            cancelPendingUpdates()
            lastFocusedItem = null
            val count = items.size
            items.clear()
            notifyItemRangeRemoved(0, count)
        }
        listAdapter = null
        listLayout = null
        recyclerView = null
    }
}
