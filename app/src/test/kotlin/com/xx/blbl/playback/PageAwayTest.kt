package com.xx.blbl.playback

import android.app.Dialog
import android.content.DialogInterface
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.platform.ContinueWatching
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/** What the page does when it is put away, comes back or closes. */
class PageAwayTest : PageTest() {
    @Test
    fun letsThePlayerGoWhileThePageIsAway() {
        start()
        fake.position = 30_000
        val first = fake
        val order = inOrder(first.player, view)
        home()
        order.verify(view).onPause()
        order.verify(first.player).release()
        order.verify(view).player = null
        assertNull(page.player)
        assertEquals(30_000, state.startPosition)
        assertEquals("playUgc|1|11|30001", events.first())
        comeBack()
        assertEquals(2, players.size)
        verify(player).seekTo(30_000)
        assertTrue(fake.playWhenReady)
        assertNull("only the first start says so", lastToast())
        order.verify(view).onResume()
    }

    @Test
    fun staysPausedWhenItWasPaused() {
        start()
        page.player?.pause()
        hide(true)
        assertNull(page.player)
        hide(false)
        assertEquals(2, players.size)
        assertFalse(fake.playWhenReady)
    }

    @Test
    fun startsAnEndedVideoAgainPaused() {
        start()
        fake.position = 600_000
        fake.state = Player.STATE_ENDED
        hide(true)
        assertEquals(0, state.startPosition)
        hide(false)
        assertFalse(fake.playWhenReady)
        verify(player, never()).seekTo(org.mockito.ArgumentMatchers.anyLong())
    }

    /** Otherwise the detail page would start it at its last second. */
    @Test
    fun tellsOtherScreensThatAVideoWasFinished() {
        start()
        fake.position = 589_000
        page.saveProgress()
        assertEquals("playUgc|1|11|589001", events.last())
        fake.position = 590_000
        page.saveProgress()
        assertEquals("playUgc|1|11|-1000", events.last())
    }

    @Test
    fun forgetsAVideoThatEndedBeforeThePageCloses() {
        val video = checkNotNull(start().let { state.video }).apply { bvid = "BV1xx411c7mD" }
        ContinueWatching.save(video, 580_000, 600_000)
        fake.position = 600_000
        fake.end()
        assertNull(ContinueWatching.load())
    }

    @Test
    fun goesOnAfterTheHomeButtonPausedIt() {
        start()
        page.player?.pause()
        fake.each {
            onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        }
        // The system's media key arrives before the page goes away.
        val session = get<Any>(page, "remoteSession")
        put(session, "pausedAt", android.os.SystemClock.elapsedRealtime())
        home()
        comeBack()
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun joinsTheLiveRoomAgain() {
        startLive()
        val chat = mock(WebSocketEcho::class.java)
        state.liveChat = chat
        val generation = page.liveChatGeneration()
        assertTrue(page.acceptsLiveChat(generation, 6))
        assertFalse(page.acceptsLiveChat(generation, 7))
        assertFalse(page.acceptsLiveChat(generation - 1, 6))
        hide(true)
        verify(chat).release()
        assertNull(state.liveChat)
        assertFalse(page.isPlaybackActive)
        val before = asked("getLiveChatRoomUrl").size
        hide(false)
        assertTrue(page.isPlaybackActive)
        assertEquals(
            "with the stream, and again without a chat",
            before + 2,
            asked("getLiveChatRoomUrl").size
        )
        assertEquals(2, players.size)
    }

    @Test
    fun connectsALostChatAgain() {
        startLive()
        val before = asked("getLiveChatRoomUrl").size
        val generation = page.liveChatGeneration()
        page.liveChatLost(generation, 6)
        idle(4900)
        assertEquals(before, asked("getLiveChatRoomUrl").size)
        idle(100)
        assertEquals(before + 1, asked("getLiveChatRoomUrl").size)
        page.liveChatLost(generation, 6)
        idle(5000)
        assertEquals("an old chat", before + 1, asked("getLiveChatRoomUrl").size)
    }

    private fun dialog() = ShadowDialog.getLatestDialog() as AlertDialog

    private fun press(button: Int) {
        dialog().getButton(button).performClick()
        idle()
    }

    private fun askToVerify(video: VideoModel = json("""{"aid":5,"cid":12,"title":"video"}""")) {
        open(video)
        state.onPlayInfo(playInfo())
        page.showPlaybackVerification()
    }

    @Test
    fun opensTheOfficialPageForAVerification() {
        val pages = """"pages":[{"cid":11,"page":1},{"cid":12,"page":2}]"""
        askToVerify(json("""{"aid":5,"bvid":"BV1234567890","cid":12,$pages}"""))
        assertFalse(fake.playWhenReady)
        assertEquals(text(R.string.playback_verification_message), errors().last())
        val first = dialog()
        page.showPlaybackVerification()
        assertEquals("one dialog", first, dialog())
        press(DialogInterface.BUTTON_POSITIVE)
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals("https://www.bilibili.com/video/BV1234567890?p=2", opened.dataString)
    }

    @Test
    fun saysThatThereIsNoBrowser() {
        askToVerify()
        shadowOf(app).checkActivities(true)
        press(DialogInterface.BUTTON_POSITIVE)
        assertEquals(text(R.string.playback_no_browser), lastToast())
    }

    @Test
    fun asksWithoutAPageToOpen() {
        askToVerify(json("""{"cid":12}"""))
        assertEquals(View.GONE, dialog().getButton(DialogInterface.BUTTON_POSITIVE).visibility)
    }

    @Test
    fun triesAgainAfterAVerification() {
        askToVerify()
        val before = asked("getVideoPlayInfoWbi").size
        press(DialogInterface.BUTTON_NEUTRAL)
        assertEquals(before + 1, asked("getVideoPlayInfoWbi").size)
        assertNull(errors().last())
        val told = errors().size
        page.clearPlaybackVerification()
        assertEquals("nothing to clear", told, errors().size)
        state.onPlayInfo(playInfo())
        assertTrue("the prompt had paused it", fake.playWhenReady)
    }

    @Test
    fun leavesWithoutAVerification() {
        askToVerify()
        press(DialogInterface.BUTTON_NEGATIVE)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
    }

    @Test
    fun leavesWhenTheVerificationIsCancelled() {
        askToVerify()
        dialog().cancel()
        idle()
        assertFalse(page.isOpen)
    }

    @Test
    fun asksForTheVerificationWhenItIsBack() {
        askToVerify()
        val first: Dialog = dialog()
        home()
        assertFalse(first.isShowing)
        comeBack()
        assertTrue(dialog().isShowing && dialog() !== first)
        assertEquals("no player before it", 1, players.size)
    }

    @Test
    fun clearsUpWhenItCloses() {
        start()
        page.showDanmaku(emptyList(), true)
        val last = player
        activity.back()
        idle()
        verify(last).release()
        verify(view).destroy()
        assertNull(page.player)
        assertNull(page.playerView)
        assertNull(page.relatedAdapter)
        assertFalse(page.handleBack())
        idle(20_000)
        assertEquals(1, players.size)
    }

    @Test
    fun showsDanmakuOnceItPlays() {
        open()
        page.showDanmaku(emptyList(), true)
        verify(view).initDmPlayer()
        verify(view).pauseDm()
        start()
        verify(view).startDm()
        fake.position = 4000
        page.showDanmaku(emptyList(), false)
        verify(view).seekDmTo(4000)
        verify(view, times(2)).startDm()
        hide(true)
        val before = calls(view, "updateDmData").size
        page.showDanmaku(emptyList(), false)
        assertEquals(before, calls(view, "updateDmData").size)
        hide(false)
        assertEquals("kept until the page shows", before + 1, calls(view, "updateDmData").size)
    }

    @Test
    fun reportsWhatThePlayerDoes() {
        start()
        verify(view, times(2)).setKeepScreenOn(true)
        assertEquals(listOf(3), asked("playHeartbeat").map { it[3] })
        page.player?.pause()
        fake.each { onIsPlayingChanged(false) }
        verify(view).setKeepScreenOn(false)
        assertEquals(listOf(3, 2), asked("playHeartbeat").map { it[3] })
        assertEquals(View.VISIBLE, find<View>(R.id.text_clock).visibility)
        fake.position = 12_345
        fake.each { onIsPlayingChanged(true) }
        val request = asked("playHeartbeat").last()
        assertEquals(listOf(state.video, state.settings.userId, 12L, 3), request.take(4))
        assertEquals(listOf<Any>(state.openedAt, state.seriesType), request.subList(4, 6))
        callback("playHeartbeat").onFailure(IOException())
        answer("playHeartbeat", null)
        val listeners = players.last()
        activity.back()
        idle()
        listeners.each { onIsPlayingChanged(true) }
    }

    @Test
    fun goesOnWithTheNextVideoAtTheEnd() {
        start()
        state.related = listOf(video(7), video(8))
        state.settings.continuationMode = 1
        state.autoplay = true
        page.showRelated(true)
        fake.end()
        assertEquals("the viewer is choosing", 1L, state.video?.aid)
        page.showRelated(false)
        fake.end()
        assertEquals("told once", 1L, state.video?.aid)
        fake.ready()
        fake.end()
        assertEquals(7L, state.video?.aid)
    }

    @Test
    fun offersTheChoicesAtTheEndOfAStory() {
        start()
        state.interactive = true
        val story = mock(com.xx.blbl.ui.view.interaction.InteractionVideoHandleView::class.java)
        page.interaction = story
        fake.each { onVideoSizeChanged(androidx.media3.common.VideoSize(16, 9)) }
        verify(story).setVideoViewport(16, 9)
        fake.position = 700
        idle(500)
        verify(story).askAt(700)
        fake.end()
        verify(story).askAtEnd()
    }
}
