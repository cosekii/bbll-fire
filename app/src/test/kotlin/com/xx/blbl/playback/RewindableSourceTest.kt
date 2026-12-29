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

    /** Up to where it lets go at 100 s, when the player asks for all before 70 s. */
    private fun discarded(loadedTo: Long): Pair<Long, Boolean> {
        `when`(real.bufferedPositionUs).thenReturn(loadedTo)
        period.discardBuffer(70 * SECOND, true)
        val calls = mockingDetails(real).invocations.filter { it.method.name == "discardBuffer" }
        return calls.last().run { getArgument<Long>(0) / SECOND to getArgument<Boolean>(1) }
    }

    @Test
    fun keepsWhatWasWatchedUnlessTheNextMinuteNeedsTheMemory() {
        val kept = 70L to true
        val gone = 100L to false
        allocator.allocate()
        assertEquals("room left", kept, discarded(110 * SECOND))
        allocator.allocate()
        assertEquals("full", gone, discarded(110 * SECOND))
        assertEquals("a minute ahead", kept, discarded(160 * SECOND))
        assertEquals("the next part needs it", gone, discarded(C.TIME_END_OF_SOURCE))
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
