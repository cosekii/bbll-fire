package com.xx.blbl.ui.catalog

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodeProgressModel
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.playback.MediaHosts
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult

/** A series: what it is, its episodes, what belongs to it and its other seasons. */
class SeriesDetailFragment : BaseScreenFragment() {
    private val rows = SeriesDetailAdapter { list?.smoothScrollToPosition(0) }
    private var list: RecyclerView? = null

    override fun layoutResource() = R.layout.fragment_series_detail

    override fun bindScreen(view: View) {
        list = view.findViewById<RecyclerView>(R.id.recyclerView).apply {
            layoutManager = SeriesListLayout(context)
            adapter = rows
            itemAnimator = null
        }
        MediaHosts.connect()
        reloadContent()
    }

    override fun reloadContent() {
        setLoading(true)
        AppController.network().getVideoEpisodes(
            arguments?.getLong("seasonId"),
            arguments?.getLong("episodeId"),
            ScreenResult.bind(
                this,
                { answer: Base2Response<EpisodesDetailModel> ->
                    setLoading(false)
                    answer.result?.let {
                        rows.show(it)
                        showContent()
                    }
                },
                { error ->
                    setLoading(false)
                    showError(RequestMessages.error(requireContext(), error))
                }
            )
        )
    }

    /** "playEpisode|id|milliseconds|number", from the player. */
    override fun onMessageEvent(event: String) {
        val values = event.split('|')
        if (values.size != 4 || values[0] != "playEpisode") return
        val progress = EpisodeProgressModel().apply {
            last_ep_id = values[1].toLongOrNull() ?: return
            last_time = (values[2].toLongOrNull() ?: return) / 1000
            last_ep_index = values[3]
        }
        rows.showProgress(progress)
    }

    override fun releaseScreenView() {
        list?.adapter = null
        list = null
        super.releaseScreenView()
    }
}

/** Moves focus between the header buttons, the reverse button and the lanes without side jumps. */
private class SeriesListLayout(context: Context) :
    LinearLayoutManager(context, VERTICAL, false) {

    override fun onInterceptFocusSearch(focused: View, direction: Int): View? {
        val item = findContainingItemView(focused)
            ?: return super.onInterceptFocusSearch(focused, direction)
        val lane = item.findViewById<RecyclerView>(R.id.recyclerView)
        return when {
            lane == null -> headerFocus(item, focused, direction)

            focused.id == R.id.button_order && focused.isVisible ->
                orderFocus(lane, focused, direction)

            lane.findContainingItemView(focused) != null ->
                laneFocus(item, focused, direction)

            else -> super.onInterceptFocusSearch(focused, direction)
        }
    }

    private fun headerFocus(item: View, focused: View, direction: Int): View? {
        val buttons = listOf(
            item.findViewById<View>(R.id.button_continue_watch),
            item.findViewById<View>(R.id.button_follow_series)
        ).filter { it.isVisible }
        if (focused !in buttons) return super.onInterceptFocusSearch(focused, direction)
        val index = buttons.indexOf(focused)
        return when (direction) {
            View.FOCUS_LEFT -> buttons.getOrElse(index - 1) { focused }

            View.FOCUS_RIGHT -> buttons.getOrElse(index + 1) { focused }

            View.FOCUS_UP -> focused

            View.FOCUS_DOWN -> {
                val lane = findViewByPosition(1)?.findViewById<RecyclerView>(R.id.recyclerView)
                cardBelow(focused, if (lane == null) emptyList() else cards(lane)) ?: focused
            }

            else -> super.onInterceptFocusSearch(focused, direction)
        }
    }

    private fun orderFocus(lane: RecyclerView, order: View, direction: Int): View? =
        when (direction) {
            View.FOCUS_LEFT, View.FOCUS_RIGHT -> order

            View.FOCUS_UP -> {
                val header = findViewByPosition(0)
                val buttons = listOfNotNull(
                    header?.findViewById<View>(R.id.button_continue_watch),
                    header?.findViewById<View>(R.id.button_follow_series)
                ).filter { it.isVisible && frame(it).bottom <= frame(order).top }
                buttons.minByOrNull { distanceTo(it, order) }
                    ?: super.onInterceptFocusSearch(order, direction)
            }

            View.FOCUS_DOWN -> cardBelow(order, cards(lane)) ?: order

            else -> super.onInterceptFocusSearch(order, direction)
        }

    private fun laneFocus(item: View, focused: View, direction: Int): View? {
        if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) return focused
        if (direction != View.FOCUS_UP || getPosition(item) != 1) {
            return super.onInterceptFocusSearch(focused, direction)
        }
        val header = findViewByPosition(0)
        val candidates = listOfNotNull(
            header?.findViewById<View>(R.id.button_continue_watch),
            header?.findViewById<View>(R.id.button_follow_series),
            item.findViewById<View>(R.id.button_order)
        ).filter {
            it.isVisible && frame(it).bottom <= frame(focused).top &&
                it.getGlobalVisibleRect(Rect())
        }
        if (candidates.isEmpty()) return super.onInterceptFocusSearch(focused, direction)
        return candidates.minBy { distanceTo(it, focused) }
    }

    private fun cards(lane: RecyclerView): List<View> =
        (0 until lane.childCount).mapNotNull { lane.getChildAt(it) }
            .filter { it.isVisible && it.width > 0 }
            .sortedBy { lane.getChildAdapterPosition(it) }
}

private fun cardBelow(button: View, cards: List<View>): View? {
    val center = centerX(button)
    return cards.firstOrNull {
        val r = frame(it)
        center in r.left..r.right
    } ?: cards.firstOrNull()
}

private fun centerX(view: View): Int {
    val r = frame(view)
    return (r.left + r.right) / 2
}

private fun distanceTo(a: View, b: View): Int {
    val ra = frame(a)
    val rb = frame(b)
    val dx = (ra.left + ra.right) / 2 - (rb.left + rb.right) / 2
    val dy = (ra.top + ra.bottom) / 2 - (rb.top + rb.bottom) / 2
    return dx * dx + dy * dy
}

/** Layout bounds in window coordinates, ignoring the focus scale animation. */
private fun frame(view: View): Rect {
    var left = 0
    var top = 0
    var current: View? = view
    while (current != null) {
        left += current.left
        top += current.top
        val parent = current.parent as? View
        if (parent != null) {
            left -= parent.scrollX
            top -= parent.scrollY
        }
        current = parent
    }
    return Rect(left, top, left + view.width, top + view.height)
}
