package com.xx.blbl.model.series

import java.io.Serializable

class SeriesModel : Serializable {
    var badge_info: BadgeInfoModel? = null
    var season_id: Long = 0
    var cover: String? = ""
    var season_title: String? = ""
    var title: String? = ""
    var progress: String? = ""
}

class BadgeInfoModel : Serializable {
    var text: String? = ""
    var bg_color_night: String? = ""
}

class AllSeriesFilterModel : Serializable {
    var currentSelect: Int = 0
    var iconResourceId: Int = 0
    var options: List<AllSeriesFilterOption>? = null
    var title: String? = ""
    var key: String? = ""
}

class AllSeriesFilterOption : Serializable {
    var title: String? = ""
    var value: String? = ""
}
