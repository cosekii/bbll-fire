package com.xx.blbl.playback

import android.view.View
import android.view.ViewGroup
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.model.ContinuationPlayEnum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

/** The next-part preview banner (view_next): margin and BACK cancelling this auto-next only. */
class NextPreviewCancelTest : PageTest() {
    private fun next() = find<View>(R.id.view_next)

    private fun startMultiPart() {
        start()
        state.autoplay = true
        state.settings.continuationMode = ContinuationPlayEnum.PlayEpisode.order
        state.parts =
            json(
                """[{"cid":11,"part":"first"},{"cid":12,"part":"second"},{"cid":13,"part":"third"}]"""
            )
        fake.position = 588_001
        idle(500)
        assertEquals("preview should be up at T-12s", View.VISIBLE, next().visibility)
    }

    @Test
    fun nextPreviewHasTvSafeRightMargin() {
        start()
        val params = next().layoutParams as ViewGroup.MarginLayoutParams
        val expected = next().resources.getDimensionPixelSize(R.dimen.px56)
        assertEquals(
            "view_next right margin must be px56 so ink clears the edge",
            expected,
            params.marginEnd
        )
        assertTrue("margin too small: ${params.marginEnd}", params.marginEnd >= 48)
    }

    @Test
    fun backOnPreviewHidesItWithoutHidingBarOrExitingAndPartDoesNotAdvance() {
        startMultiPart()
        `when`(view.hideControllerOnBack()).thenReturn(false)

        assertTrue("BACK on the preview must stay in the player", page.handleBack())
        assertEquals(View.GONE, next().visibility)
        assertFalse("cancelling preview must not exit the player", page.exiting)
        verify(view, never()).hideControllerOnBack()

        fake.position = 600_000
        fake.end()
        idle(1000)
        state.playNext(false)
        assertEquals("cancelled auto-next must not advance at part end", 11L, state.video?.cid)
        assertFalse(page.exiting)
    }

    @Test
    fun backOnPreviewWithBarShownAlsoCancelsWithoutTouchingBar() {
        startMultiPart()
        `when`(view.hideControllerOnBack()).thenReturn(true)

        assertTrue(page.handleBack())
        assertEquals(View.GONE, next().visibility)
        verify(view, never()).hideControllerOnBack()
        assertFalse(page.exiting)

        fake.position = 600_000
        fake.end()
        idle(1000)
        assertEquals(11L, state.video?.cid)
    }

    @Test
    fun manualNextAfterCancelStillAdvancesAndNextPartAutoNextResets() {
        startMultiPart()
        assertTrue(page.handleBack())
        assertEquals(View.GONE, next().visibility)

        state.playNext(true)
        assertEquals(
            "manual next must still work after cancelling auto-next",
            12L,
            state.video?.cid
        )

        // Part 2's streams arrive: cancellation was for part 1 only.
        state.onPlayInfo(playInfo())
        fake.state = Player.STATE_READY
        fake.playWhenReady = true
        fake.position = 588_001
        idle(500)
        assertEquals("next part should preview again", View.VISIBLE, next().visibility)
        assertFalse(page.exiting)
        state.playNext(false)
        assertEquals("next part must auto-advance again", 13L, state.video?.cid)
    }

    @Test
    fun streamReloadAfterCancelDoesNotRearmAutoNextForThisPart() {
        startMultiPart()
        assertTrue(page.handleBack())

        // Changing quality or refreshing the stream of the same part answers onPlayInfo again.
        state.onPlayInfo(playInfo())
        fake.position = 600_000
        fake.end()
        idle(1000)
        state.playNext(false)
        assertEquals(
            "stream reload of the same part must keep auto-next cancelled",
            11L,
            state.video?.cid
        )
    }

    @Test
    fun backWithoutPreviewKeepsExistingBehavior() {
        start()
        `when`(view.hideControllerOnBack()).thenReturn(true)
        assertTrue(page.handleBack())
        `when`(view.hideControllerOnBack()).thenReturn(false)
        assertFalse(page.handleBack())
    }
}
