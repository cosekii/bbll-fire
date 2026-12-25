package com.xx.blbl.model.series

enum class SeriesTypeEnum(val type: Int, val showName: String) {
    Anime(1, "番剧"),
    ChinaAnime(4, "国创"),
    Movie(2, "电影"),
    Variety(7, "综艺"),
    Drama(5, "电视剧"),
    Documentary(3, "纪录片")
}
