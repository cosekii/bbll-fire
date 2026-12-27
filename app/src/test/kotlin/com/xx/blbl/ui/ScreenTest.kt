package com.xx.blbl.ui

import android.app.Dialog
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.card.cardWorker
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Pages in the real activity, on a 1080p screen. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
abstract class ScreenTest : AppTest() {
    protected lateinit var controller: ActivityController<MainActivity>
    protected val activity: MainActivity get() = controller.get()
    protected val account get() = AppController.state()

    @Before
    fun openApp() {
        preferences.edit().putBoolean("userAgree", true).putInt("source_ui_schema", 3).commit()
        `when`(network.currentUA).thenReturn("agent")
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
    }

    @After
    fun closeApp() {
        controller.pause().stop().destroy()
        account.signedIn = false
        account.cache.clear()
    }

    /** After the activity was made again. */
    protected fun resumed() = ActivityLifecycleMonitorRegistry.getInstance()
        .getActivitiesInStage(Stage.RESUMED).single() as MainActivity

    protected fun <T : Fragment> show(page: T): T {
        activity.showScreen(page, "page")
        idle()
        return page
    }

    protected fun idle(milliseconds: Long = 500) {
        val main = shadowOf(Looper.getMainLooper())
        main.idle()
        cardWorker.submit {}.get()
        main.idleFor(Duration.ofMillis(milliseconds))
    }

    /** For what a background thread brings. */
    protected fun waitFor(what: String, done: () -> Boolean) {
        repeat(250) {
            idle(0)
            if (done()) return
            Thread.sleep(20)
        }
        assertTrue(what, done())
    }

    protected fun Fragment.list(): RecyclerView = requireView().findViewById(R.id.recyclerView)

    protected fun RecyclerView.row(position: Int): View {
        scrollToPosition(position)
        idle()
        val row = checkNotNull(findViewHolderForAdapterPosition(position)).itemView
        return row.findViewById(R.id.click_view) ?: row
    }

    protected fun press(view: View, key: Int, action: Int = KeyEvent.ACTION_DOWN) =
        view.dispatchKeyEvent(KeyEvent(action, key))

    protected fun View.all(): Sequence<View> =
        sequenceOf(this) + ((this as? ViewGroup)?.children.orEmpty().flatMap { it.all() })

    protected fun dialog(): Dialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }
}
