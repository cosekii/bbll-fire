package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.search.SearchFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** U7: the phone-input icon button shows its words on screen while the remote focuses it. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchPhoneCaptionTest : SearchPageTest() {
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

    private fun phoneLabelOrNull(page: SearchFragment): TextView? =
        page.requireView().all().filterIsInstance<TextView>().firstOrNull {
            it.isShown && it.text.toString() == activity.getString(R.string.phone_input)
        }

    private fun phoneLabel(page: SearchFragment): TextView {
        val label = phoneLabelOrNull(page)
        assertTrue("聚焦手机输入按钮后屏幕上能看到文字「手机输入」", label != null)
        return checkNotNull(label)
    }

    private fun screenRect(v: View): Rect {
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
    }

    private fun assertClearOf(label: View, other: View, what: String) {
        assertFalse(
            "$what 与文字标签重叠: ${screenRect(label)} vs ${screenRect(other)}",
            Rect.intersects(screenRect(label), screenRect(other))
        )
    }

    private fun assertReadable(label: TextView, theme: String) {
        val bmp = Bitmap.createBitmap(label.width, label.height, Bitmap.Config.ARGB_8888)
        label.background?.setBounds(0, 0, label.width, label.height)
        label.draw(Canvas(bmp))
        val bg = bmp.getPixel(6, label.height / 2)
        assertEquals("$theme 标签底色不透明", 255, Color.alpha(bg))
        val ratio = ColorUtils.calculateContrast(label.currentTextColor, bg)
        assertTrue("$theme 标签对比度 $ratio 低于 4.5", ratio >= 4.5)
    }

    @Test
    fun homePhoneButtonShowsLabelOnlyWhileFocused() {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        recent("alpha")
        val page = show(SearchFragment())
        hotWords()
        layoutWindow()

        val edit = page.view<View>(R.id.edit_text)
        val phone = page.view<View>(R.id.button_phone_input)
        assertTrue(edit.requestFocus())
        idle()
        assertNull("输入框聚焦时不显示手机输入文字", phoneLabelOrNull(page))

        assertEquals(R.id.button_phone_input, edit.focusSearch(View.FOCUS_RIGHT)?.id)
        assertTrue(phone.requestFocus())
        layoutWindow()

        val label = phoneLabel(page)
        assertEquals(activity.getString(R.string.phone_input), label.text.toString())
        assertEquals(phone.contentDescription.toString(), label.text.toString())
        assertTrue("字号不小于 px23: ${label.textSize}", label.textSize >= Look.px(23))
        assertFalse("标签本身不抢焦点", label.isFocusable)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, label.importantForAccessibility)
        val rect = screenRect(label)
        assertTrue(
            "标签在屏幕内: $rect",
            rect.left >= 0 && rect.top >= 0 &&
                rect.right <= 1920 && rect.bottom <= 1080
        )
        val hotFirst = page.view<RecyclerView>(R.id.recycler_view_end).getChildAt(0)
        assertClearOf(label, hotFirst, "热搜第一行")
        assertClearOf(label, page.view(R.id.view_keyboard), "键盘")
        assertReadable(label, "dark")

        assertTrue(edit.requestFocus())
        idle()
        assertFalse("焦点移走后标签隐藏", label.isShown)
    }

    @Test
    fun resultsPhoneButtonLabelDoesNotCoverFiltersOrCards() {
        val page = show(
            SearchFragment().apply {
                arguments = bundleOf("keyword" to "cats")
            }
        )
        answerAll("video" to items(1..8))
        layoutWindow()

        assertTrue(page.view<View>(R.id.button_phone_input).requestFocus())
        layoutWindow()

        val label = phoneLabel(page)
        assertClearOf(label, page.view(R.id.button_order), "综合排序")
        assertClearOf(label, page.view(R.id.button_zone), "分区筛选")
        assertClearOf(label, page.view(R.id.tab_search_result), "搜索类型页签")
        assertClearOf(label, page.found().getChildAt(0), "第一张结果卡")
        assertReadable(label, "dark-results")
    }

    @Test
    fun labelContrastHoldsInAllEightThemes() {
        val styles = listOf(
            "dark" to R.style.DarkTheme,
            "light" to R.style.LightTheme,
            "classic" to R.style.ClassicsTheme,
            "pink" to R.style.PinkTheme,
            "blue" to R.style.BlueTheme,
            "purple" to R.style.PurpleTheme,
            "red" to R.style.RedTheme,
            "black" to R.style.BlackTheme
        )
        for ((name, style) in styles) {
            val themed = ContextThemeWrapper(activity, style)
            val root =
                LayoutInflater.from(themed).inflate(R.layout.fragment_search_new, null, false)
            val found = root.all().filterIsInstance<TextView>().firstOrNull {
                it.text.toString() == themed.getString(R.string.phone_input) && !it.isFocusable
            }
            assertTrue("$name 布局里有手机输入文字标签", found != null)
            val label = checkNotNull(found)
            assertEquals("$name 标签默认隐藏", View.GONE, label.visibility)
            label.isVisible = true
            label.measure(
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.AT_MOST)
            )
            label.layout(0, 0, label.measuredWidth, label.measuredHeight)
            assertReadable(label, name)
        }
    }
}
