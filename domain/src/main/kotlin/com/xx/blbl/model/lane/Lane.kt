package com.xx.blbl.model.lane

import com.xx.blbl.model.series.BadgeInfoModel
import com.xx.blbl.model.series.timeline.TimeLineADayModel
import java.io.Serializable

class LaneInfoModel : Serializable {
    var headers: List<LaneHeaderModel>? = null
    var items: List<LaneItemModel>? = null
    var timelineDay: List<TimeLineADayModel>? = null
    var title: String? = ""
    var style: String? = ""
}

class LaneHeaderModel : Serializable {
    var url: String? = ""
}

class LaneItemModel : Serializable {
    var badge_info: BadgeInfoModel? = null
    var season_id: Long = 0
    var cover: String? = ""
    var desc: String? = ""
    var title: String? = ""
    var subTitle: String? = ""
}
