package com.xx.blbl.network.response

import com.google.gson.annotations.SerializedName
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.interaction.InteractionInfo
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.model.subtitle.SubtitleWrapper
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.channel.ChannelVideoModel
import java.io.Serializable

class RecommendListDataModel<T> {
    var item: ArrayList<T>? = null
}

class ListDataModel<T> {
    var list: ArrayList<T>? = null
}

class AllDynamicResponse : Serializable {
    var items: List<VideoModel>? = null
    var offset: Long = 0
}

class UserDynamicResponse : Serializable {
    var archives: List<VideoModel>? = null
}

class HistoryListResponse : Serializable {
    var list: ArrayList<HistoryVideoModel>? = null
}

class LaterWatchWrapper : Serializable {
    var list: List<VideoModel>? = null
}

class GetVideoByChannelWrapper : Serializable {
    var list: List<ChannelVideoModel>? = null
    var offset: String? = ""
    val has_more get() = true
}

class FavoriteFoldersWrapper : Serializable {
    var list: List<FavoriteFolderModel>? = null
}

class FavoriteFolderDetailWrapper : Serializable {
    var medias: List<HistoryVideoModel>? = null
}

class PlayerInfoDataWrapper : Serializable {
    @SerializedName("last_play_cid")
    @JvmField
    var lastPlayCid: Long = 0
    var interaction: InteractionInfo? = null
    var subtitle: SubtitleWrapper? = null
}

class SubtitleResponse : Serializable {
    var body: List<SubtitleModel>? = null
}
