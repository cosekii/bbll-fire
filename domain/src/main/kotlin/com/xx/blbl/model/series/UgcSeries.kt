package com.xx.blbl.model.series

import com.xx.blbl.model.video.VideoModel
import java.io.Serializable

class UgcSeriesModel : Serializable {
    var sections: List<UgcSectionModel>? = null
    var title: String? = ""
}

class UgcSectionModel : Serializable {
    var episodes: List<UgcEpisodeModel>? = null
    var title: String? = ""
}

class UgcEpisodeModel : Serializable {
    var aid: Long = 0
    var arc: VideoModel? = null
    var cid: Long = 0
    var bvid: String? = ""
    var title: String? = ""
}
