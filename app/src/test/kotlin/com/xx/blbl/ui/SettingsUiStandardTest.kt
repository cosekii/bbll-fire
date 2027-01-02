package com.xx.blbl.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.core.graphics.ColorUtils.compositeColors
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.ui.settings.SettingsFragment
import com.xx.blbl.ui.view.AmbientBackground
import kotlin.math.round
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode

/** Settings screen against STANDARD U1 (body >= 29px), U6 (dpad) and U9 (contrast >= 4.5). */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsUiStandardTest : ScreenTest() {
    private val common = R.id.button_setting_common
    private val play = R.id.button_setting_play
    private val dm = R.id.button_setting_dm
    private val about = R.id.button_setting_about
    private val device = R.id.button_setting_device

    private fun page(): Pair<View, RecyclerView> {
        val fragment = show(SettingsFragment())
        idle()
        val root = fragment.requireView()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1920, 1080)
        idle(100)
        decor.layout(0, 0, 1920, 1080)
        idle(50)
        return root to root.findViewById(R.id.recyclerViewSetting)
    }

    private fun View.choose(group: Int) {
        findViewById<View>(group).performClick()
        idle()
    }

    private fun go(from: View, direction: Int, keyCode: Int): View? {
        val next = from.focusSearch(direction)
        assertFalse(
            "MainActivity swallowed key $keyCode",
            activity.onKeyDown(keyCode, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        )
        next?.requestFocus()
        idle()
        assertSame("focus after direction $direction", next, activity.window.decorView.findFocus())
        return next
    }

    @Test
    fun leftReturnsToTheGroupOnScreenAndRightEntersItsFirstRow() {
        val (root, list) = page()
        for ((group, lastRowToTry) in listOf(common to 8, play to 8, dm to 8)) {
            root.choose(group)
            val button = root.findViewById<View>(group)
            assertTrue(button.isSelected)
            val groupName = activity.resources.getResourceEntryName(group)
            for (position in listOf(0, lastRowToTry)) {
                val row = list.row(position)
                assertTrue("$groupName row $position takes focus", row.requestFocus())
                idle()
                val left = go(row, View.FOCUS_LEFT, KeyEvent.KEYCODE_DPAD_LEFT)
                assertSame("LEFT from $groupName row $position", button, left)
                val right = go(button, View.FOCUS_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT)
                assertSame("RIGHT from $groupName button", list.row(0), right)
            }
        }
        // Vertical keys still move one row at a time inside the list.
        root.choose(play)
        val first = list.row(0)
        assertTrue(first.requestFocus())
        idle()
        val below = first.focusSearch(View.FOCUS_DOWN)
        assertEquals(list.row(1), below)
        // Left column keeps its own up/down/left behaviour.
        root.choose(common)
        val commonButton = root.findViewById<View>(common)
        assertEquals(
            root.findViewById<View>(R.id.button_setting_appearance),
            commonButton.focusSearch(View.FOCUS_DOWN)
        )
        val furtherLeft = commonButton.focusSearch(View.FOCUS_LEFT)
        assertTrue(furtherLeft == null || furtherLeft.id != R.id.click_view)
        // About has nothing focusable on the right: right stays on its button.
        root.choose(about)
        val aboutButton = root.findViewById<View>(about)
        assertTrue(aboutButton.requestFocus())
        idle()
        assertSame(aboutButton, aboutButton.focusSearch(View.FOCUS_RIGHT))
    }

    @Test
    fun deviceFactsCannotBeFocusedButUserAgentStillRefreshes() {
        val (root, list) = page()
        root.choose(device)
        val titles = (0 until 6).map {
            list.row(it).findViewById<TextView>(R.id.text_title).text.toString()
        }
        assertEquals(
            listOf("CPU", "设备", "系统", "分辨率", "网络", "User-Agent（按确定键刷新）"),
            titles
        )
        val userAgent = list.row(5)
        assertTrue(userAgent.requestFocus())
        idle()
        for (position in 0..4) {
            val fact = list.row(position)
            assertFalse("fact $position focusable", fact.isFocusable)
            assertFalse("fact $position clickable", fact.isClickable)
            assertFalse("fact $position takes focus", fact.requestFocus())
        }
        assertTrue(userAgent.isFocusable)
        assertTrue(userAgent.isClickable)

        // Left returns to 设备信息; right from it lands straight on User-Agent, past the facts.
        val deviceButton = root.findViewById<View>(device)
        assertTrue(userAgent.requestFocus())
        idle()
        assertSame(deviceButton, go(userAgent, View.FOCUS_LEFT, KeyEvent.KEYCODE_DPAD_LEFT))
        assertSame(userAgent, go(deviceButton, View.FOCUS_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT))

        `when`(network.currentUA).thenReturn("agent-2")
        assertTrue(userAgent.performClick())
        idle()
        assertEquals(1, asked("refreshUA").size)
        assertEquals("agent-2", userAgent.findViewById<TextView>(R.id.text_sub).text.toString())

        // Rows recycled from the device group stay focusable in other groups.
        root.choose(common)
        for (position in 0 until 6) {
            assertTrue(list.row(position).isFocusable)
            assertTrue(list.row(position).isClickable)
        }
    }

    @Test
    fun aboutBodyIsAtLeast30pxAndFitsInsideItsPanel() {
        val (root, _) = page()
        root.choose(about)
        val panel = root.findViewById<View>(R.id.container_about)
        val body = root.findViewById<TextView>(R.id.text_desc)
        assertEquals(activity.resources.getDimension(R.dimen.px30), body.textSize, 0.01f)
        val layout = body.layout
        assertNotNull(layout)
        checkNotNull(layout)
        val panelLoc = IntArray(2).also(panel::getLocationOnScreen)
        val bodyLoc = IntArray(2).also(body::getLocationOnScreen)
        val lastLineBottom = bodyLoc[1] + layout.getLineBottom(body.lineCount - 1)
        val limit = panelLoc[1] + panel.height - panel.paddingBottom
        assertTrue(
            "about body clipped: bottom=$lastLineBottom limit=$limit",
            lastLineBottom <= limit
        )
        assertTrue("about body squeezed", layout.height <= body.height)
    }

    @Test
    fun rightSkipsARowThatIsOnlyPartlyOnScreen() {
        val (root, list) = page()
        root.choose(common)
        list.scrollBy(0, list.row(0).height - 10)
        idle()
        val button = root.findViewById<View>(common)
        assertTrue(button.requestFocus())
        val target = requireNotNull(button.focusSearch(View.FOCUS_RIGHT))
        assertTrue("partly hidden row: top=${target.top}", target.top >= list.paddingTop)
    }

    @Test
    fun settingValuesAndAboutBodyHaveAtLeast45ContrastInEveryTheme() {
        val themes = mapOf(
            "dark" to R.style.DarkTheme,
            "light" to R.style.LightTheme,
            "classic" to R.style.ClassicsTheme,
            "pink" to R.style.PinkTheme,
            "blue" to R.style.BlueTheme,
            "purple" to R.style.PurpleTheme,
            "red" to R.style.RedTheme,
            "black" to R.style.BlackTheme
        )
        val errors = mutableListOf<String>()
        for ((name, style) in themes) {
            val themed = ContextThemeWrapper(activity, style)
            val pageColor = compositeColors(
                themed.color(R.attr.backgroundColor),
                activity.getColor(R.color.tv_base)
            )
            val surfaces = mapOf(
                "glassTop" to compositeColors(themed.color(R.attr.tvGlassStrong), pageColor),
                "glassBottom" to compositeColors(themed.color(R.attr.tvGlass), pageColor)
            )
            val row = LayoutInflater.from(themed).inflate(
                R.layout.cell_setting,
                LinearLayout(themed),
                false
            )
            val sub = row.findViewById<TextView>(R.id.text_sub)
            val aboutHost = LinearLayout(themed)
            LayoutInflater.from(themed).inflate(R.layout.view_about, aboutHost, true)
            val desc = aboutHost.findViewById<TextView>(R.id.text_desc)
            for ((label, view) in listOf("row value" to sub, "about body" to desc)) {
                val normal = view.textColors.defaultColor
                for ((surfaceName, background) in surfaces) {
                    val ratio = calculateContrast(normal, background)
                    if (ratio < 4.5) {
                        errors.add("$name $label on $surfaceName: %.2f < 4.5".format(ratio))
                    }
                }
                if (label == "row value") {
                    val focused = view.textColors.getColorForState(
                        intArrayOf(android.R.attr.state_focused),
                        normal
                    )
                    val focusSurface = compositeColors(themed.color(R.attr.tvFocus), pageColor)
                    val focusRatio = calculateContrast(focused, focusSurface)
                    if (focusRatio < 4.5) {
                        errors.add("$name $label focused: %.2f < 4.5".format(focusRatio))
                    }
                }
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    /** Classic shows background_image and Dark shows the blurred cover behind the glass panels. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun bodyTextStaysAbove45OverClassicPictureAndBrightCovers() {
        val tooPale = sortedMapOf<String, Double>()
        recreateWithTheme(3)
        val (classicRoot, classicList) = page()
        assertNotNull("classic page picture is shown", backdrop().background)
        checkCommonRows("classic", classicRoot, classicList, tooPale)
        checkAboutAndTitle("classic", classicRoot, tooPale)

        recreateWithTheme(1)
        val (darkRoot, darkList) = page()
        val levels = listOf("标准" to 0.34f, "高" to 0.5f, "低" to 0.2f)
        val covers = listOf(
            "white" to Color.WHITE,
            "pink" to Color.rgb(255, 221, 238),
            "yellow" to Color.rgb(255, 255, 0)
        )
        for ((levelName, level) in levels) {
            for ((coverName, color) in covers) {
                if (level < 0.5f && coverName != "white") continue
                val pixels = IntArray(160 * 90) { color }
                backdrop().setImageBitmap(AmbientBackground.enlarge(pixels, 160, 90, level))
                val tag = "dark/$levelName/$coverName"
                checkCommonRows(tag, darkRoot, darkList, tooPale)
                checkAboutAndTitle(tag, darkRoot, tooPale)
            }
        }
        assertTrue(tooPale.entries.joinToString("; "), tooPale.isEmpty())
    }

    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun backdrop(): ImageView = activity.findViewById(R.id.mainBackgroundImage)

    private fun recreateWithTheme(theme: Int) {
        controller.pause().stop().destroy()
        preferences.edit().putInt("theme", theme).commit()
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
    }

    private fun checkCommonRows(
        label: String,
        root: View,
        list: RecyclerView,
        tooPale: MutableMap<String, Double>
    ) {
        root.choose(common)
        root.findViewById<View>(common).requestFocus()
        idle()
        val count = list.adapter?.itemCount ?: 0
        var lastOffset = Int.MIN_VALUE
        for (position in 0 until count) {
            list.row(position)
            val offset = list.computeVerticalScrollOffset()
            if (offset == lastOffset) continue
            lastOffset = offset
            val texts = mutableListOf<TextView>()
            for (i in 0 until list.childCount) {
                val child = list.getChildAt(i) ?: continue
                child.findViewById<TextView>(R.id.text_title)?.let(texts::add)
                child.findViewById<TextView>(R.id.text_sub)?.let(texts::add)
            }
            val bg = renderWithout(texts)
            for (i in 0 until list.childCount) {
                val child = list.getChildAt(i) ?: continue
                val pos = list.getChildAdapterPosition(child)
                if (pos == RecyclerView.NO_POSITION) continue
                val topOnScreen = IntArray(2).also(child::getLocationOnScreen)[1]
                val listTop = IntArray(2).also(list::getLocationOnScreen)[1]
                if (topOnScreen < listTop + list.paddingTop - 2 ||
                    topOnScreen + child.height > listTop + list.height - list.paddingBottom + 2
                ) {
                    continue
                }
                for ((what, id) in listOf("title" to R.id.text_title, "value" to R.id.text_sub)) {
                    val view = child.findViewById<TextView>(id)
                    val ratio = rounded(minContrastOn(view, bg))
                    val key = "$label $what pos$pos"
                    if (ratio < 4.5) tooPale[key] = minOf(tooPale[key] ?: 99.0, ratio)
                }
            }
            bg.recycle()
        }
    }

    private fun checkAboutAndTitle(label: String, root: View, tooPale: MutableMap<String, Double>) {
        root.choose(about)
        val texts = listOf(
            root.findViewById<TextView>(R.id.text_desc),
            root.findViewById<TextView>(R.id.text_app_name),
            activity.findViewById<TextView>(R.id.text_main_title)
        )
        val bg = renderWithout(texts)
        for (text in texts) {
            val ratio = rounded(minContrastOn(text, bg))
            val name = activity.resources.getResourceEntryName(text.id)
            if (ratio < 4.5) tooPale["$label $name"] = ratio
        }
        bg.recycle()
    }

    private fun renderWithout(texts: List<TextView>): Bitmap {
        val alphas = texts.map { it.alpha }
        texts.forEach { it.alpha = 0f }
        val bitmap = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        texts.zip(alphas).forEach { (text, alpha) -> text.alpha = alpha }
        return bitmap
    }

    private fun minContrastOn(text: TextView, backdrop: Bitmap): Double {
        val decor = activity.window.decorView as ViewGroup
        val rect = Rect(0, 0, text.width, text.height)
        decor.offsetDescendantRectToMyCoords(text, rect)
        val layout = text.layout ?: return 99.0
        var min = 99.0
        for (line in 0 until layout.lineCount) {
            val left = (rect.left + text.paddingLeft + layout.getLineLeft(line)).toInt()
                .coerceIn(0, 1919)
            val right = (rect.left + text.paddingLeft + layout.getLineRight(line)).toInt()
                .coerceIn(left, 1920)
            val top = (rect.top + text.paddingTop + layout.getLineTop(line))
                .coerceIn(0, 1080)
            val bottom = (rect.top + text.paddingTop + layout.getLineBottom(line))
                .coerceIn(top, 1080)
            for (x in left until right step 2) {
                for (y in top until bottom step 2) {
                    val contrast = calculateContrast(text.currentTextColor, backdrop.getPixel(x, y))
                    if (contrast < min) min = contrast
                }
            }
        }
        return min
    }

    private fun rounded(ratio: Double) = round(ratio * 100) / 100

    private fun Context.color(attribute: Int): Int {
        val values = obtainStyledAttributes(intArrayOf(attribute))
        return values.getColor(0, 0).also { values.recycle() }
    }
}
