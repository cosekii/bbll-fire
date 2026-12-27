package com.xx.blbl.ui.card

import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.xx.blbl.R
import com.xx.blbl.model.interaction.PostPage.Post
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader

/** A post with its first picture or, without one, with its text in that place. */
class PostCard(parent: ViewGroup) : Card<Post>(parent, R.layout.cell_post) {
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val words: TextView = itemView.findViewById(R.id.text_desc)
    private val owner: TextView = itemView.findViewById(R.id.textView_owner)
    private val count: TextView = itemView.findViewById(R.id.text_picture_count)

    override fun bind(item: Post) {
        val pictures = item.pictures()
        val text = item.text()
        words.isVisible = pictures.isEmpty()
        words.text = text
        title.text = item.title().ifEmpty { if (pictures.isEmpty()) "" else text }
        title.isVisible = title.text.isNotEmpty()
        owner.text = DisplayFormat.byline(item.author(), item.time())
        count.isVisible = pictures.size > 1
        count.text = count.context.getString(R.string.picture_count, pictures.size)
        val cover = itemView.findViewById<ImageView>(R.id.imageView)
        if (pictures.isEmpty()) {
            Glide.with(cover.context.applicationContext).clear(cover)
            cover.setImageDrawable(null)
        } else {
            ImageLoader.loadThumbnail(pictures[0], cover)
        }
    }
}
