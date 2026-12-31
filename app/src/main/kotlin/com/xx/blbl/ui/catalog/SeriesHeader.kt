package com.xx.blbl.ui.catalog

import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.CheckUserSeriesResult
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.FollowSeriesResult
import com.xx.blbl.model.series.SeriesTypeEnum
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.TvMotion
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.VideoModelMapper
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.ScreenEvents

private const val PLAIN_THEME = 3
const val FOLLOW_SERIES_CHANGED = "seriesFollowChanged"

/** What a series is, and the buttons that play and follow it. */
class SeriesHeader(parent: ViewGroup, focused: () -> Unit) :
    Card<EpisodesDetailModel>(parent, R.layout.cell_series_head) {
    private val context = itemView.context
    private val watched: TextView = itemView.findViewById(R.id.text_watch_info)
    private val description: TextView = itemView.findViewById(R.id.text_description)
    private val play: Button = itemView.findViewById(R.id.button_continue_watch)
    private val follow: Button = itemView.findViewById(R.id.button_follow_series)
    private var detail = EpisodesDetailModel()
    private var episode: EpisodeModel? = null
    private var progressMs = 0L
    private var followed = false
    private var busy = false
    private var expanded = false

    init {
        play.setOnClickListener {
            episode?.let {
                ScreenNavigator.resumeVideo(context, VideoModelMapper.fromEpisode(it), progressMs)
            }
        }
        follow.setOnClickListener { toggleFollow() }
        description.setOnClickListener {
            if (!description.isFocusable) return@setOnClickListener
            expanded = !expanded
            showDescription()
        }
        description.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) focused() }
        description.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            syncDescriptionFocus()
        }
        for (button in listOf(play, follow)) {
            button.onFocusChangeListener = View.OnFocusChangeListener { view, hasFocus ->
                TvMotion.focus(view, hasFocus)
                if (hasFocus) focused()
            }
            if (button.isFocused) TvMotion.focus(button, true)
        }
    }

    override fun bind(item: EpisodesDetailModel) {
        detail = item
        ImageLoader.loadPoster(item.cover.orEmpty(), itemView.findViewById(R.id.image_cover))
        val backdrop: ImageView = itemView.findViewById(R.id.image_top)
        backdrop.isVisible = Look.prefs(context).getInt("theme", 1) != PLAIN_THEME
        if (backdrop.isVisible) {
            Glide.with(context.applicationContext).load(item.square_cover).into(backdrop)
        }
        itemView.findViewById<TextView>(R.id.text_title).text = item.season_title
        itemView.findViewById<TextView>(R.id.text_subtitle).text = item.facts()
        description.text = item.evaluate
        description.isFocusable = false
        expanded = false
        showDescription()
        showProgress()
        checkFollowed()
    }

    private fun showDescription() {
        description.maxLines = if (expanded) Int.MAX_VALUE else 2
        description.ellipsize = if (expanded) null else TextUtils.TruncateAt.END
    }

    private fun syncDescriptionFocus() {
        val layout = description.layout ?: return
        if (layout.width <= 0) return
        val canFocus = !description.text.isNullOrBlank() && ellipsizedInTwoLines(layout)
        if (!canFocus && expanded) {
            expanded = false
            showDescription()
        }
        if (description.isFocusable != canFocus) description.isFocusable = canFocus
    }

    private fun EpisodesDetailModel.facts() = listOfNotNull(
        new_ep?.desc?.ifEmpty { null },
        rating?.score?.let { "${it}分" },
        stat?.let { "${DisplayFormat.count(it.views)}次观看" },
        stat?.let { "${DisplayFormat.count(it.danmakus)}条弹幕" }
    ).joinToString(" · ")

    private fun showProgress() {
        val episodes = detail.episodes.orEmpty()
        val progress = detail.user_status?.progress
        // The last one watched can be a trailer, which this list leaves out.
        val last = progress?.let { episodes.find { episode -> episode.id == it.last_ep_id } }
        val finished = last != null && progress.last_time < 0
        val next = if (finished) episodes.getOrNull(episodes.indexOf(last) + 1) else null
        episode = next ?: last ?: episodes.firstOrNull()
        watched.isVisible = last != null
        play.setText(if (last == null) R.string.start_watch else R.string.continue_watch)
        progressMs = 0
        if (last != null) {
            val seconds = progress.last_time
            progressMs = seconds.coerceAtLeast(0) * 1000
            val time = if (finished) {
                context.getString(R.string.watched)
            } else {
                "%02d:%02d".format(seconds / 60, seconds % 60)
            }
            watched.text = context.getString(R.string.last_watch_, progress.last_ep_index, time)
        }
    }

    private fun checkFollowed() {
        busy = true
        AppController.network().checkSeriesUserState(
            detail.season_id,
            null,
            answer({}) { result: CheckUserSeriesResult -> showFollowed(result.follow == 1) }
        )
    }

    private fun toggleFollow() {
        if (busy) return
        if (!AppController.state().signedIn) {
            UiSupport.toast(context, context.getString(R.string.need_sign_in))
            return
        }
        busy = true
        val follows = !followed
        val season = detail.season_id
        val answer = answer(
            { UiSupport.toast(context, RequestMessages.error(context, it)) }
        ) { result: FollowSeriesResult ->
            if (follows == (result.status != 0)) {
                showFollowed(follows)
                ScreenEvents.post("$FOLLOW_SERIES_CHANGED|$season|${if (follows) 1 else 0}")
            }
            UiSupport.toast(context, result.toast)
        }
        if (follows) {
            AppController.network().followSeries(season, answer)
        } else {
            AppController.network().cancelFollowSeries(season, answer)
        }
    }

    private fun <T : Any> answer(failed: (Throwable?) -> Unit, shown: (T) -> Unit) =
        object : NetResultCallback<Base2Response<T>> {
            override fun onResponse(value: Base2Response<T>?) {
                busy = false
                val refusal = ApiFailure.fromResponse(value)
                if (refusal == null) value?.result?.let(shown) else failed(refusal)
            }

            override fun onFailure(error: Throwable?) {
                busy = false
                failed(error)
            }
        }

    private fun showFollowed(followed: Boolean) {
        this.followed = followed
        val anime = detail.type == SeriesTypeEnum.Anime.type
        follow.setBackgroundResource(
            if (followed) R.drawable.button_common_2 else R.drawable.button_common
        )
        follow.setText(
            when {
                followed && anime -> R.string.followed_animation
                followed -> R.string.followed_series
                anime -> R.string.follow_animation
                else -> R.string.follow_series
            }
        )
    }
}

internal fun ellipsizedInTwoLines(layout: android.text.Layout): Boolean {
    val lines = minOf(layout.lineCount, 2)
    return layout.lineCount > 2 || (0 until lines).any { layout.getEllipsisCount(it) > 0 }
}
