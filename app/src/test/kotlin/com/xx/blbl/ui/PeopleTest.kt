@file:Suppress("DEPRECATION")

package com.xx.blbl.ui

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.user.CollectionsFragment
import com.xx.blbl.ui.user.PostsFragment
import com.xx.blbl.ui.user.RelationshipListFragment
import com.xx.blbl.ui.user.UserSearchFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VIDEOS = "getUserDynamic"
private const val RELATION = "checkUserRelation"
private const val SPACE = "getUserSpace"
private const val FOLLOW = "userRelationModify"
private const val COLLECTIONS = "getCollections"
private const val COLLECTED = "getCollectionVideos"
private const val FOUND = "searchUserVideos"

/** The page of a user and the lists of users. */
class PeopleTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private fun space(signedIn: Boolean = false) = show(
        UserSpaceFragment().apply {
            arguments = bundleOf("mid" to "5", "name" to "Ann", "avatar" to "//a")
        }
    ).also { account.signedIn = signedIn }

    private fun videos(ids: Iterable<Int>) {
        val answer = """{"data":{"archives":${ids.map(::plain)}}}"""
        answer(VIDEOS, json<BaseResponse<UserDynamicResponse>>(answer))
        idle()
    }

    private fun UserSpaceFragment.titles(rows: IntRange) =
        rows.map { list().row(it).label(R.id.textView)?.removePrefix("video ") }

    private val UserSpaceFragment.button get() =
        list().row(0).findViewById<TextView>(R.id.button_follow)

    private fun relation(attribute: Int) {
        val answer = """{"data":{"attribute":$attribute}}"""
        answer(RELATION, json<BaseResponse<CheckRelationModel>>(answer))
        idle()
    }

    @Test
    fun showsAUserAboveTheVideos() {
        val page = space()
        assertEquals(listOf<Any?>("5", 1, 20), asked(VIDEOS).last().dropLast(1))
        videos(1..20)
        val layout = page.list().layoutManager as GridLayoutManager
        assertEquals(listOf(4, 1), listOf(0, 1).map(layout.spanSizeLookup::getSpanSize))
        val header = page.list().row(0)
        page.button.requestFocus()
        idle()
        assertTrue(page.button.scaleX > 1f)
        val row = page.button.parent as ViewGroup
        val pv = row.parent as ViewGroup
        assertFalse("cuts grown button", row.clipChildren || row.clipToPadding || pv.clipChildren)
        assertEquals("Ann", header.label(R.id.text_title))
        assertEquals(null, header.label(R.id.text_subtitle))
        val info = """{"data":{"name":"Anna","sign":"hello","face":"//f","top_photo":"//t"}}"""
        answer(SPACE, json<BaseResponse<UserSpaceInfo>>(info))
        idle()
        assertEquals("Anna", header.label(R.id.text_title))
        assertEquals("hello", header.label(R.id.text_subtitle))
        assertEquals((1..20).map { "$it" }, page.titles(1..20))
        assertEquals(2, asked(VIDEOS).last()[1])
        fail(VIDEOS, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        page.list().scrollToPosition(0)
        idle()
        page.list().scrollToPosition(20)
        idle()
        assertEquals("tries the same page again", 2, asked(VIDEOS).last()[1])
        videos(21..22)
        assertEquals(listOf("20", "21", "22"), page.titles(20..22))
        val sent = asked(VIDEOS).size
        videos(emptyList())
        page.list().scrollToPosition(0)
        page.list().scrollToPosition(22)
        idle()
        assertEquals("that was the end", sent, asked(VIDEOS).size)
    }

    @Test
    fun saysThatAUserHasNoVideos() {
        val page = space()
        val note: View = page.requireView().findViewById(R.id.text_no_videos)
        assertFalse(note.isShown)
        videos(emptyList())
        assertTrue(note.isShown)
        assertTrue("the header stays", page.button.isShown)
        page.reloadContent()
        videos(1..2)
        assertFalse(note.isShown)
        activity.back()
        idle()
        assertFalse("the remote's back key still leaves the page", page.isAdded)
    }

    @Test
    fun followsWithoutKnowingTheRelation() {
        val page = space(signedIn = true)
        videos(1..1)
        fail(RELATION, IOException())
        page.button.performClick()
        assertEquals(listOf<Any?>("5", 1), asked(FOLLOW).last().dropLast(1))
        answer(FOLLOW, json<BaseBaseResponse>("""{"code":22014,"message":"twice"}"""))
        idle()
        assertEquals("was followed before", text(R.string.followed), "${page.button.text}")
        assertEquals("nothing to complain about", null, lastToast())
        answer(RELATION, json<BaseResponse<CheckRelationModel>>("""{"code":-352,"data":{}}"""))
        idle()
        assertEquals("a refusal tells nothing", text(R.string.followed), "${page.button.text}")
    }

    @Test
    fun followsAUser() {
        val page = space(signedIn = true)
        videos(1..1)
        relation(0)
        assertEquals(text(R.string.follow), "${page.button.text}")
        page.button.performClick()
        assertEquals(listOf<Any?>("5", 1), asked(FOLLOW).last().dropLast(1))
        answer(FOLLOW, json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(text(R.string.followed), "${page.button.text}")
        page.button.performClick()
        assertEquals(2, asked(FOLLOW).last()[1])
        fail(FOLLOW, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        answer(FOLLOW, json<BaseBaseResponse>("""{"code":22,"message":"not now"}"""))
        idle()
        assertEquals("not now（22）", lastToast())
        assertEquals(text(R.string.followed), "${page.button.text}")
        relation(6)
        assertEquals(text(R.string.follow_as_friend), "${page.button.text}")
        fail(RELATION, IOException())
        fail(SPACE, IOException())
        idle()
        assertEquals("Ann", page.list().row(0).label(R.id.text_title))
    }

    @Test
    fun opensAVideoOfAUser() {
        val page = space()
        fail(VIDEOS, IOException())
        idle()
        assertTrue(page.showsStatus())
        assertEquals("once is enough", null, lastToast())
        val sent = asked(SPACE).size
        page.reloadContent()
        videos(1..3)
        assertFalse(page.showsStatus())
        assertTrue("asks who it is again", asked(SPACE).size > sent)
        relation(2)
        assertEquals(text(R.string.followed), "${page.button.text}")
        val card = page.list().row(2)
        card.requestFocus()
        card.performClick()
        idle()
        assertTrue(opened is PlaybackFragment)
        assertEquals(2L, (opened.arguments?.getSerializable("model") as VideoModel).aid)
        leave()
        idle()
        assertTrue("the focus comes back", card.isFocused)
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    private val UserSpaceFragment.years get() =
        list().row(0).findViewById<TextView>(R.id.button_years)

    /** Page [page] of 70: June 2024, from 31 June 2022, from 41 March, from 56 June 2021. */
    private fun dated(page: Int) {
        assertEquals("the page it asks for", page, asked(VIDEOS).last()[1])
        val rows = ((page - 1) * 20 + 1..minOf(page * 20, 70)).map {
            val day = when {
                it <= 30 -> 1718409600
                it <= 40 -> 1655251200
                it <= 55 -> 1647216000
                else -> 1623715200
            }
            """{"aid":$it,"title":"video $it","pubdate":$day}"""
        }
        val answer = """{"data":{"archives":$rows,"page":{"count":70}}}"""
        answer(VIDEOS, json<BaseResponse<UserDynamicResponse>>(answer))
        idle()
    }

    private fun pick(position: Int, names: List<String>) {
        val options = (dialog() as AlertDialog).listView
        assertEquals(names, (0 until options.count).map(options::getItemAtPosition))
        options.performItemClick(null, position, position.toLong())
        idle()
    }

    private fun UserSpaceFragment.choose(position: Int) {
        years.requestFocus()
        years.performClick()
        dated(4)
        pick(position, listOf("全部时间", "2024年", "2023年", "2022年", "2021年"))
    }

    private fun months(range: IntRange) = listOf("全年") + range.reversed().map { "${it}月" }

    @Test
    fun showsTheVideosOfAYear() {
        val page = space()
        assertFalse("not before it knows", page.years.isShown)
        dated(1)
        assertEquals("全部时间", "${page.years.text}")
        assertEquals("18", page.titles(18..18).single())
        val next = callback(VIDEOS)
        page.choose(3)
        pick(0, months(1..12))
        page.years.performClick()
        assertEquals("already looking", 2, asked(VIDEOS).last()[1])
        val old = """{"data":{"archives":[${plain(99)}]}}"""
        next.onResponse(json<BaseResponse<UserDynamicResponse>>(old))
        idle()
        assertEquals("the page before the choice", 1, page.list().adapter?.itemCount)
        val late = callback(VIDEOS)
        dated(2)
        dated(1)
        dated(2)
        assertEquals("2022年", "${page.years.text}")
        assertTrue("the focus stays", page.years.isFocused)
        assertEquals((31..33).map { "$it" }, page.titles(1..3))
        dated(3)
        assertEquals("55", page.titles(25..25).single())
        assertEquals("and no older one", 26, page.list().adapter?.itemCount)
        val sent = asked(VIDEOS).size
        page.list().scrollToPosition(0)
        page.list().scrollToPosition(25)
        idle()
        assertEquals("that was the year", sent, asked(VIDEOS).size)
        page.choose(0)
        late.onResponse(json<BaseResponse<UserDynamicResponse>>("""{"data":{"archives":[]}}"""))
        idle()
        dated(1)
        assertEquals("1", page.titles(1..1).single())
        assertEquals("全部时间", "${page.years.text}")
    }

    @Test
    fun showsTheVideosOfAMonth() {
        val page = space()
        dated(1)
        page.choose(3)
        pick(10, months(1..12))
        dated(2)
        dated(3)
        dated(3)
        assertEquals("2022年3月", "${page.years.text}")
        assertEquals((41..55).map { "$it" }, page.titles(1..15))
        assertEquals("only that month", 16, page.list().adapter?.itemCount)
    }

    @Test
    fun saysThatAYearHasNoVideos() {
        val page = space()
        dated(1)
        page.choose(2)
        pick(0, months(1..12))
        fail(VIDEOS, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        idle()
        dated(2)
        dated(1)
        dated(2)
        val note: TextView = page.requireView().findViewById(R.id.text_no_videos)
        assertTrue(note.isShown)
        assertEquals(text(R.string.no_videos_then), "${note.text}")
        page.choose(1)
        pick(6, months(1..6))
        assertFalse("only when it is known", note.isShown)
    }

    private fun collections(total: Int, seasons: String = "", series: String = "") {
        val rows = """"seasons_list":[$seasons],"series_list":[$series]"""
        val lists = """{"page":{"total":$total},$rows}"""
        val answer = """{"data":{"items_lists":$lists}}"""
        answer(COLLECTIONS, json<BaseResponse<CollectionsResponse>>(answer))
        idle()
    }

    private fun collected(ids: Iterable<Int>, total: Int) {
        val answer = """{"data":{"archives":${ids.map(::plain)},"page":{"total":$total}}}"""
        answer(COLLECTED, json<BaseResponse<CollectionVideosResponse>>(answer))
        idle()
    }

    @Test
    fun searchesTheVideosOfAUser() {
        val page = space()
        videos(1..3)
        val button: View = page.list().row(0).findViewById(R.id.button_search)

        fun search(words: String) {
            button.performClick()
            idle()
            val prompt = dialog() as AlertDialog
            checkNotNull(prompt.window).decorView.all().filterIsInstance<EditText>().single()
                .setText(words)
            prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            idle()
        }
        search(" ")
        assertEquals("nothing to search for", page, opened)
        search(" cat ")
        val found = opened as UserSearchFragment
        assertEquals("Ann：cat", found.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>("5", "cat", 1, 30), asked(FOUND).last().dropLast(1))
        val videos = """{"aid":1,"title":"a","stat":{"view":7}}"""
        answer(
            FOUND,
            json<BaseResponse<CollectionVideosResponse>>(
                """{"data":{"archives":[$videos],"page":{"total":31}}}"""
            )
        )
        idle()
        val card = found.list().row(0)
        assertTrue(card.isFocused)
        assertEquals("7", card.label(R.id.text_play_count))
        assertEquals("the search does not tell", "—", card.label(R.id.text_danmaku_count))
        assertEquals("the total tells of more", 2, asked(FOUND).last()[2])
    }

    @Test
    fun opensTheCollectionsOfAUser() {
        val page = space()
        videos(1..3)
        val button: View = page.list().row(0).findViewById(R.id.button_collections)
        assertFalse("not before it is known", button.isShown)
        collections(0)
        assertFalse("nothing to open", button.isShown)
        collections(21)
        assertTrue(button.isShown)
        val park: View = page.requireView().findViewById(R.id.view_park)
        val fromTop = checkNotNull(park.focusSearch(View.FOCUS_DOWN))
        assertTrue(
            "down from the top of the page lands on the user's header",
            page.list().row(0).all().any { it === fromTop }
        )
        button.requestFocus()
        button.performClick()
        idle()
        val list = opened as CollectionsFragment
        assertEquals(text(R.string.collections), list.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>("5", 1, 20), asked(COLLECTIONS).last().dropLast(1))
        collections(
            21,
            """{"meta":{"mid":5,"season_id":7,"name":"season","total":31}}""",
            """{"meta":{"mid":5,"series_id":8,"name":"series","total":2}}"""
        )
        assertEquals("the total tells of more", 2, asked(COLLECTIONS).last()[1])
        collections(21, series = """{"meta":{"mid":5,"series_id":9,"name":"last"}}""")
        assertFalse(list.hasMore())
        assertEquals(listOf(7L, 0L, 0L), list.rows.map { (it as CollectionModel).season_id })
        val card = list.list().row(0)
        assertEquals("season" to "31个视频", card.label(R.id.textView) to card.label(R.id.text_sub))
        assertTrue(card.isFocused)
        card.performClick()
        idle()
        val videos = opened as CollectionFragment
        assertEquals("season", videos.requireView().label(R.id.text_main_title))
        assertEquals(7L, (asked(COLLECTED).last()[0] as CollectionModel).season_id)
        collected(1..30, 31)
        waitFor("focus on the first video") { videos.focused() == "1" }
        videos.list().scrollToPosition(29)
        idle()
        assertEquals(2, asked(COLLECTED).last()[1])
        collected(31..31, 31)
        videos.shows(*(1..31).toList().toTypedArray())
        assertFalse(videos.hasMore())
        leave()
        leave()
        idle()
        assertTrue("the focus comes back", button.isFocused)
    }

    private fun people(type: Int) = show(
        RelationshipListFragment().apply {
            arguments = bundleOf("userId" to "5", "type" to type)
        }
    )

    private fun users(request: String, ids: Iterable<Int>) {
        val list = ids.map { """{"mid":"$it","uname":"u$it","sign":"s$it","face":"//$it"}""" }
        answer(request, json<BaseResponse<GetFollowUserWrapper>>("""{"data":{"list":$list}}"""))
        idle()
    }

    private fun RelationshipListFragment.ids() = rows.map { (it as UserInfoModel).mid }

    @Test
    fun listsTheFollowers() {
        val request = "getFollower"
        val page = people(1)
        assertEquals(text(R.string.my_follower), page.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>("5", 1), asked(request).last().dropLast(1))
        assertEquals(8, page.spanCount())
        users(request, 1..50)
        page.list().scrollToPosition(49)
        idle()
        assertEquals(2, asked(request).last()[1])
        val busy = ApiFailure.fromResponse(json<BaseBaseResponse>("""{"code":-502}"""))
        fail(request, checkNotNull(busy))
        idle()
        assertEquals(1, page.pageNumber)
        assertTrue("DOWN tries again", page.hasMore())
        page.loadPage(++page.pageNumber)
        users(request, 51..52)
        assertEquals((1..52).map { "$it" }, page.ids())
        assertTrue("a short page may be followed by another", page.hasMore())
        page.loadPage(++page.pageNumber)
        users(request, emptyList())
        assertFalse(page.hasMore())
        val card = page.list().row(1)
        assertEquals("u2" to "s2", card.label(R.id.textView) to card.label(R.id.text_sub))
        card.performClick()
        idle()
        val user = (opened as UserSpaceFragment).requireArguments()
        assertEquals("2, u2, //2", listOf("mid", "name", "avatar").joinToString { "${user[it]}" })
    }

    @Test
    fun saysWhyAListOfPeopleIsHidden() {
        val request = "getFollowing"
        val page = people(2)
        assertEquals(text(R.string.my_following), page.requireView().label(R.id.text_main_title))
        val refusal = """{"code":22115,"message":"private"}"""
        answer(request, json<BaseResponse<GetFollowUserWrapper>>(refusal))
        idle()
        assertTrue(page.showsStatus())
        assertTrue(page.requireView().label(R.id.text_error).orEmpty().startsWith("private"))
        page.reloadContent()
        users(request, emptyList())
        assertTrue(page.showsStatus())
        page.reloadContent()
        fail(request, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        users(request, 1..3)
        assertFalse(page.showsStatus())
        assertFalse(page.hasMore())
    }

    @Test
    fun opensThePostsOfSomebodyOneFollows() {
        val page = space()
        videos(1..3)
        val button: View = page.list().row(0).findViewById(R.id.button_posts)
        relation(0)
        assertFalse("Bilibili would send none", button.isShown)
        relation(2)
        assertTrue(button.isShown)
        button.performClick()
        idle()
        assertTrue(opened is PostsFragment)
        assertEquals("5", opened.arguments?.getString("userId"))
    }
}
