package com.xx.blbl.model.live

import com.google.gson.annotations.SerializedName
import java.io.Serializable

class LiveRoomModel : Serializable {
    /** 1 on air; 0 off air; 2 repeats old videos, which have no live address. */
    @SerializedName("live_status")
    @JvmField
    var status: Int = 0

    @JvmField
    var title: String? = null
}

class LivePlayUrlDataModel : Serializable {
    var current_qn: Int = 0
    var durl: List<LiveDUrlModel>? = null
    var quality_description: List<LiveQualityModel>? = null
}

class LiveDUrlModel : Serializable {
    var url: String? = ""
}

class LiveQualityModel : Serializable {
    var desc: String? = ""
    var qn: Int = 0
}

class ChatHostUrlModel : Serializable {
    var host: String? = ""
    var wss_port: Int = 0
}

class ChatAuthModel : Serializable {
    var roomid: Long = 0
    var uid: Long = 0
    var key: String? = ""
    val platform = "web"
    val protover = 3
    val type = 2
}
