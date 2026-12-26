package com.xx.blbl.ui.catalog

import android.content.Context
import com.xx.blbl.R
import com.xx.blbl.model.series.AllSeriesFilterModel
import com.xx.blbl.model.series.AllSeriesFilterOption
import com.xx.blbl.model.series.SeriesTypeEnum
import java.util.Calendar

/**
 * The filters of the index of one kind of series, in the order of the website. A value that the
 * website does not offer for that kind filters nothing: the server answers with everything.
 */
internal class SeriesFilters(
    private val context: Context,
    private val kind: SeriesTypeEnum,
    private val thisYear: Int = Calendar.getInstance().get(Calendar.YEAR)
) {
    fun all(): List<AllSeriesFilterModel> = when (kind) {
        SeriesTypeEnum.Anime -> listOf(
            order(),
            version(),
            filter(
                "spoken_language_type",
                R.string.filter_spoken,
                R.drawable.ic_voice,
                options("全部配音=-1 原声=1 中文配音=2")
            ),
            area(),
            status(),
            payment(),
            filter(
                "season_month",
                R.string.filter_season,
                R.drawable.ic_flower,
                options("全部季度=-1 一月=1 四月=4 七月=7 十月=10")
            ),
            year(),
            style()
        )

        SeriesTypeEnum.ChinaAnime ->
            listOf(order(), version(), status(), payment(), year(), style())

        SeriesTypeEnum.Movie, SeriesTypeEnum.Drama ->
            listOf(order(), area(), style(), releaseDate(), payment())

        SeriesTypeEnum.Documentary ->
            listOf(order(), style(), producer(), releaseDate(), payment())

        SeriesTypeEnum.Variety -> listOf(order(), payment(), style())
    }

    private fun filter(key: String, title: Int, icon: Int, options: List<AllSeriesFilterOption>) =
        AllSeriesFilterModel().also {
            it.key = key
            it.title = context.getString(title)
            it.iconResourceId = icon
            it.options = options
        }

    private fun option(title: String, value: String) = AllSeriesFilterOption().also {
        it.title = title
        it.value = value
    }

    /** From "title=value title=value". */
    private fun options(table: String) =
        table.split(' ').map { option(it.substringBefore('='), it.substringAfter('=')) }

    private fun order() = filter(
        "order",
        R.string.filter_order,
        R.drawable.ic_sort,
        options(orders())
    )

    private fun orders() = when (kind) {
        SeriesTypeEnum.Anime, SeriesTypeEnum.ChinaAnime ->
            "追番人数=3 最近更新=0 最高评分=4 播放数量=2 开播时间=5"

        SeriesTypeEnum.Movie ->
            "播放数量=2 最近更新=0 最新上映=6 最高评分=4"

        SeriesTypeEnum.Drama ->
            "播放数量=2 最近更新=0 弹幕数量=1 追剧人数=3 最高评分=4"

        SeriesTypeEnum.Documentary ->
            "播放数量=2 最高评分=4 最近更新=0 最新上映=6 弹幕数量=1"

        SeriesTypeEnum.Variety ->
            "播放数量=2 最近更新=0 最新上映=6 最高评分=4 弹幕数量=1"
    }

    private fun version() = filter(
        "season_version",
        R.string.filter_type,
        R.drawable.tab_recommend,
        options("全部类型=-1 正片=1 电影=2 其他=3")
    )

    private fun status() = filter(
        "is_finish",
        R.string.filter_status,
        R.drawable.ic_status,
        options("全部状态=-1 完结=1 连载=0")
    )

    private fun payment() = filter(
        "season_status",
        R.string.filter_pay_type,
        R.drawable.ic_pay,
        options(
            when (kind) {
                SeriesTypeEnum.Anime, SeriesTypeEnum.ChinaAnime, SeriesTypeEnum.Movie ->
                    "全部付费类型=-1 免费=1 付费=2,6 大会员=4,6"

                else -> "全部付费类型=-1 免费=1 大会员=4,6"
            }
        )
    )

    private fun producer() = filter(
        "producer_id",
        R.string.filter_publish,
        R.drawable.ic_publish,
        options(
            "全部出品=-1 央视=4 BBC=1 探索频道=7 国家地理=14 NHK=2 历史频道=6 卫视=8 自制=9 ITV=5 SKY=3 " +
                "ZDF=10 合作机构=11 国内其他=12 国外其他=13 索尼=15 环球=16 迪士尼=19"
        )
    )

    private fun area(): AllSeriesFilterModel {
        val named = when (kind) {
            SeriesTypeEnum.Anime -> "日本=2 美国=3"

            SeriesTypeEnum.Movie ->
                "中国大陆=1 中国港台=6,7 美国=3 日本=2 韩国=8 法国=9 英国=4 德国=15 泰国=10 意大利=35 西班牙=13"

            else -> "中国=1,6,7 日本=2 美国=3 英国=4"
        }
        val areas = options("全部地区=-1 $named")
        val others =
            (1..70).map { "$it" } - areas.flatMap { it.value.orEmpty().split(',') }.toSet()
        return filter(
            "area",
            R.string.filter_area,
            R.drawable.ic_earth,
            areas + option("其他", others.joinToString(","))
        )
    }

    private fun year() = filter(
        "year",
        R.string.filter_year,
        R.drawable.ic_calendar,
        years(2015) { "$it" }
    )

    private fun releaseDate() = filter(
        "release_date",
        R.string.filter_year,
        R.drawable.ic_calendar,
        years(2016) { "$it-01-01 00:00:00" }
    )

    /** Single years back to [oldest], then spans of years. */
    private fun years(oldest: Int, date: (Int) -> String): List<AllSeriesFilterOption> {
        val starts = (thisYear downTo oldest).map { "$it" to it } + listOf(
            "${oldest - 1}-2010" to 2010,
            "2009-2005" to 2005,
            "2004-2000" to 2000,
            "90年代" to 1990,
            "80年代" to 1980
        )
        var end = thisYear + 1
        val spans = starts.map { (title, start) ->
            option(title, "[${date(start)},${date(end)})").also { end = start }
        }
        return listOf(option("全部年份", "-1")) + spans + option("更早", "[,${date(end)})")
    }

    private fun style() = filter(
        "style_id",
        R.string.filter_style,
        R.drawable.tab_dynamic,
        options("全部风格=-1 " + styles())
    )

    private fun styles() = when (kind) {
        SeriesTypeEnum.Anime ->
            "原创=10010 漫画改=10011 小说改=10012 游戏改=10013 特摄=10102 布袋戏=10015 热血=10016 " +
                "穿越=10017 奇幻=10018 战斗=10020 搞笑=10021 日常=10022 科幻=10023 萌系=10024 治愈=10025 " +
                "校园=10026 少儿=10027 泡面=10028 恋爱=10029 少女=10030 魔法=10031 冒险=10032 历史=10033 " +
                "架空=10034 机战=10035 神魔=10036 声控=10037 运动=10038 励志=10039 音乐=10040 推理=10041 " +
                "社团=10042 智斗=10043 催泪=10044 美食=10045 偶像=10046 乙女=10047 职场=10048"

        SeriesTypeEnum.ChinaAnime ->
            "原创=10010 漫画改=10011 小说改=10012 游戏改=10013 动态漫=10014 布袋戏=10015 热血=10016 " +
                "奇幻=10018 玄幻=10019 战斗=10020 搞笑=10021 武侠=10078 日常=10022 科幻=10023 萌系=10024 " +
                "治愈=10025 悬疑=10057 校园=10026 少儿=10027 泡面=10028 恋爱=10029 少女=10030 魔法=10031 " +
                "历史=10033 机战=10035 神魔=10036 声控=10037 运动=10038 励志=10039 音乐=10040 推理=10041 " +
                "社团=10042 智斗=10043 催泪=10044 美食=10045 偶像=10046 乙女=10047 职场=10048 古风=10049"

        SeriesTypeEnum.Movie ->
            "短片=10104 剧情=10050 喜剧=10051 爱情=10052 动作=10053 恐怖=10054 科幻=10023 犯罪=10055 " +
                "惊悚=10056 悬疑=10057 奇幻=10018 战争=10058 动画=10059 传记=10060 家庭=10061 歌舞=10062 " +
                "历史=10033 冒险=10032 纪实=10063 灾难=10064 漫画改=10011 小说改=10012"

        SeriesTypeEnum.Drama ->
            "剧情=10050 情感=10084 搞笑=10021 悬疑=10057 都市=10080 家庭=10061 古装=10081 历史=10033 " +
                "奇幻=10018 青春=10079 战争=10058 武侠=10078 励志=10039 短剧=10103 科幻=10023 " +
                "其他=10086,10088,10089,10017,10083,10082,10087,10085"

        SeriesTypeEnum.Documentary ->
            "历史=10033 美食=10045 人文=10065 科技=10066 探险=10067 宇宙=10068 萌宠=10069 社会=10070 " +
                "动物=10071 自然=10072 医疗=10073 军事=10074 灾难=10064 罪案=10075 神秘=10076 旅行=10077 " +
                "运动=10038 电影=-10"

        SeriesTypeEnum.Variety ->
            "音乐=10040 访谈=10090 脱口秀=10091 真人秀=10092 选秀=10094 美食=10045 旅游=10095 晚会=10098 " +
                "演唱会=10096 情感=10084 喜剧=10051 亲子=10097 文化=10100 职场=10048 萌宠=10069 养成=10099"
    }
}
