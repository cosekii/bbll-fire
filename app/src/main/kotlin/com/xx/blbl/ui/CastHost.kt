package com.xx.blbl.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.ui.playback.CastPlayback

/**
 * Receives videos from phones while the app is on screen. They can also send one while the screen
 * is off or shows the screensaver.
 */
internal class CastHost(private val activity: MainActivity) :
    BroadcastReceiver(),
    DefaultLifecycleObserver {
    var receiver: CastReceiver? = null
        private set

    /** Read by the threads of the receiver. */
    @Volatile var dreaming = false
        private set

    private var onWake: Runnable? = null
    private val view get() = activity.window.decorView
    private val power
        get() = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val started
        get() = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        val changes = IntentFilter(Intent.ACTION_SCREEN_ON)
        changes.addAction(Intent.ACTION_DREAMING_STARTED)
        changes.addAction(Intent.ACTION_DREAMING_STOPPED)
        activity.registerReceiver(this, changes)
    }

    /** After the screensaver another app may come to the front instead of this one. */
    override fun onReceive(context: Context, intent: Intent) {
        dreaming = intent.action == Intent.ACTION_DREAMING_STARTED
        view.postDelayed(::closeHidden, 5_000)
    }

    override fun onStart(owner: LifecycleOwner) {
        start()
        onWake?.let(view::post)
        onWake = null
    }

    override fun onStop(owner: LifecycleOwner) {
        // The screensaver's broadcast may come a moment later.
        view.postDelayed(::closeHidden, 1_000)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        activity.unregisterReceiver(this)
        close()
    }

    private fun start() {
        if (receiver == null) receiver = CastReceiver.start(activity, CastPlayback(activity))
    }

    private fun close() {
        receiver?.close()
        receiver = null
    }

    private fun closeHidden() {
        // The screen counts as interactive during the screensaver.
        if (!started && !dreaming && power.isInteractive) close()
    }

    /** Applies a changed switch or device name. */
    fun restart() {
        close()
        // The goodbye of the old one must reach phones before the new one announces itself.
        view.postDelayed({ if (started) start() }, 700)
    }

    /**
     * Lights the screen up and runs the action once the app is back.
     * shortcut: Fire TV's screensaver stays until back is pressed, as it ignores wake locks and
     * notifications; leaving it needs the permission to draw over other apps, if the user grants it.
     */
    fun wake(action: Runnable) {
        onWake = action
        @Suppress("DEPRECATION")
        val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
        power.newWakeLock(flags, "bbll:cast").acquire(5_000)
        // Another app may be in front; the video must not start when this one is opened much later.
        val expire = {
            if (onWake === action) onWake = null
            closeHidden()
        }
        view.postDelayed(expire, 120_000)
    }
}
