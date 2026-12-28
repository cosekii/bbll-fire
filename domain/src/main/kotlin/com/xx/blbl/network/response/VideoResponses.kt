package com.xx.blbl.network.response

import com.google.gson.annotations.SerializedName
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.interaction.InteractionInfo
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.model.subtitle.SubtitleWrapper
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import java.io.Serializable

class RecommendListDataModel<T> {
    var item: ArrayList<T>? = null
}

/** A list of videos that the editors pick each week. */
class WeekModel {
    var number = 0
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
    var page: PageCount? = null
}

class PageCount : Serializable {
    var count = 0
}

class HistoryListResponse : Serializable {
    var list: ArrayList<HistoryVideoModel>? = null

    /** Only a search tells. */
    var has_more = false
}

class LaterWatchWrapper : Serializable {
    var list: List<VideoModel>? = null
}

class FavoriteFoldersWrapper : Serializable {
    var list: List<FavoriteFolderModel>? = null
}

class FavoriteFolderDetailWrapper : Serializable {
    var medias: List<HistoryVideoModel>? = null
}

class PlayerInfoDataWrapper : Serializable {
    @SerializedName("last_play_cid")
    var lastPlayCid: Long = 0
    var interaction: InteractionInfo? = null
    var subtitle: SubtitleWrapper? = null

    @SerializedName("view_points")
    var chapters: List<ChapterModel>? = null
}

class ChapterModel : Serializable {
    /** In seconds. */
    var from: Long = 0
    var content: String? = null
}

class SubtitleResponse : Serializable {
    var body: List<SubtitleModel>? = null
}
