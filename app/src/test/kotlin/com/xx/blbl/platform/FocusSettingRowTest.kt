package com.xx.blbl.platform

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.setPadding
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Shared row centering for settings and the episode picker. */
class FocusSettingRowTest : AppTest() {
    private val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
    private val activity get() = controller.get()
    private lateinit var root: FrameLayout

    @Before
    fun openActivity() {
        activity.setTheme(R.style.Theme_Blbl_NoActionBar)
        controller.setup()
        root = FrameLayout(activity)
        activity.setContentView(root)
    }

    @After
    fun closeActivity() {
        controller.destroy()
    }

    private fun list(count: Int, span: Int = 1, rowPx: Int = 94): RecyclerView {
        val list = RecyclerView(activity)
        list.layoutManager = if (span > 1) {
            GridLayoutManager(activity, span)
        } else {
            LinearLayoutManager(activity)
        }
        list.itemAnimator = null
        list.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = count

            override fun onCreateViewHolder(
                parent: ViewGroup,
                viewType: Int
            ): RecyclerView.ViewHolder {
                val row = FrameLayout(activity)
                row.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    rowPx
                )
                row.addView(
                    View(activity).apply {
                        id = R.id.click_view
                        isFocusable = true
                    },
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowPx)
                )
                return object : RecyclerView.ViewHolder(row) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
        }
        root.addView(list)
        return list
    }

    private fun settle(list: RecyclerView, height: Int) {
        list.layoutParams = FrameLayout.LayoutParams(1000, height)
        val w = View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        repeat(3) {
            list.measure(w, h)
            list.layout(0, 0, 1000, height)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
        list.measure(w, h)
        list.layout(0, 0, 1000, height)
    }

    private fun assertNoCutRows(list: RecyclerView, height: Int) {
        val visible = list.children.filter { it.top < height && it.bottom > 0 }.toList()
        assertTrue(visible.isNotEmpty())
        for (row in visible) {
            assertTrue("top ${row.top}", row.top >= 0)
            assertTrue("bottom ${row.bottom} <= $height", row.bottom <= height)
        }
    }

    private fun row(list: RecyclerView, position: Int): View =
        checkNotNull(list.findViewHolderForAdapterPosition(position)).itemView

    @Test
    fun centersAGridRowAndClampsAtBothEnds() {
        val list = list(count = 30, span = 2, rowPx = 94)
        focusSettingRow(list, 14, rowHeight = 94)
        settle(list, 470)
        assertNoCutRows(list, 470)
        assertEquals(188, row(list, 14).top)
        assertEquals(0, row(list, 10).top)
        assertEquals(470, row(list, 18).bottom)
        assertEquals(14, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))

        focusSettingRow(list, 15, rowHeight = 94)
        settle(list, 470)
        assertNoCutRows(list, 470)
        assertEquals(188, row(list, 14).top)
        assertEquals(row(list, 14).top, row(list, 15).top)
        assertEquals(15, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))

        focusSettingRow(list, 0, rowHeight = 94)
        settle(list, 470)
        assertNoCutRows(list, 470)
        assertEquals(0, row(list, 0).top)
        assertEquals(0, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))

        focusSettingRow(list, 29, rowHeight = 94)
        settle(list, 470)
        assertNoCutRows(list, 470)
        assertEquals(376, row(list, 28).top)
        assertEquals(470, row(list, 29).bottom)
        assertEquals(29, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))

        val oneCol = list(count = 40, span = 1, rowPx = 94)
        oneCol.layoutManager = GridLayoutManager(activity, 1)
        focusSettingRow(oneCol, 20, rowHeight = 94)
        settle(oneCol, 470)
        assertNoCutRows(oneCol, 470)
        assertEquals(188, row(oneCol, 20).top)
        assertEquals(20, oneCol.getChildAdapterPosition(checkNotNull(oneCol.focusedChild)))

        focusSettingRow(oneCol, 39, rowHeight = 94)
        settle(oneCol, 470)
        assertNoCutRows(oneCol, 470)
        assertEquals(470, row(oneCol, 39).bottom)
        assertEquals(39, oneCol.getChildAdapterPosition(checkNotNull(oneCol.focusedChild)))
    }

    @Test
    fun defaultRowHeightMatchesSettingsAndCoercesOutOfRangeFocus() {
        val rowPx = Look.px(90)
        val height = rowPx * 5
        val list = list(count = 20, span = 1, rowPx = rowPx)
        focusSettingRow(list, 10)
        settle(list, height)
        assertEquals(2 * rowPx, row(list, 10).top)
        assertEquals(10, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))

        focusSettingRow(list, -5, rowHeight = rowPx, requestFocus = false)
        settle(list, height)
        assertEquals(0, row(list, 0).top)

        focusSettingRow(list, 100, rowHeight = rowPx, requestFocus = false)
        settle(list, height)
        assertEquals(height, row(list, 19).bottom)
    }

    @Test
    fun requestFocusFalseScrollsWithoutStealingFocusFromOutside() {
        val rowPx = Look.px(90)
        val height = rowPx * 5
        val outside = View(activity)
        outside.isFocusable = true
        root.addView(outside, FrameLayout.LayoutParams(40, 40))
        val list = list(count = 20, span = 1, rowPx = rowPx)
        settle(list, height)
        assertTrue(outside.requestFocus())
        RecyclerFocus.request(list, 3)
        focusSettingRow(list, 12, rowHeight = rowPx, requestFocus = false)
        settle(list, height)
        assertTrue(outside.isFocused)
        assertNull(list.focusedChild)
        assertEquals(2 * rowPx, row(list, 12).top)
    }

    @Test
    fun shortListsKeepTheirTopWithoutScrolling() {
        val list = list(count = 3, span = 1, rowPx = 94)
        focusSettingRow(list, 2, rowHeight = 94)
        settle(list, 470)
        assertEquals(0, row(list, 0).top)
        assertEquals(188, row(list, 2).top)
        assertEquals(2, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))
    }

    @Test
    fun skipsListsWithoutRowsHeightOrALinearManager() {
        val empty = list(count = 0)
        focusSettingRow(empty, 0, rowHeight = 94)
        settle(empty, 470)
        assertEquals(0, empty.childCount)

        val flat = list(count = 5, rowPx = 94)
        focusSettingRow(flat, 2, rowHeight = 94)
        settle(flat, 0)
        assertEquals(0, flat.height)

        val noAdapter = list(count = 5)
        noAdapter.adapter = null
        focusSettingRow(noAdapter, 0)
        settle(noAdapter, 470)

        val custom = list(count = 5)
        custom.layoutManager = object : RecyclerView.LayoutManager() {
            override fun generateDefaultLayoutParams() = RecyclerView.LayoutParams(50, 50)
        }
        focusSettingRow(custom, 1, rowHeight = 94)
        settle(custom, 470)
    }

    @Test
    fun bottomPaddingStaysOutsideTheFiveRowViewport() {
        val list = list(count = 30, span = 2, rowPx = 94)
        list.setPadding(0, 0, 0, 18)
        focusSettingRow(list, 14, rowHeight = 94)
        settle(list, 488)
        assertEquals(488 - 18, list.height - list.paddingBottom)
        assertEquals(188, row(list, 14).top)
        assertEquals(0, row(list, 10).top)
        assertEquals(470, row(list, 18).bottom)
        assertNoCutRows(list, 470)
        assertEquals(14, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))

        focusSettingRow(list, 29, rowHeight = 94)
        settle(list, 488)
        assertEquals(376, row(list, 28).top)
        assertEquals(470, row(list, 29).bottom)
        assertNoCutRows(list, 470)
        assertEquals(29, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))
    }
}
