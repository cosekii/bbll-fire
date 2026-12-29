package com.xx.blbl.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.upstream.DefaultAllocator
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SECOND = 1_000_000L

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RewindableSourceTest {
    private val allocator = DefaultAllocator(true, 1000)
    private val id = MediaPeriodId("video")
    private val real = mock(MediaPeriod::class.java)
    private val inside = mock(MediaSource::class.java)
    private val source = RewindableSource(inside, 2000)
    private val period = run {
        `when`(inside.createPeriod(id, allocator, 0)).thenReturn(real)
        source.createPeriod(id, allocator, 0)
    }

    /** What is let go of at 100 s, when the player asks for everything before 70 s. */
    private fun discarded(loadedTo: Long): Long {
        `when`(real.bufferedPositionUs).thenReturn(loadedTo)
        period.discardBuffer(70 * SECOND, true)
        val calls = mockingDetails(real).invocations.filter { it.method.name == "discardBuffer" }
        return calls.last().getArgument<Long>(0) / SECOND
    }

    @Test
    fun keepsWhatWasWatchedUnlessTheNextMinuteNeedsTheMemory() {
        allocator.allocate()
        assertEquals("room left", 70, discarded(110 * SECOND))
        allocator.allocate()
        assertEquals("full", 100, discarded(110 * SECOND))
        assertEquals("a minute ahead", 70, discarded(160 * SECOND))
        assertEquals("all loaded", 70, discarded(C.TIME_END_OF_SOURCE))
    }

    @Test
    fun standsInForThePeriodItWraps() {
        val heard = mutableListOf<MediaPeriod>()
        val listener = object : MediaPeriod.Callback {
            override fun onPrepared(ready: MediaPeriod) {
                heard += ready
            }

            override fun onContinueLoadingRequested(source: MediaPeriod) {
                heard += source
            }
        }
        period.prepare(listener, 0)
        val call = mockingDetails(real).invocations.last { it.method.name == "prepare" }
        val inner = call.getArgument<MediaPeriod.Callback>(0)
        inner.onPrepared(real)
        inner.onContinueLoadingRequested(real)
        assertEquals(listOf(period, period), heard)
        source.releasePeriod(period)
        verify(inside).releasePeriod(real)
    }
}
