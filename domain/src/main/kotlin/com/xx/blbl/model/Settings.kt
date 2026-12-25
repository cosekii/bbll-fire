package com.xx.blbl.model

import java.io.Serializable

/** A row of the settings; without [isReadOnly] it opens a choice. */
class SettingModel
@JvmOverloads
constructor(
    val title: String,
    var info: String,
    val isReadOnly: Boolean = false
) : Serializable {
    companion object {
        /** A fact with nothing to choose, so its row has no arrow. */
        @JvmStatic
        fun fact(title: String, info: String) = SettingModel(title, info, true)
    }
}

class CategoryModel(val id: Int, val name: String) : Serializable

enum class StartPageEnum(val order: Int, val showName: String) {
    Hot(1, "热门"),
    Recommend(0, "推荐"),
    Category(2, "分区"),
    Dynamic(3, "动态"),
    History(4, "历史"),
    Collection(5, "收藏"),
    FollowingAnimation(6, "追番"),
    FollowingSeries(7, "追剧"),
    LaterWatch(8, "稍后观看")
}

enum class ContinuationPlayEnum(val order: Int, val showName: String) {
    Disable(0, "什么都不做"),
    Recommend(1, "播推荐视频"),
    CurrentList(2, "播列表中的下一个"),
    PlayEpisode(3, "播下一集或下一个分 P")
}
