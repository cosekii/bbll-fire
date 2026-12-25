package com.xx.blbl.network.response

import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.model.user.following.FollowingProfileModelWrapper
import java.io.Serializable

class FollowingResponse : Serializable {
    var items: List<FollowingProfileModelWrapper>? = null
}

class GetFollowUserWrapper : Serializable {
    var list: List<UserInfoModel>? = null
}

/** Named by the Java network code only. */
class GetBiliTicketWrapper
