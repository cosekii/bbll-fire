package com.xx.blbl.ui

import android.view.View
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.ui.search.SearchFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edge columns of a result grid keep focus on the open tab, not ViewPager2's off-screen page. */
class SearchGridEdgeFocusTest : SearchPageTest() {
    private val answeredKinds = mutableSetOf<Int>()

    private fun inside(root: View, target: View?): Boolean {
        var cur = target
        while (cur != null) {
            if (cur === root) return true
            cur = cur.parent as? View
        }
        return false
    }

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

    /** Direction keys call focusSearch then requestFocus on what it finds. */
    private fun move(from: View, direction: Int): View? {
        val next = from.focusSearch(direction)
        if (next != null) next.requestFocus(direction)
        idle(80)
        return activity.window.decorView.findFocus()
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

    private fun openMiddleTab(): Pair<SearchFragment, ViewPager2> {
        val page = show(
            SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        val pager: ViewPager2 = page.view(R.id.view_pager_result)
        pager.offscreenPageLimit = 1
        answerAll("video" to items(1..24), "live_room" to items(31..54))
        layoutWindow()
        answerKindType(SearchType.Video, items(1..24))
        layoutWindow()
        page.choose(1)
        layoutWindow()
        answerKindType(SearchType.LiveRoom, items(31..54))
        layoutWindow()
        assertEquals(1, pager.currentItem)
        return page to pager
    }

    @Test
    fun firstColumnLeftAndLastColumnRightStayOnOpenResultPage() {
        val (page, pager) = openMiddleTab()
        val list = page.found()
        val pagerRows = pager.getChildAt(0) as RecyclerView
        assertTrue("off-screen neighbour page is attached", pagerRows.childCount >= 2)

        val card0 = list.row(0)
        assertTrue(card0.requestFocus())
        idle(50)
        val afterLeft = move(card0, View.FOCUS_LEFT)
        assertTrue("col 0 LEFT stays on result page, was $afterLeft", inside(list, afterLeft))
        assertEquals(card0, afterLeft)
        assertEquals(1, pager.currentItem)

        val cardDown = list.row(4)
        assertTrue(cardDown != card0)
        assertEquals(list.row(4), move(card0, View.FOCUS_DOWN))

        val card1 = list.row(1)
        assertTrue(card1.requestFocus())
        idle(50)
        assertEquals(card0, move(card1, View.FOCUS_LEFT))
        assertEquals(list.row(2), move(card1, View.FOCUS_RIGHT))

        val card3 = list.row(3)
        assertTrue(card3.requestFocus())
        idle(50)
        val afterRight = move(card3, View.FOCUS_RIGHT)
        assertTrue("last col RIGHT stays on result page, was $afterRight", inside(list, afterRight))
        assertEquals(card3, afterRight)
        assertEquals(1, pager.currentItem)
    }

    @Test
    fun firstTabLastColumnRightDoesNotEnterNextTab() {
        val page = show(
            SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        val pager: ViewPager2 = page.view(R.id.view_pager_result)
        pager.offscreenPageLimit = 1
        answerAll("video" to items(1..24), "live_room" to items(31..54))
        layoutWindow()
        answerKindType(SearchType.Video, items(1..24))
        layoutWindow()

        val list = page.found()
        val card0 = list.row(0)
        assertTrue(card0.requestFocus())
        idle(50)
        assertEquals(card0, move(card0, View.FOCUS_LEFT))

        val card3 = list.row(3)
        assertTrue(card3.requestFocus())
        idle(50)
        val afterRight = move(card3, View.FOCUS_RIGHT)
        assertTrue("tab 0 last col RIGHT stays, was $afterRight", inside(list, afterRight))
        assertEquals(card3, afterRight)
        assertEquals(0, pager.currentItem)
    }

    @Test
    fun userGridFirstColumnLeftKeepsFocusInsideItsPage() {
        val page = show(
            SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        val pager: ViewPager2 = page.view(R.id.view_pager_result)
        pager.offscreenPageLimit = 1
        answerAll("video" to items(1..12), "live_room" to items(31..36))
        layoutWindow()
        val tabLayout: TabLayout = page.view(R.id.tab_search_result)
        tabLayout.getTabAt(tabLayout.tabCount - 1)?.select()
        layoutWindow()
        val users = (1..12).map { item(it, ",\"mid\":$it,\"uname\":\"up$it\"") }
        answerKindType(SearchType.User, users)
        layoutWindow()

        val list = page.found()
        val card0 = list.row(0)
        assertTrue(card0.requestFocus())
        idle(50)
        val afterLeft = move(card0, View.FOCUS_LEFT)
        assertTrue("user col 0 LEFT keeps focus, was $afterLeft", afterLeft != null)
        assertTrue("user col 0 LEFT stays in user page, was $afterLeft", inside(list, afterLeft))
        assertEquals(card0, afterLeft)
    }
}
