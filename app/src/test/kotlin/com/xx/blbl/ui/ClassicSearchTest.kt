package com.xx.blbl.ui

import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayout
import com.xx.blbl.R
import com.xx.blbl.ui.search.ClassicSearchFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassicSearchTest : SearchPageTest() {
    private fun classic(keyword: String? = null) = show(
        ClassicSearchFragment().apply {
            if (keyword != null) arguments = bundleOf("keyword" to keyword)
        }
    )

    private fun ClassicSearchFragment.chips(): FlexboxLayout = view(R.id.view_flex_layout)

    @Test
    fun landsOnContentOnceLoadedWithoutTheKeyboard() {
        val page = classic()
        assertTrue(page.view<View>(R.id.view_park).isFocused)
        hotWords()
        val hot = page.view<RecyclerView>(R.id.recyclerViewHotSearch)
        assertTrue(hot.row(0).isFocused)
        assertFalse(page.view<EditText>(R.id.edit_search).isFocused)
    }

    @Test
    fun offersTerms() {
        recent("one", "two")
        val page = classic()
        hotWords()
        val hot = listOf("1、Hot 1", "2、Hot 2", "3、Hot 3")
        assertEquals(hot, page.words(R.id.recyclerViewHotSearch))
        waitFor("shows the newest term first") { page.chips().childCount == 2 }
        assertEquals("two", "${(page.chips().getChildAt(0) as TextView).text}")
        page.chips().getChildAt(1).run {
            requestFocus()
            performLongClick()
        }
        idle()
        (dialog() as AlertDialog)
            .getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals(1, page.chips().childCount)
        assertTrue("the next one has the focus", page.chips().getChildAt(0).isFocused)
        waitFor("forgets it") { keptTerms() == listOf("two") }
        page.view<RecyclerView>(R.id.recyclerViewHotSearch).row(1).performClick()
        idle()
        assertEquals("hot2", page.typed(R.id.edit_search))
        assertEquals(listOf<Any?>("hot2"), sent(ALL))
        page.chips().getChildAt(0).performClick()
        idle()
        assertEquals(listOf<Any?>("two"), sent(ALL))
        val edit: EditText = page.view(R.id.edit_search)
        edit.setText("")
        edit.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        assertEquals(text(R.string.empty_keyword), lastToast())
    }

    @Test
    fun showsResults() {
        val page = classic("cats")
        assertEquals("cats", page.typed(R.id.edit_search))
        assertEquals(listOf<Any?>("cats"), sent(ALL))
        answerAll("video" to items(1..2), "live_room" to items(1..1))
        assertEquals(3, page.tabs().size)
        assertEquals(listOf("v1", "v2"), page.titles())
        assertFalse(page.sees(R.id.view_hot_search))
        page.view<View>(R.id.button_order).performClick()
        idle()
        (dialog() as AlertDialog).listView.performItemClick(null, 2, 2)
        idle()
        assertEquals("pubdate", sent(KIND)[3])
        page.choose(1)
        assertFalse(page.sees(R.id.button_order))
        page.reloadContent()
        assertEquals(2, asked(ALL).size)
        leave()
        idle()
        assertTrue(page.sees(R.id.view_hot_search))
        assertFalse(page.sees(R.id.view_search_result))
        assertEquals("cats", "${(page.chips().getChildAt(0) as TextView).text}")
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun backFromResultsFocusesTheHotWordItCameFrom() {
        val page = classic()
        hotWords()
        val hot: RecyclerView = page.view(R.id.recyclerViewHotSearch)
        val row = hot.row(1)
        assertTrue(row.requestFocus())
        row.performClick()
        idle()
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))
        leave()
        idle()
        assertFalse(page.sees(R.id.view_search_result))
        val now = activity.window.decorView.findFocus()
        assertTrue("focus returns to the hot word, was $now", row.isFocused)
    }

    @Test
    fun backFromAFailedSearchShowsTheSearchHomeInsteadOfLeaving() {
        val page = classic()
        hotWords()
        val edit: EditText = page.view(R.id.edit_search)
        edit.setText("cats")
        edit.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        fail(ALL, IOException())
        idle()
        assertTrue(page.showsStatus())
        assertTrue(page.handleBack())
        assertFalse(page.showsStatus())
        assertTrue(page.sees(R.id.view_hot_search))
        assertTrue(page.isAdded)
    }

    @Test
    fun suggestsWhileTyping() {
        val page = classic()
        val edit: EditText = page.view(R.id.edit_search)
        edit.setText("ca")
        assertEquals(listOf<Any?>("ca"), sent(SUGGEST))
        suggest("cat", "cattle")
        assertTrue(page.sees(R.id.recyclerViewSuggest))
        assertEquals(listOf("cat", "cattle"), page.words(R.id.recyclerViewSuggest))
        leave()
        idle()
        assertFalse(page.sees(R.id.recyclerViewSuggest))
        assertTrue(page.isAdded)
        edit.setText("cat")
        suggest("cat")
        edit.setText("")
        assertFalse(page.sees(R.id.recyclerViewSuggest))
        edit.setText("cat")
        suggest("catfish")
        page.view<RecyclerView>(R.id.recyclerViewSuggest).row(0).performClick()
        idle()
        assertEquals(listOf<Any?>("catfish"), sent(ALL))
        answerAll()
        assertFalse(page.sees(R.id.recyclerViewSuggest))
    }

    @Test
    fun searchesTheTermItOpenedWithAfterARestart() {
        val page = classic("cats")
        answerAll("video" to items(1..2))
        page.view<EditText>(R.id.edit_search).setText("dogs")
        val state = activity.supportFragmentManager.saveFragmentInstanceState(page)
        val again = ClassicSearchFragment().apply { arguments = page.arguments }
        again.setInitialSavedState(state)
        show(again)
        assertEquals("cats", again.typed(R.id.edit_search))
        assertEquals(listOf<Any?>("cats"), sent(ALL))
    }
}
