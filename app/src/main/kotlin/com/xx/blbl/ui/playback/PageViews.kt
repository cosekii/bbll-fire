package com.xx.blbl.ui.playback

import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.settings.ExtraSettings

/** What the player page shows around and over the player. */
internal class PageViews(root: View) {
    val related: View = root.findViewById(R.id.view_related)
    val relatedList: RecyclerView = root.findViewById(R.id.recyclerViewRelated)
    val closeRelated: View = root.findViewById(R.id.button_close_related)
    val next: View = root.findViewById(R.id.view_next)
    val nextTitle: TextView = root.findViewById(R.id.text_next)
    val nextCover: ImageView = root.findViewById(R.id.imageView_next)
    val debug: View = root.findViewById(R.id.view_debug)
    val debugText: TextView = root.findViewById(R.id.text_debug)
    val subtitle: TextView = root.findViewById(R.id.text_subtitle)
    val progress: ProgressBar = root.findViewById(R.id.bottom_progress_bar)
    val superChat: LinearLayout = root.findViewById(R.id.super_chat)
    private val clock: View = root.findViewById(R.id.text_clock)

    fun showClock(show: Boolean) {
        clock.isVisible = show || ExtraSettings.enabled(ExtraSettings.CLOCK)
        // Subtitles sit where the controls open.
        subtitle.translationY = if (show) -Look.px(300).toFloat() else 0f
    }
}
