package com.xx.blbl.ui.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.view.isVisible
import androidx.media3.common.Player.REPEAT_MODE_OFF
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.SleepTimerDialog
import com.xx.blbl.ui.view.exoplayer.MyPlayerView

/** Stops playback at a deadline or after this part; quality switches do not reset it. */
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
    private val ticker = Runnable { tick() }

    val status: String
        get() = when {
            minutes == 0 -> ""
            minutes == EPISODE -> "播完这一集"
            else -> "剩 ${((deadline - clock() - 1) / MINUTE_MS + 1).coerceAtLeast(1)} 分钟"
        }

    fun options(live: Boolean): List<Int> = if (live) OPTIONS.dropLast(1) else OPTIONS

    fun label(option: Int): String = when (option) {
        0 -> "关闭"
        EPISODE -> "播完这一集"
        else -> "$option 分钟"
    }

    fun select(option: Int) {
        if (minutes == EPISODE && option != EPISODE) page.coordinator.nextPreviewed = false
        if (minutes == EPISODE && option != EPISODE) restoreRepeat()
        if (option == EPISODE && minutes != EPISODE) repeatRestore = page.player?.repeatMode
        if (option == EPISODE && minutes != EPISODE) page.player?.repeatMode = REPEAT_MODE_OFF
        minutes = option
        deadline = if (option > 0) clock() + option * MINUTE_MS else 0L
        warned = false
        if (option == EPISODE) blockEpisodeEnd()
        schedule()
        publish()
    }

    fun cancel() = select(0)

    fun tick() {
        if (!page.isOpen) return cancel()
        val active = page.isPlaybackActive
        if (active && minutes == EPISODE) blockEpisodeEnd()
        val left = deadline - clock()
        if (minutes > 0 && left <= 0) return if (active) stopAndLeave() else cancel()
        if (active && !warned && minutes > 0 && left <= MINUTE_MS) {
            warned = true
            page.toast(page.getString(R.string.sleep_timer_warning))
        }
        schedule()
        publish()
    }

    fun onEnded(): Boolean {
        if (minutes != EPISODE) return false
        return page.isPlaybackActive.also { if (it) stopAndLeave() else cancel() }
    }

    fun setUp(view: MyPlayerView) {
        view.settings().onSleepTimer = { showChoices(true) { view.settings().focusSleep() } }
        view.settings().sleepStatus(status)
    }

    fun showChoices(live: Boolean, onDismiss: () -> Unit = {}) {
        if (!page.isOpen) return
        page.pauseFor(SleepTimerDialog(page.requireContext(), this, live, onDismiss))
    }

    private fun schedule() {
        handler.removeCallbacks(ticker)
        if (minutes != 0 && page.isOpen) handler.postDelayed(ticker, 1_000L)
    }

    private fun blockEpisodeEnd() {
        page.coordinator.nextPreviewed = true
        page.views?.next?.isVisible = false
        val mode = page.player?.repeatMode
        if (mode != null && mode != REPEAT_MODE_OFF) repeatRestore = null
    }

    private fun restoreRepeat() {
        val restore = repeatRestore
        repeatRestore = null
        val player = page.player
        if (restore != null && player?.repeatMode == REPEAT_MODE_OFF) player.repeatMode = restore
    }

    private fun publish() {
        val now = status
        if (now == lastStatus) return
        lastStatus = now
        page.playerView?.settings()?.sleepStatus(now)
    }

    private fun stopAndLeave() {
        cancel()
        page.player?.pause()
        page.playerView?.keepScreenOn = false
        page.saveProgress()
        page.leave()
        page.dismissPausedDialogs()
        page.player?.pause()
    }

    companion object {
        const val EPISODE = -1
        val OPTIONS = listOf(0, 15, 30, 60, 90, EPISODE)
        private const val MINUTE_MS = 60_000L
    }
}
