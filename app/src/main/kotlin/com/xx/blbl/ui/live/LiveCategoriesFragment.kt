@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.live

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategory
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

/** The areas of one group. */
class LiveCategoriesFragment : BaseScreenFragment() {
    override fun layoutResource() = R.layout.fragment_base_list

    /** Scrim under the grid keeps area names off bright ambient covers and the wallpaper. */
    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        val colors = view.context.obtainStyledAttributes(intArrayOf(R.attr.tvSettingsScrim))
        val scrim = colors.getColor(0, 0)
        colors.recycle()
        view.background = scrim.toDrawable()
    }

    override fun bindScreen(view: View) {
        val group = arguments?.getSerializable("category") as? LiveAreaCategoryParent
        val cards = CardAdapter(::AreaCard) { context, area, _ ->
            ScreenNavigator.openLiveArea(context, area)
        }
        cards.setHasLoadMoreRow(false)
        view.findViewById<RecyclerView>(R.id.recyclerView).run {
            updatePaddingRelative(start = Look.px(80), end = Look.px(80))
            layoutManager = WrapContentGirdLayoutManager(context, 8)
            adapter = cards
            itemAnimator = null
            post { cards.showInParts(group?.list.orEmpty()) }
        }
    }
}

private class AreaCard(parent: ViewGroup) : Card<LiveAreaCategory>(parent, R.layout.cell_user) {
    private val picture: ImageView = itemView.findViewById(R.id.imageView)
    private val name: TextView = itemView.findViewById(R.id.textView)

    init {
        itemView.findViewById<View>(R.id.text_sub).isVisible = false
        // Covers sit 96 px from the screen edges (80 + 16) and 32 px apart, names get full width.
        itemView.updatePaddingRelative(start = 0, end = 0)
        itemView.findViewById<View>(R.id.cover).updateLayoutParams<MarginLayoutParams> {
            marginStart = Look.px(16)
            marginEnd = Look.px(16)
        }
    }

    override fun bind(item: LiveAreaCategory) {
        Glide.with(itemView.context.applicationContext).load(item.pic).into(picture)
        name.text = item.title.orEmpty().ifEmpty { item.name }
    }
}
