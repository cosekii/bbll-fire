package com.xx.blbl.ui

import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.fragment.app.Fragment
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.ui.search.ClassicSearchFragment
import com.xx.blbl.ui.search.SearchFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Video search can also filter by section (tids), like time and length. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchZoneFilterTest : SearchPageTest() {
    private val zoneTids = listOf(
        "全部分区" to 0,
        "动画" to 1,
        "番剧" to 13,
        "国创" to 167,
        "音乐" to 3,
        "舞蹈" to 129,
        "游戏" to 4,
        "知识" to 36,
        "科技" to 188,
        "运动" to 234,
        "汽车" to 223,
        "生活" to 160,
        "美食" to 211,
        "动物圈" to 217,
        "鬼畜" to 119,
        "时尚" to 155,
        "资讯" to 202,
        "娱乐" to 5,
        "影视" to 181,
        "纪录片" to 177,
        "电影" to 23,
        "电视剧" to 11
    )
    private val zoneLabels = zoneTids.map { it.first }

    private fun searchPage() = show(
        SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
    )

    private fun normal(): Fragment {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page: Fragment = searchPage()
        assertEquals(listOf<Any?>("cats"), sent(ALL))
        answerAll(
            "video" to items(1..2),
            "media_bangumi" to items(3..3),
            "live_room" to items(4..4)
        )
        return page
    }

    private fun filterButtons(page: Fragment): List<View> =
        page.view<ViewGroup>(R.id.view_search_result).children
            .filterIsInstance<LinearLayoutCompat>().toList()

    private fun labelView(button: View) = button.all().filterIsInstance<TextView>().first()

    private fun label(button: View) = labelView(button).text.toString()

    private fun zoneButton(page: Fragment): View {
        val buttons = filterButtons(page)
        assertEquals("视频筛选行有分区、时间、时长、排序四个按钮", 4, buttons.size)
        val zone = buttons.firstOrNull { label(it) in zoneLabels }
        assertNotNull("筛选行里有分区按钮", zone)
        return checkNotNull(zone)
    }

    private fun openZoneDialog(page: Fragment): AlertDialog {
        val button = zoneButton(page)
        assertTrue("分区按钮可聚焦", button.isFocusable)
        button.performClick()
        idle()
        val dialog = dialog() as AlertDialog
        assertTrue(dialog.isShowing)
        return dialog
    }

    private fun chooseZone(page: Fragment, label: String) {
        val dialog = openZoneDialog(page)
        val list = dialog.listView
        assertEquals(zoneLabels.size, list.adapter.count)
        assertEquals(zoneLabels, zoneLabels.indices.map { "${list.getItemAtPosition(it)}" })
        val position = zoneLabels.indexOf(label)
        assertTrue("有分区选项 $label", position >= 0)
        list.performItemClick(null, position, position.toLong())
        idle()
        assertFalse("选完关掉弹窗", dialog.isShowing)
    }

    private fun screenRect(view: View): Rect {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + view.width, loc[1] + view.height)
    }

    @Test
    fun offersAllMainZonesOnlyForVideoTab() {
        val page = normal()
        val zone = zoneButton(page)
        assertTrue(zone.isShown)
        assertEquals("全部分区", label(zone))

        val time: View = page.view(R.id.button_time)
        val length: View = page.view(R.id.button_length)
        val order: View = page.view(R.id.button_order)
        assertSame(zone, time.focusSearch(View.FOCUS_LEFT))
        assertSame(time, zone.focusSearch(View.FOCUS_RIGHT))
        assertSame(time, length.focusSearch(View.FOCUS_LEFT))
        assertSame(length, time.focusSearch(View.FOCUS_RIGHT))
        assertSame(length, order.focusSearch(View.FOCUS_LEFT))
        assertSame(order, length.focusSearch(View.FOCUS_RIGHT))

        val initial = openZoneDialog(page).listView
        assertEquals(0, initial.checkedItemPosition)
        assertEquals(zoneLabels, zoneLabels.indices.map { "${initial.getItemAtPosition(it)}" })
        (dialog() as AlertDialog).dismiss()
        idle()

        chooseZone(page, "美食")
        assertEquals("美食", label(zone))
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 0, 0, 211),
            sent(KIND)
        )
        assertEquals("换分区后不混综合搜索旧卡片", emptyList<String>(), page.titles())
        answerKind(items(30..31))
        assertEquals(listOf("v30", "v31"), page.titles())

        page.choose(1)
        assertFalse("番剧标签不显示分区筛选", zone.isShown)
        assertEquals(
            listOf<Any?>(SearchType.Animation, "cats", 1, "totalrank", 0, 0, 0),
            asked(KIND).last { it[0] == SearchType.Animation }.dropLast(1)
        )
        answerKind(items(40..41))

        page.choose(0)
        assertTrue(zone.isShown)
        assertEquals("美食", label(zone))
        val kept = openZoneDialog(page)
        assertEquals(zoneLabels.indexOf("美食"), kept.listView.checkedItemPosition)
        val decor = checkNotNull(kept.window).decorView
        assertTrue(decor.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertTrue(decor.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        idle()
        assertFalse(kept.isShowing)
        assertTrue("BACK 只关弹窗，不关结果页", page.sees(R.id.view_search_result))
        assertEquals("BACK 不改分区", "美食", label(zone))

        chooseZone(page, "动画")
        assertEquals(1, sent(KIND).getOrNull(6))
        assertEquals("动画", label(zone))
        answerKind(items(50..51))
        chooseZone(page, "全部分区")
        assertEquals(0, sent(KIND).getOrNull(6))
        assertEquals("全部分区", label(zone))
        answerKind(items(60..61))
        assertSame(zone, zoneButton(page))
    }

    @Test
    fun combinesZoneWithOtherFiltersAndPagesToPageThree() {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page: Fragment = searchPage()
        answerAll("video" to items(1..20))
        answerKind(items(1..20), pages = 5)

        chooseZone(page, "美食")
        assertEquals(listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 0, 0, 211), sent(KIND))
        assertEquals(emptyList<String>(), page.titles())
        answerKind(items(100..119), pages = 5)

        page.view<View>(R.id.button_length).performClick()
        idle()
        (dialog() as AlertDialog).listView.performItemClick(null, 4, 4)
        idle()
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 4, 0, 211),
            sent(KIND)
        )
        answerKind(items(120..139), pages = 5)

        page.view<View>(R.id.button_time).performClick()
        idle()
        (dialog() as AlertDialog).listView.performItemClick(null, 2, 2)
        idle()
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 4, 7, 211),
            sent(KIND)
        )
        answerKind(items(140..159), pages = 5)

        page.view<View>(R.id.button_order).performClick()
        idle()
        (dialog() as AlertDialog).listView.performItemClick(null, 1, 1)
        idle()
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 1, "click", 4, 7, 211),
            sent(KIND)
        )
        answerKind(items(200..219), pages = 5)

        val list = page.found()
        list.scrollToPosition(19)
        idle()
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 2, "click", 4, 7, 211),
            sent(KIND)
        )
        answerKind(items(220..239), pages = 5)

        list.scrollToPosition(35)
        idle()
        list.scrollToPosition(39)
        idle()
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 3, "click", 4, 7, 211),
            sent(KIND)
        )
        answerKind(items(240..259), pages = 3)
        assertTrue("第 3 页分区结果已显示", page.titles().contains("v240"))
    }

    @Test
    fun worksTheSameInClassicSearch() {
        val page: Fragment = show(
            ClassicSearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        answerAll("video" to items(1..2), "live_room" to items(3..4))
        val zone = zoneButton(page)
        assertTrue(zone.isShown)
        assertEquals("全部分区", label(zone))
        chooseZone(page, "游戏")
        assertEquals(
            listOf<Any?>(SearchType.Video, "cats", 1, "totalrank", 0, 0, 4),
            sent(KIND)
        )
        assertEquals("游戏", label(zone))
        answerKind(items(7..8))
        assertEquals(listOf("v7", "v8"), page.titles())

        page.choose(1)
        assertFalse("直播标签不显示分区筛选", zone.isShown)
    }

    private fun assertFilterRowGeometry(page: Fragment) {
        val zone = zoneButton(page)
        val time: View = page.view(R.id.button_time)
        val length: View = page.view(R.id.button_length)
        val order: View = page.view(R.id.button_order)
        val tabs: View = page.view(R.id.tab_search_result)
        val orderRect = screenRect(order)
        val tabsRect = screenRect(tabs)
        val initialZone = screenRect(zone)
        assertTrue("分区按钮量到真实文字宽度：${initialZone.width()}", initialZone.width() >= 120)
        assertEquals("右边距保持 80px", 1840, orderRect.right)
        assertTrue("分区按钮在安全区内", initialZone.left >= 80)
        assertTrue(
            "分区按钮不碰分类标签：tabsRight=${tabsRect.right} zoneLeft=${initialZone.left}",
            tabsRect.right + 40 <= initialZone.left
        )
        val row = listOf(zone, time, length, order).sortedBy { screenRect(it).left }
        assertEquals(
            "从左到右是分区、时间、时长、排序",
            listOf("全部分区", "全部时间", "全部时长", "综合排序"),
            row.map { label(it) }
        )
        val rects = row.map(::screenRect)
        assertEquals(
            "相邻筛选按钮间距都是 20px",
            listOf(20, 20, 20),
            listOf(
                rects[1].left - rects[0].right,
                rects[2].left - rects[1].right,
                rects[3].left - rects[2].right
            )
        )
        assertEquals("四个按钮底边对齐", rects.map { it.bottom }.distinct().size, 1)
        assertEquals(30.0f, labelView(zone).textSize, 0.01f)
        assertEquals(labelView(time).currentTextColor, labelView(zone).currentTextColor)

        for (name in zoneLabels) {
            chooseZone(page, name)
            answerKind(items(1..1))
            val rect = screenRect(zone)
            assertEquals(name, label(zone))
            assertEquals("改选分区不推移右邻按钮", initialZone.right, rect.right)
            assertTrue("改选分区不变宽", rect.width() <= initialZone.width())
            assertTrue("最长标签也不碰分类标签", tabsRect.right + 40 <= rect.left)
            assertTrue(zone.isFocusable)
        }
        println(
            "ZONE-MEASURE page=${page.javaClass.simpleName} root=${page.requireView().width}x" +
                "${page.requireView().height} tabs=${tabsRect.left}..${tabsRect.right}" +
                " rects=${rects.map { "${it.left}..${it.right}(h=${it.height()})" }}" +
                " textSize=${labelView(zone).textSize}"
        )
    }

    @Test
    fun filterRowFits1080pAndKeepsGeometryForEveryZone() {
        assertFilterRowGeometry(normal())
    }

    @Test
    fun classicFilterRowFits1080pAndKeepsGeometryForEveryZone() {
        val page: Fragment = show(
            ClassicSearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        answerAll("video" to items(1..2), "live_room" to items(3..4))
        assertFilterRowGeometry(page)
    }
}
