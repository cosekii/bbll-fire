package com.xx.blbl.ui

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.ui.search.SearchFragment
import com.xx.blbl.ui.view.AmbientBackground
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Search result tabs against STANDARD U1, U3, U6 and U9 (contrast >= 4.5). */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchResultsUiStandardTest : UiStandardTestBase() {
    private val answeredKinds = mutableSetOf<Int>()
    private val tabLabels = listOf("video", "animation", "filmAndTv", "live", "user")

    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun itemJson(type: SearchType, i: Int): String {
        val id = i + 100
        return when (type) {
            SearchType.Video ->
                """{"aid":$id,"bvid":"BV$id","title":"视频标题第 $i 个","pic":"//p",
                    "author":"UP主名字$i","pubdate":1700000000,"duration":"12:05",
                    "play":12345,"danmaku":678}"""

            SearchType.LiveRoom ->
                """{"roomid":${id + 500},"title":"直播间标题第 $i 个","cover":"//c",
                    "uname":"主播名字$i","online":1234,"danmaku":56,"duration":"01:02:03"}"""

            SearchType.Animation, SearchType.FilmAndTv ->
                """{"pgc_season_id":${id + 900},"title":"番剧影视标题 $i","cover":"//c",
                    "desc":"作品简介文字 $i",
                    "badges":[{"text":"独家","bg_color_night":"#fb7299"}]}"""

            SearchType.User ->
                """{"mid":"${id + 1300}","uname":"用户昵称 $i","upic":"//u",
                    "usign":"这是一段用户签名文字 $i"}"""
        }
    }

    private fun answerKinds() {
        val calls = asked("searchByTypeWbi")
        for (index in calls.indices) {
            if (index in answeredKinds) continue
            val type = calls[index][0] as SearchType
            answeredKinds += index
            val rows = (1..24).joinToString(",") { itemJson(type, it) }
            val body = """{"code":0,"data":{"numPages":1,"result":[$rows]}}"""
            @Suppress("UNCHECKED_CAST")
            (calls[index].last() as NetResultCallback<BaseResponse<SearchResponseWrapper>>)
                .onResponse(json(body))
        }
        idle()
    }

    private fun openSearch(theme: Int): SearchFragment {
        useTheme(theme)
        val page = show(
            SearchFragment().apply { arguments = bundleOf("keyword" to "猫") }
        )
        waitFor("searchAll request") { asked("searchAll").isNotEmpty() }
        val kinds = listOf("video", "media_bangumi", "media_ft", "live_room")
        val counts = kinds.joinToString(",") { """"$it":{"numResults":24}""" }
        val all = """{"code":0,"data":{"pageinfo":{$counts},"result":[]}}"""
        answer("searchAll", json<BaseResponse<SearchAllResponseData>>(all))
        idle()
        answerKinds()
        layoutScreen()
        return page
    }

    private fun resultsPage(page: SearchFragment): View {
        val pager = page.requireView().findViewById<ViewPager2>(R.id.view_pager_result)
        val pages = pager.getChildAt(0) as RecyclerView
        return checkNotNull(pages.findViewHolderForAdapterPosition(pager.currentItem)).itemView
    }

    private fun brightBackdrop(ambient: Float?, cards: RecyclerView) {
        val backdrop = activity.findViewById<ImageView>(R.id.mainBackgroundImage)
        if (ambient != null) {
            val white = IntArray(160 * 90) { Color.WHITE }
            backdrop.setImageBitmap(AmbientBackground.enlarge(white, 160, 90, ambient))
        } else {
            backdrop.setImageDrawable(null)
        }
        for (i in 0 until cards.childCount) {
            cards.getChildAt(i)?.findViewById<ImageView>(R.id.imageView)?.setImageDrawable(
                Color.WHITE.toDrawable()
            )
        }
    }

    private fun firstText(view: View): TextView? = when (view) {
        is TextView -> view

        is ViewGroup -> (0 until view.childCount)
            .firstNotNullOfOrNull { firstText(view.getChildAt(it)) }

        else -> null
    }

    private fun onScreen(view: TextView, decor: View): Boolean {
        if (!view.isShown || view.text.isNullOrEmpty() || view.width == 0) return false
        val loc = IntArray(2).also(view::getLocationInWindow)
        val dLoc = IntArray(2).also(decor::getLocationInWindow)
        return loc[0] >= dLoc[0] && loc[1] >= dLoc[1] &&
            loc[0] + view.width <= dLoc[0] + decor.width &&
            loc[1] + view.height <= dLoc[1] + decor.height
    }

    private fun cardTexts(row: View): List<Pair<String, TextView>> = listOfNotNull(
        row.findViewById<TextView>(R.id.textView)?.let { "title" to it },
        row.findViewById<TextView>(R.id.textView_owner)?.let { "owner" to it },
        row.findViewById<TextView>(R.id.text_sub)?.let { "sub" to it },
        row.findViewById<TextView>(R.id.text_play_count)
            ?.takeIf { it.isShown }?.let { "views" to it },
        row.findViewById<TextView>(R.id.text_danmaku_count)
            ?.takeIf { it.isShown }?.let { "dm" to it },
        row.findViewById<TextView>(R.id.text_duration)
            ?.takeIf { it.isShown }?.let { "dur" to it }
    )

    private fun checkTab(
        themeName: String,
        page: SearchFragment,
        tabIndex: Int,
        levels: List<Pair<String, Float?>>,
        errors: MutableList<String>
    ) {
        val root = page.requireView()
        val tabs = root.findViewById<TabLayout>(R.id.tab_search_result)
        tabs.getTabAt(tabIndex)?.select()
        idle(400)
        answerKinds()
        layoutScreen()
        val tabName = "$themeName/${tabLabels[tabIndex]}"
        val pageView = resultsPage(page)
        val list = pageView.findViewById<RecyclerView>(R.id.recyclerView)
        if (list.childCount == 0) errors.add("$tabName list has no cards")
        val decor = activity.window.decorView

        for ((levelName, ambient) in levels) {
            val tag = "$tabName/$levelName"
            list.scrollToPosition(0)
            idle(200)
            tabs.getTabAt(tabIndex)?.view?.requestFocus()
            idle(200)
            brightBackdrop(ambient, list)
            val selectedTab = checkNotNull(tabs.getTabAt(tabs.selectedTabPosition)).view
            firstText(selectedTab)?.let {
                checkBody("$tag selected tab", it, errors)
                checkContrast("$tag selected tab unfocused", decor, listOf("tab" to it), errors)
            }
            val otherTabs = (0 until tabs.tabCount).filter { it != tabs.selectedTabPosition }
                .mapNotNull { i ->
                    tabs.getTabAt(i)?.view?.let { firstText(it) }?.let { "tab$i" to it }
                }
            checkContrast("$tag unselected tabs", decor, otherTabs, errors)

            val unfocused = mutableListOf<Pair<String, TextView>>()
            for (i in 0 until list.childCount) {
                val row = list.getChildAt(i) ?: continue
                for ((name, text) in cardTexts(row)) {
                    if (text.id == R.id.textView) checkBody("$tag card title", text, errors)
                    if (onScreen(text, decor)) unfocused.add("${name}$i" to text)
                }
            }
            checkContrast("$tag cards unfocused", decor, unfocused, errors)

            for (pos in listOf(0, 1)) {
                val row = list.findViewHolderForAdapterPosition(pos)?.itemView ?: continue
                if (!row.requestFocus()) errors.add("$tag card $pos did not take focus")
                idle(500)
                brightBackdrop(ambient, list)
                layoutScreen()
                val cover = row.findViewById<View>(R.id.cover)
                if (cover.scaleX <= 1.02f) {
                    errors.add("$tag card $pos cover did not grow: ${cover.scaleX}")
                }
                clipProblem(decor, cover)?.let { errors.add("$tag card $pos cover clipped: $it") }
                checkContrast("$tag card $pos focused", decor, cardTexts(row), errors)
            }

            val headerButtons = listOf(
                R.id.button_order to R.id.text_order,
                R.id.button_length to R.id.text_length,
                R.id.button_time to R.id.text_time,
                R.id.button_zone to R.id.text_zone
            ).filter { (id, _) -> root.findViewById<View>(id).isShown }
            for ((buttonId, textId) in headerButtons) {
                val button = root.findViewById<View>(buttonId)
                val label = button.findViewById<TextView>(textId)
                checkBody("$tag filter $buttonId", label, errors)
                checkContrast(
                    "$tag filter $buttonId unfocused",
                    decor,
                    listOf("l" to label),
                    errors
                )
                button.requestFocus()
                idle(300)
                brightBackdrop(ambient, list)
                checkContrast(
                    "$tag filter $buttonId focused",
                    decor,
                    listOf("label" to label),
                    errors
                )
                focusIndicator("$tag filter $buttonId", button, decor, null, errors)
            }

            selectedTab.requestFocus()
            idle(200)
            brightBackdrop(ambient, list)
            firstText(selectedTab)?.let {
                checkContrast("$tag tab focused", decor, listOf("tab" to it), errors)
            }
        }

        val card0 = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
        card0.requestFocus()
        idle(200)
        val toRight = go(card0, View.FOCUS_RIGHT, errors, "$tabName card0 RIGHT")
        if (toRight == null || !inside(list, toRight) || toRight === card0) {
            errors.add("$tabName card0 RIGHT stuck -> ${desc(toRight)}")
        }
        card0.requestFocus()
        idle(200)
        val toDown = go(card0, View.FOCUS_DOWN, errors, "$tabName card0 DOWN")
        if (toDown == null || !inside(list, toDown) || toDown === card0) {
            errors.add("$tabName card0 DOWN stuck -> ${desc(toDown)}")
        }
        card0.requestFocus()
        idle(200)
        val up = go(card0, View.FOCUS_UP, errors, "$tabName card0 UP")
        if (up == null || !inside(tabs, up)) {
            errors.add("$tabName card0 UP did not reach tabs -> ${desc(up)}")
        }
        val fromTabDown = if (up != null && inside(tabs, up)) {
            go(up, View.FOCUS_DOWN, errors, "$tabName tab DOWN")
        } else {
            null
        }
        if (fromTabDown == null || !inside(list, fromTabDown)) {
            errors.add("$tabName tab DOWN did not return to list -> ${desc(fromTabDown)}")
        }
        if (tabIndex == 2) {
            val middle = checkNotNull(tabs.getTabAt(2)).view
            middle.requestFocus()
            idle(200)
            val left = go(middle, View.FOCUS_LEFT, errors, "$tabName tab2 LEFT")
            if (left == null || !inside(tabs, left)) {
                errors.add("$tabName tab2 LEFT left tab row -> ${desc(left)}")
            }
            middle.requestFocus()
            idle(200)
            val right = go(middle, View.FOCUS_RIGHT, errors, "$tabName tab2 RIGHT")
            if (right == null || !inside(tabs, right)) {
                errors.add("$tabName tab2 RIGHT left tab row -> ${desc(right)}")
            }
        }
    }

    @Test
    fun searchResultTabsMeetStandardAcrossThemesAndBrightCovers() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2, "classic" to 3)) {
            val levels = when (theme) {
                2 -> listOf("light" to null)
                3 -> listOf("wallpaper" to null, "std" to 0.34f, "high" to 0.5f)
                else -> listOf("std" to 0.34f, "high" to 0.5f)
            }
            val page = openSearch(theme)
            for (tabIndex in 0 until 5) {
                checkTab(name, page, tabIndex, levels, errors)
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
