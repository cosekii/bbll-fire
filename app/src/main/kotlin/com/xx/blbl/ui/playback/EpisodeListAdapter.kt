package com.xx.blbl.ui.playback

import android.text.TextUtils.TruncateAt
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.video.VideoPvModel
import kotlin.math.ceil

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
                // Marquee only starts on a single-line layout; rest wraps to two lines.
                title.isSelected = false
                title.isSingleLine = focused
                if (!focused) title.maxLines = 2
                title.ellipsize = if (focused) TruncateAt.MARQUEE else TruncateAt.END
                title.isSelected = focused
            }
        }
    }

    override fun getItemCount() = entries.size

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Row(
        LayoutInflater.from(parent.context).inflate(R.layout.cell_episode_list, parent, false)
    )

    /** Every number takes the width of the longest, so that the titles line up. */
    private val longest = List(entries.size, ::number).maxOfOrNull(String::length) ?: 0

    override fun onBindViewHolder(row: Row, position: Int) {
        val playing = position == current
        row.icon.visibility = if (playing) View.VISIBLE else View.INVISIBLE
        val text = row.number
        text.minWidth = if (longest == 0) {
            0
        } else {
            val widest = "0".repeat(longest - 1) + "、"
            text.paddingStart + ceil(text.paint.measureText(widest)).toInt()
        }
        text.text = number(position)
        row.title.text = title(entries[position])
        row.button.isSelected = playing
    }

    private fun number(position: Int): String {
        val entry = entries[position]
        return when {
            entry is EpisodeModel -> if (entry.isNumbered()) "${entry.title}、" else ""
            entries.size > 1 -> "${position + 1}、"
            else -> ""
        }
    }

    private fun title(entry: Any?): CharSequence? = when (entry) {
        is VideoPvModel -> entry.part

        is UgcEpisodeModel -> entry.title

        is EpisodeModel -> {
            val name = if (entry.isNumbered()) entry.long_title else entry.fullTitle
            if (entry.badge.isNullOrEmpty()) name else "(${entry.badge})$name"
        }

        else -> null
    }

    /** Extras split one sentence across title and long_title; only a number is a number. */
    private fun EpisodeModel.isNumbered(): Boolean {
        val number = title.orEmpty()
        return number.isNotEmpty() && number.all(Char::isDigit) && !long_title.isNullOrEmpty()
    }
}
