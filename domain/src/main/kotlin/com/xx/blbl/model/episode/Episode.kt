package com.xx.blbl.model.episode

import com.google.gson.annotations.SerializedName
import com.xx.blbl.model.series.BadgeInfoModel
import java.io.Serializable

class EpisodeModel : Serializable {
    @SerializedName("duration")
    @JvmField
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
    var title: String? = ""
}

class EpisodeStatModel : Serializable {
    var danmakus: Long = 0
    var views: Long = 0
}

class NewEpisodeInfoModel : Serializable {
    var desc: String? = ""
}
