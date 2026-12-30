package com.xx.blbl.ui

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.ui.search.SearchFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Left and right move between the keyboard, the history column and the hot-word column. */
class SearchHomeFocusTest : SearchPageTest() {
    private fun open(t9: Boolean = true): SearchFragment {
        preferences.edit().putBoolean("isT9Keyboard", t9).commit()
        return show(SearchFragment())
    }

    private fun layoutWindow() {
        val decor = activity.window.decorView
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1920, 1080)
            idle(80)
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

    private fun centerY(view: View): Int {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return loc[1] + view.height / 2
    }

    private fun describe(view: View?): String {
        if (view == null) return "null"
        val r = Rect().also { view.getGlobalVisibleRect(it) }
        return "${view.javaClass.simpleName}#${view.id} text=${(view as? TextView)?.text} $r"
    }

    private fun keyWithPrefix(page: SearchFragment, prefix: String): View {
        val keyboard: View = page.view(R.id.view_keyboard)
        val match = keyboard.all().filterIsInstance<TextView>().firstOrNull {
            it.id == R.id.button_key &&
                it.text.toString().replace("\n", "").startsWith(prefix)
        }
        assertNotNull("no keyboard key starting with $prefix", match)
        return checkNotNull(match)
    }

    @Test
    fun keyboardRightEdgeJumpsOneBlockNotTwoRowsOrPhoneButton() {
        recent("alpha", "beta", "gamma", "delta")
        val page = open()
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        waitFor("history rows") { center.adapter?.itemCount == 4 }
        layoutWindow()

        val three = keyWithPrefix(page, "3DEF")
        assertTrue(three.requestFocus())
        val right = three.focusSearch(View.FOCUS_RIGHT)
        assertTrue(
            "3 DEF RIGHT should land in history, got ${describe(right)}",
            right != null && isUnder(right, center)
        )
        val itemView = center.findContainingItemView(right)
        assertNotNull(itemView)
        assertEquals(
            "3 DEF RIGHT lands on the row beside it (top≈451), not a skipped row",
            2,
            center.getChildAdapterPosition(checkNotNull(itemView))
        )
        assertTrue(
            "vertical drift within a row: diff=${centerY(checkNotNull(right)) - centerY(three)}",
            kotlin.math.abs(centerY(checkNotNull(right)) - centerY(three)) <= 40
        )

        val back: View = page.view<ViewGroup>(R.id.view_keyboard).findViewById(R.id.button_back)
        assertTrue(back.requestFocus())
        val backRight = back.focusSearch(View.FOCUS_RIGHT)
        assertTrue(
            "删除 RIGHT should land on history row 0, got ${describe(backRight)}",
            backRight != null && isUnder(backRight, center)
        )
        val backItem = center.findContainingItemView(backRight)
        assertNotNull(backItem)
        assertEquals(0, center.getChildAdapterPosition(checkNotNull(backItem)))

        val keyboard = page.view<ViewGroup>(R.id.view_keyboard)
        val footerSearch: View = keyboard.findViewById(R.id.button_search)
        assertTrue(footerSearch.requestFocus())
        val footerRight = footerSearch.focusSearch(View.FOCUS_RIGHT)
        assertTrue(
            "bottom 搜索 RIGHT should land in history, got ${describe(footerRight)}",
            footerRight != null && isUnder(footerRight, center)
        )
        assertTrue(footerRight?.id != R.id.button_phone_input && footerRight?.id != R.id.edit_text)
    }

    @Test
    fun threeBlocksMoveOneStepLeftAndRightWithNoDiagonalJump() {
        recent("alpha", "beta", "gamma")
        val page = open()
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        val end: RecyclerView = page.view(R.id.recycler_view_end)
        waitFor("history rows") { center.adapter?.itemCount == 3 }
        assertEquals(3, end.adapter?.itemCount)
        layoutWindow()

        val h1 = center.row(1)
        assertTrue(h1.requestFocus())
        val toHot = h1.focusSearch(View.FOCUS_RIGHT)
        assertTrue(
            "history RIGHT must reach hot words, got ${describe(toHot)}",
            isUnder(toHot, end)
        )
        val hot1 = checkNotNull(toHot)
        assertEquals(1, end.getChildAdapterPosition(checkNotNull(end.findContainingItemView(hot1))))
        val backToHistory = hot1.focusSearch(View.FOCUS_LEFT)
        assertTrue(
            "hot LEFT must return to history, got ${describe(backToHistory)}",
            isUnder(backToHistory, center)
        )
        val backItem = center.findContainingItemView(backToHistory)
        assertNotNull(backItem)
        assertEquals(1, center.getChildAdapterPosition(checkNotNull(backItem)))

        val h0 = center.row(0)
        assertTrue(h0.requestFocus())
        val toKeyboard = h0.focusSearch(View.FOCUS_LEFT)
        val keyboard: View = page.view(R.id.view_keyboard)
        assertTrue(
            "history row 0 LEFT must return to keyboard right column, got ${describe(toKeyboard)}",
            isUnder(toKeyboard, keyboard)
        )
        assertEquals(
            "nearest right-column key to history row 0 is 删除",
            R.id.button_back,
            toKeyboard?.id
        )

        val hot0 = end.row(0)
        assertTrue(hot0.requestFocus())
        val hotRight = hot0.focusSearch(View.FOCUS_RIGHT)
        assertTrue(
            "hot words are the rightmost block; RIGHT must stay there, got ${describe(hotRight)}",
            hotRight === hot0
        )

        val zero = keyWithPrefix(page, "0/1")
        assertTrue(zero.requestFocus())
        val zeroLeft = zero.focusSearch(View.FOCUS_LEFT)
        assertTrue(
            "keyboard is the leftmost block; 0/1 LEFT must stay on 0/1, got ${describe(zeroLeft)}",
            zeroLeft === zero
        )
    }

    @Test
    fun keysInsideTheKeyboardStillMoveKeyToKey() {
        recent("alpha")
        val page = open()
        hotWords()
        layoutWindow()
        val keyboard = page.view<ViewGroup>(R.id.view_keyboard)
        val clear: View = keyboard.findViewById(R.id.button_clear)
        assertTrue(clear.requestFocus())
        val toDelete = clear.focusSearch(View.FOCUS_RIGHT)
        assertEquals(keyboard.findViewById<View>(R.id.button_back), toDelete)

        val zero = keyWithPrefix(page, "0/1")
        assertTrue(zero.requestFocus())
        val two = zero.focusSearch(View.FOCUS_RIGHT)
        assertEquals("2\nABC", (two as TextView).text.toString())
    }

    @Test
    fun withoutHistoryKeyboardAndHotWordsAreAdjacent() {
        val page = open()
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        val end: RecyclerView = page.view(R.id.recycler_view_end)
        assertEquals(3, end.adapter?.itemCount)
        layoutWindow()
        if (center.isShown && (center.adapter?.itemCount ?: 0) > 0) return

        val keyboard: View = page.view(R.id.view_keyboard)
        val back: View = keyboard.findViewById(R.id.button_back)
        assertTrue(back.requestFocus())
        val toHot = back.focusSearch(View.FOCUS_RIGHT)
        assertTrue(
            "with no history, keyboard RIGHT must land in hot words, got ${describe(toHot)}",
            isUnder(toHot, end)
        )
        assertEquals(
            0,
            end.getChildAdapterPosition(
                checkNotNull(end.findContainingItemView(checkNotNull(toHot)))
            )
        )

        val hotRow = end.row(1)
        assertTrue(hotRow.requestFocus())
        val toKeyboard = hotRow.focusSearch(View.FOCUS_LEFT)
        assertTrue(
            "with no history, hot LEFT must go straight to keyboard, got ${describe(toKeyboard)}",
            isUnder(toKeyboard, keyboard)
        )
    }

    @Test
    fun t9FiveWayChoiceAndInputFieldAreNotIntercepted() {
        recent("alpha")
        val page = open(t9 = true)
        hotWords()
        layoutWindow()
        val keyboard = page.view<ViewGroup>(R.id.view_keyboard)
        val three = keyWithPrefix(page, "3DEF")
        assertTrue(three.requestFocus())
        assertTrue(three.performClick())
        idle()

        fun findSelect(v: View): View? {
            if (v.id == R.id.view_select && v.isShown) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) findSelect(v.getChildAt(i))?.let { return it }
            }
            return null
        }

        val select = findSelect(keyboard)
        assertNotNull("T9 key click opens five-way choices", select)
        val container = checkNotNull(select)
        val centerChoice: View = container.findViewById(R.id.button_center)
        assertTrue("five-way center key holds focus", centerChoice.isFocused)
        val rightChoice = centerChoice.focusSearch(View.FOCUS_RIGHT)
        assertTrue("five-way RIGHT stays inside view_select", isUnder(rightChoice, container))
        checkNotNull(rightChoice).requestFocus()
        idle()
        assertEquals("five-way choice types one character and closes", 1, page.typed().length)

        val edit: View = page.view(R.id.edit_text)
        assertTrue(edit.requestFocus())
        assertEquals(
            "input field is outside the three blocks: RIGHT still goes to phone input",
            R.id.button_phone_input,
            edit.focusSearch(View.FOCUS_RIGHT)?.id
        )
    }

    @Test
    fun rightStaysPutWhenAdjacentBlockHasNoFocusableChildYet() {
        recent("alpha")
        val page = open()
        hotWords()
        val center: RecyclerView = page.view(R.id.recycler_view_center)
        val end: RecyclerView = page.view(R.id.recycler_view_end)
        waitFor("history rows") { center.adapter?.itemCount == 1 }
        layoutWindow()
        val row0 = center.row(0)
        assertTrue(row0.requestFocus())
        end.removeAllViews()
        assertEquals(0, end.childCount)
        assertTrue(end.isShown)
        assertTrue((end.adapter?.itemCount ?: 0) > 0)
        assertEquals(row0, row0.focusSearch(View.FOCUS_RIGHT))
    }
}
