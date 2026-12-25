package com.xx.blbl.platform

import androidx.core.text.HtmlCompat
import com.xx.blbl.model.search.SearchItemModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel

/** Turns the entries of other lists into videos. */
object VideoModelMapper {
    private fun owner(id: String?, name: String?, face: String?) = OwnerModel().also {
        it.mid = id
        it.name = name
        it.face = face
    }

    @JvmStatic
    fun fromHistory(entry: HistoryVideoModel) = VideoModel().apply {
        bvid = entry.bvid
        entry.history?.let {
            epid = it.epid
            cid = it.cid
            aid = it.oid
            bvid = it.bvid
        }
        pic = entry.cover
        redirect_url = entry.uri
        title = entry.title
        owner = owner(entry.author_mid, entry.author_name, entry.author_face)
        progress = entry.progress * 1000L
    }

    @JvmStatic
    fun fromHistoryList(entries: List<HistoryVideoModel>) = ArrayList(entries.map(::fromHistory))

    @JvmStatic
    fun fromSearch(item: SearchItemModel): VideoModel {
        // The adapter reads these again.
        if (item.roomid != 0L) {
            item.arcurl = "https://live.bilibili.com/${item.roomid}"
            item.aid = item.roomid
            item.author = item.uname
        }
        return VideoModel().apply {
            bvid = item.bvid
            aid = item.aid
            pic = "https:" + item.pic
            redirect_url = item.arcurl
            title = HtmlCompat.fromHtml(item.title, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            owner = owner(item.mid, item.author, item.upic)
        }
    }
}
