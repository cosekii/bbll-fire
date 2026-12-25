package com.xx.blbl.ui.view.exoplayer

import androidx.media3.common.Player
import com.xx.blbl.model.live.LiveQualityModel

private val TEXT_SCALES = floatArrayOf(
    .55f, .6f, .65f, .7f, .75f, .8f, .85f, .9f, .95f, 1f, 1.14f, 1.3f, 1.4f, 1.5f, 1.6f,
    1.7f, 1.8f, 2f, 2.1f, 2.2f, 2.3f, 2.4f, 2.5f, 2.6f, 2.7f, 2.8f
)

/** Seeking steps, and what the numbers in the settings mean. */
object PlayerUiLogic {
    @JvmStatic
    fun formatSeconds(seconds: Long): String {
        if (seconds <= 0) return "00:00"
        val hours = seconds / 3600
        val rest = "${twoDigits(seconds % 3600 / 60)}:${twoDigits(seconds % 60)}"
        return if (hours == 0L) rest else "${twoDigits(hours)}:$rest"
    }

    private fun twoDigits(number: Long) = number.toString().padStart(2, '0')

    @JvmStatic
    fun danmakuDuration(setting: Int): Long = when (setting) {
        1 -> 7000
        2 -> 6000
        3 -> 5000
        5 -> 3200
        6 -> 2600
        7 -> 2200
        8 -> 1800
        9 -> 1200
        else -> 3800
    }

    @JvmStatic
    fun danmakuArea(setting: Int) = when (setting) {
        -1 -> .125f
        0 -> .16f
        1 -> .25f
        3 -> .5f
        7 -> .75f
        else -> 1f
    }

    @JvmStatic
    fun danmakuTextScale(setting: Int) = TEXT_SCALES.getOrElse(setting - 30) { 1.14f }

    /** The left third of the picture goes back and the right third goes forward. */
    @JvmStatic
    fun seekDirection(
        playbackState: Int,
        position: Long,
        duration: Long,
        width: Int,
        x: Float
    ): Boolean? = when {
        playbackState !in Player.STATE_BUFFERING..Player.STATE_ENDED -> null
        position > 500 && x < width * .35 -> false
        position < duration && x > width * .65 -> true
        else -> null
    }

    /** Holding a key crosses any video in about ten seconds. */
    @JvmStatic
    fun timeBarStep(repeat: Int, duration: Long, step: Long): Long {
        val single = minOf(step, duration / 20).coerceAtLeast(1000)
        return if (repeat < 10) single else maxOf(single, duration / if (repeat < 40) 400 else 150)
    }

    /** One press skips the chosen step. A held key speeds up as it does on the time bar. */
    @JvmStatic
    fun skipStep(repeat: Int, duration: Long, step: Long) =
        if (repeat == 0 || duration <= 0) step else timeBarStep(repeat, duration, step)

    /** The best of a room's qualities below the given one. */
    @JvmStatic
    fun lowerLiveQuality(qualities: List<LiveQualityModel>?, below: Int) =
        qualities?.filter { it.qn < below }?.maxByOrNull { it.qn }

    @JvmStatic
    fun clampSeek(position: Long, duration: Long) = when {
        position <= 0 -> 0L
        duration in 0..position -> duration
        else -> position
    }
}
