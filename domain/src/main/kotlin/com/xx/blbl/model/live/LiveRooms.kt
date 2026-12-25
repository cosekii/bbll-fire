package com.xx.blbl.model.live

import java.io.Serializable

class LiveRoomWrapper : Serializable {
    var list: List<LiveRoomItem>? = null
    var module_info: LiveRoomModule? = null
}

class LiveRoomModule : Serializable {
    var title: String? = ""
}

class LiveRoomItem : Serializable {
    /** A picture of the stream stands in when the streamer has set no cover. */
    var cover: String? = ""
        get() = field.orEmpty().ifEmpty { keyframe.orEmpty() }
    private val keyframe: String? = ""
    var online: Long = 0
    var roomid: Long = 0
    var title: String? = ""
    var uname: String? = ""
}

class LiveAreaCategoryParent : Serializable {
    var list: List<LiveAreaCategory>? = null
    var name: String? = ""
}

class LiveAreaCategory : Serializable {
    var area_v2_id: Long = 0
    var area_v2_parent_id: Long = 0
    var id: Long = 0
    var parent_id: Long = 0
    var name: String? = ""
    var pic: String? = ""
    var title: String? = ""
}
