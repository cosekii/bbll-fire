package com.xx.blbl.network.response

import com.xx.blbl.model.live.ChatHostUrlModel
import com.xx.blbl.model.live.LiveRoomItem
import com.xx.blbl.model.live.LiveRoomWrapper
import java.io.Serializable

class LiveListWrapper : Serializable {
    var recommend_room_list: List<LiveRoomItem>? = null
    var room_list: List<LiveRoomWrapper>? = null
}

class LiveCategoryDetailListWrapper : Serializable {
    var count: Int = 0
    var list: List<LiveRoomItem>? = null
}

class ChatRoomWrapper : Serializable {
    var host_list: List<ChatHostUrlModel>? = null
    var token: String? = ""
}
