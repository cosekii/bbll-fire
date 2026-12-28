package com.xx.blbl.model.user

import com.xx.blbl.model.WbiImage
import java.io.Serializable

class OwnerModel : Serializable {
    var mid: String? = ""
    var name: String? = ""
    var face: String? = ""

    /** What they did in a video that several people made. */
    var title: String? = ""
}

class UserInfoModel : Serializable {
    var mid: String? = ""
    var uname: String? = ""
    var sign: String? = ""
    var face: String? = ""
}

class UserSpaceInfo : Serializable {
    var face: String? = ""
    var name: String? = ""
    var top_photo: String? = ""
    var sign: String? = ""
}

class VipInfoModel : Serializable {
    var text: String? = ""
}

class LevelInfoModel : Serializable {
    var current_level: Int = 0
}

class UserStatModel : Serializable {
    var dynamic_count: Long = 0
    var follower: Long = 0
    var following: Long = 0
}

class CheckRelationModel : Serializable {
    var attribute: Int = 0
}

class UserDetailInfoModel : Serializable {
    var isLogin: Boolean = false
    var level_info: LevelInfoModel? = null
    var mid: Long = 0
    var money: Float = 0f
    var vipStatus: Int = 0
    var vip_label: VipInfoModel? = null
    var wbi_img: WbiImage? = null
    var face: String? = ""
    var uname: String? = ""
}
