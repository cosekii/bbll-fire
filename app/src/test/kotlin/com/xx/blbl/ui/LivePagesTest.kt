@file:Suppress("DEPRECATION")

package com.xx.blbl.ui

import android.view.View
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.model.live.LiveRoomItem
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.LiveCategoryDetailListWrapper
import com.xx.blbl.network.response.LiveListWrapper
import com.xx.blbl.ui.live.LiveAreaFragment
import com.xx.blbl.ui.live.LiveCategoriesFragment
import com.xx.blbl.ui.live.LiveFragment
import com.xx.blbl.ui.live.LiveRecommendationsFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val AREAS = "getLiveArea"
private const val LANES = "getLiveList"
private const val ROOMS = "getLiveCategoryDetailList"

/** The pages of live rooms. */
class LivePagesTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private fun rooms(ids: Iterable<Int>) = ids.map {
        """{"roomid":$it,"title":"room $it","uname":"u$it","online":12345}"""
    }

    private fun lane(title: String?, ids: Iterable<Int>) =
        """{"module_info":${title?.let { """{"title":"$it"}""" }},"list":${rooms(ids)}}"""

    private fun lanes(hot: Iterable<Int>?, vararg lanes: String) {
        val data = """{"recommend_room_list":${hot?.let(::rooms)},"room_list":${lanes.toList()}}"""
        answer(LANES, json<BaseResponse<LiveListWrapper>>("""{"data":$data}"""))
        idle()
    }

    private fun Fragment.line(position: Int): View {
        list().scrollToPosition(position)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(position)).itemView
    }

    private fun View.cards(): RecyclerView = findViewById(R.id.recyclerView)

    /** The heading and the rooms of every row. */
    private fun Fragment.lines() = List(checkNotNull(list().adapter).itemCount) { position ->
        val row = line(position)
        val cards = row.cards()
        val ids = List(checkNotNull(cards.adapter).itemCount) {
            cards.row(it).label(R.id.textView)?.removePrefix("room ")
        }
        "${row.label(R.id.top_title)}: ${ids.joinToString(" ")}"
    }

    @Test
    fun hasATabForEveryArea() {
        val page = show(LiveFragment())
        val areas = """{"data":[{"name":"games","list":[]},{"name":"music"}]}"""
        answer(AREAS, json<BaseResponse<List<LiveAreaCategoryParent>>>(areas))
        idle()
        val tabs: TabLayout = page.requireView().findViewById(R.id.tabLayout)

        fun names() = List(tabs.tabCount) { "${tabs.getTabAt(it)?.text}" }
        assertEquals(listOf(text(R.string.recommend), "games", "music"), names())
        val pager: ViewPager = page.requireView().findViewById(R.id.viewPager)
        assertEquals(0, pager.currentItem)

        val sent = asked(LANES).size
        tabs.getTabAt(0)?.select()
        idle()
        assertEquals("choosing the open tab loads it again", sent + 1, asked(LANES).size)

        val refusal = ApiFailure.fromResponse(json<BaseBaseResponse>("""{"code":-502}"""))
        for (error in listOf(IOException(), checkNotNull(refusal))) {
            page.reloadContent()
            fail(AREAS, error)
            idle()
            assertTrue(page.showsStatus())
        }
        page.reloadContent()
        answer(AREAS, json<BaseResponse<List<LiveAreaCategoryParent>>>("{}"))
        idle()
        assertFalse(page.showsStatus())
        assertEquals(listOf(text(R.string.recommend)), names())
        page.reloadContent()
        leave()
        idle()
        answer(AREAS, json<BaseResponse<List<LiveAreaCategoryParent>>>(areas))
        fail(AREAS, IOException())
        idle()
    }

    /** Bilibili takes a while for the areas, which the recommended rooms do not need. */
    @Test
    fun showsRoomsBeforeTheAreasAreThere() {
        val page = show(LiveFragment())
        lanes(1..4)
        val rooms = page.childFragmentManager.fragments.first { it is LiveRecommendationsFragment }
        assertEquals(1, rooms.lines().size)
        assertFalse(page.requireView().findViewById<View>(R.id.loading_progress_bar).isShown)

        val tabs: TabLayout = page.requireView().findViewById(R.id.tabLayout)
        assertTrue(checkNotNull(tabs.getTabAt(0)).view.requestFocus())
        val areas = """{"data":[{"name":"games","list":[]}]}"""
        answer(AREAS, json<BaseResponse<List<LiveAreaCategoryParent>>>(areas))
        idle()
        assertEquals(2, tabs.tabCount)
        assertTrue("keeps the focus", checkNotNull(tabs.getTabAt(0)).view.isFocused)
        assertEquals("asks once", 1, asked(LANES).size)
    }

    @Test
    fun oneRetryLoadsRoomsAndAreas() {
        val page = show(LiveFragment())
        fail(LANES, IOException())
        fail(AREAS, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        answer(AREAS, json<BaseResponse<List<LiveAreaCategoryParent>>>("{}"))
        idle()
        assertFalse(page.showsStatus())
        assertEquals(2, asked(LANES).size)
    }

    /** The row of tabs is wide, so a button of the top bar may be nearer to the first card. */
    @Test
    fun upFromTheFirstRowGoesToTheTabs() {
        activity.findViewById<View>(R.id.button_live).performClick()
        idle()
        val areas = """{"data":[{"name":"games","list":[]}]}"""
        answer(AREAS, json<BaseResponse<List<LiveAreaCategoryParent>>>(areas))
        idle()
        lanes(1..4)
        val page = opened.childFragmentManager.fragments.first { it is LiveRecommendationsFragment }
        val tabs: View = opened.requireView().findViewById(R.id.tabLayout)
        repeat(4) {
            val card = page.line(0).cards().row(it)
            assertTrue(card.requestFocus())
            assertEquals("column $it", tabs, card.focusSearch(View.FOCUS_UP))
        }
    }

    @Test
    fun showsLanesOfFourRooms() {
        val page = show(LiveRecommendationsFragment())
        val hot = text(R.string.hot_live)
        lanes(1..5, lane("games", 1..4), lane("none", emptyList()), lane(null, 6..6))
        assertEquals(
            listOf("$hot: 1 2 3 4", "null: 5", "games: 1 2 3 4", "null: 6"),
            page.lines()
        )
        page.reloadContent()
        lanes(3..4, lane("games", 1..4))
        assertEquals("the hot ones are there already", listOf("games: 1 2 3 4"), page.lines())
        page.reloadContent()
        lanes(null, lane("games", 1..1))
        assertEquals(listOf("games: 1"), page.lines())

        val heading: View = page.line(0).findViewById(R.id.top_title)
        assertFalse(heading.isFocusable)
        val card = page.line(0).cards().row(0)
        assertEquals(listOf("room 1", "u1", "1.2万", null, null), card.texts())
        card.requestFocus()
        page.reloadContent()
        lanes(null, lane("music", 7..9))
        assertTrue("the focus stays in the list", page.list().hasFocus())

        page.line(0).cards().row(1).performClick()
        idle()
        val room = (opened as PlaybackFragment).arguments?.getSerializable("model") as VideoModel
        assertEquals("https://live.bilibili.com/8", room.redirect_url)
        assertEquals("8, room 8, u8", "${room.aid}, ${room.title}, ${room.owner?.name}")
    }

    @Test
    fun saysWhenThereAreNoLanes() {
        val page = show(LiveRecommendationsFragment())
        fail(LANES, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        lanes(1..1)
        assertFalse(page.showsStatus())
        page.reloadContent()
        answer(LANES, json<BaseResponse<LiveListWrapper>>("{}"))
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        lanes(1..1)
        page.followsEvents(LANES, "clickTab3", "clickLiveTopTab0", "keyMenuPress")
    }

    @Test
    fun opensAnArea() {
        val areas = (1..30).map { """{"id":$it,"parent_id":9,"name":"a$it"}""" } +
            """{"id":31,"parent_id":9,"area_v2_id":5,"area_v2_parent_id":2,"title":"new"}"""
        val category = json<LiveAreaCategoryParent>("""{"name":"games","list":$areas}""")
        val page = show(
            LiveCategoriesFragment().apply { arguments = bundleOf("category" to category) }
        )
        assertEquals(8, (page.list().layoutManager as GridLayoutManager).spanCount)
        val names = (1..30).map { "a$it" } + "new"
        assertEquals(names, List(31) { page.list().row(it).label(R.id.textView) })
        assertEquals(null, page.list().row(0).label(R.id.text_sub))
        for ((position, expected) in listOf(3 to "4, 9, a4", 30 to "5, 2, new")) {
            page.list().row(position).performClick()
            idle()
            val area = (opened as LiveAreaFragment).requireArguments()
            val found = listOf("areaId", "areaParentId", "title").map(area::get)
            assertEquals(expected, found.joinToString())
            leave()
            idle()
        }
        val empty = show(LiveCategoriesFragment())
        assertEquals(0, empty.list().adapter?.itemCount)
    }

    private fun area() = show(
        LiveAreaFragment().apply {
            arguments = bundleOf("areaId" to 5L, "areaParentId" to 2L, "title" to "chess")
        }
    )

    private fun answerRooms(ids: Iterable<Int>, count: Int = 0) {
        val data = """{"count":$count,"list":${rooms(ids)}}"""
        answer(ROOMS, json<BaseResponse<LiveCategoryDetailListWrapper>>("""{"data":$data}"""))
        idle()
    }

    private fun LiveAreaFragment.ids() = rows.map { (it as LiveRoomItem).roomid.toInt() }

    @Test
    fun loadsTheRoomsOfAnArea() {
        val page = area()
        assertEquals("chess", page.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>(5L, 2L, 1), asked(ROOMS).last().dropLast(1))
        answerRooms(1..20)
        assertTrue(page.hasMore())
        assertTrue("on the first room", page.list().row(0).isFocused)
        page.list().scrollToPosition(19)
        idle()
        assertEquals(2, asked(ROOMS).last()[2])
        fail(ROOMS, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        assertFalse(page.showsStatus())
        assertEquals(1, page.pageNumber)
        page.loadPage(++page.pageNumber)
        answerRooms(21..22)
        assertEquals((1..22).toList(), page.ids())
        assertFalse("a short page is the last one", page.hasMore())

        page.reloadContent()
        answerRooms(1..20, 20)
        assertFalse("the server counted them", page.hasMore())
        page.reloadContent()
        answerRooms(1..10, 40)
        assertTrue(page.hasMore())
        page.reloadContent()
        answerRooms(emptyList())
        assertTrue(page.showsStatus())
        assertEquals(emptyList<Int>(), page.ids())
    }

    @Test
    fun saysWhyAnAreaHasNoRooms() {
        val page = area()
        val refusal = """{"code":-352,"message":"no"}"""
        answer(ROOMS, json<BaseResponse<LiveCategoryDetailListWrapper>>(refusal))
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        val late = callback(ROOMS)
        page.reloadContent()
        answerRooms(3..4)
        val old = """{"data":{"list":${rooms(1..2)}}}"""
        late.onResponse(json<BaseResponse<LiveCategoryDetailListWrapper>>(old))
        idle()
        assertEquals("an old answer comes too late", listOf(3, 4), page.ids())
        page.list().row(1).performClick()
        idle()
        assertTrue(opened is PlaybackFragment)
    }
}
