package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.View
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.ImageLoader

/** The cover, title and description of the running video. */
class VideoInfoDialog(context: Context, video: VideoModel) :
    PanelDialog(context, R.layout.dialog_video_info) {
    init {
        ImageLoader.loadThumbnail(video.pic.orEmpty(), part(R.id.imageView))
        part<TextView>(R.id.text_title).text = video.title
        part<TextView>(R.id.text_description).text = video.desc
        part<View>(R.id.button_close).setOnClickListener { dismiss() }
    }
}
