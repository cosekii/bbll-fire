package com.xx.blbl.ui.home

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.lane.LaneInfoModel
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.model.series.SeriesTypeEnum
import com.xx.blbl.model.series.timeline.SeriesTimeLineModel
import com.xx.blbl.model.series.timeline.TimeLineADayModel
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.adapter.PagedListAdapter
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.SeriesCard
import com.xx.blbl.ui.card.TimelineCard
import com.xx.blbl.ui.card.showGrid
import com.xx.blbl.ui.navigation.ScreenNavigator

private const val TIMELINE = 1
private const val WIDE = 2

private val indexType = Regex("index_type=(\\d+)")
private val chineseArea = Regex("area=1,6,7(&|$)")

private val days = listOf(
    R.id.button_radio_0,
    R.id.button_radio_1,
    R.id.button_radio_2,
    R.id.button_radio_3,
    R.id.button_radio_4,
    R.id.button_radio_5,
    R.id.button_radio_6,
    R.id.button_radio_7
)

/** "猜你喜欢" comes with landscape stills, which lose their sides on a poster card. */
private val LaneInfoModel.isWide get() = style == "double_feed"
internal val LaneInfoModel.columns get() = if (isWide) 4 else 6

/** One row per line of cards: a lane as one row would create all its cards at once. */
internal fun List<LaneInfoModel>.toRows() = flatMap { lane ->
    lane.items.orEmpty().chunked(lane.columns).mapIndexed { index, cards ->
        LaneInfoModel().apply {
            title = if (index == 0) lane.title else ""
            headers = lane.headers.takeIf { index == 0 }
            style = lane.style
            items = cards
        }
    }
}

class SeriesLanesAdapter : PagedListAdapter() {
    @Suppress("UNCHECKED_CAST")
    val rows get() = items as MutableList<LaneInfoModel>

    /** The row and the series that get the focus once that row is on the screen. */
    private var chosen: Pair<LaneInfoModel, Long>? = null

    /** Shows new lanes. The focus stays with its series, best in the same row. */
    fun replaceRows(next: List<LaneInfoModel>, list: RecyclerView) {
        val position = list.focusedChild?.let(list::getChildAdapterPosition) ?: -1
        val row = list.findViewHolderForAdapterPosition(position) as? SeriesRow
        val series = row?.focusedSeries()
        replaceItems(next)

        fun has(row: LaneInfoModel) = row.items.orEmpty().any { it.season_id == series }
        val kept = next.getOrNull(position)?.takeIf(::has) ?: next.firstOrNull(::has)
        if (series == null || kept == null) return
        RecyclerFocus.cancel(list)
        chosen = kept to series
        list.scrollToPosition(next.indexOf(kept))
    }

    override fun getItemViewType(position: Int): Int {
        val row = rows.getOrNull(position)
        return when {
            row?.timelineDay != null -> TIMELINE
            row?.isWide == true -> WIDE
            else -> super.getItemViewType(position)
        }
    }

    override fun createItemHolder(parent: ViewGroup, viewType: Int) =
        if (viewType == TIMELINE) Timeline(parent) else SeriesRow(parent, viewType == WIDE)

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is Timeline -> holder.bind(rows[position])

            is SeriesRow -> {
                holder.bind(rows[position])
                chosen?.takeIf { it.first === rows[position] }?.let {
                    chosen = null
                    holder.focus(it.second)
                }
            }
        }
    }
}

/** One line of cards. The heading leads to the index of its kind, if the lane names one. */
class SeriesRow(parent: ViewGroup, wide: Boolean) :
    Card<LaneInfoModel>(parent, R.layout.cell_lane_scrollable) {
    private val title: TextView = itemView.findViewById(R.id.top_title)
    private val more: View = itemView.findViewById(R.id.button_more)
    private val list: RecyclerView = itemView.findViewById(R.id.recyclerView)
    private var type: Int? = null
    private val cards = CardAdapter({ SeriesCard(it, wide) }) { context, series, _ ->
        ScreenNavigator.openSeries(context, series.season_id, null, series.title)
    }

    init {
        list.showGrid(if (wide) 4 else 6, cards)
        for (heading in listOf(title, more)) {
            heading.setOnClickListener { view ->
                type?.let { ScreenNavigator.openSeriesIndex(view.context, it) }
            }
        }
    }

    override fun bind(item: LaneInfoModel) {
        title.text = item.title
        title.isVisible = !item.title.isNullOrEmpty()
        type = item.indexType()
        more.isVisible = type != null
        // A heading that opens nothing is not a stop for the remote.
        title.isFocusable = type != null
        val next = item.items.orEmpty()
        // Same cards: redraw them in place, because replacing them all would lose the focus.
        if (cards.items == next) {
            cards.notifyItemRangeChanged(0, next.size)
        } else {
            cards.replaceItems(next)
        }
    }

    fun focusedSeries() = list.focusedChild?.let(list::getChildAdapterPosition)
        ?.let(cards::itemAt)?.let { (it as LaneItemModel).season_id }

    fun focus(series: Long) = RecyclerFocus.request(
        list,
        cards.items.indexOfFirst { (it as LaneItemModel).season_id == series }
    )

    /** Redraws the cards in place, because a rebound row would lose the focus. */
    fun coversChanged() = cards.notifyItemRangeChanged(0, cards.itemCount, "cover")

    /** Fills up the line, also without a rebound. */
    fun cardsAdded(more: List<LaneItemModel>) = cards.appendItems(more)

    private fun LaneInfoModel.indexType(): Int? {
        val url = headers?.firstOrNull()?.url.orEmpty()
        val type = indexType.find(url)?.run { groupValues[1].toIntOrNull() }
        val chinese = type == SeriesTypeEnum.Anime.type && chineseArea.containsMatchIn(url)
        return if (chinese) SeriesTypeEnum.ChinaAnime.type else type
    }
}

/** What came out in the last days, or on one day of the week. */
private class Timeline(parent: ViewGroup) :
    Card<LaneInfoModel>(parent, R.layout.cell_lane_series_time_line) {
    private val list: RecyclerView = itemView.findViewById(R.id.recyclerView)
    private val empty: ImageView = itemView.findViewById(R.id.image_empty)
    private val choice: RadioGroup = itemView.findViewById(R.id.radio_group)
    private val cards = CardAdapter(::TimelineCard) { context, episode, _ ->
        episode.run { ScreenNavigator.openSeries(context, season_id, episode_id, title) }
    }
    private var timeline = emptyList<TimeLineADayModel>()

    init {
        list.showGrid(6, cards)
        choice.setOnCheckedChangeListener { _, _ -> showDay() }
    }

    override fun bind(item: LaneInfoModel) {
        timeline = item.timelineDay.orEmpty()
        showDay()
    }

    private fun showDay() {
        val chosen = days.indexOf(choice.checkedRadioButtonId)
        val day = if (chosen == 0) timeline.firstOrNull() else weekday(chosen)
        val episodes = (day ?: return).episodes.orEmpty()
        empty.isVisible = episodes.isEmpty()
        list.isVisible = episodes.isNotEmpty()
        cards.showInParts(episodes)
    }

    /** The day of this week, which for the days after today has yet to come. */
    private fun weekday(number: Int): TimeLineADayModel? {
        val today = timeline.indexOfLast { it.is_today == 1 }.let { if (it < 0) 7 else it }
        val search = if (timeline[today].day_of_week > number) {
            today downTo 1
        } else {
            today..timeline.lastIndex
        }
        return search.firstOrNull { timeline[it].day_of_week == number }?.let(timeline::get)
    }
}
