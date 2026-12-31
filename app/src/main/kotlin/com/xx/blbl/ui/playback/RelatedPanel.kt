package com.xx.blbl.ui.playback

import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.laneVideoCard
import com.xx.blbl.ui.view.exoplayer.MyPlayerSettingView

/** The row of related videos that slides in over the player. */
internal class RelatedPanel(private val page: PlaybackFragment) {
    private var origin: View? = null

    fun setUp(views: PageViews) {
        val context = page.requireContext()
        val adapter = CardAdapter(::darkCard) { _, video, _ ->
            val state = page.coordinator
            state.leaveVideo()
            state.video = video
            state.loadVideoDetails()
            show(false, restoreFocus = false)
        }
        adapter.setHasLoadMoreRow(false)
        page.relatedAdapter = adapter
        views.relatedList.layoutManager =
            GridLayoutManager(context, 1, RecyclerView.HORIZONTAL, false)
        views.relatedList.adapter = adapter
        views.closeRelated.background = MyPlayerSettingView.roundButton(context)
        views.closeRelated.setOnClickListener { show(false) }
    }

    fun show(show: Boolean, restoreFocus: Boolean = true) {
        val views = page.views
        if (!page.isOpen || views == null) return
        if (show && page.coordinator.related.isNullOrEmpty()) return
        if (show && !views.related.isVisible) origin = page.playerView?.rootView?.findFocus()
        views.related.isVisible = show
        val animation = if (show) R.anim.slide_up else R.anim.slide_down
        views.related.startAnimation(
            AnimationUtils.loadAnimation(page.requireContext(), animation)
        )
        val view = page.playerView ?: return
        if (show) {
            // The list covers the control bar, which would show through it.
            view.hideController()
            RecyclerFocus.request(views.relatedList, 0)
        } else {
            view.showController()
            val from = origin
            val back = restoreFocus && from?.isShown == true && from.requestFocus()
            if (!back) view.appController.requestPlayPauseFocus()
            origin = null
        }
    }
}

/** A card for the dark player, whatever the theme. */
private fun darkCard(parent: ViewGroup) = laneVideoCard(parent).apply {
    val quiet = ContextCompat.getColor(parent.context, R.color.subTextColor)
    itemView.findViewById<TextView>(R.id.textView)
        .setTextColor(ContextCompat.getColor(parent.context, R.color.textColor))
    itemView.findViewById<TextView>(R.id.textView_owner).setTextColor(quiet)
    itemView.findViewById<ImageView>(R.id.image_avatar).setColorFilter(quiet)
}
