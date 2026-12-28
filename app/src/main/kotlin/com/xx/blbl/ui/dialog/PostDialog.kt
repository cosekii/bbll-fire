package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.interaction.PostPage.Post
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.ui.navigation.ScreenNavigator

/** The text of a post, and the way to its pictures and comments. */
class PostDialog(context: Context, post: Post) : PanelDialog(context, R.layout.dialog_video_info) {
    init {
        val pictures = post.pictures()
        val video = post.forwardedVideo()
        val cover = post.cover()
        part<View>(R.id.imageView).isVisible = cover != null
        cover?.let { ImageLoader.loadThumbnail(it, part(R.id.imageView)) }
        val byline = DisplayFormat.byline(post.author(), post.time())
        val title = post.title()
        part<TextView>(R.id.text_title).text = title.ifEmpty { byline }
        part<TextView>(R.id.text_description).text =
            if (title.isEmpty()) post.text() else "$byline\n\n${post.text()}"
        part<View>(R.id.button_close).setOnClickListener { dismiss() }
        part<TextView>(R.id.button_comments).run {
            val about = post.basic
            val id = about?.comment_id_str?.toLongOrNull()
            isVisible = id != null
            if (id != null) {
                setOnClickListener { CommentsPanel(context, id, about.comment_type).show() }
            }
        }
        part<TextView>(R.id.button_pictures).run {
            isVisible = pictures.isNotEmpty() || video != null
            if (video == null) {
                text = context.getString(R.string.see_pictures, pictures.size)
                setOnClickListener { PictureViewer(context, pictures).show() }
            } else {
                setText(R.string.play)
                setOnClickListener {
                    dismiss()
                    ScreenNavigator.openVideo(context, video, true)
                }
            }
        }
        // A long text keeps the focus, so that DOWN scrolls it.
        part<View>(R.id.scrollView).run {
            post {
                if (canScrollVertically(1)) return@post
                listOf(R.id.button_pictures, R.id.button_comments, R.id.button_close)
                    .map<Int, View>(::part).first { it.isVisible }
                    .requestFocus()
            }
        }
    }
}
