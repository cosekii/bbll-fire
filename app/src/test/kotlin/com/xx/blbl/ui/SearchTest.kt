package com.xx.blbl.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.network.response.SearchSuggestWrapper
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.search.SearchFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@Suppress("DEPRECATION")
class SearchTest : SearchPageTest() {
    /** Opens the page of the top bar. */
    private fun open(arguments: Bundle? = null): SearchFragment {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        return show(SearchFragment().also { it.arguments = arguments })
    }

    private fun search(vararg kinds: Pair<String, List<String>>): SearchFragment {
        val page = open(bundleOf("keyword" to "cats"))
        assertEquals(listOf<Any?>("cats"), sent(ALL))
        answerAll(*kinds)
        return page
    }

    private fun Fragment.key(name: String) {
        val keyboard = view<View>(R.id.view_keyboard)
        val found = ArrayList<View>()
        keyboard.findViewsWithText(found, name, View.FIND_VIEWS_WITH_TEXT)
        found.first { (it as TextView).text.toString() == name }.performClick()
        idle()
    }

    private fun Fragment.keyboardButton(id: Int) {
        view<View>(R.id.view_keyboard).findViewById<View>(id).performClick()
        idle()
    }

    @Test
    fun suggestsWhileTyping() {
        recent("one", "two")
        val page = open()
        hotWords()
        assertEquals(listOf("Hot 1", "Hot 2", "Hot 3"), page.words(R.id.recycler_view_end))
        val hot = page.view<RecyclerView>(R.id.recycler_view_end).row(0)
        assertEquals(listOf(true), hot.shown(R.id.image_icon))
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("shows the newest term first") {
            page.words(R.id.recycler_view_center) == listOf("two", "one")
        }
        page.key("C")
        page.key("A")
        assertEquals("CA", page.typed())
        assertEquals(listOf<Any?>("CA"), sent(SUGGEST))
        val late = callback(SUGGEST)
        page.key("T")
        suggest("cat", "cattle")
        assertEquals(listOf("cat", "cattle"), page.words(R.id.recycler_view_center))
        assertEquals(listOf(false), center.row(0).shown(R.id.image_icon))
        late.onResponse(json<Base2Response<SearchSuggestWrapper>>("""{"result":{"tag":[]}}"""))
        idle()
        assertEquals("an old answer comes too late", 2, center.adapter?.itemCount)

        center.row(0).performLongClick()
        idle()
        assertEquals("only recent terms can be removed", null, dialog())
        page.keyboardButton(R.id.button_back)
        assertEquals("CA", page.typed())
        page.keyboardButton(R.id.button_back)
        page.keyboardButton(R.id.button_back)
        assertEquals("", page.typed())
        assertEquals(listOf("two", "one"), page.words(R.id.recycler_view_center))
        assertEquals(listOf(true), center.row(0).shown(R.id.image_icon))
        page.key("D")
        suggest("dog")
        page.keyboardButton(R.id.button_clear)
        assertEquals("", page.typed())
        assertEquals(listOf("two", "one"), page.words(R.id.recycler_view_center))
        page.keyboardButton(R.id.button_search)
        assertEquals(text(R.string.empty_keyword), lastToast())
        assertTrue(asked(ALL).isEmpty())
        page.key("D")
        suggest("dog")
        fail(SUGGEST, IOException())
        center.row(0).performClick()
        idle()
        assertEquals("dog", page.typed())
        assertEquals(listOf<Any?>("dog"), sent(ALL))
    }

    @Test
    fun keepsRecentTerms() {
        val long = "x".repeat(91)
        recent(long, "one")
        val page = open()
        waitFor("shows them") { page.words(R.id.recycler_view_center) == listOf("one", long) }
        page.view<EditText>(R.id.edit_text).run {
            setText(" one ")
            onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        }
        idle()
        assertEquals(listOf<Any?>("one"), sent(ALL))
        answerAll()
        waitFor("drops the oldest when they get long") { keptTerms() == listOf("one") }
        leave()
        idle()
        assertEquals(listOf("one"), page.words(R.id.recycler_view_center))
        page.view<RecyclerView>(R.id.recycler_view_center).row(0).performLongClick()
        idle()
        (dialog() as AlertDialog)
            .getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        waitFor("forgets it") { keptTerms() == emptyList<String>() }
        assertFalse(page.sees(R.id.recycler_view_center))
    }

    @Test
    fun hasATabForEveryKindFound() {
        val page = search(
            "video" to items(1..2),
            "media_bangumi" to items(3..3),
            "media_ft" to items(4..4),
            "live_room" to listOf(item(5))
        )
        val names = listOf(
            R.string.video,
            R.string.animation,
            R.string.film_and_television,
            R.string.live,
            R.string.user
        ).map(::text)
        assertEquals(names, page.tabs())
        assertTrue(page.sees(R.id.view_search_result))
        assertFalse(page.sees(R.id.view_keyboard) || page.sees(R.id.recycler_view_end))
        assertEquals("the first ones are there at once", listOf("v1", "v2"), page.titles())
        val kinds = listOf(
            SearchType.Video,
            SearchType.Animation,
            SearchType.FilmAndTv,
            SearchType.LiveRoom,
            SearchType.User
        )
        val columns = listOf(4, 6, 6, 4, 6)
        for ((tab, kind) in kinds.withIndex()) {
            page.choose(tab)
            val request = listOf<Any?>(kind, "cats", 1, "totalrank", 0, 0, 0)
            assertTrue("$kind", asked(KIND).any { it.dropLast(1) == request })
            val layout = page.found().layoutManager as GridLayoutManager
            assertEquals(columns[tab], layout.spanCount)
            assertEquals("$kind", tab == 0, page.sees(R.id.button_order))
            assertEquals("$kind", tab == 0, page.sees(R.id.button_length))
            assertEquals("$kind", tab == 0, page.sees(R.id.button_time))
            assertEquals("$kind", tab == 0, page.sees(R.id.button_zone))
        }
        assertEquals(text(R.string.search_result_loading), "${page.status().text}")
        assertFalse(page.status().isFocusable)
        page.reloadContent()
        answerAll("video" to emptyList(), "media_ft" to items(1..1))
        assertEquals(listOf(names[2], names[4]), page.tabs())
    }

    @Test
    fun loadsMoreResults() {
        val page = search("video" to items(1..2))
        answerKind(items(1..20), 3)
        val list = page.found()
        assertEquals(21, list.adapter?.itemCount)
        list.scrollToPosition(20)
        idle()
        assertEquals(2, sent(KIND)[2])
        fail(KIND, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        assertEquals(21, list.adapter?.itemCount)
        list.row(19).requestFocus()
        press(list, KeyEvent.KEYCODE_DPAD_DOWN)
        idle()
        assertEquals("DOWN tries again", 2, sent(KIND)[2])
        answerKind(items(21..30), 2)
        assertEquals((1..30).map { "v$it" }, page.titles())
        val requests = asked(KIND).size
        list.scrollToPosition(0)
        list.scrollToPosition(29)
        idle()
        assertEquals("that was the end", requests, asked(KIND).size)
        page.reloadContent()
        answerAll("video" to emptyList(), "live_room" to items(1..1))
        answerKind(items(1..42))
        assertEquals("a full page may have another", 43, page.found().adapter?.itemCount)
    }

    /** Bilibili sends the first results twice, in another order and with others among them. */
    @Test
    fun keepsTheResultsThatAreOnTheScreen() {
        val page = search("video" to items(1..6))
        page.found().row(4).requestFocus()
        answerKind(items(listOf(5, 9, 1, 8)), 2)
        assertEquals("v5", focusedTitle())
        page.found().scrollToPosition(7)
        idle()
        answerKind(items(listOf(6, 10)), 2)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 9, 8, 10).map { "v$it" }, page.titles())
    }

    @Test
    fun tryingAgainLeadsToTheResults() {
        val page = search("video" to emptyList())
        fail(KIND, IOException())
        idle()
        page.status().requestFocus()
        page.status().performClick()
        idle()
        assertTrue(page.status().isFocused)
        fail(KIND, IOException())
        idle()
        assertTrue(page.status().isFocused)
        page.status().performClick()
        answerKind(listOf("""{"mid":"7","uname":"Ann"}""", """{"mid":"8","uname":"Bob"}"""))
        assertEquals("Ann", focusedTitle())
    }

    private fun focusedTitle() = activity.window.decorView.findFocus().label(R.id.textView)

    @Test
    fun anEmptyPageIsTheLast() {
        val page = search("video" to emptyList())
        answerKind(emptyList(), 5)
        assertEquals(0, page.found().adapter?.itemCount)
    }

    @Test
    fun saysWhyThereAreNoResults() {
        val page = search("video" to emptyList())
        assertEquals(listOf(text(R.string.user)), page.tabs())
        fail(KIND, IOException())
        idle()

        fun retry(reason: Int) = app.getString(R.string.search_result_retry, text(reason))
        assertEquals(retry(R.string.no_connection), "${page.status().text}")
        assertTrue(page.status().isFocusable)
        page.status().performClick()
        assertEquals(1, sent(KIND)[2])
        answerKind(emptyList())
        assertEquals(retry(R.string.search_empty), "${page.status().text}")
        page.status().performClick()
        answer(KIND, json<BaseResponse<SearchResponseWrapper>>("""{"code":-1,"message":"no"}"""))
        idle()
        assertTrue("no" in page.status().text)
        page.status().performClick()
        val late = callback(KIND)
        page.reloadContent()
        answerAll("video" to emptyList())
        answerKind(listOf("""{"mid":"7","uname":"Ann","usign":"hi","upic":"//u"}"""))
        assertFalse(page.status().visibility == View.VISIBLE)
        late.onFailure(IOException())
        idle()
        assertEquals(listOf("Ann"), page.titles())
        assertEquals("hi", page.found().row(0).label(R.id.text_sub))
        page.found().row(0).performClick()
        idle()
        assertTrue(opened is UserSpaceFragment)
        val user = opened.requireArguments()
        assertEquals(
            "7, Ann, //u",
            listOf("mid", "name", "avatar").map { user.getString(it) }.joinToString()
        )
    }

    @Test
    fun sortsTheVideos() {
        val page = search("video" to items(1..2), "live_room" to items(1..1))
        page.view<View>(R.id.button_order).performClick()
        idle()
        val list = (dialog() as AlertDialog).listView
        assertEquals(6, list.adapter.count)
        assertEquals(0, list.checkedItemPosition)
        list.performItemClick(null, 1, 1)
        idle()
        assertEquals(listOf<Any?>(SearchType.Video, "cats", 1, "click", 0, 0, 0), sent(KIND))
        assertEquals("not the unsorted ones", emptyList<String>(), page.titles())
        assertEquals("最多点击", "${page.view<TextView>(R.id.text_order).text}")
        page.choose(1)
        assertEquals("totalrank", sent(KIND)[3])
        page.view<View>(R.id.button_order).performClick()
        idle()
        assertEquals(1, (dialog() as AlertDialog).listView.checkedItemPosition)
    }

    @Test
    fun goesDownToTheOnlyVideo() {
        val page = search("video" to items(1..1))
        val order: View = page.view(R.id.button_order)
        assertSame(page.found().row(0), order.focusSearch(View.FOCUS_DOWN))
    }

    @Test
    fun findsVideosOfOneLength() {
        val page = search("video" to items(1..2), "live_room" to items(1..1))
        page.view<View>(R.id.button_length).performClick()
        idle()
        val list = (dialog() as AlertDialog).listView
        assertEquals(5, list.adapter.count)
        assertEquals(0, list.checkedItemPosition)
        list.performItemClick(null, 4, 4)
        idle()
        assertEquals(listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 4, 0, 0), sent(KIND))
        assertEquals("not those of any length", emptyList<String>(), page.titles())
        assertEquals("60 分钟以上", "${page.view<TextView>(R.id.text_length).text}")
        page.choose(1)
        assertEquals("only videos have one", 0, sent(KIND)[4])
        page.view<View>(R.id.button_length).performClick()
        idle()
        assertEquals(4, (dialog() as AlertDialog).listView.checkedItemPosition)
    }

    @Test
    fun findsNewVideos() {
        val page = search("video" to items(1..2), "live_room" to items(1..1))
        page.view<View>(R.id.button_time).performClick()
        idle()
        val list = (dialog() as AlertDialog).listView
        val names = listOf("全部时间", "一天内", "一周内", "一个月内", "半年内", "一年内")
        assertEquals(names, names.indices.map(list::getItemAtPosition))
        assertEquals(0, list.checkedItemPosition)
        list.performItemClick(null, 2, 2)
        idle()
        assertEquals(listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 0, 7, 0), sent(KIND))
        assertEquals("not the older ones", emptyList<String>(), page.titles())
        assertEquals("一周内", "${page.view<TextView>(R.id.text_time).text}")
        page.choose(1)
        assertEquals("only videos have a time", 0, sent(KIND)[5])
        page.view<View>(R.id.button_time).performClick()
        idle()
        assertEquals(2, (dialog() as AlertDialog).listView.checkedItemPosition)
    }

    @Test
    fun showsWhatItKnowsOfAVideo() {
        val page = search(
            "video" to listOf(
                item(1, ""","author":"Bob","play":12345,"danmaku":7,"duration":"3:5""""),
                item(2, ""","online":12,"uname":"Ann"""")
            )
        )
        assertEquals(listOf("v1", "Bob", "1.2万", "7", "03:05"), page.found().row(0).texts())
        assertEquals(listOf("v2", "Ann", "12", null, null), page.found().row(1).texts())
        page.found().row(1).performClick()
        idle()
        assertTrue(opened is PlaybackFragment)
        assertEquals("v2", (opened.arguments?.getSerializable("model") as VideoModel).title)
        assertEquals(null, opened.arguments?.getSerializable("list"))
        leave()
        idle()
        account.continuationMode = 2
        page.found().row(0).performClick()
        idle()
        val after = opened.arguments?.getSerializable("list") as List<*>?
        account.continuationMode = 0
        assertEquals(listOf("v2"), after?.map { (it as VideoModel).title })
    }

    @Test
    fun opensALiveRoom() {
        val page = search("live_room" to emptyList(), "video" to emptyList())
        page.reloadContent()
        answerAll("live_room" to items(1..1))
        answerKind(listOf("""{"roomid":8,"title":"r","uname":"Ann","online":3,"cover":"//c"}"""))
        assertEquals(listOf("r", "Ann", "3", null, null), page.found().row(0).texts())
        page.found().row(0).performClick()
        idle()
        val room = opened.arguments?.getSerializable("model") as VideoModel
        assertEquals("https://live.bilibili.com/8", room.redirect_url)
        assertEquals("8, Ann", "${room.aid}, ${room.owner?.name}")
    }

    @Test
    fun opensASeries() {
        val badge = """[{"text":"VIP","bg_color_night":"#ff0000"}]"""
        val page = search(
            "media_bangumi" to listOf(
                item(1, ""","pgc_season_id":5,"desc":"about","badges":$badge"""),
                item(2)
            )
        )
        val series = page.found().row(0)
        assertEquals(
            listOf("v1", "about", "VIP"),
            listOf(R.id.textView, R.id.text_sub, R.id.text_badge).map { series.label(it) }
        )
        assertEquals(null, page.found().row(1).label(R.id.text_badge))
        series.performClick()
        idle()
        assertTrue(opened is SeriesDetailFragment)
        assertEquals(5L, opened.arguments?.getLong("seasonId"))
    }

    @Test
    fun backLeavesTheResults() {
        val page = search("video" to items(1..2))
        leave()
        idle()
        assertFalse(page.sees(R.id.view_search_result))
        assertTrue(page.sees(R.id.view_keyboard) && page.sees(R.id.recycler_view_end))
        assertEquals("", page.typed())
        assertEquals(listOf("cats"), page.words(R.id.recycler_view_center))
        page.view<RecyclerView>(R.id.recycler_view_center).row(0).performClick()
        idle()
        fail(ALL, IOException())
        idle()
        assertTrue(page.showsStatus())
        leave()
        idle()
        assertFalse(page.showsStatus())
        page.reloadContent()
        val refusal = """{"code":-1,"message":"no"}"""
        answer(ALL, json<BaseResponse<SearchAllResponseData>>(refusal))
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        answer(ALL, json<BaseResponse<SearchAllResponseData>>("{}"))
        idle()
        assertFalse(page.showsStatus())
        assertFalse(page.sees(R.id.view_search_result))
    }

    @Test
    fun backFromResultsFocusesTheHotWordItCameFrom() {
        val page = open()
        hotWords()
        val row = page.view<RecyclerView>(R.id.recycler_view_end).row(1)
        assertTrue(row.requestFocus())
        row.performClick()
        idle()
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))
        leave()
        idle()
        assertFalse(page.sees(R.id.view_search_result))
        assertTrue("focus was ${activity.window.decorView.findFocus()}", row.isFocused)
    }

    @Test
    fun backFromResultsLandsOnTheHistoryTermItCameFrom() {
        recent("one", "two")
        val page = open()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("recent terms") { page.words(R.id.recycler_view_center) == listOf("two", "one") }
        val row = center.row(0)
        assertTrue(row.requestFocus())
        row.performClick()
        idle()
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))
        leave()
        idle()
        assertFalse(page.sees(R.id.view_search_result))
        assertTrue("focus is in the recent terms list", center.hasFocus())
        assertEquals(0, center.getChildAdapterPosition(center.focusedChild))
    }

    @Test
    fun backGoesToTheFirstPage() {
        activity.selectTab(5)
        idle()
        assertTrue(opened is SearchFragment)
        leave()
        idle()
        assertEquals(0, activity.selectedTab)
    }

    @Test
    fun phoneInputNeedsANetwork() {
        val page = open()
        page.view<View>(R.id.button_phone_input).performClick()
        idle()
        assertTrue(dialog() != null || lastToast() == "电视没有连上局域网")
    }
}
