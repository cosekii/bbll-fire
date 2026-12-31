package com.xx.blbl.ui

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayout
import com.xx.blbl.R
import com.xx.blbl.ui.search.ClassicSearchFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Back from classic search results and opening results never pop the system keyboard. */
class ClassicSearchBackImeTest : SearchPageTest() {
    private fun classic(keyword: String? = null) = show(
        ClassicSearchFragment().apply {
            if (keyword != null) arguments = bundleOf("keyword" to keyword)
        }
    )

    private fun ClassicSearchFragment.field() = view<EditText>(R.id.edit_search)

    private fun ClassicSearchFragment.chips() = view<FlexboxLayout>(R.id.view_flex_layout)

    private fun softKeyboardShown(): Boolean {
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return shadowOf(imm).isSoftInputVisible
    }

    private fun inside(root: View, target: View?): Boolean {
        var cur = target
        while (cur != null) {
            if (cur === root) return true
            cur = cur.parent as? View
        }
        return false
    }

    @Test
    fun hotWordSearchShowsResultsWithoutSoftKeyboard() {
        val page = classic()
        hotWords()
        val hot: RecyclerView = page.view(R.id.recyclerViewHotSearch)
        val row = hot.row(1)
        assertTrue(row.requestFocus())
        row.performClick()
        idle()
        answerAll("video" to items(1..2))
        idle(100)

        assertTrue(page.sees(R.id.view_search_result))
        assertFalse("soft keyboard must stay closed over results", softKeyboardShown())
        assertFalse(page.field().isFocused)
        assertNotEquals(R.id.edit_search, activity.window.decorView.findFocus()?.id)
    }

    @Test
    fun hotWordBackReturnsToHotWordWithoutSoftKeyboard() {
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
        assertTrue(
            "focus returns to the hot word, was ${activity.window.decorView.findFocus()}",
            row.isFocused
        )
        assertFalse("soft keyboard must stay closed on hot word back", softKeyboardShown())
    }

    @Test
    fun chipBackReturnsToTheSameChipWithoutSoftKeyboard() {
        recent("one", "two")
        val page = classic()
        hotWords()
        waitFor("recent chips") { page.chips().childCount == 2 }
        val chip = page.chips().getChildAt(1)
        assertEquals("one", (chip as TextView).text.toString())
        assertTrue(chip.requestFocus())
        chip.performClick()
        idle()
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))
        assertFalse("soft keyboard must stay closed over results", softKeyboardShown())

        leave()
        idle()

        assertFalse(page.sees(R.id.view_search_result))
        val focused = activity.window.decorView.findFocus()
        assertTrue(
            "focus returns to a chip, was $focused",
            inside(page.chips(), focused) && focused is TextView
        )
        assertEquals("one", (focused as TextView).text.toString())
        assertFalse("soft keyboard must stay closed on chip back", softKeyboardShown())
    }

    @Test
    fun keywordOriginResultsAndBackNeverFocusInputOrPopKeyboard() {
        val page = classic("cats")
        hotWords()
        answerAll("video" to items(1..2))
        idle(100)

        assertTrue(page.sees(R.id.view_search_result))
        assertFalse("soft keyboard must not open for keyword results", softKeyboardShown())
        assertNotEquals(R.id.edit_search, activity.window.decorView.findFocus()?.id)

        leave()
        idle()

        assertFalse(page.sees(R.id.view_search_result))
        assertTrue(page.sees(R.id.view_hot_search))
        assertFalse("soft keyboard must not open on keyword back", softKeyboardShown())
        assertFalse(page.field().isFocused)
        val focused = activity.window.decorView.findFocus()
        assertTrue(
            "focus lands on visible hot search content, was $focused",
            inside(page.view(R.id.view_hot_search), focused)
        )
    }

    @Test
    fun keywordFirstSearchFailureBackClosesStatusWithoutSoftKeyboard() {
        recent("one", "two")
        val page = classic("cats")
        hotWords()
        fail(ALL, IOException("offline"))
        idle()

        assertTrue(page.showsStatus())
        assertFalse("keyboard stays closed on error screen", softKeyboardShown())

        leave()
        idle(100)

        assertFalse(page.showsStatus())
        assertFalse(
            "soft keyboard must not pop on back from first search error",
            softKeyboardShown()
        )
        assertFalse(page.field().isFocused)
        assertNotEquals(R.id.edit_search, activity.window.decorView.findFocus()?.id)
    }

    @Test
    fun chipSearchFailureBackClosesStatusWithoutSoftKeyboard() {
        recent("one", "two")
        val page = classic()
        hotWords()
        waitFor("recent chips") { page.chips().childCount == 2 }
        val chip = page.chips().getChildAt(1)
        assertTrue(chip.requestFocus())
        chip.performClick()
        idle()
        fail(ALL, IOException("offline"))
        idle()
        assertTrue(page.showsStatus())
        assertFalse("keyboard stays closed on error screen", softKeyboardShown())

        leave()
        idle(100)

        assertFalse(page.showsStatus())
        assertFalse(
            "soft keyboard must not pop on back from chip search error",
            softKeyboardShown()
        )
        assertFalse(page.field().isFocused)
        val focused = activity.window.decorView.findFocus()
        assertTrue(
            "focus stays off search input, was $focused",
            focused != null && focused.id != R.id.edit_search
        )
    }

    @Test
    fun leavingSearchAfterFailureBackNeverPopsKeyboardOnUnderlyingPage() {
        recent("one", "two")
        val page = classic("cats")
        hotWords()
        fail(ALL, IOException("offline"))
        idle()
        assertTrue(page.showsStatus())

        leave()
        idle(100)
        assertFalse(page.showsStatus())
        assertFalse("keyboard closed after first back", softKeyboardShown())

        leave()
        idle(200)
        assertFalse("second back leaves classic search", page.isAdded && page.view?.isShown == true)
        assertFalse("keyboard must stay closed after leaving classic search", softKeyboardShown())
    }

    @Test
    fun dpadFocusOnInputDoesNotPopKeyboardAndLeavingClosesOpenKeyboard() {
        val page = classic()
        hotWords()
        val edit = page.field()
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

        assertTrue(edit.requestFocus())
        idle()
        assertTrue(edit.isFocused)
        assertFalse("focusing edit_search with remote must not pop keyboard", softKeyboardShown())

        imm.showSoftInput(edit, 0)
        assertTrue("precondition: keyboard open", softKeyboardShown())
        val hot: RecyclerView = page.view(R.id.recyclerViewHotSearch)
        assertTrue(hot.row(0).requestFocus())
        idle()
        assertFalse(edit.isFocused)
        assertFalse("leaving edit_search must close open keyboard", softKeyboardShown())
    }

    @Test
    fun hidingSearchPageClosesKeyboardAndReturningDoesNotReopenIt() {
        val page = classic()
        hotWords()
        val edit = page.field()
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

        assertTrue(edit.requestFocus())
        imm.showSoftInput(edit, 0)
        assertTrue("precondition: keyboard open", softKeyboardShown())

        show(QuietPage())
        assertTrue(page.isHidden)
        assertFalse("upper page closes keyboard", softKeyboardShown())

        leave()
        idle()
        assertFalse("back returns to classic search", page.isHidden)
        assertFalse("keyboard stays closed after back from upper page", softKeyboardShown())

        assertTrue(edit.requestFocus())
        imm.showSoftInput(edit, 0)
        assertTrue(softKeyboardShown())
        page.onHiddenChanged(true)
        assertFalse("onHiddenChanged(true) closes keyboard", softKeyboardShown())
        page.onHiddenChanged(false)
    }

    @Test
    fun clickingInputOpensKeyboardForTyping() {
        val page = classic()
        hotWords()
        val edit = page.field()

        assertTrue(edit.requestFocus())
        idle()
        assertFalse(softKeyboardShown())

        assertTrue(edit.performClick())
        idle()
        assertTrue("pressing OK on edit_search must open the soft keyboard", softKeyboardShown())
    }

    @Test
    fun dpadOkOnFocusedInputOpensKeyboard() {
        val page = classic()
        hotWords()
        val edit = page.field()

        assertTrue(edit.requestFocus())
        idle()
        assertFalse(softKeyboardShown())

        val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(edit.dispatchKeyEvent(down))
        val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(edit.dispatchKeyEvent(up))
        idle()
        assertTrue("pressing OK on edit_search opens keyboard for typing", softKeyboardShown())
    }

    @Test
    fun lateHotWordsDoNotHideAVisibleSearchError() {
        val page = classic("cats")
        fail(ALL, IOException("offline"))
        idle()

        assertTrue(page.showsStatus())
        val retry = page.view<View>(R.id.button_retry)
        val retryFocused = retry.isFocused

        hotWords()
        idle()

        assertTrue("late hot words must not hide the visible error", page.showsStatus())
        assertTrue(page.sees(R.id.button_retry))
        if (retryFocused) assertTrue("retry keeps focus", retry.isFocused)
    }
}
