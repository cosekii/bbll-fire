package com.xx.blbl.playback

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.ui.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.shadows.ShadowDialog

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

    @Test
    fun activityBackWhilePreviewShowsCancelsAutoNextBeforeBarHides() {
        startMultiPart()
        `when`(view.hideControllerOnBack()).thenReturn(true)

        activity.goBack()
        assertEquals(View.GONE, next().visibility)
        assertTrue(state.autoNextCancelled)
        assertFalse(page.exiting)
        verify(view, never()).hideControllerOnBack()

        fake.position = 600_000
        fake.end()
        idle(1000)
        assertEquals(11L, state.video?.cid)
    }

    /** 138's p2back timing: BACK landed after the 5s card auto-hid, while the bar stayed up. */
    @Test
    fun backAfterPreviewBannerAutoHidesHitsBarAndKeepsAutoNext() {
        startMultiPart()
        idle(5000)
        assertEquals(View.GONE, next().visibility)
        assertFalse(state.autoNextCancelled)
        `when`(view.hideControllerOnBack()).thenReturn(true)

        activity.goBack()
        verify(view).hideControllerOnBack()
        assertFalse(state.autoNextCancelled)

        fake.position = 600_000
        fake.end()
        idle(1000)
        assertEquals(12L, state.video?.cid)
    }

    private var previewShows = 0
    private var previewWasVisible = false

    private fun notePreview() {
        val visible = next().visibility == View.VISIBLE
        if (visible && !previewWasVisible) previewShows++
        previewWasVisible = visible
    }

    private fun advance(ms: Long) {
        repeat((ms / 500).toInt()) {
            idle(500)
            notePreview()
        }
    }

    /** Moves the playing position forward in half-second ticks, as the ticker sees it. */
    private fun playTo(target: Long) {
        while (fake.position < target) {
            fake.position = minOf(target, fake.position + 500L)
            advance(500)
        }
    }

    private fun startThreeParts() {
        start()
        `when`(view.hideControllerOnBack()).thenReturn(false)
        state.autoplay = true
        state.settings.continuationMode = ContinuationPlayEnum.PlayEpisode.order
        state.parts = json(
            """[{"cid":11,"part":"first"},{"cid":12,"part":"second"},{"cid":13,"part":"third"}]"""
        )
    }

    private fun chooseSleep(index: Int) {
        page.sleep.showChoices(false)
        idle()
        val dialog = ShadowDialog.getLatestDialog()
        dialog.findViewById<ViewGroup>(R.id.sleep_choices).getChildAt(index).performClick()
        idle()
        notePreview()
    }

    private fun prefetchesOf(cid: Long) = asked("getVideoPlayInfoWbi").count { it[2] == cid }

    private fun nextTitle() = find<TextView>(R.id.text_next).text.toString()

    @Test
    fun backDismissedPreviewDoesNotReappearAfterAfterEpisodeCancelled() {
        startThreeParts()
        playTo(588_500)
        assertEquals("first preview at T-12s", 1, previewShows)
        assertEquals(View.VISIBLE, next().visibility)
        assertEquals("second", nextTitle())
        assertEquals(1, prefetchesOf(12L))

        assertTrue(page.handleBack())
        notePreview()
        assertEquals(View.GONE, next().visibility)
        playTo(590_000)
        assertEquals("BACK alone keeps this part's preview hidden", 1, previewShows)

        chooseSleep(5)
        assertEquals(SleepTimer.EPISODE, page.sleep.minutes)
        playTo(591_000)
        assertEquals(View.GONE, next().visibility)

        chooseSleep(0)
        assertEquals(0, page.sleep.minutes)
        assertTrue(fake.playWhenReady)
        playTo(599_000)
        assertEquals("cancel timer must not revive a BACK-dismissed preview", 1, previewShows)
        assertEquals(View.GONE, next().visibility)
        assertEquals("no second prefetch either", 1, prefetchesOf(12L))

        fake.position = 600_000
        fake.end()
        advance(1_000)
        assertEquals("BACK-cancelled auto-next must still not advance", 11L, state.video?.cid)
        assertFalse(page.exiting)
        assertEquals(1, previewShows)
    }

    @Test
    fun afterEpisodeCancelledWithoutBackRestoresOnePreviewAndNormalAutoPlay() {
        startThreeParts()
        playTo(60_000)
        chooseSleep(5)
        assertEquals(SleepTimer.EPISODE, page.sleep.minutes)
        playTo(589_000)
        assertEquals("timer holds the preview while it is on", 0, previewShows)

        chooseSleep(0)
        playTo(590_000)
        assertEquals("normal preview restored once", 1, previewShows)
        assertEquals(View.VISIBLE, next().visibility)
        playTo(599_000)
        assertEquals("preview still only once", 1, previewShows)

        fake.position = 600_000
        fake.end()
        advance(1_000)
        assertEquals("cancelling timer restores auto-next", 12L, state.video?.cid)
        assertFalse(page.exiting)

        state.onPlayInfo(playInfo())
        fake.ready()
        fake.position = 0L
        val showsBeforePart2 = previewShows
        playTo(589_000)
        assertEquals(1, previewShows - showsBeforePart2)
        assertEquals("third", nextTitle())
        fake.position = 600_000
        fake.end()
        advance(1_000)
        assertEquals(13L, state.video?.cid)
    }

    @Test
    fun manualNextAfterBackAndTimerCancelPreviewsAndAutoPlaysNewPart() {
        startThreeParts()
        playTo(588_500)
        assertTrue(page.handleBack())
        notePreview()
        chooseSleep(5)
        chooseSleep(0)
        val showsBeforeSwitch = previewShows

        buttons.onNext()
        assertEquals("manual next still works", 12L, state.video?.cid)
        state.onPlayInfo(playInfo())
        fake.ready()
        fake.position = 0L
        playTo(589_000)
        assertEquals(1, previewShows - showsBeforeSwitch)
        assertEquals("third", nextTitle())

        fake.position = 600_000
        fake.end()
        advance(1_000)
        assertEquals("new part auto-next is not blocked by part 1's BACK", 13L, state.video?.cid)
    }

    @Test
    fun interactiveStoryKeepsItsOwnEndChoicesAcrossTimerChanges() {
        start()
        state.interactive = true
        val story = mock(com.xx.blbl.ui.view.interaction.InteractionVideoHandleView::class.java)
        page.interaction = story
        playTo(589_000)
        chooseSleep(5)
        playTo(592_000)
        chooseSleep(0)
        playTo(599_000)
        assertEquals(0, previewShows)
        assertEquals(View.GONE, next().visibility)

        fake.position = 600_000
        fake.end()
        advance(1_000)
        verify(story).askAtEnd()
        assertEquals(11L, state.video?.cid)
        assertFalse(page.exiting)
    }
}
