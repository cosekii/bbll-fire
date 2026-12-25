package com.xx.blbl.model.series.timeline

import java.io.Serializable

class TimeLineADayModel : Serializable {
    var day_of_week: Int = 0
    var episodes: List<SeriesTimeLineModel>? = null
    var is_today: Int = 0
}

class SeriesTimeLineModel : Serializable {
    var dayOfWeek: Int = 0
    var episode_id: Long = 0
    var season_id: Long = 0
    var cover: String? = ""
    var delay_reason: String? = ""
    var pub_index: String? = ""
    var pub_time: String? = ""
    var title: String? = ""
}
