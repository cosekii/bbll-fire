package com.xx.blbl.ui

import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.ui.search.SearchFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus on search results: first card, UP to the tabs, and an empty page that keeps focus. */
class SearchResultFocusTest : SearchPageTest() {
    private val answeredKinds = mutableSetOf<Int>()

    private fun open() = show(
        SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
    )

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

    private fun isUnder(view: View?, root: View): Boolean {
        var cur = view
        while (cur != null) {
            if (cur === root) return true
            cur = cur.parent as? View
        }
        return false
    }

    private fun describe(view: View?): String {
        if (view == null) return "null"
        return "${view.javaClass.simpleName}#${view.id} text=${(view as? TextView)?.text}"
    }

    private fun pendingVideoKinds(): List<Int> {
        val calls = asked(KIND)
        return calls.indices.filter {
            it !in answeredKinds && calls[it][0] == SearchType.Video && calls[it][2] == 1
        }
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

    private fun answerVideoKinds(rows: List<String>) = answerKindType(SearchType.Video, rows)

    @Suppress("UNCHECKED_CAST")
    private fun failVideoKinds(error: Throwable = IOException()) {
        val calls = asked(KIND)
        for (i in pendingVideoKinds()) {
            answeredKinds += i
            (calls[i].last() as NetResultCallback<BaseResponse<SearchResponseWrapper>>)
                .onFailure(error)
        }
        idle()
    }

    private fun answerVideoEmptyFirst() {
        val data = "{\"data\":{\"pageinfo\":{\"video\":{\"numResults\":6}}," +
            "\"result\":[{\"result_type\":\"video\",\"data\":[]}]}}"
        answer(ALL, json<BaseResponse<SearchAllResponseData>>(data))
        idle()
    }

    @Test
    fun resultsFocusTheFirstCardNotTheCategoryTab() {
        recent("old")
        val page = open()
        val origin: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("recent row") { origin.adapter?.itemCount == 1 }
        answerAll("video" to items(1..20), "live_room" to items(1..8))
        layoutWindow()
        answerVideoKinds(items(1..20))
        layoutWindow()

        val tabs: View = page.view(R.id.tab_search_result)
        assertFalse("the category tab row took the focus", tabs.hasFocus())
        val list = page.found()
        val focused = activity.window.decorView.findFocus()
        val card = list.findContainingItemView(checkNotNull(focused))
        assertNotNull("focus is not on a result card, was ${describe(focused)}", card)
        assertEquals(0, list.getChildAdapterPosition(checkNotNull(card)))
        assertEquals("v1", focused?.label(R.id.textView))
    }

    @Test
    fun upFromEveryFirstRowCardLandsOnTheSelectedTab() {
        val page = open()
        answerAll("video" to items(1..12), "live_room" to items(1..12))
        layoutWindow()
        answerVideoKinds(items(1..12))
        layoutWindow()
        val tabs: View = page.view(R.id.tab_search_result)
        val tabLayout: TabLayout = page.view(R.id.tab_search_result)

        for (col in 0..3) {
            val card = page.found().row(col)
            assertTrue(card.requestFocus())
            idle()
            val up = card.focusSearch(View.FOCUS_UP)
            assertTrue(
                "col $col UP went to ${describe(up)} instead of the tabs",
                up != null && (up === tabs || isUnder(up, tabs))
            )
            assertFalse(
                "MainActivity swallowed UP",
                activity.onKeyDown(
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)
                )
            )
            checkNotNull(up).requestFocus()
            idle()
            assertTrue("UP from col $col did not focus the tab row", tabs.hasFocus())
            assertEquals(0, tabLayout.selectedTabPosition)
            assertEquals(tabLayout.getTabAt(0)?.view, up)
        }

        page.choose(1)
        layoutWindow()
        answerKindType(SearchType.LiveRoom, items(1..12))
        layoutWindow()
        val card = page.found().row(0)
        assertTrue(card.requestFocus())
        idle()
        val up = card.focusSearch(View.FOCUS_UP)
        assertEquals(tabLayout.getTabAt(1)?.view, up)
        checkNotNull(up).requestFocus(View.FOCUS_UP)
        idle()
        assertTrue(tabs.hasFocus())
        assertEquals(1, tabLayout.selectedTabPosition)
        assertTrue(
            "UP must land on selected tab 1, not tab 0",
            tabLayout.getTabAt(1)?.view?.isFocused == true
        )
    }

    @Test
    fun upFromTheSecondRowMovesWithinTheListFirst() {
        val page = open()
        answerAll("video" to items(1..20))
        answerVideoKinds(items(1..20))
        layoutWindow()
        val list = page.found()
        val card = list.row(4)
        assertTrue(card.requestFocus())
        idle()
        val up = card.focusSearch(View.FOCUS_UP)
        assertTrue(
            "UP from row 2 should reach row 1, went to ${describe(up)}",
            up != null && list.findContainingItemView(up) != null
        )
        val down = up?.focusSearch(View.FOCUS_DOWN)
        assertTrue("DOWN from row 1 stays in the list", isUnder(down, list))
    }

    @Test
    fun anEmptyResultPageFocusesItsRetryBarAndRetryReturnsToCards() {
        val page = open()
        answerVideoEmptyFirst()
        answerVideoKinds(emptyList())
        layoutWindow()
        idle()

        val status = page.status()
        assertTrue("empty status bar is visible", status.isShown)
        assertTrue(status.text.toString().contains(text(R.string.search_empty)))
        assertTrue("status bar must stay focusable", status.isFocusable)
        assertTrue(
            "focus must land on empty status bar, was ${describe(
                activity.window.decorView.findFocus()
            )}",
            status.isFocused
        )

        val upFromStatus = status.focusSearch(View.FOCUS_UP)
        val tabs: TabLayout = page.view(R.id.tab_search_result)
        assertTrue(
            "UP from empty status bar reaches the category tabs",
            upFromStatus != null && (upFromStatus === tabs || isUnder(upFromStatus, tabs))
        )
        val list = page.found()
        assertFalse("empty list container itself must not hold focus", list.isFocusable)
        val tab0 = checkNotNull(tabs.getTabAt(0)?.view)
        val downFromTab = tab0.focusSearch(View.FOCUS_DOWN)
        assertTrue(
            "DOWN from tab on empty page reaches retry bar, was ${describe(downFromTab)}",
            downFromTab === status || isUnder(downFromTab, status)
        )

        val sentBefore = asked(KIND).size
        status.performClick()
        idle()
        assertEquals("pressing OK on the empty bar asks again", sentBefore + 1, asked(KIND).size)

        answerVideoKinds(items(1..6))
        layoutWindow()
        idle()
        assertTrue(list.isFocusable)
        assertTrue("results after retry focus the list", page.found().hasFocus())
    }

    @Test
    fun aFailedPageFocusesStatusAndBackDoesNotJumpBackIntoHiddenCards() {
        recent("alpha", "beta")
        val page = open()
        answerVideoEmptyFirst()
        failVideoKinds()
        layoutWindow()
        assertTrue("failed status bar must hold focus", page.status().isFocused)

        page.status().performClick()
        answerVideoKinds(items(1..12))
        layoutWindow()
        assertTrue(page.found().hasFocus())

        leave()
        idle(100)
        layoutWindow()
        assertFalse(page.sees(R.id.view_search_result))
        val focused = activity.window.decorView.findFocus()
        assertFalse("focus jumped back into hidden results", isUnder(focused, page.results()))
        val center: View = page.view(R.id.recycler_view_center)
        assertTrue(
            "back lands on search home terms, was ${describe(focused)}",
            isUnder(focused, center)
        )
    }

    @Test
    fun latePageResultsAfterBackDoNotStealFocusFromHome() {
        recent("alpha", "beta")
        val page = open()
        answerVideoEmptyFirst()
        layoutWindow()
        assertTrue(page.found().adapter?.itemCount == 0)

        leave()
        idle(100)
        layoutWindow()
        assertFalse(page.sees(R.id.view_search_result))
        val before = activity.window.decorView.findFocus()
        assertTrue(isUnder(before, page.view(R.id.recycler_view_center)))

        answerVideoKinds(items(1..6))
        idle(100)
        assertFalse(page.sees(R.id.view_search_result))
        val after = activity.window.decorView.findFocus()
        assertTrue(
            "late results must not move focus into hidden cards: ${describe(after)}",
            after === before
        )
    }
}
