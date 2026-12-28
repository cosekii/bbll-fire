package com.xx.blbl.model.video

import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.user.OwnerModel
import java.io.Serializable

class VideoModel : Serializable {
    var aid: Long = 0
    var bangumi: BangumiModel? = null
    var cid: Long = 0
    var duration: Long = 0
    var epid: Long = 0
    var id: Long = 0
    var owner: OwnerModel? = null
    var pages: ArrayList<VideoPvModel>? = null
    var progress: Long = 0
    var pub_time: Long = 0
    var pubdate: Long = 0
    var sid: Long = 0

    /** Everyone who made it, the [owner] too, when several people did. */
    var staff: ArrayList<OwnerModel>? = null
    var stat: VideoStatModel? = null
    var ugc_season: UgcSeriesModel? = null
    var title: String? = ""
    var bvid: String? = ""
    var pic: String? = ""
    var cover: String? = ""
    var desc: String? = ""
    var redirect_url: String? = ""

    fun ownerNames(): String? {
        val people = staff?.size ?: 0
        return if (people > 1) "${owner?.name} 等 $people 人" else owner?.name
    }
}

class VideoStatModel : Serializable {
    var coin: Long = 0
    var danmaku: Long = 0
    var favorite: Long = 0
    var like: Long = 0
    var view: Long = 0
}

class VideoPvModel : Serializable {
    var cid: Long = 0
    var page: Int = 0
    var part: String? = ""
    var first_frame: String? = ""
}

class BangumiModel : Serializable {
    var cover: String? = ""
    var long_title: String? = ""
}

class TagModel : Serializable {
    var tag_name: String? = ""
    var tag_type: String? = ""
}
