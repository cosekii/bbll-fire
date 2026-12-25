@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.live

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategory
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

/** The areas of one group. */
class LiveCategoriesFragment : BaseScreenFragment() {
    override fun layoutResource() = R.layout.fragment_base_list

    override fun bindScreen(view: View) {
        val group = arguments?.getSerializable("category") as? LiveAreaCategoryParent
        val cards = CardAdapter(::AreaCard) { context, area, _ ->
            ScreenNavigator.openLiveArea(context, area)
        }
        cards.setHasLoadMoreRow(false)
        view.findViewById<RecyclerView>(R.id.recyclerView).run {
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
    }

    override fun bind(item: LiveAreaCategory) {
        Glide.with(itemView.context.applicationContext).load(item.pic).into(picture)
        name.text = item.title.orEmpty().ifEmpty { item.name }
    }
}
