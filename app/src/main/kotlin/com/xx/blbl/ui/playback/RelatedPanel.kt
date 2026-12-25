package com.xx.blbl.ui.playback

import android.view.animation.AnimationUtils
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.RelatedVideosAdapter
import com.xx.blbl.ui.view.exoplayer.MyPlayerSettingView

/** The row of related videos that slides in over the player. */
internal class RelatedPanel(private val page: PlaybackFragment) {
    fun setUp(views: PageViews) {
        val context = page.requireContext()
        val adapter = RelatedVideosAdapter()
        page.relatedAdapter = adapter
        views.relatedList.layoutManager =
            GridLayoutManager(context, 1, RecyclerView.HORIZONTAL, false)
        views.relatedList.adapter = adapter
        views.closeRelated.background = MyPlayerSettingView.roundButton(context)
        views.closeRelated.setOnClickListener { show(false) }
        adapter.f10351b = ItemClickCallback { _, position ->
            val state = page.coordinator
            state.related?.getOrNull(position)?.let {
                state.leaveVideo()
                state.video = it
                state.loadVideoDetails()
                show(false)
            }
        }
    }

    fun show(show: Boolean) {
        val views = page.views
        if (!page.isOpen || views == null) return
        if (show && page.coordinator.related.isNullOrEmpty()) return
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
            view.appController.requestPlayPauseFocus()
        }
    }
}
