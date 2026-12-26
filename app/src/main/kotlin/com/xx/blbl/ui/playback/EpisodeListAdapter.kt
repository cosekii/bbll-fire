package com.xx.blbl.ui.playback

import android.text.TextUtils.TruncateAt
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.video.VideoPvModel

/** The episodes of a series, or the numbered parts of a video or videos of a collection. */
internal class EpisodeListAdapter(
    private val entries: List<*>,
    private var current: Int,
    private val choose: (Any) -> Unit
) : RecyclerView.Adapter<EpisodeListAdapter.Row>() {
    inner class Row(view: View) : RecyclerView.ViewHolder(view) {
        val icon: View = view.findViewById(R.id.icon_playing)
        val number: TextView = view.findViewById(R.id.text_number)
        val title: TextView = view.findViewById(R.id.text_title)
        val button: View = view.findViewById(R.id.click_view)

        init {
            button.setOnClickListener {
                val position = bindingAdapterPosition
                val entry = entries.getOrNull(position) ?: return@setOnClickListener
                choose(entry)
                val old = current
                current = position
                notifyItemChanged(old)
                notifyItemChanged(position)
            }
            button.setOnFocusChangeListener { _, focused ->
                // Deselect first: a TextView stops its marquee only while it is in marquee mode.
                title.isSelected = focused
                title.ellipsize = if (focused) TruncateAt.MARQUEE else TruncateAt.END
            }
        }
    }

    override fun getItemCount() = entries.size

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Row(
        LayoutInflater.from(parent.context).inflate(R.layout.cell_episode_list, parent, false)
    )

    override fun onBindViewHolder(row: Row, position: Int) {
        val playing = position == current
        row.icon.isVisible = playing
        // Its own view, so that the number stays while a long title scrolls.
        val numbered = entries.size > 1 && entries[position] !is EpisodeModel
        row.number.text = if (numbered) "${position + 1}、" else ""
        row.title.text = title(entries[position])
        row.button.isSelected = playing
    }

    private fun title(entry: Any?) = when (entry) {
        is VideoPvModel -> entry.part

        is UgcEpisodeModel -> entry.title

        is EpisodeModel ->
            if (entry.badge.isNullOrEmpty()) {
                entry.fullTitle
            } else {
                "(${entry.badge})${entry.fullTitle}"
            }

        else -> null
    }
}
