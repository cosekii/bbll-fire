package com.xx.blbl.ui.view.exoplayer

import android.annotation.SuppressLint
import android.content.Context
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.view.isVisible
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.xx.blbl.R
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.Look
import kotlin.math.abs
import kotlin.math.roundToLong

private const val SEEK_DELAY_MS = 420L
private const val SHOWN_MS = 900L

/** The time bar while LEFT and RIGHT skip through the video. Quick presses add up to one seek. */
@SuppressLint("ViewConstructor")
@OptIn(UnstableApi::class)
internal class SeekOverlay(
    context: Context,
    private val host: MyPlayerView,
    private val preview: SeekPreviewView
) : LinearLayout(context) {
    private val commitLater = Runnable(::commit)
    private val hideLater = Runnable(::hide)
    private var target = -1L
    private var moved = 0L

    var player: Player? = null
        set(value) {
            target = -1
            removeCallbacks(commitLater)
            if (isSeeking) hide()
            field = value
        }

    var stepMs = 10_000L

    var isSeeking = false
        private set

    var onVisibilityChange: () -> Unit = {}

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        onVisibilityChange()
    }

    init {
        orientation = VERTICAL
        setBackgroundResource(R.drawable.tv_player_scrim)
        setPadding(Look.px(80), Look.px(160), Look.px(80), Look.px(48))
        inflate(context, R.layout.view_seek_overlay, this)
        isVisible = false
    }

    private val movedText: TextView = findViewById(R.id.seek_moved)
    private val chapter: TextView = findViewById(R.id.seek_chapter)
    private val time: TextView = findViewById(R.id.seek_time)
    private val bar: RoundTimeBar = findViewById(R.id.seek_bar)
    var chapters by bar::chapters

    /** The left third of the picture goes back and the right third goes forward. */
    fun seek(x: Float, repeat: Int) {
        val player = player ?: return
        // Seeking a live stream would connect it again.
        if (player.playbackState == Player.STATE_IDLE || !player.isCurrentMediaItemSeekable) return
        val from = if (target >= 0) target else player.currentPosition
        val duration = player.duration
        val forward =
            PlayerUiLogic.seekDirection(player.playbackState, from, duration, host.width, x)
        if (forward == null && !isSeeking) return
        if (!isSeeking) show()
        removeCallbacks(hideLater)
        postDelayed(hideLater, SHOWN_MS)
        // Held at either end of the video.
        if (forward == null) return
        val step = PlayerUiLogic.skipStep(repeat, duration, stepMs)
        target = PlayerUiLogic.clampSeek(from + if (forward) step else -step, duration)
        if (if (forward) moved < 0 else moved > 0) moved = 0
        moved += target - from
        describe(forward, duration)
        bar.setDuration(duration)
        bar.setBufferedPosition(player.bufferedPosition)
        bar.setPosition(target)
        preview.onScrubMove(bar, target)
        removeCallbacks(commitLater)
        postDelayed(commitLater, SEEK_DELAY_MS)
    }

    private fun show() {
        isSeeking = true
        moved = 0
        host.useController = false
        animate().cancel()
        alpha = 1f
        preview.alpha = 1f
        isVisible = true
    }

    @SuppressLint("SetTextI18n")
    private fun describe(forward: Boolean, duration: Long) {
        val by = (abs(moved) / 1000f).roundToLong()
        movedText.text = (if (forward) "+" else "−") +
            if (by < 60) "$by 秒" else DisplayFormat.time(by)
        chapter.text = bar.chapterAt(target)?.content
        time.text = DisplayFormat.time(target / 1000) +
            if (duration > 0) " / ${DisplayFormat.time(duration / 1000)}" else ""
    }

    /** Seeks and leaves at once, for a key that does something else. */
    fun finish() {
        commit()
        hide()
    }

    private fun commit() {
        removeCallbacks(commitLater)
        if (target >= 0) player?.seekTo(target)
        target = -1
    }

    private fun hide() {
        removeCallbacks(hideLater)
        isSeeking = false
        host.useController = true
        animate().alpha(0f).setDuration(200)
            .setUpdateListener { preview.alpha = alpha }
            .withEndAction {
                isVisible = false
                preview.end()
            }
    }
}
