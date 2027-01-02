package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetLaneWrapper
import com.xx.blbl.network.response.GetTimeLineWrapper
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.home.SeriesLanesFragment
import com.xx.blbl.ui.search.SearchFragment
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Poster and still corner badges keep at least 4.5:1 text contrast in every theme. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BadgeContrastTest : UiStandardTestBase() {
    private val defaultPink = "#e9618d"

    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun onScreen(view: View, decor: View): Boolean {
        if (!view.isShown || view.width == 0 || view.height == 0) return false
        val loc = IntArray(2).also(view::getLocationInWindow)
        val dLoc = IntArray(2).also(decor::getLocationInWindow)
        return loc[0] >= dLoc[0] && loc[1] >= dLoc[1] &&
            loc[0] + view.width <= dLoc[0] + decor.width &&
            loc[1] + view.height <= dLoc[1] + decor.height
    }

    private fun badgesIn(root: View): List<TextView> {
        val found = mutableListOf<TextView>()

        fun walk(view: View) {
            if (view.id == R.id.text_badge && view is TextView && view.isShown &&
                view.text.isNotEmpty()
            ) {
                found.add(view)
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i))
            }
        }
        walk(root)
        return found
    }

    private fun fillOf(badge: TextView): Int {
        val drawable = checkNotNull(badge.background) { "badge has no background" }
        drawable.state = badge.drawableState
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.MAGENTA)
        val old = Rect(drawable.bounds)
        drawable.setBounds(0, 0, 40, 40)
        drawable.draw(Canvas(bitmap))
        drawable.bounds = old
        val pixel = bitmap.getPixel(20, 20)
        bitmap.recycle()
        return pixel
    }

    private fun checkBadges(
        tag: String,
        badges: List<TextView>,
        expected: Map<String, String>,
        seen: MutableSet<String>,
        errors: MutableList<String>
    ) {
        val decor = activity.window.decorView
        val visible = badges.filter { onScreen(it, decor) }
        checkContrast(tag, decor, visible.map { it.text.toString() to it }, errors)
        for (badge in visible) {
            val label = badge.text.toString()
            val source = expected[label] ?: continue
            seen.add(label)
            val fill = fillOf(badge)
            val ratio = ColorUtils.calculateContrast(badge.currentTextColor, fill)
            if (ratio < 4.5) {
                errors.add(
                    "$tag $label contrast %.2f < 4.5 (fg=#%06x bg=#%06x)".format(
                        Locale.ROOT,
                        ratio,
                        badge.currentTextColor and 0xFFFFFF,
                        fill and 0xFFFFFF
                    )
                )
            }
            val wantBlue = Color.blue(source.toColorInt()) > Color.red(source.toColorInt())
            val isBlue = Color.blue(fill) > Color.red(fill)
            if (isBlue != wantBlue) {
                errors.add(
                    "$tag $label hue changed: fill=#%06x".format(Locale.ROOT, fill and 0xFFFFFF)
                )
            }
        }
    }

    private fun checkListRows(
        tag: String,
        list: RecyclerView,
        expected: Map<String, String>,
        errors: MutableList<String>
    ) {
        val seen = mutableSetOf<String>()
        val count = checkNotNull(list.adapter).itemCount
        for (pos in 0 until count) {
            list.scrollToPosition(pos)
            idle()
            layoutScreen()
            val row = list.findViewHolderForAdapterPosition(pos)?.itemView ?: continue
            val badges = badgesIn(row)
            if (badges.isNotEmpty()) checkBadges("$tag row$pos", badges, expected, seen, errors)
        }
        val missing = expected.keys - seen
        if (missing.isNotEmpty()) errors.add("$tag badges not checked on screen: $missing")
    }

    private fun lanesBadges(themeName: String, errors: MutableList<String>) {
        val page = show(SeriesLanesFragment().apply { arguments = bundleOf("type" to 1) })
        val laneItems = listOf(
            "蓝片" to """"badge_info":{"text":"蓝片","bg_color_night":"#0B91BE"}""",
            "粉片" to """"badge_info":{"text":"粉片","bg_color_night":"#fb7299"}""",
            "玫片" to """"badge_info":{"text":"玫片","bg_color_night":"#D44E7D"}""",
            "默片" to """"badge_info":{"text":"默片"}""",
            "坏片" to """"badge_info":{"text":"坏片","bg_color_night":"damaged"}"""
        ).mapIndexed { i, (name, info) ->
            """{"season_id":${i + 1},"title":"$name","desc":"d",$info}"""
        }
        val module = """{"title":"lane","items":[${laneItems.joinToString(",")}]}"""
        val lanes = """{"code":0,"data":{"next_cursor":5,"has_next":0,"modules":[$module]}}"""
        answer("getLane", json<BaseResponse<GetLaneWrapper>>(lanes))
        val days = (0..12).joinToString(",") { i ->
            """{"day_of_week":${i % 7 + 1},"is_today":${if (i == 7) 1 else 0},"episodes":[""" +
                """{"season_id":${i + 1},"episode_id":${i + 100},"title":"e$i",""" +
                """"pub_index":"第${i + 1}话","pub_time":"12:00"}]}"""
        }
        answer("getSeriesTimeLine", json<GetTimeLineWrapper>("""{"code":0,"result":[$days]}"""))
        idle()

        val laneExpected = mapOf(
            "蓝片" to "#0B91BE",
            "粉片" to "#fb7299",
            "玫片" to "#D44E7D",
            "默片" to defaultPink,
            "坏片" to defaultPink
        )
        checkListRows("lanes/$themeName", page.list(), laneExpected, errors)

        // Timeline row shows time on the default badge background for the selected day only.
        val timeExpected = "一二三四五六日".associate { "周$it 12:00" to defaultPink }
        val seenTime = mutableSetOf<String>()
        val list = page.list()
        val count = checkNotNull(list.adapter).itemCount
        for (pos in 0 until count) {
            list.scrollToPosition(pos)
            idle()
            layoutScreen()
            val row = list.findViewHolderForAdapterPosition(pos)?.itemView ?: continue
            val badges = badgesIn(row).filter { it.text.toString().endsWith("12:00") }
            if (badges.isNotEmpty()) {
                checkBadges("timeline/$themeName row$pos", badges, timeExpected, seenTime, errors)
            }
        }
        if (seenTime.isEmpty()) errors.add("timeline/$themeName badges not checked on screen")
        activity.back()
        idle()
    }

    @Test
    fun lanesAndTimelineBadgesHaveAtLeast45ContrastAcrossThemes() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "classic" to 3, "light" to 2)) {
            useTheme(theme)
            lanesBadges(name, errors)
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test
    fun episodeAndSeasonBadgesHaveAtLeast45ContrastAcrossThemes() {
        val errors = mutableListOf<String>()
        val specs = listOf(
            Triple("剧蓝", "#0B91BE", true),
            Triple("剧粉", "#fb7299", true),
            Triple("剧红", "#FF0000", true),
            Triple("剧默", null, true),
            Triple("季蓝", "#0B91BE", false),
            Triple("季玫", "#D44E7D", false),
            Triple("季默", null, false)
        )
        for ((name, theme) in listOf("dark" to 1, "classic" to 3, "light" to 2)) {
            useTheme(theme)
            val page = show(SeriesDetailFragment().apply { arguments = bundleOf("seasonId" to 7L) })
            val eps = specs.filter { it.third }.mapIndexed { i, (label, color, _) ->
                val bg = if (color != null) ""","bg_color_night":"$color"""" else ""
                """{"id":${i + 1},"aid":${i + 101},"cid":${i + 201},"bvid":"BV$i",""" +
                    """"title":"${i + 1}","cover":"//c/$i","pub_time":5,"share_url":"u$i",""" +
                    """"long_title":"long $i","show_title":"ep $i","badge":"$label",""" +
                    """"badge_info":{"text":"$label"$bg}}"""
            }
            val seasons = specs.filter { !it.third }.mapIndexed { i, (label, color, _) ->
                val bg = if (color != null) ""","bg_color_night":"$color"""" else ""
                """{"season_id":${8 + i},"season_title":"S$i","badge_info":{"text":"$label"$bg}}"""
            }
            val body = """{"code":0,"result":{"season_id":7,"season_title":"Season",""" +
                """"title":"Title","cover":"//cover","square_cover":"//square",""" +
                """"episodes":[${eps.joinToString(",")}],""" +
                """"seasons":[${seasons.joinToString(",")}]}}"""
            answer("getVideoEpisodes", json<Base2Response<EpisodesDetailModel>>(body))
            idle()

            val expected = specs.associate { it.first to (it.second ?: defaultPink) }
            checkListRows("detail/$name", page.list(), expected, errors)

            // A focused episode card scales its cover; its badge must stay readable too.
            val list = page.list()
            list.scrollToPosition(1)
            idle()
            val epRow = list.findViewHolderForAdapterPosition(1)?.itemView
            val card = epRow?.findViewById<RecyclerView>(R.id.recyclerView)
                ?.findViewHolderForAdapterPosition(0)?.itemView
            if (card == null || !card.requestFocus()) {
                errors.add("detail-focused/$name episode card did not take focus")
            } else {
                idle(500)
                layoutScreen()
                val badge = card.findViewById<TextView>(R.id.text_badge)
                checkBadges(
                    "detail-focused/$name",
                    listOf(badge),
                    expected,
                    mutableSetOf(),
                    errors
                )
            }
            activity.back()
            idle()
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test
    fun searchSeriesBadgesHaveAtLeast45ContrastAcrossThemes() {
        val errors = mutableListOf<String>()
        val badgesSpec = listOf<Pair<String, String?>>(
            "搜蓝" to "#0B91BE",
            "搜粉" to "#fb7299",
            "搜红" to "#FF0000",
            "搜默" to null,
            "搜蓝二" to "#0B91BE",
            "搜玫" to "#D44E7D"
        )
        val answeredCallbacks = mutableSetOf<Any?>()
        for ((name, theme) in listOf("dark" to 1, "classic" to 3, "light" to 2)) {
            useTheme(theme)
            val page = show(SearchFragment().apply { arguments = bundleOf("keyword" to "猫") })
            waitFor("searchAll request") { asked("searchAll").isNotEmpty() }
            val kinds = listOf("video", "media_bangumi", "media_ft", "live_room")
            val counts = kinds.joinToString(",") { "\"$it\":{\"numResults\":24}" }
            val allBody = """{"code":0,"data":{"pageinfo":{$counts},"result":[]}}"""
            answer("searchAll", json<BaseResponse<SearchAllResponseData>>(allBody))
            idle()
            val root = page.requireView()
            root.findViewById<TabLayout>(R.id.tab_search_result).getTabAt(1)?.select()
            idle(400)

            repeat(2) {
                val calls = asked("searchByTypeWbi")
                for (call in calls) {
                    val callback = call.last()
                    if (!answeredCallbacks.add(callback)) continue
                    val type = call[0] as SearchType
                    val rows = if (type == SearchType.Animation || type == SearchType.FilmAndTv) {
                        (1..24).joinToString(",") { i ->
                            val (label, color) = badgesSpec[(i - 1) % badgesSpec.size]
                            val bg = color?.let { ""","bg_color_night":"$it"""" }.orEmpty()
                            """{"pgc_season_id":${i + 900},"title":"番剧影视 $i","cover":"//c",""" +
                                """"desc":"简介 $i","badges":[{"text":"$label"$bg}]}"""
                        }
                    } else {
                        (1..24).joinToString(",") { i ->
                            """{"aid":$i,"bvid":"BV$i","title":"视频 $i","pic":"//p"}"""
                        }
                    }
                    val body = """{"code":0,"data":{"numPages":1,"result":[$rows]}}"""
                    @Suppress("UNCHECKED_CAST")
                    (callback as NetResultCallback<BaseResponse<SearchResponseWrapper>>)
                        .onResponse(json(body))
                }
                idle()
            }
            layoutScreen()

            val pager = root.findViewById<ViewPager2>(R.id.view_pager_result)
            val pages = pager.getChildAt(0) as RecyclerView
            val pageView = checkNotNull(
                pages.findViewHolderForAdapterPosition(pager.currentItem)
            ).itemView
            val list = pageView.findViewById<RecyclerView>(R.id.recyclerView)
            checkListRows(
                "search/$name",
                list,
                badgesSpec.associate { it.first to (it.second ?: defaultPink) },
                errors
            )
            activity.back()
            idle()
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
