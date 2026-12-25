package com.xx.blbl.model.video.detail

import com.google.gson.annotations.SerializedName
import com.xx.blbl.model.video.TagModel
import com.xx.blbl.model.video.VideoModel
import java.io.Serializable

class VideoDetailModel : Serializable {
    @SerializedName("Related")
    var related: List<VideoModel>? = null

    @SerializedName("Tags")
    var tag: List<TagModel>? = null

    @SerializedName("View")
    var view: VideoModel? = null
}
