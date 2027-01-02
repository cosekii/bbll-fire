package com.xx.blbl.ui

import android.graphics.Rect
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategory
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.ui.live.LiveCategoriesFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** STANDARD U2, U10 for the live area grid, on a 1920x1080 screen with real font metrics. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveUiStandardTest : ListTest() {
    private val names = listOf(
        "英雄联盟手游", "崩坏：星穹铁道", "王者荣耀", "金铲铲之战",
        "英雄联盟", "无畏契约", "永劫无间", "三角洲行动",
        "原神", "第五人格", "逆水寒手游", "和平精英",
        "光遇", "蛋仔派对", "明日方舟", "鸣潮"
    )

    private fun openAreas(): LiveCategoriesFragment {
        val areas = names.mapIndexed { i, name ->
            LiveAreaCategory().apply {
                id = (i + 1).toLong()
                this.name = name
            }
        }
        val group = LiveAreaCategoryParent().apply {
            name = "手游"
            list = areas
        }
        val page = show(
            LiveCategoriesFragment().apply {
                arguments = bundleOf("category" to group)
            }
        )
        idle(400)
        layoutScreen()
        return page
    }

    private fun layoutScreen() {
        val decor = activity.window.decorView
        val width = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        val height = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        decor.measure(width, height)
        decor.layout(0, 0, 1920, 1080)
        idle(100)
        decor.layout(0, 0, 1920, 1080)
    }

    private fun globalRect(view: View) = Rect().also(view::getGlobalVisibleRect)

    private fun coverAt(page: LiveCategoriesFragment, position: Int): View =
        page.list().row(position).findViewById(R.id.cover)

    @Test
    fun areaCoversKeepTvMarginsAndEvenEightPixelGaps() {
        val page = openAreas()
        val first = globalRect(coverAt(page, 0))
        val second = globalRect(coverAt(page, 1))
        val third = globalRect(coverAt(page, 2))
        val eighth = globalRect(coverAt(page, 7))
        val leftMargin = first.left
        val rightMargin = 1920 - eighth.right
        assertTrue("first cover left margin $leftMargin not in 80..96", leftMargin in 80..96)
        assertTrue("last cover right margin $rightMargin not in 80..96", rightMargin in 80..96)
        assertEquals("left and right margins match", leftMargin, rightMargin)
        val gaps = listOf(
            second.left - first.right,
            third.left - second.right
        )
        for (gap in gaps) {
            assertTrue("gap $gap between covers is a multiple of 8", gap % 8 == 0)
            assertTrue("gap $gap is smaller than the cover width", gap < first.width())
        }
    }

    @Test
    fun commonSixAndSevenCharacterAreaNamesAreNotEllipsized() {
        val page = openAreas()
        for (position in 0 until names.size) {
            val text = page.list().row(position).findViewById<TextView>(R.id.textView)
            assertEquals(names[position], text.text.toString())
            assertTrue("area name text size ${text.textSize} >= 29px", text.textSize >= 29f)
            val layout = checkNotNull(text.layout)
            assertEquals("ellipsis on '${text.text}'", 0, layout.getEllipsisCount(0))
        }
    }

    @Test
    fun directionKeysStillMoveAcrossTheAreaGrid() {
        val page = openAreas()
        val list = page.list()
        val start = list.row(0)
        assertTrue(start.requestFocus())
        idle(100)
        assertEquals(0, focusedPosition(list))
        moveFocus(list, View.FOCUS_RIGHT)
        assertEquals(1, focusedPosition(list))
        moveFocus(list, View.FOCUS_DOWN)
        assertEquals(9, focusedPosition(list))
        moveFocus(list, View.FOCUS_LEFT)
        assertEquals(8, focusedPosition(list))
        moveFocus(list, View.FOCUS_UP)
        assertEquals(0, focusedPosition(list))
    }

    private fun moveFocus(list: RecyclerView, direction: Int) {
        val current = checkNotNull(list.findFocus())
        val next = checkNotNull(current.focusSearch(direction))
        assertTrue(next.requestFocus())
        idle(200)
        layoutScreen()
    }

    private fun focusedPosition(list: RecyclerView): Int {
        val focused = checkNotNull(list.focusedChild)
        return list.getChildAdapterPosition(focused)
    }
}
