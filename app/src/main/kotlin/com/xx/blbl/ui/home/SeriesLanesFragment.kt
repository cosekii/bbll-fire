package com.xx.blbl.ui.home

import android.view.View
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.model.lane.LaneInfoModel
import com.xx.blbl.model.series.timeline.TimeLineADayModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetLaneWrapper
import com.xx.blbl.network.response.GetTimeLineWrapper
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenResult

private const val POSTER_PAGE = 30
private const val ANIME = 1
private const val CINEMA = 2

/** Lanes of anime, or of films and shows. */
class SeriesLanesFragment : PagedListFragment<LaneInfoModel>() {
    private val type get() = arguments?.getInt("type") ?: ANIME
    private val lanes get() = listAdapter as? SeriesLanesAdapter
    private var cursor = 0L

    /** The lanes on the screen are those of the last time. */
    private var saved = false

    /** By season, for the lane of followed series. */
    private val posters = mutableMapOf<Long, String>()

    override fun cacheKey() = "laneCacheList$type"

    override fun createAdapter() = SeriesLanesAdapter()

    override fun createLayoutManager() = object : LinearLayoutManager(requireContext()) {
        override fun onFocusSearchFailed(
            focused: View,
            direction: Int,
            recycler: RecyclerView.Recycler,
            state: RecyclerView.State
        ): View? {
            if (direction == View.FOCUS_DOWN) retryFailedPage()
            return super.onFocusSearchFailed(focused, direction, recycler, state)
        }
    }

    /** The lanes bring the page margin themselves, so that they scroll to the screen edge. */
    override fun bindScreen(view: View) {
        super.bindScreen(view)
        recyclerView?.updatePadding(left = 0, top = 0, right = 0)
    }

    override fun renderCachedData(value: Any) {
        if (value !is List<*> || !lanes?.items.isNullOrEmpty()) return
        val cached = value.filterIsInstance<LaneInfoModel>()
        for (series in cached.followed()) posters[series.season_id] = series.cover.orEmpty()
        super.renderCachedData(cached.toRows())
        saved = true
    }

    override fun loadPage(page: Int) {
        if (page == 1) cursor = 0
        load(page, {
            AppController.network().getLane(type, if (page == 1) 0 else 1, cursor, it)
        }) { answer: GetLaneWrapper? ->
            if (answer != null) cursor = answer.next_cursor
            if (type == ANIME && page == 1) loadTimeline()
            showLanes(page, answer?.modules.orEmpty(), answer?.has_next == 1)
        }
    }

    private fun showLanes(page: Int, modules: List<LaneInfoModel>, more: Boolean) {
        val adapter = lanes ?: return
        val sent = modules.filter { !it.items.isNullOrEmpty() }
        val found = if (page == 1) sent else withoutRepeats(sent)
        when {
            modules.isEmpty() -> if (page == 1 && adapter.items.isEmpty()) showEmptyState()

            page == 1 -> {
                showContent()
                usePosters(found)
                val list = recyclerView?.takeIf { saved }
                saved = false
                if (list == null) {
                    adapter.replaceItems(found.toRows())
                } else {
                    adapter.replaceRows(found.toRows(), list)
                }
                cacheData(ArrayList(found))
                loadPosters(found, 1, found.followed().map { it.season_id })
            }

            else -> addLanes(found)
        }
        setHasMore(more && found.isNotEmpty())
    }

    /** Bilibili mixes the feed anew for each page, and starts over once all of it was sent. */
    private fun withoutRepeats(found: List<LaneInfoModel>): List<LaneInfoModel> {
        val rows = lanes?.rows.orEmpty()
        val start = rows.indexOfLast { !it.title.isNullOrEmpty() }
        val next = found.firstOrNull()
        if (start < 0 || next?.title != rows[start].title) return found
        val shown = rows.drop(start).flatMap { it.items.orEmpty() }.map { it.season_id }.toSet()
        next?.items = next.items?.filter { it.season_id !in shown }
        return found.filter { !it.items.isNullOrEmpty() }
    }

    /** A page after the first mostly brings more of the last lane, which goes on without a gap. */
    private fun addLanes(found: List<LaneInfoModel>) {
        val adapter = lanes ?: return
        val last = adapter.rows.lastOrNull()
        val heading = adapter.rows.lastOrNull { !it.title.isNullOrEmpty() }?.title
        val next = found.firstOrNull()
        if (last != null && next?.title == heading && next?.style == last.style) {
            val cards = next?.items.orEmpty()
            val filling = cards.take(last.columns - last.items.orEmpty().size)
            if (filling.isNotEmpty()) {
                last.items = last.items.orEmpty() + filling
                val position = adapter.rows.lastIndex
                val row = recyclerView?.findViewHolderForAdapterPosition(position) as? SeriesRow
                if (row != null) row.cardsAdded(filling) else adapter.notifyItemChanged(position)
            }
            next?.title = ""
            next?.items = cards.drop(filling.size)
        }
        adapter.appendItems(found.toRows())
    }

    private fun List<LaneInfoModel>.followed() =
        filter { it.style == "follow" }.flatMap { it.items.orEmpty() }

    /** False when no cover changed. */
    private fun usePosters(lanes: List<LaneInfoModel>): Boolean {
        val outdated = lanes.followed().filter { series ->
            val poster = posters[series.season_id]
            !poster.isNullOrEmpty() && poster != series.cover
        }
        for (series in outdated) series.cover = posters[series.season_id]
        return outdated.isNotEmpty()
    }

    /** The lane itself only has landscape stills; the user's list of followed series has posters. */
    private fun loadPosters(lanes: List<LaneInfoModel>, page: Int, wanted: List<Long>) {
        if (wanted.isEmpty() || page > 5) return
        val answered = ScreenResult.Action<BaseResponse<MyFollowingResponseWrapper>> { answer ->
            val followed = answer.data?.list ?: return@Action
            for (series in followed) posters[series.season_id] = series.cover.orEmpty()
            if (usePosters(lanes)) {
                redrawFollowed()
                cacheData(ArrayList(lanes))
            }
            val missing = wanted - followed.map { it.season_id }.toSet()
            if (followed.size == POSTER_PAGE) loadPosters(lanes, page + 1, missing)
        }
        AppController.network().getMyFollowingSeries(
            type,
            page,
            POSTER_PAGE,
            AppController.state().userId,
            ScreenResult.bind(this, answered) {}
        )
    }

    private fun redrawFollowed() {
        val adapter = lanes ?: return
        adapter.rows.forEachIndexed { position, row ->
            if (row.style != "follow") return@forEachIndexed
            val shown = recyclerView?.findViewHolderForAdapterPosition(position) as? SeriesRow
            if (shown != null) shown.coversChanged() else adapter.notifyItemChanged(position)
        }
    }

    private fun loadTimeline() = AppController.network().getSeriesTimeLine(
        ScreenResult.bind(
            this,
            { answer: GetTimeLineWrapper -> showTimeline(answer.result.orEmpty()) },
            {}
        )
    )

    private fun showTimeline(days: List<TimeLineADayModel>) {
        val adapter = lanes ?: return
        if (days.size < 10 || adapter.items.isEmpty()) return
        for (day in days) {
            for (episode in day.episodes.orEmpty()) {
                episode.dayOfWeek = day.day_of_week
            }
        }
        val today = days.indexOfLast { it.is_today == 1 }.let { if (it < 0) 6 else it }
        val recent = days.subList(maxOf(0, today - 3), today + 1).asReversed()
        val lately = TimeLineADayModel().apply {
            episodes = recent.flatMap { it.episodes.orEmpty() }
        }
        // Below all rows of the first lane.
        val rows = adapter.rows
        val next = rows.drop(1).indexOfFirst { !it.title.isNullOrEmpty() }
        val position = if (next < 0) rows.size else next + 1
        rows.add(position, LaneInfoModel().apply { timelineDay = listOf(lately) + days })
        adapter.notifyItemInserted(position)
    }

    override fun onMessageEvent(event: String) {
        val asked = when (event) {
            "clickTab0", "signIn" -> true

            // Also sent on each start without an account.
            "signOut" -> lanes?.rows.orEmpty().followed().isNotEmpty()

            "clickTopTab2" -> type == ANIME

            "clickTopTab3" -> type == CINEMA

            else -> false
        }
        if (asked && !isHidden) refresh()
    }
}
