package com.xx.blbl.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.exoplayer.upstream.Allocator

private const val AHEAD_US = 60_000_000L

/**
 * Keeps what was just watched, so that a step back needs no download. When the buffer is full
 * at [maxBytes] with less than a minute ahead, as in 4K, what comes next is worth more.
 * The player must have a back buffer of [KEPT_MS].
 */
@OptIn(UnstableApi::class)
internal class RewindableSource(val source: MediaSource, private val maxBytes: Int) :
    WrappingMediaSource(source) {
    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, start: Long) =
        Period(super.createPeriod(id, allocator, start), allocator)

    override fun releasePeriod(period: MediaPeriod) = super.releasePeriod((period as Period).period)

    inner class Period(val period: MediaPeriod, private val allocator: Allocator) :
        MediaPeriod by period {
        override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) {
            // The player only listens to the period it knows.
            val renamed = object : MediaPeriod.Callback {
                override fun onPrepared(ready: MediaPeriod) = callback.onPrepared(this@Period)

                override fun onContinueLoadingRequested(source: MediaPeriod) =
                    callback.onContinueLoadingRequested(this@Period)
            }
            period.prepare(renamed, positionUs)
        }

        /** The player asks to let go of everything before [positionUs], [KEPT_MS] ago. */
        override fun discardBuffer(positionUs: Long, toKeyframe: Boolean) {
            val playing = positionUs + KEPT_MS * 1000L
            // Also once all is loaded: the next part of the video may be waiting for memory.
            val short = period.bufferedPositionUs < playing + AHEAD_US
            if (short && allocator.totalBytesAllocated >= maxBytes) {
                period.discardBuffer(playing, false)
            } else {
                period.discardBuffer(positionUs, toKeyframe)
            }
        }
    }

    companion object {
        const val KEPT_MS = 30_000
    }
}
