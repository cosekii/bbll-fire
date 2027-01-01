package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.search.SearchVideoTime
import com.xx.blbl.ui.search.ClassicSearchFragment
import com.xx.blbl.ui.search.SearchFragment
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Video search filters by a chosen start and end date, not only the relative presets. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchDateFilterTest : SearchPageTest() {
    private fun searchPage() = show(
        SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
    )

    private fun normal(): Fragment {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page: Fragment = searchPage()
        answerAll(
            "video" to items(1..2),
            "media_bangumi" to items(3..3),
            "live_room" to items(4..4)
        )
        return page
    }

    private fun classic(): Fragment {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page: Fragment = show(
            ClassicSearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        answerAll("video" to items(1..2), "live_room" to items(3..4))
        return page
    }

    private fun sentVideo() = asked(KIND).last { it[0] == SearchType.Video }.dropLast(1)

    private fun timeLabel(page: Fragment) = page.view<TextView>(R.id.text_time).text.toString()

    private fun openTimeDialog(page: Fragment): AlertDialog {
        page.view<View>(R.id.button_time).performClick()
        idle()
        val found = dialog()
        assertTrue("投稿时间弹窗已打开", found is AlertDialog && found.isShowing)
        return checkNotNull(found) as AlertDialog
    }

    private fun openCustomDialog(page: Fragment): AlertDialog {
        val timeDialog = openTimeDialog(page)
        assertEquals("投稿时间弹窗有六档预设加自选日期", 7, timeDialog.listView.count)
        assertEquals(
            text(R.string.custom_date),
            timeDialog.listView.getItemAtPosition(6).toString()
        )
        timeDialog.listView.performItemClick(null, 6, 6L)
        idle()
        assertFalse("选完关掉预设弹窗", timeDialog.isShowing)
        val found = dialog()
        assertTrue("自选日期弹窗已打开", found is AlertDialog && found.isShowing)
        return checkNotNull(found) as AlertDialog
    }

    private fun cell(dialog: AlertDialog, id: Int): TextView {
        val view = dialog.findViewById<TextView>(id)
        assertNotNull("日期弹窗里找到格子 $id", view)
        return checkNotNull(view)
    }

    private fun pickOption(dialog: AlertDialog, cellId: Int, option: String) {
        cell(dialog, cellId).performClick()
        idle()
        val latest = dialog()
        assertTrue("点开格子出选项弹窗", latest is AlertDialog && latest !== dialog && latest.isShowing)
        val picker = checkNotNull(latest) as AlertDialog
        val list = picker.listView
        val position = (0 until list.count).firstOrNull {
            list.getItemAtPosition(it).toString() == option
        }
        assertTrue("选项里有 $option", position != null)
        val index = checkNotNull(position)
        list.performItemClick(null, index, index.toLong())
        idle()
        assertFalse("选完选项弹窗关闭", picker.isShowing)
        assertTrue("日期区间弹窗还在", dialog.isShowing)
        assertTrue("焦点回到刚点过的格子", cell(dialog, cellId).isFocused)
    }

    private fun setPart(dialog: AlertDialog, yId: Int, mId: Int, dId: Int, y: Int, m: Int, d: Int) {
        pickOption(dialog, yId, app.getString(R.string.year_, y))
        pickOption(dialog, mId, app.getString(R.string.month_, m))
        pickOption(dialog, dId, app.getString(R.string.day_, d))
    }

    private fun setRange(dialog: AlertDialog, s: Triple<Int, Int, Int>, e: Triple<Int, Int, Int>) {
        setPart(
            dialog,
            R.id.start_year,
            R.id.start_month,
            R.id.start_day,
            s.first,
            s.second,
            s.third
        )
        setPart(dialog, R.id.end_year, R.id.end_month, R.id.end_day, e.first, e.second, e.third)
    }

    private fun confirm(dialog: AlertDialog) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
    }

    private fun secondsOf(y: Int, m: Int, d: Int, endOfDay: Boolean): Long {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(
            y,
            m - 1,
            d,
            if (endOfDay) 23 else 0,
            if (endOfDay) 59 else 0,
            if (endOfDay) 59 else 0
        )
        return cal.timeInMillis / 1000
    }

    @Test
    fun defaultsToLastThirtyDaysThenSendsPickedRange() {
        val page = normal()
        val dialog = openCustomDialog(page)
        assertTrue("初始焦点在第一个格子", cell(dialog, R.id.start_year).isFocused)
        val end = Calendar.getInstance()
        val start = (end.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -30) }
        assertEquals(
            app.getString(R.string.year_, start.get(Calendar.YEAR)),
            cell(dialog, R.id.start_year).text.toString()
        )
        assertEquals(
            app.getString(R.string.day_, end.get(Calendar.DAY_OF_MONTH)),
            cell(dialog, R.id.end_day).text.toString()
        )

        setRange(dialog, Triple(2025, 12, 25), Triple(2026, 1, 2))
        confirm(dialog)
        assertFalse("确认后关闭日期弹窗", dialog.isShowing)
        assertEquals("2025-12-25~2026-01-02", timeLabel(page))
        val begin = secondsOf(2025, 12, 25, false)
        val endSec = secondsOf(2026, 1, 2, true)
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 0, begin, endSec, 0),
            sentVideo()
        )
        assertEquals("换自定义日期后不混综合搜索旧卡片", emptyList<String>(), page.titles())
        answerKind(items(31..32))
        assertEquals(listOf("v31", "v32"), page.titles())

        val again = openCustomDialog(page)
        assertEquals("重开时保留已选开始年", "2025年", cell(again, R.id.start_year).text.toString())
        assertEquals("重开时保留已选结束日", "2日", cell(again, R.id.end_day).text.toString())
        again.dismiss()
        idle()
    }

    @Test
    fun customRangeReachesPageThreeAndStacksWithOtherFilters() {
        val page = normal()
        answerKind(items(1..20), pages = 5)
        val dialog = openCustomDialog(page)
        setRange(dialog, Triple(2025, 6, 1), Triple(2025, 6, 30))
        confirm(dialog)
        val begin = secondsOf(2025, 6, 1, false)
        val end = secondsOf(2025, 6, 30, true)
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 0, begin, end, 0),
            sentVideo()
        )
        answerKind(items(100..119), pages = 5)

        page.view<View>(R.id.button_length).performClick()
        idle()
        (dialog() as AlertDialog).listView.performItemClick(null, 4, 4L)
        idle()
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 4, begin, end, 0),
            sentVideo()
        )
        answerKind(items(120..139), pages = 5)

        page.view<View>(R.id.button_zone).performClick()
        idle()
        val zoneList = (dialog() as AlertDialog).listView
        val food = (0 until zoneList.count).first { zoneList.getItemAtPosition(it) == "美食" }
        zoneList.performItemClick(null, food, food.toLong())
        idle()
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 4, begin, end, 211),
            sentVideo()
        )
        answerKind(items(140..159), pages = 5)

        page.view<View>(R.id.button_order).performClick()
        idle()
        (dialog() as AlertDialog).listView.performItemClick(null, 1, 1L)
        idle()
        assertEquals(listOf(SearchType.Video, "cats", 1, "click", 4, begin, end, 211), sentVideo())
        answerKind(items(200..219), pages = 5)

        val list = page.found()
        list.scrollToPosition(19)
        idle()
        assertEquals(listOf(SearchType.Video, "cats", 2, "click", 4, begin, end, 211), sentVideo())
        answerKind(items(220..239), pages = 5)

        list.scrollToPosition(35)
        idle()
        list.scrollToPosition(39)
        idle()
        assertEquals(listOf(SearchType.Video, "cats", 3, "click", 4, begin, end, 211), sentVideo())
        answerKind(items(240..259), pages = 3)
        assertTrue("第 3 页自定义日期结果已显示", page.titles().contains("v240"))
    }

    @Test
    fun rejectsReversedRangeWithoutSendingAndAcceptsSingleDay() {
        val page = normal()
        val dialog = openCustomDialog(page)
        setRange(dialog, Triple(2025, 6, 10), Triple(2025, 6, 9))
        val beforeConfirm = asked(KIND).size
        confirm(dialog)
        assertTrue("起止颠倒时不关弹窗", dialog.isShowing)
        assertEquals(text(R.string.date_range_invalid), lastToast())
        assertEquals("起止颠倒时不发新请求", beforeConfirm, asked(KIND).size)

        pickOption(dialog, R.id.end_day, app.getString(R.string.day_, 10))
        confirm(dialog)
        assertFalse(dialog.isShowing)
        assertEquals("2025-06-10~2025-06-10", timeLabel(page))
        val begin = secondsOf(2025, 6, 10, false)
        val end = secondsOf(2025, 6, 10, true)
        assertEquals(begin + 86399L, end)
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 0, begin, end, 0),
            sentVideo()
        )
    }

    @Test
    fun clampsDayForLeapYearAndBackOrCancelKeepsStateAndFocus() {
        val page = normal()
        val dialog = openCustomDialog(page)
        pickOption(dialog, R.id.start_year, "2024年")
        pickOption(dialog, R.id.start_month, "1月")
        pickOption(dialog, R.id.start_day, "31日")
        pickOption(dialog, R.id.start_month, "2月")
        assertEquals("闰年二月把 31 日收到 29 日", "29日", cell(dialog, R.id.start_day).text.toString())
        pickOption(dialog, R.id.start_year, "2023年")
        assertEquals("平年二月把 29 日收到 28 日", "28日", cell(dialog, R.id.start_day).text.toString())

        cell(dialog, R.id.start_day).performClick()
        idle()
        val dayPicker = checkNotNull(dialog())
        val list = (dayPicker as AlertDialog).listView
        assertEquals(28, list.count)
        assertEquals(27, list.checkedItemPosition)
        val decor = checkNotNull(dayPicker.window).decorView
        assertTrue(decor.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertTrue(decor.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        idle()
        assertFalse(dayPicker.isShowing)
        assertTrue(dialog.isShowing)
        assertTrue(cell(dialog, R.id.start_day).isFocused)
        assertEquals("28日", cell(dialog, R.id.start_day).text.toString())

        val labelBefore = timeLabel(page)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
        assertFalse(dialog.isShowing)
        assertEquals("取消不改筛选标签", labelBefore, timeLabel(page))
        assertTrue("取消后焦点回投稿时间按钮", page.view<View>(R.id.button_time).isFocused)

        val again = openCustomDialog(page)
        val root = checkNotNull(again.window).decorView
        assertTrue(root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertTrue(root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        idle()
        assertFalse(again.isShowing)
        assertTrue("BACK 只关弹窗，不关结果页", page.sees(R.id.view_search_result))
        assertEquals("BACK 不改筛选标签", labelBefore, timeLabel(page))
        assertTrue("BACK 后焦点回投稿时间按钮", page.view<View>(R.id.button_time).isFocused)
    }

    @Test
    fun presetClearsCustomAndNonVideoTabsIgnoreIt() {
        val page = normal()
        val customDialog = openCustomDialog(page)
        setRange(customDialog, Triple(2025, 3, 1), Triple(2025, 3, 10))
        confirm(customDialog)
        val begin = secondsOf(2025, 3, 1, false)
        val end = secondsOf(2025, 3, 10, true)
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 0, begin, end, 0),
            sentVideo()
        )
        answerKind(items(20..21))

        page.choose(1)
        assertFalse("番剧标签不显示投稿时间筛选", page.view<View>(R.id.button_time).isShown)
        val anime = asked(KIND).last { it[0] == SearchType.Animation }.dropLast(1)
        assertEquals(listOf(SearchType.Animation, "cats", 1, "totalrank", 0, 0, 0), anime)
        answerKind(items(40..41))

        page.choose(0)
        assertTrue(page.view<View>(R.id.button_time).isShown)
        assertEquals("2025-03-01~2025-03-10", timeLabel(page))
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 0, begin, end, 0),
            sentVideo()
        )

        val kept = openTimeDialog(page)
        assertEquals(6, kept.listView.checkedItemPosition)
        kept.dismiss()
        idle()

        val preset = openTimeDialog(page)
        preset.listView.performItemClick(
            null,
            SearchVideoTime.Week.ordinal,
            SearchVideoTime.Week.ordinal.toLong()
        )
        idle()
        assertEquals("一周内", timeLabel(page))
        assertEquals(listOf(SearchType.Video, "cats", 1, "totalrank", 0, 7, 0), sentVideo())
        assertEquals(2, openTimeDialog(page).listView.checkedItemPosition)
        checkNotNull(dialog()).dismiss()
        idle()
    }

    @Test
    fun classicSearchSupportsCustomDates() {
        val page = classic()
        val dialog = openCustomDialog(page)
        setRange(dialog, Triple(2025, 11, 1), Triple(2025, 11, 7))
        confirm(dialog)
        assertEquals("2025-11-01~2025-11-07", timeLabel(page))
        val begin = secondsOf(2025, 11, 1, false)
        val end = secondsOf(2025, 11, 7, true)
        assertEquals(
            listOf(SearchType.Video, "cats", 1, "totalrank", 0, begin, end, 0),
            sentVideo()
        )
    }

    @Test
    fun normalFilterRowFits1080pWithCustomLabel() {
        assertFilterRowGeometry(normal())
    }

    @Test
    fun classicFilterRowFits1080pWithCustomLabel() {
        assertFilterRowGeometry(classic())
    }

    private fun assertFilterRowGeometry(page: Fragment) {
        val dialog = openCustomDialog(page)
        setRange(dialog, Triple(2025, 1, 1), Triple(2026, 12, 31))
        confirm(dialog)
        answerKind(items(1..1))

        val time: View = page.view(R.id.button_time)
        val zone: View = page.view(R.id.button_zone)
        val length: View = page.view(R.id.button_length)
        val order: View = page.view(R.id.button_order)
        val tabs: View = page.view(R.id.tab_search_result)
        val orderRect = screenRect(order)
        val tabsRect = screenRect(tabs)
        assertEquals("右边距保持 80px", 1840, orderRect.right)
        assertTrue(
            "最长自定义标签也不碰分类标签：tabsRight=${tabsRect.right} zoneLeft=${screenRect(zone).left}",
            tabsRect.right + 40 <= screenRect(zone).left
        )
        val row = listOf(zone, time, length, order).sortedBy { screenRect(it).left }
        val rects = row.map(::screenRect)
        assertEquals(
            listOf(20, 20, 20),
            listOf(
                rects[1].left - rects[0].right,
                rects[2].left - rects[1].right,
                rects[3].left - rects[2].right
            )
        )
        assertEquals("四个按钮底边对齐", 1, rects.map { it.bottom }.distinct().size)
        val timeText = page.view<TextView>(R.id.text_time)
        assertEquals(30.0f, timeText.textSize, 0.01f)
        assertEquals("标签不折行", 1, timeText.lineCount)
        assertTrue("标签文字在按钮内", screenRect(timeText).width() <= rects[1].width())
    }

    private fun screenRect(view: View): Rect {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + view.width, loc[1] + view.height)
    }

    @Test
    fun cellsHavePinnedDpadEdgesAndReadableContrast() {
        val page = normal()
        val dialog = openCustomDialog(page)
        val root = checkNotNull(dialog.window).decorView
        val sy = cell(dialog, R.id.start_year)
        val sm = cell(dialog, R.id.start_month)
        val sd = cell(dialog, R.id.start_day)
        val ed = cell(dialog, R.id.end_day)
        assertEquals(R.id.start_year, sy.nextFocusLeftId)
        assertEquals(R.id.start_day, sd.nextFocusRightId)
        assertEquals(R.id.end_day, ed.nextFocusRightId)
        assertEquals(R.id.end_year, sy.nextFocusDownId)
        assertEquals(R.id.end_month, sm.nextFocusDownId)
        assertEquals(R.id.start_month, cell(dialog, R.id.end_month).nextFocusUpId)
        assertEquals(R.id.start_day, ed.nextFocusUpId)
        assertTrue("字号 px30", sy.textSize == 30.0f)

        val errors = mutableListOf<String>()
        for (other in listOf(sm, sd)) {
            other.requestFocusFromTouch()
            idle()
            assertFalse(sy.isFocused)
            val normalRatio = sampleContrast(dialog, root, sy)
            sy.requestFocusFromTouch()
            idle()
            assertTrue(sy.isFocused)
            val focusRatio = sampleContrast(dialog, root, sy)
            println("DATE-CELL-CONTRAST normal=$normalRatio focused=$focusRatio")
            if (normalRatio < 4.5) errors.add("unfocused contrast $normalRatio < 4.5")
            if (focusRatio < 4.5) errors.add("focused contrast $focusRatio < 4.5")
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    private fun sampleContrast(dialog: AlertDialog, root: View, target: TextView): Double {
        val w = if (root.width > 0) root.width else root.measuredWidth
        val h = if (root.height > 0) root.height else root.measuredHeight
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(14, 14, 16))
        val ta =
            dialog.context.obtainStyledAttributes(intArrayOf(android.R.attr.backgroundDimAmount))
        val dim = ta.getFloat(0, 0.35f)
        ta.recycle()
        val left = (1920 - w) / 2
        val top = (1080 - h) / 2
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.argb((255 * dim).roundToInt(), 0, 0, 0))
        canvas.translate(left.toFloat(), top.toFloat())
        root.draw(canvas)
        val p = IntArray(2).also { root.getLocationInWindow(it) }
        val c = IntArray(2).also { target.getLocationInWindow(it) }
        val l = left + c[0] - p[0]
        val t = top + c[1] - p[1]
        val mid = t + target.height / 2
        val samples = listOf(bmp.getPixel(l + 5, mid), bmp.getPixel(l + target.width - 5, mid))
        return samples.minOf { contrast(target.currentTextColor, it) }
    }

    private fun luminance(color: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) +
            0.0722 * channel(Color.blue(color))
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }
}
