package com.xx.blbl.ui

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.xx.blbl.R
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenEvents
import java.util.Calendar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** The tabs, the pages above them, and the remote control keys between them. */
class MainActivityTest : ScreenTest() {
    private val events = ArrayList<String>()
    private val listener = ScreenEvents.Listener { events += it }

    @Before
    fun listen() = ScreenEvents.register(listener)

    @After
    fun stopListening() = ScreenEvents.unregister(listener)

    private fun View.shown() = visibility == View.VISIBLE

    private fun item(id: Int): View = activity.tabBar.findViewById(id)

    private fun tab(position: Int) =
        activity.supportFragmentManager.findFragmentByTag("tab$position")

    private fun page(tag: String) = activity.supportFragmentManager.findFragmentByTag(tag)

    private fun key(code: Int): Boolean {
        val used = activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        idle()
        return used
    }

    @Test
    fun connectsToTheLiveServerWhenTheFocusComesToTheTabs() {
        assertEquals("when the app opens", 1, asked("connectLive").size)
        assertTrue(item(R.id.button_home_movie).requestFocus())
        assertTrue(item(R.id.button_live).requestFocus())
        assertEquals("not for every tab", 1, asked("connectLive").size)
        val outside = View(activity).apply { isFocusableInTouchMode = true }
        activity.addContentView(outside, ViewGroup.LayoutParams(9, 9))
        idle()
        assertTrue(outside.requestFocus())
        assertTrue(item(R.id.button_live).requestFocus())
        assertEquals("when it comes back", 2, asked("connectLive").size)
    }

    /** Another start of the app. */
    private fun launch(
        settings: SharedPreferences.Editor.() -> Unit = {},
        intent: Intent = Intent(),
        test: (MainActivity) -> Unit
    ) {
        preferences.edit().apply(settings).commit()
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        idle()
        test(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    fun startsOnTheChosenPage() {
        val pages = listOf(0, 0, 1, 2, 4, 4, 4, 4, 4, 4, 0)
        pages.forEachIndexed { setting, tab ->
            launch({ putInt("defaultStartPage", setting) }) {
                assertEquals("start page $setting", tab, it.selectedTab)
                val shown = checkNotNull(it.supportFragmentManager.findFragmentByTag("tab$tab"))
                assertTrue(shown.isVisible)
            }
        }
    }

    @Test
    fun usesTheChosenTheme() {
        val dark = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) !in 6..17
        val themes = listOf(
            if (dark) R.style.DarkTheme else R.style.LightTheme,
            R.style.DarkTheme,
            R.style.LightTheme,
            R.style.ClassicsTheme,
            R.style.PinkTheme,
            R.style.BlueTheme,
            R.style.PurpleTheme,
            R.style.RedTheme,
            R.style.BlackTheme,
            R.style.DarkTheme
        )
        // The default theme follows the focused cover, and the classic one has a picture.
        val withPicture = setOf(R.style.DarkTheme, R.style.ClassicsTheme)
        themes.forEachIndexed { setting, theme ->
            launch({ putInt("theme", setting) }) {
                val used = it.javaClass.getMethod("getThemeResId").invoke(it)
                assertEquals("theme $setting", theme, used)
                val picture = it.findViewById<View>(R.id.mainBackgroundImage)
                assertEquals("picture $setting", theme in withPicture, picture.shown())
                assertEquals(theme == R.style.ClassicsTheme, picture.background != null)
            }
        }
    }

    @Test
    @Config(qualifiers = "w1920dp-h1080dp-land-mdpi")
    fun drawsEveryScreenAsOneOf960Dp() {
        assertEquals(320, activity.resources.displayMetrics.densityDpi)
        assertEquals(1f, activity.resources.configuration.fontScale, 0f)
        assertEquals(1920 to 1080, account.displayWidth to account.displayHeight)
    }

    @Test
    fun asksForTheAgreementOnce() {
        assertNull(dialog())
        launch({ remove("userAgree") }) {
            val question = dialog() as AlertDialog
            question.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            idle()
            assertTrue(it.isFinishing)
            assertFalse(preferences.contains("userAgree"))
        }
        launch {
            val question = dialog() as AlertDialog
            question.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            idle()
            assertFalse(it.isFinishing)
            assertTrue(preferences.getBoolean("userAgree", false))
        }
        launch { assertNull(dialog()) }
    }

    @Suppress("DEPRECATION")
    @Test
    fun coversTheSystemBars() {
        fun covers(app: MainActivity) = app.window.attributes.flags and FLAG_FULLSCREEN != 0
        launch { assertTrue(covers(it)) }
        launch({ putBoolean("fullscreenEnable", false) }) { assertFalse(covers(it)) }
    }

    @Test
    fun theBarChoosesTabs() {
        val home = tab(0)
        events.clear()
        item(R.id.button_category).performClick()
        idle()
        assertEquals(listOf("clickTab1"), events)
        assertEquals(1, activity.selectedTab)
        assertTrue(item(R.id.button_category).isSelected)
        assertFalse(checkNotNull(home).isVisible)
        val category = checkNotNull(tab(1))
        assertTrue(category.isVisible)
        val space = category.requireView().layoutParams as ViewGroup.MarginLayoutParams
        assertEquals(
            activity.resources.getDimensionPixelSize(R.dimen.tv_bar_height),
            space.topMargin
        )
        activity.selectTab(0)
        idle()
        assertSame(home, tab(0))
        assertTrue(home.isVisible)
        assertFalse(category.isVisible)
        events.clear()
        activity.selectTab(-1)
        activity.selectTab(6)
        assertTrue(events.isEmpty())
    }

    @Test
    fun theBarChoosesHomePages() {
        events.clear()
        // The page on screen is loaded again.
        item(R.id.button_home_hot).performClick()
        idle()
        assertEquals(listOf("clickTopTab1"), events)
        events.clear()
        item(R.id.button_home_series).performClick()
        idle()
        assertTrue(events.isEmpty())
        assertTrue(item(R.id.button_home_series).isSelected)
        activity.selectTab(4)
        idle()
        events.clear()
        item(R.id.button_home_movie).performClick()
        idle()
        assertEquals(listOf("clickTab0"), events)
        assertTrue(item(R.id.button_home_movie).isSelected)
        assertEquals(0, activity.selectedTab)
    }

    @Test
    fun aHomePageCanBeTheFirstOfHome() = launch({ putInt("defaultStartPage", 4) }) {
        assertNull(it.supportFragmentManager.findFragmentByTag("tab0"))
        it.tabBar.findViewById<View>(R.id.button_home_movie).performClick()
        idle()
        assertEquals(0, it.selectedTab)
        assertTrue(it.tabBar.findViewById<View>(R.id.button_home_movie).isSelected)
    }

    @Test
    fun opensSettingsAboveTheTabs() {
        item(R.id.button_setting).performClick()
        idle()
        assertEquals("SettingsFragment", checkNotNull(page("setting")).javaClass.simpleName)
        assertFalse(activity.tabBar.shown())
        assertFalse(checkNotNull(tab(0)).isVisible)
        activity.back()
        idle()
        assertNull(page("setting"))
        assertTrue(activity.tabBar.shown())
        assertTrue(checkNotNull(tab(0)).isVisible)
    }

    /** Four buttons in a column, or side by side. */
    class ButtonsPage : BaseScreenFragment() {
        val buttons = ArrayList<Button>()

        override fun layoutResource() = R.layout.fragment_web

        override fun bindScreen(view: View) {
            val row = LinearLayout(view.context)
            repeat(3) { row.addView(Button(view.context).also(buttons::add), 200, 200) }
            view.findViewById<ViewGroup>(R.id.web_container).addView(row)
        }
    }

    class AskingPage :
        Fragment(),
        MainActivity.BackHandler {
        var asked = 0

        override fun onCreateView(
            inflater: android.view.LayoutInflater,
            container: ViewGroup?,
            state: Bundle?
        ) = View(context)

        override fun handleBack() = ++asked == 1
    }

    @Test
    fun backReturnsToWhereTheFocusWas() {
        val first = show(ButtonsPage())
        first.buttons[1].requestFocus()
        show(QuietPage())
        assertFalse(first.isVisible)
        activity.back()
        idle()
        assertTrue(first.isVisible)
        assertTrue(first.buttons[1].isFocused)
        assertFalse(activity.tabBar.shown())
        // The focused view may be gone by then.
        show(QuietPage())
        (first.buttons[1].parent as ViewGroup).removeView(first.buttons[1])
        activity.back()
        idle()
        assertTrue(first.requireView().hasFocus())
        activity.back()
        idle()
        assertTrue(activity.tabBar.shown())
    }

    class QuietPage : BaseScreenFragment() {
        override fun layoutResource() = R.layout.fragment_base_list

        override fun bindScreen(view: View) = Unit
    }

    @Test
    fun aPageMayUseBackItself() {
        val page = show(AskingPage())
        activity.back()
        idle()
        assertTrue(page.isVisible)
        activity.back()
        idle()
        assertEquals(2, page.asked)
        assertFalse(page.isAdded)
    }

    @Test
    fun backLeavesTheAppFromTheBar() {
        activity.selectTab(4)
        idle()
        activity.tabBar.clearFocus()
        show(ButtonsPage())
        activity.back()
        idle()
        if (!activity.tabBar.hasFocus()) activity.back()
        assertTrue(item(R.id.button_me).isFocused)
        assertNull(lastToast())
        activity.back()
        assertEquals(text(R.string.app_exit), lastToast())
        assertFalse(activity.isFinishing)
        activity.back()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun aTabBetweenTwoBackPressesCountsAsNew() {
        activity.tabBar.focusSelected()
        activity.back()
        activity.selectTab(1)
        idle()
        activity.tabBar.focusSelected()
        activity.back()
        assertFalse(activity.isFinishing)
    }

    @Test
    fun onlyUpLeadsToTheBar() {
        val page = show(ButtonsPage())
        activity.showTabBar(true)
        // Beside the bar, so every direction could end there.
        activity.tabBar.bringToFront()
        val (left, middle, right) = page.buttons
        left.isFocusable = true
        idle()
        middle.requestFocus()
        assertFalse(
            "a neighbour can be reached",
            key(KeyEvent.KEYCODE_DPAD_LEFT) && middle.isFocused
        )
        middle.requestFocus()
        middle.nextFocusLeftId = R.id.button_me
        middle.nextFocusRightId = R.id.button_me
        middle.nextFocusDownId = R.id.button_me
        middle.nextFocusUpId = R.id.button_me
        for (code in listOf(
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_DOWN
        )) {
            assertTrue(activity.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code)))
            assertTrue(middle.isFocused)
        }
        val up = KeyEvent.KEYCODE_DPAD_UP
        assertTrue(activity.onKeyDown(up, KeyEvent(KeyEvent.ACTION_DOWN, up)))
        assertTrue("the current tab, not the nearest", item(R.id.button_home_hot).isFocused)
        // From the bar the keys are free.
        assertFalse(activity.onKeyDown(up, KeyEvent(KeyEvent.ACTION_DOWN, up)))
        assertFalse(right.isFocused)
    }

    @Test
    fun theMenuKeyIsAnEvent() {
        events.clear()
        key(KeyEvent.KEYCODE_MENU)
        assertEquals(listOf("keyMenuPress"), events)
    }

    @Test
    fun recreatingKeepsTheTab() {
        activity.selectTab(1)
        idle()
        val old = activity
        val category = tab(1)
        activity.recreate()
        idle()
        val new = resumed()
        assertNotSame(old, new)
        assertEquals(1, new.selectedTab)
        val restored = checkNotNull(new.supportFragmentManager.findFragmentByTag("tab1"))
        assertNotSame(category, restored)
        assertTrue(restored.isVisible)
        assertTrue(new.tabBar.findViewById<View>(R.id.button_category).isSelected)
    }

    @Test
    fun dropsTheStateOfTheOldApp() {
        activity.selectTab(1)
        idle()
        preferences.edit().remove("source_ui_schema").commit()
        activity.recreate()
        idle()
        assertEquals(0, resumed().selectedTab)
        assertEquals(3, preferences.getInt("source_ui_schema", 0))
    }

    @Test
    fun aRestoredPageHidesTheBar() {
        show(QrLoginFragment())
        activity.recreate()
        idle()
        assertFalse(resumed().tabBar.shown())
        assertTrue(resumed().supportFragmentManager.findFragmentByTag("page") is QrLoginFragment)
    }
}
