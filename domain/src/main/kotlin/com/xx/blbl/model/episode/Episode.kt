package com.xx.blbl.model.episode

import com.google.gson.annotations.SerializedName
import com.xx.blbl.model.series.BadgeInfoModel
import java.io.Serializable

class EpisodeModel : Serializable {
    @SerializedName("duration")
    var durationMs: Long = 0
    var aid: Long = 0
    var badge_info: BadgeInfoModel? = null
    var cid: Long = 0
    var id: Long = 0
    var pub_time: Long = 0
    var badge: String? = ""
    var bvid: String? = ""
    var cover: String? = ""
    var long_title: String? = ""
    var share_url: String? = ""
    var show_title: String? = null
    var title: String? = ""

    /** Number and title together. Uploads by users only have a title. */
    val fullTitle: String? get() = show_title ?: title
}

class EpisodeStatModel : Serializable {
    var danmakus: Long = 0
    var views: Long = 0
}

class NewEpisodeInfoModel : Serializable {
    var desc: String? = ""
}
