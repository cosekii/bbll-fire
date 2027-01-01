package com.xx.blbl.ui

import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.video.TagModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.ui.catalog.VideoDetailFragment
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.OfferedVideosFragment
import com.xx.blbl.ui.search.ClassicSearchFragment
import com.xx.blbl.ui.search.SearchFragment
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.user.CollectionsFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Loading focus on secondary pages: never on an unfocused container or off the screen. */
class LoadingFocusTest : SearchPageTest() {
    private val answeredKinds = mutableSetOf<Int>()

    private fun layoutWindow() {
        val decor = activity.window.decorView
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1920, 1080)
            idle(100)
        }
    }

    private fun inside(root: View, target: View?): Boolean {
        var cur = target
        while (cur != null) {
            if (cur === root) return true
            cur = cur.parent as? View
        }
        return false
    }

    private fun onScreen(view: View?): Boolean =
        view != null && view.isShown && view.getGlobalVisibleRect(Rect())

    private fun where(view: View?): String {
        if (view == null) return "null"
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        val id = runCatching { activity.resources.getResourceEntryName(view.id) }
            .getOrDefault("${view.id}")
        return "${view.javaClass.simpleName}#$id loc=[${loc[0]},${loc[1]}] " +
            "shown=${view.isShown} onScreen=${onScreen(view)}"
    }

    private fun keyOf(direction: Int) = when (direction) {
        View.FOCUS_UP -> KeyEvent.KEYCODE_DPAD_UP
        View.FOCUS_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
        View.FOCUS_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        else -> KeyEvent.KEYCODE_DPAD_RIGHT
    }

    /** Default D-pad navigation: focusSearch + requestFocus, then MainActivity.onKeyDown. */
    private fun move(direction: Int): View? {
        val root = activity.window.decorView
        val start = root.findFocus()
        val next = start?.focusSearch(direction)
        next?.requestFocus(direction)
        idle(80)
        if (root.findFocus() === start) {
            val code = keyOf(direction)
            activity.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code))
        }
        idle(80)
        layoutWindow()
        return root.findFocus()
    }

    @Suppress("UNCHECKED_CAST")
    private fun answerKindType(type: SearchType, rows: List<String>) {
        val calls = asked(KIND)
        val indices = calls.indices.filter {
            it !in answeredKinds && calls[it][0] == type && calls[it][2] == 1
        }
        for (i in indices) {
            answeredKinds += i
            (calls[i].last() as NetResultCallback<BaseResponse<SearchResponseWrapper>>).onResponse(
                json<BaseResponse<SearchResponseWrapper>>(
                    """{"data":{"numPages":1,"result":$rows}}"""
                )
            )
        }
        idle()
    }

    private fun inNeighbourPage(pager: ViewPager2, page: View, target: View?): Boolean {
        val pages = pager.getChildAt(0) as RecyclerView
        for (i in 0 until pages.childCount) {
            val child = pages.getChildAt(i)
            if (child !== page && inside(child, target)) return true
        }
        return false
    }

    @Test
    fun collectionListLoadingKeepsFocusOffTheBareListAndRecovers() {
        val page = show(CollectionsFragment().apply { arguments = bundleOf("userId" to "5") })
        layoutWindow()
        assertEquals(R.id.view_park, activity.window.decorView.findFocus()?.id)

        for (dir in listOf(View.FOCUS_DOWN, View.FOCUS_UP, View.FOCUS_LEFT, View.FOCUS_RIGHT)) {
            val after = move(dir)
            assertTrue("direction $dir left focus at ${where(after)}", onScreen(after))
            assertFalse(
                "bare list container held focus after $dir: ${where(after)}",
                after is RecyclerView
            )
        }

        val body = """{"data":{"items_lists":{"page":{"total":1},"seasons_list":[
            {"meta":{"mid":5,"season_id":7,"name":"season","total":3}}],"series_list":[]}}}"""
        answer("getCollections", json<BaseResponse<CollectionsResponse>>(body))
        idle()
        layoutWindow()
        assertTrue(
            "first card takes focus once the answer arrives",
            page.recyclerView?.focusedChild?.isFocused == true
        )
    }

    @Test
    fun collectionVideosLoadingWithoutFavButtonKeepsFocusOffTheBareListAndRecovers() {
        account.signedIn = true
        val model = CollectionModel().apply {
            mid = 5
            season_id = 7L
            name = "season"
        }
        val page = show(CollectionFragment().apply { arguments = bundleOf("model" to model) })
        layoutWindow()
        assertEquals(View.GONE, page.requireView().findViewById<View>(R.id.button_group).visibility)
        assertEquals(R.id.view_park, activity.window.decorView.findFocus()?.id)

        for (dir in listOf(
            View.FOCUS_DOWN,
            View.FOCUS_UP,
            View.FOCUS_DOWN,
            View.FOCUS_LEFT,
            View.FOCUS_RIGHT
        )) {
            val after = move(dir)
            assertTrue("direction $dir left focus at ${where(after)}", onScreen(after))
            assertFalse(
                "bare list container held focus after $dir: ${where(after)}",
                after is RecyclerView
            )
        }

        val archives = """[{"aid":101,"bvid":"BV101","title":"v"}]"""
        val videos = """{"code":0,"data":{"archives":$archives,"page":{"total":1}}}"""
        answer("getCollectionVideos", json<BaseResponse<CollectionVideosResponse>>(videos))
        idle()
        layoutWindow()
        assertTrue(page.recyclerView?.focusedChild?.isFocused == true)
    }

    @Test
    fun kindLoadingPageDoesNotFocusTheBareResultList() {
        val page = show(ClassicSearchFragment().apply { arguments = bundleOf("keyword" to "cats") })
        val emptyAll = """{"data":{"pageinfo":{"video":{"numResults":6}},"result":[
            {"result_type":"video","data":[]}]}}"""
        answer(ALL, json<BaseResponse<SearchAllResponseData>>(emptyAll))
        idle()
        layoutWindow()

        val list = page.found()
        assertEquals(0, list.adapter?.itemCount)
        assertEquals(View.VISIBLE, page.status().visibility)
        assertFalse("loading list container itself must not hold focus", list.isFocusable)

        val tabs: TabLayout = page.view(R.id.tab_search_result)
        assertTrue(checkNotNull(tabs.getTabAt(0)?.view).requestFocus())
        val fromTab = move(View.FOCUS_DOWN)
        assertTrue(
            "DOWN from tab lands on a visible control, was ${where(fromTab)}",
            onScreen(fromTab)
        )
        assertFalse("DOWN from tab must not focus the bare list", fromTab is RecyclerView)

        page.parkFocus()
        val fromPark = move(View.FOCUS_DOWN)
        assertTrue("DOWN from park stays on screen, was ${where(fromPark)}", onScreen(fromPark))
        assertFalse("DOWN from park must not focus the bare list", fromPark is RecyclerView)

        answerKindType(SearchType.Video, items(1..6))
        layoutWindow()
        assertTrue(list.isFocusable)
        assertTrue(onScreen(activity.window.decorView.findFocus()))
    }

    @Test
    fun loneCardAndOrderButtonRightDuringKindLoadStayOnScreen() {
        val page = show(ClassicSearchFragment().apply { arguments = bundleOf("keyword" to "cats") })
        val pager: ViewPager2 = page.view(R.id.view_pager_result)
        pager.offscreenPageLimit = 1
        answerAll("video" to items(1..1), "live_room" to items(31..35))
        layoutWindow()

        val card = page.found().row(0)
        assertTrue(card.requestFocus())
        idle()
        val fromCard = move(View.FOCUS_RIGHT)
        assertTrue("card RIGHT landed off screen: ${where(fromCard)}", onScreen(fromCard))
        assertFalse(
            "card RIGHT entered a neighbour page: ${where(fromCard)}",
            inNeighbourPage(pager, page.results(), fromCard)
        )
        assertEquals(0, pager.currentItem)

        val order = page.requireView().findViewById<View>(R.id.button_order)
        assertTrue(order.requestFocus())
        idle()
        val fromOrder = move(View.FOCUS_RIGHT)
        assertTrue("order RIGHT landed off screen: ${where(fromOrder)}", onScreen(fromOrder))
        assertFalse(
            "order RIGHT entered a neighbour page: ${where(fromOrder)}",
            inNeighbourPage(pager, page.results(), fromOrder)
        )
        assertEquals(0, pager.currentItem)
    }

    @Test
    fun partialRowLastCardRightStaysWhenNeighbourPageHasCards() {
        val page = show(SearchFragment().apply { arguments = bundleOf("keyword" to "cats") })
        val pager: ViewPager2 = page.view(R.id.view_pager_result)
        pager.offscreenPageLimit = 1
        answerAll("video" to items(1..2), "live_room" to items(31..50))
        layoutWindow()

        page.choose(1)
        layoutWindow()
        answerKindType(SearchType.LiveRoom, items(31..50))
        layoutWindow()
        page.choose(0)
        layoutWindow()
        answerKindType(SearchType.Video, items(1..2))
        layoutWindow()
        assertEquals(0, pager.currentItem)

        val last = page.found().row(1)
        assertTrue(last.requestFocus())
        idle()
        val after = move(View.FOCUS_RIGHT)
        assertEquals(
            "partial row last card RIGHT must stay on itself, was ${where(after)}",
            last,
            after
        )
        assertEquals(0, pager.currentItem)
    }

    @Test
    fun upFromCardAboveHiddenTabSearchUsesOwnTabBar() {
        activity.selectTab(5)
        idle()
        layoutWindow()
        hotWords()
        val tab5 = activity.supportFragmentManager.fragments
            .filterIsInstance<SearchFragment>().first { it.isVisible }
        val hot = tab5.view<RecyclerView>(R.id.recycler_view_end).row(0)
        assertTrue(hot.requestFocus())
        hot.performClick()
        idle(50)
        answerAll("video" to items(1..8), "live_room" to items(31..36))
        layoutWindow()
        answerKindType(SearchType.Video, items(1..8))
        layoutWindow()
        val hiddenTabs: TabLayout = tab5.view(R.id.tab_search_result)
        assertTrue(hiddenTabs.width > 0 && hiddenTabs.isShown)

        val model = VideoModel().apply {
            aid = 99L
            bvid = "BV99"
            title = "v"
        }
        activity.showScreen(
            VideoDetailFragment().apply { arguments = bundleOf("model" to model) },
            "videoDetail"
        )
        idle(100)
        layoutWindow()
        assertFalse("tab 5 is hidden under the detail page", hiddenTabs.isShown)

        ScreenNavigator.openTag(activity, TagModel().apply { tag_name = "cats" })
        idle(100)
        layoutWindow()
        val classic = activity.supportFragmentManager.fragments
            .filterIsInstance<ClassicSearchFragment>().last()
        answerAll("video" to items(1..8))
        layoutWindow()
        answerKindType(SearchType.Video, items(1..8))
        layoutWindow()

        val card = classic.found().row(0)
        assertTrue(card.requestFocus())
        idle()
        val after = move(View.FOCUS_UP)
        val ownTabs: TabLayout = classic.view(R.id.tab_search_result)
        assertNotNull("UP from card found nothing", after)
        assertTrue(
            "UP must land on this page's visible tab, was ${where(after)}",
            after != null && after.isShown && inside(ownTabs, after)
        )
    }

    @Test
    fun classicSearchLoadingDoesNotFocusTheEmptyHotWordContainer() {
        val page = show(ClassicSearchFragment().apply { arguments = bundleOf("keyword" to "cats") })
        layoutWindow()
        assertEquals(R.id.view_park, activity.window.decorView.findFocus()?.id)

        val after = move(View.FOCUS_DOWN)
        assertTrue(
            "focus stays on park or another visible view, was ${where(after)}",
            onScreen(after)
        )
        assertFalse("empty hot-word container must not hold focus", after is RecyclerView)

        hotWords()
        layoutWindow()
        page.parkFocus()
        val toHot = move(View.FOCUS_DOWN)
        assertTrue(
            "after hot words arrive, DOWN reaches a visible control: ${where(toHot)}",
            onScreen(toHot) && toHot !is RecyclerView
        )

        // Long offline ends in the retry button, which is visible and focused.
        fail(ALL, IOException("offline"))
        idle()
        layoutWindow()
        assertTrue(onScreen(activity.window.decorView.findFocus()))
    }

    class OfferedPage : OfferedVideosFragment() {
        override fun loadPage(page: Int) = Unit
    }

    @Test
    fun videosListEmptiedByDiffKeepsBareListUnfocusable() {
        val page = show(OfferedPage())
        val list = checkNotNull(page.recyclerView)
        assertFalse(list.isFocusable)
        val adapter = checkNotNull(page.listAdapter)
        val one = VideoModel().apply {
            aid = 1L
            bvid = "BV1"
            title = "one"
        }
        val two = VideoModel().apply {
            aid = 2L
            bvid = "BV2"
            title = "two"
        }
        adapter.replaceItems(listOf(one, two))
        idle()
        layoutWindow()
        assertEquals(2, adapter.items.size)
        assertTrue(list.isFocusable)

        adapter.replaceItems(emptyList())
        idle()
        idle(50)
        assertEquals(0, adapter.items.size)
        assertFalse("bare list stays focusable after DiffUtil removal", list.isFocusable)
    }
}
