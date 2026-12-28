package com.xx.blbl.model.search

enum class SearchType(val value: String) {
    Video("video"),
    Animation("media_bangumi"),
    FilmAndTv("media_ft"),
    LiveRoom("live_room"),
    User("bili_user")
}

enum class SearchVideoOrder(val value: String, val showName: String) {
    TotalRank("totalrank", "综合排序"),
    Click("click", "最多点击"),
    PubDate("pubdate", "最新发布"),
    Dm("dm", "最多弹幕"),
    MostCollection("stow", "最多收藏"),
    MostComment("scores", "最多评论")
}

/** As Bilibili numbers them. */
enum class SearchVideoLength(val value: Int, val showName: String) {
    Any(0, "全部时长"),
    Short(1, "10 分钟以下"),
    Medium(2, "10–30 分钟"),
    Long(3, "30–60 分钟"),
    Longest(4, "60 分钟以上")
}

enum class SearchVideoTime(val days: Int, val showName: String) {
    Any(0, "全部时间"),
    Day(1, "一天内"),
    Week(7, "一周内"),
    Month(30, "一个月内"),
    HalfYear(180, "半年内"),
    Year(365, "一年内")
}
