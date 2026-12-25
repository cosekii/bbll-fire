package com.xx.blbl.model.video.channel

import java.io.Serializable

class ChannelVideoModel : Serializable {
    var danmaku: Long = 0
    var author_id: String? = ""
    var author_name: String? = ""
    var bvid: String? = ""
    var cover: String? = ""
    var duration: String? = ""
    var name: String? = ""
    var view_count: String? = ""
}
