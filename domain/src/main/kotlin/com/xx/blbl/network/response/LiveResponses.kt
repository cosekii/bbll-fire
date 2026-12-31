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

class SuperChatWrapper : Serializable {
    var list: List<SuperChatModel?>? = null
}

/** Times are Unix seconds. [time] is how many seconds the message stays on screen. */
class SuperChatModel : Serializable {
    var id: Long = 0
    var price: Long = 0
    var message: String? = null
    var start_time: Long = 0
    var end_time: Long = 0
    var time: Long = 0
    var user_info: SuperChatUser? = null
}

class SuperChatUser : Serializable {
    var uname: String? = null
}
