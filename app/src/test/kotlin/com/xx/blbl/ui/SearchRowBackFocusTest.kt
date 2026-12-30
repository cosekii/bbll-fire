package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.ui.search.SearchFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Back from results on the top-bar search page lands on a visible row of the reloaded terms. */
class SearchRowBackFocusTest : SearchPageTest() {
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
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1920, 1080)
        idle(100)
        decor.layout(0, 0, 1920, 1080)
        idle(50)
    }

    private fun assertFocusedTerm(center: RecyclerView, expected: String) {
        val focused = activity.window.decorView.findFocus()
        val target = checkNotNull(activity.window.decorView.findFocus())
        assertTrue("focused view is attached: $target", target.isAttachedToWindow)
        assertTrue("focused view is in the visible terms list: $target", inside(center, target))
        val itemView = center.findContainingItemView(target) ?: target
        assertTrue("item view is attached", itemView.isAttachedToWindow)
        assertEquals(0, center.getChildAdapterPosition(itemView))
        assertEquals(expected, itemView.findViewById<TextView>(R.id.text_title)?.text?.toString())
        val next = checkNotNull(target.focusSearch(View.FOCUS_DOWN))
        assertTrue("direction moves to another view", next !== target)
        assertTrue(next.requestFocus())
        idle()
        assertSame(next, activity.window.decorView.findFocus())
    }

    @Test
    fun historyRowBackLandsOnTheSearchedTermNotRecycledRow() {
        recent("alpha", "beta", "gamma")
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page = show(SearchFragment())
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("recent terms") {
            page.words(R.id.recycler_view_center) == listOf("gamma", "beta", "alpha")
        }
        val row = center.row(1)
        assertEquals("beta", row.label(R.id.text_title))
        assertTrue(row.requestFocus())
        row.performClick()
        idle()
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))

        leave()
        idle(100)
        layoutWindow()

        assertFalse(page.sees(R.id.view_search_result))
        assertEquals(listOf("beta", "gamma", "alpha"), page.words(R.id.recycler_view_center))
        assertFocusedTerm(center, "beta")
    }

    @Test
    fun suggestionRowBackLandsOnSearchedTermInHistory() {
        recent("old")
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page = show(SearchFragment())
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("recent terms") { page.words(R.id.recycler_view_center) == listOf("old") }
        page.onCharacter("c")
        page.onCharacter("a")
        suggest("cat", "cattle")
        assertEquals(listOf("cat", "cattle"), page.words(R.id.recycler_view_center))
        val row = center.row(1)
        assertTrue(row.requestFocus())
        row.performClick()
        idle()
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))

        leave()
        idle(100)
        layoutWindow()

        assertFalse(page.sees(R.id.view_search_result))
        assertFocusedTerm(center, "cattle")
    }

    @Test
    fun keywordSearchWithoutRowOriginBackLandsOnSearchedTerm() {
        recent("old")
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page = show(
            SearchFragment().apply {
                arguments = bundleOf("keyword" to "cats")
            }
        )
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("keyword search") { sent(ALL).contains("cats") }
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))

        leave()
        idle(100)
        layoutWindow()

        assertFalse(page.sees(R.id.view_search_result))
        assertFocusedTerm(center, "cats")
    }
}
