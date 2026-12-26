package com.xx.blbl.ui.live

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveRoomItem
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.navigation.ScreenNavigator

/** A live room, with how many are watching. */
class LiveRoomCard(parent: ViewGroup) : Card<LiveRoomItem>(parent, R.layout.cell_video) {
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val avatar: View = itemView.findViewById(R.id.image_avatar)
    private val owner: TextView = itemView.findViewById(R.id.textView_owner)
    private val viewers: TextView = itemView.findViewById(R.id.text_play_count)

    init {
        for (unknown in listOf(R.id.icon_danmaku, R.id.text_danmaku_count, R.id.text_duration)) {
            itemView.findViewById<View>(unknown).isVisible = false
        }
        title.setLines(1)
    }

    override fun bind(item: LiveRoomItem) {
        ImageLoader.loadThumbnail(item.cover.orEmpty(), itemView.findViewById(R.id.imageView))
        title.text = item.title
        owner.text = item.uname
        owner.isVisible = !item.uname.isNullOrEmpty()
        avatar.isVisible = owner.isVisible
        viewers.text = DisplayFormat.count(item.online)
    }
}

internal fun openRoom(context: Context, room: LiveRoomItem) {
    val video = VideoModel().apply {
        aid = room.roomid
        title = room.title
        owner = OwnerModel().apply { name = room.uname }
        redirect_url = "https://live.bilibili.com/${room.roomid}"
    }
    ScreenNavigator.openVideo(context, video, false)
}
