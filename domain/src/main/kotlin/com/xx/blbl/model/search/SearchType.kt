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

/** Main archive sections for `tids`; 0 asks for every section. */
enum class SearchVideoZone(val tid: Int, val showName: String) {
    Any(0, "全部分区"),
    Animation(1, "动画"),
    Anime(13, "番剧"),
    Guochuang(167, "国创"),
    Music(3, "音乐"),
    Dance(129, "舞蹈"),
    Game(4, "游戏"),
    Knowledge(36, "知识"),
    Tech(188, "科技"),
    Sports(234, "运动"),
    Car(223, "汽车"),
    Life(160, "生活"),
    Food(211, "美食"),
    Animal(217, "动物圈"),
    Kichiku(119, "鬼畜"),
    Fashion(155, "时尚"),
    Information(202, "资讯"),
    Entertainment(5, "娱乐"),
    FilmTv(181, "影视"),
    Documentary(177, "纪录片"),
    Movie(23, "电影"),
    TvSeries(11, "电视剧")
}
