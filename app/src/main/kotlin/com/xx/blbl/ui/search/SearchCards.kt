package com.xx.blbl.ui.search

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.text.parseAsHtml
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchItemModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.PosterCard
import com.xx.blbl.ui.card.showBadge
import com.xx.blbl.ui.card.showText
import com.xx.blbl.ui.user.showUser

/** Something to search for. An [icon] tells where it comes from. */
class Term(val keyword: String, val label: String?, val icon: Int = 0)

internal class TermsAdapter(layout: Int, choose: (String) -> Unit) :
    CardAdapter<Term>({ TermCard(it, layout) }, { _, term, _ -> choose(term.keyword) }) {
    init {
        setHasLoadMoreRow(false)
    }
}

private class TermCard(parent: ViewGroup, layout: Int) : Card<Term>(parent, layout) {
    /** Only the page of the top bar has icons. */
    private val icon: ImageView? = itemView.findViewById(R.id.image_icon)
    private val title: TextView = itemView.findViewById(R.id.text_title)

    override fun bind(item: Term) {
        title.text = item.label
        icon?.setImageResource(item.icon)
        icon?.isVisible = item.icon != 0
    }
}

/** Bilibili marks the words that match. */
private val SearchItemModel.plainTitle get() = title.orEmpty().parseAsHtml().toString()

/** A video or a live room. */
internal class FoundVideoCard(parent: ViewGroup) :
    Card<SearchItemModel>(parent, R.layout.cell_video) {
    override fun bind(item: SearchItemModel) {
        val cover = item.pic.orEmpty().ifEmpty { item.cover.orEmpty() }
        ImageLoader.loadThumbnail(cover, itemView.findViewById(R.id.imageView))
        text(R.id.textView).text = item.plainTitle
        text(R.id.textView_owner).text =
            DisplayFormat.byline(item.author.orEmpty().ifEmpty { item.uname }, item.pubdate)
        text(R.id.text_duration).showText(DisplayFormat.duration(item.duration))
        val views = if (item.play != 0L) item.play else item.online
        showCount(R.id.text_play_count, R.id.icon_play_count, views)
        showCount(R.id.text_danmaku_count, R.id.icon_danmaku, item.danmaku)
    }

    private fun text(id: Int): TextView = itemView.findViewById(id)

    private fun showCount(text: Int, icon: Int, count: Long) {
        text(text).showText(if (count == 0L) null else DisplayFormat.count(count))
        itemView.findViewById<View>(icon).isVisible = count != 0L
    }
}

internal class FoundSeriesCard(parent: ViewGroup) :
    PosterCard<SearchItemModel>(parent, R.layout.cell_movie) {
    override fun bind(item: SearchItemModel) {
        ImageLoader.loadPoster(item.cover.orEmpty(), poster)
        title.text = item.plainTitle
        line.text = item.desc
        val first = item.badges?.firstOrNull()
        badge.showBadge(first?.text, first)
    }
}

internal class FoundUserCard(parent: ViewGroup) :
    Card<SearchItemModel>(parent, R.layout.cell_user) {
    override fun bind(item: SearchItemModel) = itemView.showUser(item.upic, item.uname, item.usign)
}
