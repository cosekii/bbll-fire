package com.xx.blbl.model.subtitle

import java.io.Serializable

class SubtitleWrapper : Serializable {
    var subtitles: List<SubtitleInfoModel>? = null
}

class SubtitleInfoModel : Serializable {
    var id: String? = ""
    var lan_doc: String? = ""
    var lan: String? = ""
    var subtitle_url: String? = ""

    /** Shown below this one. */
    var second: SubtitleInfoModel? = null
}

class SubtitleModel : Serializable {
    var content: String? = ""
    var from: Double = 0.0
    var to: Double = 0.0
}
