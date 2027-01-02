package com.xx.blbl.ui.card

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.model.series.BadgeInfoModel
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.model.series.timeline.SeriesTimeLineModel
import com.xx.blbl.platform.ImageLoader

/** A poster with a title, a line below it and a badge. */
abstract class PosterCard<T>(parent: ViewGroup, layout: Int) : Card<T>(parent, layout) {
    protected val poster: ImageView = itemView.findViewById(R.id.imageView)
    protected val title: TextView = itemView.findViewById(R.id.textView)
    protected val line: TextView = itemView.findViewById(R.id.text_sub)
    protected val badge: TextView = itemView.findViewById(R.id.text_badge)
}

/** A series of a lane or of the index. A [wide] one has a still instead of a poster. */
class SeriesCard(parent: ViewGroup, private val wide: Boolean = false) :
    PosterCard<LaneItemModel>(parent, R.layout.cell_movie) {
    init {
        if (wide) {
            val cover = itemView.findViewById<View>(R.id.cover)
            (cover.layoutParams as ConstraintLayout.LayoutParams).dimensionRatio = "h,16:9"
        }
    }

    override fun bind(item: LaneItemModel) {
        if (wide) {
            ImageLoader.loadThumbnail(item.cover.orEmpty(), poster)
        } else {
            ImageLoader.loadPoster(item.cover.orEmpty(), poster)
        }
        title.text = item.title
        line.showText(item.desc.orEmpty().ifEmpty { item.subTitle })
        badge.showBadge(item.badge_info?.text, item.badge_info)
    }
}

/** A season of a series, with how far it was watched. The default [layout] is for a lane. */
class SeasonCard(parent: ViewGroup, layout: Int = R.layout.cell_series) :
    PosterCard<SeriesModel>(parent, layout) {
    override fun bind(item: SeriesModel) {
        ImageLoader.loadPoster(item.cover.orEmpty(), poster)
        title.showText(item.title.orEmpty().ifEmpty { item.season_title })
        line.text = item.progress
        badge.showBadge(item.badge_info?.text, item.badge_info)
    }
}

/** An episode of the timeline, with the time it comes out. */
class TimelineCard(parent: ViewGroup) :
    PosterCard<SeriesTimeLineModel>(parent, R.layout.cell_movie) {
    override fun bind(item: SeriesTimeLineModel) {
        ImageLoader.loadPoster(item.cover.orEmpty(), poster)
        title.text = item.title
        line.text = item.delay_reason.orEmpty().ifEmpty {
            itemView.context.getString(R.string.pub_to_, item.pub_index)
        }
        val day = "一二三四五六日".getOrNull(item.dayOfWeek - 1)?.let { "周$it" }.orEmpty()
        val time = "$day ${item.pub_time}"
        badge.text = time
    }
}

internal fun TextView.showText(text: String?) {
    isVisible = !text.isNullOrEmpty()
    this.text = text
}

private val badgeTints = HashMap<Pair<String, Int>, ColorStateList?>()

/** Shows [text] in the colour of [badge]. */
internal fun TextView.showBadge(text: String?, badge: BadgeInfoModel?) {
    showText(text.takeIf { badge != null })
    val key = badge?.bg_color_night?.ifEmpty { null }?.let { it to currentTextColor }
    val tint = if (key == null) {
        null
    } else {
        if (!badgeTints.containsKey(key)) {
            badgeTints[key] = try {
                ColorStateList.valueOf(readableBadgeColor(key.first.toColorInt(), key.second))
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        badgeTints[key]
    }
    if (backgroundTintList !== tint) backgroundTintList = tint
}

/** Darkens [background] toward black until [text] on it reaches 4.5:1, keeping its hue. */
private fun readableBadgeColor(background: Int, text: Int): Int {
    var color = background
    while (ColorUtils.calculateContrast(text, color) < 4.5) {
        color = Color.rgb(
            (Color.red(color) * 0.9).toInt(),
            (Color.green(color) * 0.9).toInt(),
            (Color.blue(color) * 0.9).toInt()
        )
    }
    return color
}
