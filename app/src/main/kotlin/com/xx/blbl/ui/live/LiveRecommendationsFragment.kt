package com.xx.blbl.ui.live

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveRoomItem
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.LiveListWrapper
import com.xx.blbl.ui.adapter.PagedListAdapter
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.showGrid
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult

private const val COLUMNS = 4
private val RELOADS = setOf("clickTab3", "clickLiveTopTab0", "keyMenuPress")

/** The rooms that Bilibili recommends, in lanes. */
class LiveRecommendationsFragment : BaseScreenFragment() {
    private val rows = Rows()

    override fun layoutResource() = R.layout.fragment_base_list

    override fun bindScreen(view: View) {
        view.findViewById<RecyclerView>(R.id.recyclerView).run {
            updatePadding(0, 0, 0)
            layoutManager = object : LinearLayoutManager(context) {
                /** From the top of the row, or its title stays outside on the way up. */
                override fun requestChildRectangleOnScreen(
                    parent: RecyclerView,
                    child: View,
                    rect: Rect,
                    immediate: Boolean,
                    focusedChildVisible: Boolean
                ): Boolean {
                    rect.top = 0
                    return super.requestChildRectangleOnScreen(
                        parent,
                        child,
                        rect,
                        immediate,
                        focusedChildVisible
                    )
                }
            }
            adapter = rows
            itemAnimator = null
        }
        reloadContent()
    }

    override fun reloadContent() {
        setLoading(true)
        AppController.network().getLiveList(
            ScreenResult.bind(
                this,
                { answer: BaseResponse<LiveListWrapper> ->
                    setLoading(false)
                    val lanes = answer.data ?: return@bind showEmptyState()
                    showContent()
                    rows.replaceItems(lanes.toRows(getString(R.string.hot_live)))
                },
                {
                    setLoading(false)
                    showNetworkError()
                }
            )
        )
    }

    override fun onMessageEvent(event: String) {
        if (event in RELOADS && !isHidden) reloadContent()
    }
}

/** A line of rooms; only the first one of a lane has a [title]. */
private class Row(val title: String?, val rooms: List<LiveRoomItem>)

/** One row per line of rooms: a lane as one row would create all its rooms at once. */
private fun LiveListWrapper.toRows(hotTitle: String): List<Row> {
    val lanes = room_list.orEmpty().map { it.module_info?.title to it.list.orEmpty() }
    val hot = recommend_room_list.orEmpty()
    // Bilibili puts the hot rooms at the start of the recommended lane as well.
    val below = lanes.flatMap { (_, rooms) -> rooms }.map { it.roomid }.toSet()
    val shown = if (hot.all { it.roomid in below }) lanes else listOf(hotTitle to hot) + lanes
    return shown.flatMap { (title, rooms) ->
        rooms.chunked(COLUMNS)
            .mapIndexed { line, part -> Row(title.takeIf { line == 0 }, part) }
    }
}

private class Rows : PagedListAdapter() {
    init {
        setHasLoadMoreRow(false)
    }

    override fun createItemHolder(parent: ViewGroup, viewType: Int) = RoomRow(parent)

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) =
        (holder as RoomRow).bind(items[position] as Row)
}

private class RoomRow(parent: ViewGroup) : Card<Row>(parent, R.layout.cell_lane_scrollable) {
    private val title: TextView = itemView.findViewById(R.id.top_title)
    private val cards = CardAdapter(::LiveRoomCard) { context, room, _ ->
        openRoom(context, room)
    }

    init {
        // Unlike a series lane, there is nothing to open.
        title.isFocusable = false
        title.isClickable = false
        itemView.findViewById<RecyclerView>(R.id.recyclerView).showGrid(COLUMNS, cards)
    }

    override fun bind(item: Row) {
        title.isVisible = item.title != null
        title.text = item.title
        cards.replaceItems(item.rooms)
    }
}
