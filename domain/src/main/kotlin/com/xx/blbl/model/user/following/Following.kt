package com.xx.blbl.model.user.following

import java.io.Serializable

class FollowingProfileModelWrapper : Serializable {
    var defaultItem: Int = 0
    var user_profile: FollowingProfileModel? = null
}

class FollowingProfileModel : Serializable {
    var info: BaseUserModel? = null
}

class BaseUserModel : Serializable {
    var uid: String? = ""
    var uname: String? = ""
    var face: String? = ""
}
