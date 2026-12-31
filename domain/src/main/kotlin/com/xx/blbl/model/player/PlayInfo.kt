package com.xx.blbl.model.player

import com.google.gson.annotations.SerializedName
import java.io.Serializable

class PlayInfoModel : Serializable {
    var accept_quality: ArrayList<Int>? = null

    @SerializedName("clip_info_list")
    var clips: ArrayList<Clip>? = null

    /** Where this account stopped, on any device; milliseconds. */
    @SerializedName("last_play_time")
    var lastPlayTime: Long = 0

    @SerializedName("last_play_cid")
    var lastPlayCid: Long = 0

    @SerializedName("timelength")
    var durationMs: Long = 0
    var dash: DashInfoModel? = null
    var durl: ArrayList<VideoSegmentModel>? = null
    var volume: VolumeInfo? = null
    var quality: Int = 0

    @SerializedName("v_voucher")
    private val verificationVoucher: String? = null

    fun requiresVerification() = !verificationVoucher.isNullOrBlank()

    /** Opening and ending of a series episode. */
    class Clip : Serializable {
        var start: Double = 0.0

        var end: Double = 0.0

        var clipType: String? = null
    }
}

class DashInfoModel {
    var audio: List<DashMediaModel>? = null
    var dolby: DolbyModel? = null
    var flac: FlacInfoModel? = null
    var video: List<DashMediaModel>? = null
}

class DashMediaModel : Serializable {
    var id: Int = 0
    var codecs: String? = ""
    var base_url: String? = ""
    var backup_url: ArrayList<String>? = null

    fun playableURLs(): List<String> =
        (listOf(base_url.orEmpty()) + backup_url.orEmpty()).sortedBy(::deprioritized)
}

/** The servers of other viewers and of the cheapest network, which are slow or unreliable. */
fun deprioritized(url: String) = "szbdyd.com" in url || "mcdn.bilivideo." in url

class DolbyModel {
    var audio: List<DashMediaModel>? = null
}

class FlacInfoModel : Serializable {
    var audio: DashMediaModel? = null
}

class VideoSegmentModel {
    var backup_url: ArrayList<String?>? = null
    var url: String? = ""
}

class WatchingTotalNumberModel : Serializable {
    var total: String? = ""
}
