package com.xx.blbl.network.response

import com.xx.blbl.model.video.VideoModel
import java.io.Serializable

/** Videos that a user put together. Bilibili has two kinds: seasons (合集) and series (列表). */
class CollectionModel : Serializable {
    var mid: Long = 0

    /** 0 for a series. */
    var season_id: Long = 0

    /** 0 for a season. */
    var series_id: Long = 0
    var total: Int = 0
    var name: String? = ""
    var cover: String? = ""
}

class CollectionWrapper : Serializable {
    var meta: CollectionModel? = null
}

class PageTotal : Serializable {
    var total: Int = 0
}

class CollectionLists : Serializable {
    var page: PageTotal? = null
    var seasons_list: List<CollectionWrapper>? = null
    var series_list: List<CollectionWrapper>? = null
}

class CollectionsResponse : Serializable {
    var items_lists: CollectionLists? = null
}

class CollectionVideosResponse : Serializable {
    var archives: List<VideoModel>? = null
    var page: PageTotal? = null
}

class SubscriptionModel : Serializable {
    var id: Long = 0

    /** Of its owner. */
    var mid: Long = 0

    /** 21 for a season (合集), 11 for a folder of favourites. */
    var type: Int = 0

    /** 1 once it is gone. */
    var state: Int = 0
    var media_count: Int = 0
    var title: String? = ""
    var cover: String? = ""

    val isCollection get() = type == 21
}

class SubscriptionsResponse : Serializable {
    var list: List<SubscriptionModel>? = null
    var has_more: Boolean = false
}

/** Subscription state of the season a video belongs to; null when Bilibili left it out. */
class SeasonFavModel {
    var season_fav: Boolean? = null
}
