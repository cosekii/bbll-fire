package com.xx.blbl.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Point
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.platform.CacheMaintenance
import com.xx.blbl.platform.CellStash
import com.xx.blbl.platform.ImageCachePolicy
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.Toasts
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.catalog.CategoryFragment
import com.xx.blbl.ui.home.DynamicFragment
import com.xx.blbl.ui.home.HomeFragment
import com.xx.blbl.ui.live.LiveFragment
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.search.SearchFragment
import com.xx.blbl.ui.settings.SettingsFragment
import com.xx.blbl.ui.user.MyLibraryFragment
import com.xx.blbl.ui.view.AmbientBackground
import com.xx.blbl.ui.view.Backdrop
import com.xx.blbl.ui.view.TabBarView
import java.util.Calendar

private const val SELECTED_TAB = "recovery_selected_tab"
private const val SCHEMA = "source_ui_schema"
private const val SEARCH = 5
private const val EXIT_MS = 2000

private val TABS = listOf(
    ::HomeFragment,
    ::CategoryFragment,
    ::DynamicFragment,
    ::LiveFragment,
    ::MyLibraryFragment,
    ::SearchFragment
)

/** After the first, which follows the time of day. */
private val THEMES = listOf(
    R.style.DarkTheme,
    R.style.LightTheme,
    R.style.ClassicsTheme,
    R.style.PinkTheme,
    R.style.BlueTheme,
    R.style.PurpleTheme,
    R.style.RedTheme,
    R.style.BlackTheme
)

/** The only activity: the bar with the tabs, and the pages opened above them. */
class MainActivity :
    FragmentActivity(),
    ScreenEvents.Listener {
    /** A page that uses the back key itself. */
    interface BackHandler {
        fun handleBack(): Boolean
    }

    lateinit var tabBar: TabBarView
        private set
    var selectedTab = 0
        private set
    private val tabs = arrayOfNulls<Fragment>(TABS.size)
    private val preferences by lazy { Look.prefs(this) }
    private val account by lazy { AccountRefresh(this) }
    private val cast = CastHost(this)
    private val backdrop = Backdrop(this)
    private var lastBackPressAt = 0L
    private var startFocusPending = false
    private var ambient = false

    private fun theme() = when (val chosen = preferences.getInt("theme", 1)) {
        0 -> {
            val day = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 6..17
            if (day) R.style.LightTheme else R.style.DarkTheme
        }

        else -> THEMES.getOrElse(chosen - 1) { R.style.DarkTheme }
    }

    /**
     * Boxes report any density for the same picture: 160, 213, 240 or 320 at 1080p. Comments and dp
     * sizes follow it, so it is always the one of a 960 dp wide TV.
     */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val size = Point()
        @Suppress("DEPRECATION")
        (base.getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(size)
        val change = Configuration()
        // Android 5 starts with 1 here, which would replace the user's own.
        change.fontScale = 0f
        change.densityDpi = maxOf(size.x, size.y) / 6
        applyOverrideConfiguration(change)
    }

    override fun onCreate(state: Bundle?) {
        setTheme(theme())
        Look.apply(this)
        CellStash.start(this)
        // The state of the first versions names classes that are gone.
        val known = state.takeIf { preferences.getInt(SCHEMA, 0) == 3 }
        preferences.edit { putInt(SCHEMA, 3) }
        super.onCreate(known)
        ImageCachePolicy.connect()
        setContentView(R.layout.activity_main)
        tabBar = findViewById(R.id.myTabView)
        supportFragmentManager.registerFragmentLifecycleCallbacks(pages, false)
        setUpBackground()
        setUpBar()
        for (index in TABS.indices) {
            tabs[index] = supportFragmentManager.findFragmentByTag("tab$index")
        }
        selectTab(known?.getInt(SELECTED_TAB) ?: startTab())
        if (known == null) {
            playShared(intent)
            tabBar.post { tabBar.focusSelected() }
            startFocusPending = true
        }
        supportFragmentManager.addOnBackStackChangedListener {
            if (supportFragmentManager.backStackEntryCount == 0) {
                tabs[selectedTab]?.let { supportFragmentManager.commit { show(it) } }
                showTabBar(true)
            }
        }
        showTabBar(supportFragmentManager.backStackEntryCount == 0)
        AppController.state().displayWidth = resources.displayMetrics.widthPixels
        AppController.state().displayHeight = resources.displayMetrics.heightPixels
        if (!preferences.getBoolean("userAgree", false)) askForAgreement()
        account.refresh()
        CacheMaintenance.enforceLimit(this)
    }

    private fun startTab() = when (preferences.getInt("defaultStartPage", 1)) {
        2 -> 1
        3 -> 2
        in 4..9 -> 4
        else -> 0
    }

    private fun askForAgreement() {
        AlertDialog.Builder(this)
            .setTitle(R.string.user_agree_title)
            .setMessage(R.string.user_agree)
            .setCancelable(false)
            .setNegativeButton(R.string.reject) { _, _ -> finish() }
            .setPositiveButton(R.string.accept) { _, _ ->
                preferences.edit { putBoolean("userAgree", true) }
            }
            .show()
    }

    private fun setUpBar() {
        tabBar.setOnTabClick(
            object : TabBarView.OnTabClick {
                override fun onTabSelected(position: Int) = selectTab(position)

                override fun onHomePage(page: Int) = selectHomePage(page)
            }
        )
        // Not when live itself has the focus: a quick press would come before the connection.
        tabBar.onFocusEnters = { AppController.network().connectLive() }
        tabBar.setActionListener(
            object : TabBarView.ActionListener {
                override fun onSettings() = showScreen(SettingsFragment(), "setting")

                override fun onAccount(signedIn: Boolean) = account.open()
            }
        )
    }

    private val background get() = findViewById<ImageView>(R.id.mainBackgroundImage)

    /** Classics has its own picture, the default dark theme follows the focused cover. */
    private fun setUpBackground() = background.run {
        val theme = theme()
        isVisible = theme == R.style.DarkTheme || theme == R.style.ClassicsTheme
        // Decoding it takes 35 ms, so only the theme that shows it does.
        if (theme == R.style.ClassicsTheme) setBackgroundResource(R.mipmap.background_image)
        ambient = theme == R.style.DarkTheme
        if (ambient) {
            viewTreeObserver.addOnGlobalFocusChangeListener(AmbientBackground(this))
        }
    }

    private val pages = object : FragmentManager.FragmentLifecycleCallbacks() {
        /**
         * The tab pages leave room for the bar themselves. If the container did, the page behind
         * would jump up while a screen opens over it.
         */
        override fun onFragmentViewCreated(
            manager: FragmentManager,
            page: Fragment,
            view: View,
            state: Bundle?
        ) {
            if (page.tag?.startsWith("tab") != true) return
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = resources.getDimensionPixelSize(R.dimen.tv_bar_height)
            }
        }

        override fun onFragmentStarted(manager: FragmentManager, page: Fragment) =
            showBackground(page, false)

        override fun onFragmentStopped(manager: FragmentManager, page: Fragment) =
            showBackground(page, true)

        /** Nothing of it can be seen behind a video. */
        private fun showBackground(page: Fragment, show: Boolean) {
            if (page is PlaybackFragment && ambient) background.isVisible = show
        }
    }

    /** A dialog takes the window focus. A playing video stays visible behind it. */
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        // On boxes with a status bar, a dialog brings it back.
        if (focused) hideSystemBars()
        // After a touch or an air mouse, leaving touch mode moves the focus to the first button.
        if (focused && startFocusPending) {
            startFocusPending = false
            tabBar.focusSelected()
        }
        val video = supportFragmentManager.fragments.any { it is PlaybackFragment && it.isVisible }
        val started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        backdrop.show(!focused && !video && started)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        playShared(intent)
    }

    /** Plays the link that a phone sent through Fire TV's DIAL server, see whisperplay.xml. */
    private fun playShared(intent: Intent) {
        val text = intent.getStringExtra("com.amazon.extra.DIAL_PARAM")
        if (text.isNullOrEmpty()) return
        val player = CastPlayback(this)
        val find = Runnable {
            val request = CastReceiver.shared(text)
            runOnUiThread {
                if (request == null) player.castUnsupported() else player.castPlay(request)
            }
        }
        Thread(find, "dial-share").start()
    }

    fun wake(action: Runnable) = cast.wake(action)

    fun inScreensaver() = cast.dreaming

    fun castReceiver() = cast.receiver

    fun restartCastReceiver() = cast.restart()

    override fun onStart() {
        super.onStart()
        ScreenEvents.register(this)
    }

    override fun onStop() {
        ScreenEvents.unregister(this)
        super.onStop()
    }

    override fun onDestroy() {
        CellStash.stop(this)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(SELECTED_TAB, selectedTab)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    private fun hideSystemBars() {
        if (!preferences.getBoolean("fullscreenEnable", true)) return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Before Android 11 the bar comes back with every dialog unless the window has the flag.
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WindowCompat.getInsetsController(window, window.decorView).run {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** Android made this public; androidx only marks its own override as internal. */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) RecyclerFocus.catchUp(currentFocus)
        return super.dispatchKeyEvent(event)
    }

    /** The nearest view may be in the top bar; only UP may go there, and to the current tab. */
    private fun leavesContent(direction: Int): Boolean {
        val focused = findViewById<View>(R.id.container).findFocus() ?: return false
        val next = focused.focusSearch(direction) ?: return false
        return tabBar.findViewById<View>(next.id) === next
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) ScreenEvents.post("keyMenuPress")
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN -> leavesContent(View.FOCUS_DOWN)
            KeyEvent.KEYCODE_DPAD_LEFT -> leavesContent(View.FOCUS_LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT -> leavesContent(View.FOCUS_RIGHT)
            KeyEvent.KEYCODE_DPAD_UP -> leavesContent(View.FOCUS_UP) && tabBar.focusSelected()
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onMessageEvent(event: String) {
        when (event) {
            "signIn" -> {
                account.showInBar()
                account.refresh()
            }

            "updateUserInfo", "signOut" -> account.showInBar()
        }
    }

    fun selectTab(index: Int) {
        if (index !in TABS.indices || supportFragmentManager.isStateSaved) return
        lastBackPressAt = 0
        val selected = tabs[index] ?: TABS[index]().also { tabs[index] = it }
        supportFragmentManager.commit {
            setCustomAnimations(
                R.anim.nav_default_enter_anim,
                R.anim.nav_default_exit_anim,
                R.anim.nav_default_pop_enter_anim,
                R.anim.nav_default_pop_exit_anim
            )
            tabs.filterNotNull().filter { it.isAdded }.forEach(::hide)
            if (!selected.isAdded) add(R.id.container, selected, "tab$index")
            if (supportFragmentManager.backStackEntryCount == 0) show(selected)
        }
        selectedTab = index
        tabBar.select(index)
        ScreenEvents.post("clickTab$index")
    }

    /** Choosing the page on screen again reloads it, as choosing any other tab again does. */
    private fun selectHomePage(page: Int) {
        val home = tabs[0] as HomeFragment? ?: HomeFragment().also { tabs[0] = it }
        if (selectedTab == 0 && home.currentPage() == page) {
            return ScreenEvents.post("clickTopTab$page")
        }
        home.showPage(page)
        tabBar.setHomePage(page)
        if (selectedTab != 0) selectTab(0)
    }

    fun showTabBar(show: Boolean) {
        if (tabBar.isVisible == show) return
        tabBar.isVisible = show
        val slide = if (show) R.anim.slide_in_to_left else R.anim.slide_out_to_left
        tabBar.startAnimation(AnimationUtils.loadAnimation(this, slide))
    }

    fun showLogin() = showScreen(QrLoginFragment(), "signIn")

    /** Opens a page above the others, which keep their focus for [goBack]. */
    fun showScreen(target: Fragment, tag: String) {
        val manager = supportFragmentManager
        if (manager.isStateSaved) return
        lastBackPressAt = 0
        manager.executePendingTransactions()
        manager.commit {
            setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE)
            manager.fragments.filter { it.isVisible }.forEach { page ->
                page.view?.run {
                    setTag(R.id.container, findFocus())
                    clearFocus()
                }
                hide(page)
            }
            add(R.id.container, target, tag)
            addToBackStack(tag)
        }
        showTabBar(false)
    }

    /** Decides alone what closes. The activity would close one page more. */
    @SuppressLint("MissingSuperCall")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goBack()

    /** Closes the page on top. Without one it leads to the tabs, and from there out of the app. */
    fun goBack() {
        account.cancelOpen()
        val manager = supportFragmentManager
        if (manager.isStateSaved) return
        manager.executePendingTransactions()
        val used = manager.fragments.asReversed()
            .any { it.isVisible && it is BackHandler && it.handleBack() }
        when {
            used -> lastBackPressAt = 0
            manager.backStackEntryCount > 0 -> closePage()
            selectedTab == SEARCH -> selectTab(0)
            tabBar.hasFocus() || !tabBar.focusSelected() -> leaveApp()
        }
    }

    private fun closePage() {
        lastBackPressAt = 0
        val manager = supportFragmentManager
        manager.popBackStackImmediate()
        manager.executePendingTransactions()
        if (manager.backStackEntryCount == 0) showTabBar(true)
        val page = manager.fragments.lastOrNull { it.isVisible }?.view ?: return
        val focused = page.getTag(R.id.container) as View?
        val back = focused?.isShown == true && focused.requestFocus()
        if (!back) page.requestFocus()
    }

    private fun leaveApp() {
        val now = System.currentTimeMillis()
        if (now - lastBackPressAt <= EXIT_MS) {
            Toasts.cancel()
            finish()
        } else {
            lastBackPressAt = now
            Toasts.makeText(this, R.string.app_exit, Toast.LENGTH_SHORT).show()
        }
    }
}
