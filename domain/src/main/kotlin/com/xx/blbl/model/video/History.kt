package com.xx.blbl.model.video

import com.xx.blbl.model.favorite.FolderStatModel
import java.io.Serializable

class HistoryVideoModel : Serializable {
    /** Favourites only: the resource and its kind, 2 being a video. */
    @JvmField
    var id: Long = 0

    @JvmField
    var type: Int = 0
    var cnt_info: FolderStatModel? = null
    var covers: ArrayList<String>? = null
    var duration: Long = 0
    var fav_time: Long = 0
    var history: HistoryModel? = null
    var kid: Long = 0
    var progress: Long = 0
    var view_at: Long = 0
    var title: String? = ""
    var bvid: String? = ""
    var cover: String? = ""
    var uri: String? = ""
    var author_name: String? = ""
    var author_face: String? = ""
    var author_mid: String? = ""
    var badge: String? = ""
}

class HistoryModel : Serializable {
    var cid: Long = 0
    var epid: Long = 0
    var oid: Long = 0
    var bvid: String? = ""
    var business: String? = ""
}
