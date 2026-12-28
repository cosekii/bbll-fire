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

/** People that the user follows, put together under a name. */
class FollowGroup : Serializable {
    var tagid: Long = 0
    var name: String? = ""
    var count: Int = 0
}
