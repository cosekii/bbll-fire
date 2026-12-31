package com.xx.blbl.ui.playback

import android.app.Dialog
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.platform.Toasts
import com.xx.blbl.ui.dialog.SleepTimerDialog
import com.xx.blbl.ui.view.exoplayer.MyPlayerView

/** Stops playback at a deadline or after this part; quality switches and retries do not reset it. */
internal class SleepTimer(
    private val page: PlaybackFragment,
    var clock: () -> Long = SystemClock::elapsedRealtime
) {
    var minutes: Int = 0
        private set

    private var deadline = 0L
    private var warned = false
    private var repeatRestore: Int? = null
    private var lastStatus = ""
    private val handler = Handler(Looper.getMainLooper())
    private val dialogs = mutableSetOf<Dialog>()
    private val listeners = mutableSetOf<() -> Unit>()

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            schedule()
        }
    }

    val status: String
        get() = when {
            minutes == 0 -> ""
            minutes == EPISODE -> EPISODE_LABEL
            else -> "剩 ${remainingMinutes()} 分钟"
        }

    fun options(live: Boolean): List<Int> = if (live) OPTIONS.dropLast(1) else OPTIONS

    fun label(option: Int): String = when (option) {
        0 -> OFF_LABEL
        EPISODE -> EPISODE_LABEL
        else -> "$option 分钟"
    }

    fun select(option: Int) {
        if (minutes == EPISODE && option != EPISODE) {
            page.coordinator.nextPreviewed = false
            restoreRepeat()
        }
        if (option == EPISODE && minutes != EPISODE) {
            repeatRestore = page.player?.repeatMode
            page.player?.repeatMode = Player.REPEAT_MODE_OFF
        }
        minutes = option
        deadline = if (option > 0) clock() + option * MINUTE_MS else 0L
        warned = false
        if (option == EPISODE) blockEpisodeEnd()
        schedule()
        publish()
    }

    fun cancel() {
        select(0)
    }

    fun tick() {
        if (!page.isOpen) {
            cancel()
            return
        }
        if (!page.isPlaybackActive) {
            if (minutes > 0 && deadline - clock() <= 0) cancel() else schedule()
            return
        }
        when {
            minutes == EPISODE -> {
                blockEpisodeEnd()
                publish()
            }

            minutes > 0 -> {
                val left = deadline - clock()
                if (left <= 0) {
                    stopAndLeave()
                    return
                }
                if (!warned && left <= MINUTE_MS) {
                    warned = true
                    Toasts.makeText(
                        page.requireContext(),
                        R.string.sleep_timer_warning,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                publish()
            }

            else -> Unit
        }
    }

    fun onEnded(): Boolean {
        if (minutes != EPISODE) return false
        if (!page.isPlaybackActive) {
            cancel()
            return false
        }
        stopAndLeave()
        return true
    }

    fun setUp(view: MyPlayerView) {
        view.settings().onSleepTimer = {
            showChoices(live = true) { view.settings().focusSleep() }
        }
        view.settings().sleepStatus(status)
    }

    fun showChoices(live: Boolean, onDismiss: () -> Unit = {}) {
        if (!page.isOpen) return
        page.pauseFor(SleepTimerDialog(page.requireContext(), this, live, onDismiss).also(::track))
    }

    fun track(dialog: Dialog) {
        dialogs += dialog
    }

    fun untrack(dialog: Dialog) {
        dialogs -= dialog
    }

    fun listen(listener: () -> Unit) {
        listeners += listener
    }

    fun unlisten(listener: () -> Unit) {
        listeners -= listener
    }

    private fun remainingMinutes(): Long =
        ((deadline - clock()).coerceAtLeast(1L) + MINUTE_MS - 1L) / MINUTE_MS

    private fun schedule() {
        handler.removeCallbacks(ticker)
        if (minutes != 0 && page.isOpen) handler.postDelayed(ticker, 1_000L)
    }

    private fun blockEpisodeEnd() {
        page.coordinator.nextPreviewed = true
        page.views?.next?.isVisible = false
        val mode = page.player?.repeatMode
        if (repeatRestore != null && mode != null && mode != Player.REPEAT_MODE_OFF) {
            repeatRestore = null
        }
    }

    private fun restoreRepeat() {
        val restore = repeatRestore
        repeatRestore = null
        val player = page.player
        if (restore != null && player != null && player.repeatMode == Player.REPEAT_MODE_OFF) {
            player.repeatMode = restore
        }
    }

    private fun publish() {
        val now = status
        if (now != lastStatus) {
            lastStatus = now
            page.playerView?.settings()?.sleepStatus(now)
            listeners.toList().forEach { it() }
        }
    }

    private fun stopAndLeave() {
        cancel()
        page.player?.pause()
        page.playerView?.keepScreenOn = false
        page.saveProgress()
        val open = dialogs.toList()
        dialogs.clear()
        page.leave()
        open.forEach { dialog ->
            if (dialog.isShowing) dialog.dismiss()
        }
        page.player?.pause()
    }

    companion object {
        const val EPISODE = -1
        val OPTIONS = listOf(0, 15, 30, 60, 90, EPISODE)
        private const val OFF_LABEL = "关闭"
        private const val EPISODE_LABEL = "播完这一集"
        private const val MINUTE_MS = 60_000L
    }
}
