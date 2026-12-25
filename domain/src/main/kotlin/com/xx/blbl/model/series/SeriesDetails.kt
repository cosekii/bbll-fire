package com.xx.blbl.model.series

import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.episode.EpisodeStatModel
import com.xx.blbl.model.episode.NewEpisodeInfoModel
import com.xx.blbl.model.video.VideoModel
import java.io.Serializable

class EpisodesDetailModel : Serializable {
    var episodes: List<EpisodeModel>? = null
    var new_ep: NewEpisodeInfoModel? = null
    var rating: EpisodesRatingModel? = null
    var season_id: Long = 0
    var seasons: List<SeriesModel>? = null
    var section: List<SectionModel>? = null
    var stat: EpisodeStatModel? = null
    var type: Int = 0
    var user_status: SeriesUserState? = null
    var cover: String? = ""
    var evaluate: String? = ""
    var season_title: String? = ""
    var title: String? = ""
    var square_cover: String? = ""
}

class EpisodesRatingModel : Serializable {
    var score: String? = ""
}

class SectionModel : Serializable {
    var episodes: List<VideoModel>? = null
    var title: String? = ""
}

class SeriesUserState : Serializable {
    var progress: EpisodeProgressModel? = null
}

class EpisodeProgressModel : Serializable {
    var last_ep_id: Long = 0
    var last_ep_index: String? = ""
    var last_time: Long = 0
}

class FollowSeriesResult : Serializable {
    var status: Int = 0
    var toast: String? = ""
}

class CheckUserSeriesResult : Serializable {
    var follow: Int = 0
}
