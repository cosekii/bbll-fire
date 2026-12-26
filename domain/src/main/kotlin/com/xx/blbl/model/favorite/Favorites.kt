package com.xx.blbl.model.favorite

import java.io.Serializable

class FavoriteFolderModel : Serializable {
    var id: Long = 0

    /** 1 if it holds the video that was asked about. */
    var fav_state: Int = 0
    var media_count: Int = 0
    var title: String? = ""
    var imageUrl: String? = ""
}

class FolderDetailModel : Serializable {
    var id: Long = 0
    var cover: String? = ""
}

class FolderStatModel : Serializable {
    var danmaku: Long = 0
    var play: Long = 0
}
