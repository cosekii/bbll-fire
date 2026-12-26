package com.xx.blbl.network.response

import com.xx.blbl.model.lane.LaneInfoModel
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.model.series.timeline.TimeLineADayModel
import java.io.Serializable

class GetLaneWrapper : Serializable {
    var modules: List<LaneInfoModel>? = null
    var next_cursor: Long = 0

    /** 1 when another page follows. */
    var has_next: Int = 0
}

class GetTimeLineWrapper : Serializable {
    var result: List<TimeLineADayModel>? = null
}

class GetAllSeriesWrapper : Serializable {
    var list: List<LaneItemModel>? = null
}

class MyFollowingResponseWrapper : Serializable {
    var list: List<SeriesModel>? = null
}
