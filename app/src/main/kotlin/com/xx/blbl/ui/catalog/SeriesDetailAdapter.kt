package com.xx.blbl.ui.catalog

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodeProgressModel
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.SectionModel
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.VideoModelMapper
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.EpisodeCard
import com.xx.blbl.ui.card.ExtraCard
import com.xx.blbl.ui.card.Lane
import com.xx.blbl.ui.card.SeasonCard
import com.xx.blbl.ui.navigation.ScreenNavigator

private const val HEADER = 0
private const val EPISODES = 1
private const val EXTRAS = 2
private const val SEASONS = 3

class SeriesDetailAdapter(private val headerFocused: () -> Unit) :
    RecyclerView.Adapter<Card<*>>() {
    private class Row(val type: Int, val item: Any)

    private var detail: EpisodesDetailModel? = null
    private var rows = emptyList<Row>()

    fun show(detail: EpisodesDetailModel) {
        this.detail = detail
        notifyItemRangeRemoved(0, rows.size)
        rows = buildList {
            add(Row(HEADER, detail))
            if (!detail.episodes.isNullOrEmpty()) add(Row(EPISODES, detail))
            for (section in detail.section.orEmpty()) {
                if (!section.episodes.isNullOrEmpty()) add(Row(EXTRAS, section))
            }
            if (!detail.seasons.isNullOrEmpty()) add(Row(SEASONS, detail))
        }
        notifyItemRangeInserted(0, rows.size)
    }

    /** A trailer or clip leaves the place in the series as it was. */
    fun showProgress(progress: EpisodeProgressModel) {
        if (detail?.episodes.orEmpty().none { it.id == progress.last_ep_id }) return
        detail?.user_status?.progress = progress
        if (rows.isNotEmpty()) notifyItemChanged(0)
    }

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) = rows[position].type

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = when (viewType) {
        HEADER -> SeriesHeader(parent, headerFocused)
        EPISODES -> EpisodesLane(parent)
        EXTRAS -> ExtrasLane(parent)
        else -> SeasonsLane(parent)
    }

    @Suppress("UNCHECKED_CAST")
    override fun onBindViewHolder(holder: Card<*>, position: Int) =
        (holder as Card<Any>).bind(rows[position].item)
}

/** The episodes, the newest first until the user turns them round. */
private class EpisodesLane(parent: ViewGroup) : Lane<EpisodesDetailModel>(parent) {
    private val cards = CardAdapter(::EpisodeCard) { context, episode, _ ->
        ScreenNavigator.openVideo(context, VideoModelMapper.fromEpisode(episode), false)
    }

    init {
        show(cards)
        letReverse(cards)
        title.setText(R.string.episodes)
    }

    override fun bind(item: EpisodesDetailModel) {
        val episodes = item.episodes.orEmpty()
        val last = item.user_status?.progress?.last_ep_id
        cards.showInOrder(episodes, episodes.find { it.id == last })
    }
}

private class ExtrasLane(parent: ViewGroup) : Lane<SectionModel>(parent) {
    private val cards = CardAdapter(::ExtraCard) { context, extra, _ ->
        ScreenNavigator.openVideo(context, VideoModelMapper.fromEpisode(extra), false)
    }

    init {
        show(cards)
    }

    override fun bind(item: SectionModel) {
        title.text = item.title
        cards.showItems(item.episodes.orEmpty())
    }
}

private class SeasonsLane(parent: ViewGroup) : Lane<EpisodesDetailModel>(parent) {
    private var shownSeason = 0L
    private val cards = CardAdapter(::SeasonCard) { context, season, _ ->
        if (season.season_id == shownSeason) {
            UiSupport.toast(context, context.getString(R.string.series_already_open))
        } else {
            ScreenNavigator.openSeries(context, season.season_id, null, season.season_title)
        }
    }

    init {
        show(cards)
    }

    override fun bind(item: EpisodesDetailModel) {
        shownSeason = item.season_id
        title.text = itemView.context.getString(R.string.other_series_, item.title)
        cards.showItems(item.seasons.orEmpty())
    }
}
