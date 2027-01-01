package com.xx.blbl.ui.search

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchItemModel
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.search.SearchVideoLength
import com.xx.blbl.model.search.SearchVideoOrder
import com.xx.blbl.model.search.SearchVideoTime
import com.xx.blbl.model.search.SearchVideoZone
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.VideoModelMapper
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.openVideo
import com.xx.blbl.ui.card.playsList
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.view.FadingRecyclerView
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

/** Bilibili sends this many results at once. */
private const val FULL_PAGE = 42
private const val LOAD_AHEAD = 12

private val SearchType.columns get() = when (this) {
    SearchType.Video, SearchType.LiveRoom -> 4
    else -> 6
}

private fun SearchType.cards() = when (this) {
    SearchType.Video, SearchType.LiveRoom ->
        CardAdapter(::FoundVideoCard) { context, video, after ->
            val list = if (playsList()) after.map(VideoModelMapper::fromSearch) else emptyList()
            openVideo(context, VideoModelMapper.fromSearch(video), list)
        }

    SearchType.Animation, SearchType.FilmAndTv ->
        CardAdapter(::FoundSeriesCard) { context, series, _ ->
            ScreenNavigator.openSeries(context, series.pgc_season_id, null, series.title)
        }

    SearchType.User -> CardAdapter(::FoundUserCard) { context, user, _ ->
        ScreenNavigator.openUserSpace(
            context,
            user.mid.orEmpty(),
            user.uname.orEmpty(),
            user.upic.orEmpty()
        )
    }
}

/** The results of one search, with a page for every kind that it found. */
internal class ResultPages(
    private val isCurrent: (Int) -> Boolean = { true },
    private val showsResults: () -> Boolean = { true }
) : RecyclerView.Adapter<ResultPage>() {
    private var term = ""
    private var found = SearchAllResponseData()
    private var types = emptyList<SearchType>()

    /** Of the videos, which come first. */
    var order = SearchVideoOrder.TotalRank
        set(value) {
            field = value
            notifyItemChanged(0)
        }

    /** Of the videos too. */
    var length = SearchVideoLength.Any
        set(value) {
            field = value
            notifyItemChanged(0)
        }

    /** And of the videos, when they were published. */
    var time = SearchVideoTime.Any
        set(value) {
            field = value
            notifyItemChanged(0)
        }

    /** Chosen start and end seconds of a custom publish range, overriding time.days. */
    var range: Pair<Long, Long>? = null
        set(value) {
            field = value
            notifyItemChanged(0)
        }

    /** And of the videos, in one section. */
    var zone = SearchVideoZone.Any
        set(value) {
            field = value
            notifyItemChanged(0)
        }

    fun show(term: String, found: SearchAllResponseData) {
        this.term = term
        this.found = found
        val before = types.size
        types = emptyList()
        notifyItemRangeRemoved(0, before)
        val counts = found.pageinfo
        types = listOf(
            SearchType.Video to counts?.video,
            SearchType.Animation to counts?.media_bangumi,
            SearchType.FilmAndTv to counts?.media_ft,
            SearchType.LiveRoom to counts?.live_room
        ).filter { (_, count) -> count != null && count.numResults > 0 }.map { it.first } +
            // The combined search counts 0 users even when the user search finds hundreds.
            SearchType.User
        notifyItemRangeInserted(0, types.size)
    }

    fun title(position: Int) = when (types[position]) {
        SearchType.Video -> R.string.video
        SearchType.Animation -> R.string.animation
        SearchType.FilmAndTv -> R.string.film_and_television
        SearchType.LiveRoom -> R.string.live
        SearchType.User -> R.string.user
    }

    override fun getItemCount() = types.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ResultPage(parent, isCurrent, showsResults)

    override fun onBindViewHolder(holder: ResultPage, position: Int) {
        val type = types[position]
        val order = if (type == SearchType.Video) order else SearchVideoOrder.TotalRank
        val length = if (type == SearchType.Video) length else SearchVideoLength.Any
        val time = if (type == SearchType.Video) time else SearchVideoTime.Any
        val range = if (type == SearchType.Video) range else null
        val zone = if (type == SearchType.Video) zone else SearchVideoZone.Any
        val first = found.result.orEmpty().takeUnless {
            type == SearchType.LiveRoom || type == SearchType.User ||
                order != SearchVideoOrder.TotalRank || length != SearchVideoLength.Any ||
                time != SearchVideoTime.Any || range != null || zone != SearchVideoZone.Any
        }?.firstOrNull { it.result_type == type.value }?.data
        holder.show(type, term, order, length, time, range, zone, first.orEmpty())
    }
}

private class ResultGrid(context: Context, spanCount: Int) :
    WrapContentGirdLayoutManager(context, spanCount) {
    override fun onInterceptFocusSearch(focused: View, direction: Int): View? {
        if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) {
            val item = findContainingItemView(focused)
            if (item != null) {
                val position = getPosition(item)
                val span = spanSizeLookup.getSpanSize(position)
                val start = spanSizeLookup.getSpanIndex(position, spanCount)
                if (direction == View.FOCUS_LEFT && start == 0) return focused
                if (direction == View.FOCUS_RIGHT && start + span >= spanCount) return focused
            }
        }
        return super.onInterceptFocusSearch(focused, direction)
    }
}

/** The results of one kind, or why there are none. */
internal class ResultPage(
    parent: ViewGroup,
    private val isCurrent: (Int) -> Boolean = { true },
    private val showsResults: () -> Boolean = { true }
) : RecyclerView.ViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.view_search_results, parent, false)
) {
    private val context = itemView.context
    private val list: FadingRecyclerView = itemView.findViewById(R.id.recyclerView)
    private val status: TextView = itemView.findViewById(R.id.search_result_status)
    private lateinit var cards: CardAdapter<SearchItemModel>
    private lateinit var ask: (Int, NetResultCallback<BaseResponse<SearchResponseWrapper>>) -> Unit
    private var loadedPages = 0
    private var request = 0
    private var loading = false
    private var hasMore = true

    init {
        list.fadeBottom = true
        status.setOnClickListener { if (!loading) load(1) }
        list.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) = loadMore()
            }
        )
    }

    fun show(
        type: SearchType,
        term: String,
        order: SearchVideoOrder,
        length: SearchVideoLength,
        time: SearchVideoTime,
        range: Pair<Long, Long>?,
        zone: SearchVideoZone,
        first: List<SearchItemModel>
    ) {
        ask = { page, answer ->
            val api = AppController.network()
            if (range == null) {
                api.searchByTypeWbi(
                    type,
                    term,
                    page,
                    order.value,
                    length.value,
                    time.days,
                    zone.tid,
                    answer
                )
            } else {
                api.searchByTypeWbi(
                    type,
                    term,
                    page,
                    order.value,
                    length.value,
                    range.first,
                    range.second,
                    zone.tid,
                    answer
                )
            }
        }
        cards = type.cards()
        cards.setHasLoadMoreRow(false)
        val layout = ResultGrid(context, type.columns)
        layout.widenLoadMoreRow(cards)
        layout.downAtEnd = Runnable(::loadMore)
        list.layoutManager = layout
        list.adapter = cards
        cards.replaceItems(first)
        status.isVisible = false
        loadedPages = 0
        hasMore = true
        load(1)
        if (cards.items.isNotEmpty()) {
            // ViewPager2 clears the focus of its pages when it settles, after the pages lay out.
            list.post {
                if (focusUnplaced()) RecyclerFocus.request(list, 0)
            }
        }
    }

    /** True when the page on screen has not put focus on a tab, a filter or a card of its own. */
    private fun focusUnplaced(): Boolean {
        if (!isCurrent(bindingAdapterPosition) || !showsResults()) return false
        val focused = itemView.rootView.findFocus() ?: return true
        return focused.id == R.id.view_park || focused === list || status.hasFocus()
    }

    private fun loadMore() {
        val last = (list.layoutManager as LinearLayoutManager).findLastVisibleItemPosition()
        val near = cards.items.isNotEmpty() && last + LOAD_AHEAD >= cards.items.size
        if (near && hasMore && !loading) load(loadedPages + 1)
    }

    private fun load(page: Int) {
        val current = ++request
        loading = true
        cards.setLoadFailed(false)
        if (cards.items.isEmpty()) {
            showStatus(context.getString(R.string.search_result_loading), false)
        }
        ask(
            page,
            object : NetResultCallback<BaseResponse<SearchResponseWrapper>> {
                override fun onResponse(value: BaseResponse<SearchResponseWrapper>?) {
                    if (current != request) return
                    val error = ApiFailure.fromResponse(value)
                    if (error != null) return showFailure(error)
                    loading = false
                    showPage(page, value?.data)
                }

                override fun onFailure(error: Throwable?) {
                    if (current == request) showFailure(error)
                }
            }
        )
    }

    private fun showPage(page: Int, answer: SearchResponseWrapper?) {
        loadedPages = page
        val items = answer?.result.orEmpty()
        val pages = answer?.numPages ?: 0
        hasMore = items.isNotEmpty() && if (pages > 0) page < pages else items.size >= FULL_PAGE
        // The first results come again in another order; those on the screen stay where they are.
        val shown = cards.items.mapTo(HashSet()) { (it as SearchItemModel).key }
        cards.appendItems(items.filter { it.key !in shown })
        cards.setHasLoadMoreRow(hasMore)
        if (cards.items.isEmpty()) {
            return showStatus(context.getString(R.string.search_empty), true)
        }
        val focusHere = focusUnplaced()
        list.isFocusable = true
        status.isVisible = false
        if (focusHere) RecyclerFocus.request(list, 0)
    }

    private val SearchItemModel.key get() = listOf(aid, pgc_season_id, roomid, mid)

    private fun showFailure(error: Throwable?) {
        loading = false
        val message = RequestMessages.error(context, error)
        if (cards.items.isEmpty()) {
            showStatus(message, true)
        } else {
            cards.setLoadFailed(true)
            cards.setHasLoadMoreRow(true)
            Toasts.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showStatus(message: String, retry: Boolean) {
        status.text =
            if (retry) context.getString(R.string.search_result_retry, message) else message
        // While it tries again, the focus would fall to the first button of the window.
        status.isFocusable = retry || status.isFocused
        status.isEnabled = status.isFocusable
        list.isFocusable = false
        status.isVisible = true
        if (retry) {
            status.post {
                if (status.isVisible && focusUnplaced()) status.requestFocus()
            }
        }
    }
}
