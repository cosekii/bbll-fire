package com.xx.blbl.model.search

import com.xx.blbl.model.series.BadgeInfoModel
import java.io.Serializable

class SearchAllResponseData : Serializable {
    var pageinfo: SearchAllCountWrapper? = null
    var result: List<SearchAllResult>? = null
}

class SearchAllResult : Serializable {
    var data: List<SearchItemModel>? = null
    var result_type: String? = ""
}

class SearchAllCountWrapper : Serializable {
    var live_room: SearchAllCount? = null
    var media_bangumi: SearchAllCount? = null
    var media_ft: SearchAllCount? = null
    var video: SearchAllCount? = null
}

class SearchAllCount : Serializable {
    var numResults: Int = 0
}

class SearchItemModel : Serializable {
    var aid: Long = 0
    var badges: List<BadgeInfoModel>? = null
    var danmaku: Long = 0
    var online: Long = 0
    var pgc_season_id: Long = 0
    var play: Long = 0
    var pubdate: Long = 0
    var roomid: Long = 0
    var author: String? = ""
    var mid: String? = ""
    var usign: String? = ""
    var arcurl: String? = ""
    var bvid: String? = ""
    var title: String? = ""
    var pic: String? = ""
    var duration: String? = ""
    var upic: String? = ""
    var uname: String? = ""
    var cover: String? = ""
    var desc: String? = ""
}

class SearchSuggestModel : Serializable {
    var value: String? = ""
    var name: String? = ""
}

class HotWordModel : Serializable {
    var pos: Int = 0
    var keyword: String? = ""
    var show_name: String? = ""
    var hot_id: String? = "-1"
}

class SearchCategoryItem {
    var type: SearchType = SearchType.Video
    var showText: String = ""
}
