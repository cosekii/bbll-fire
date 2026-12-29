package com.xx.blbl.playback

import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.cast.CastRequest
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.PlayerInfoDataWrapper
import com.xx.blbl.ui.dialog.askForText
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.view.exoplayer.OnPlayerSettingInnerChange
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/** The phone's controls, on the real activity and the real player page. */
class CastPlaybackTest : PageTest() {
    private lateinit var cast: CastPlayback

    @Before
    fun connect() {
        cast = CastPlayback(activity)
        emptyQueue()
    }

    /** The queue outlives the activity. */
    @After
    fun emptyQueue() {
        while (waiting() > 0) cast.remote("drop", "0")
    }

    private fun waiting() = cast.remoteState().getJSONArray("queue").length()

    private fun request(link: String): CastRequest =
        checkNotNull(CastRequest.fromShare("https://www.bilibili.com/$link"))

    private fun screen() =
        activity.supportFragmentManager.findFragmentByTag("videoPlayer") as PlaybackFragment?

    private fun status(): List<Any> =
        cast.castStatus().let { listOf(it.state, it.positionMs, it.durationMs) }

    @Test
    fun playsWhatThePhoneSends() {
        cast.castPlay(request("video/av50?p=3&t=20"))
        idle()
        val arguments = checkNotNull(screen()?.arguments)
        assertEquals(20_000L, arguments.getLong("progress"))
        assertEquals(2, arguments.getInt("startEpisode"))
        assertFalse(arguments.getBoolean("resume") || arguments.getBoolean("anyPart"))
        assertEquals(50L, checkNotNull(screen()).coordinator.video?.aid)
        assertEquals("收到手机投放", lastToast())
        val first = screen()
        cast.castPlay(request("video/av60"))
        idle()
        assertTrue("the old player is closed", first !== screen() && first?.isAdded == false)
        assertTrue(checkNotNull(screen()?.arguments).getBoolean("resume"))
        assertTrue(checkNotNull(screen()?.arguments).getBoolean("anyPart"))
    }

    /** The part and the second that play when the account last watched part 2 up to 90 s. */
    private fun startOf(link: String): Pair<Long?, Long> {
        cast.castPlay(request(link))
        idle()
        val parts = """[{"cid":11},{"cid":22},{"cid":33}]"""
        answer("getVideoPv", json<BaseResponse<List<VideoPvModel>>>("""{"code":0,"data":$parts}"""))
        val state = checkNotNull(screen()).coordinator
        val last = ""","last_play_cid":22,"last_play_time":90000"""
        state.onPlayInfo(playInfo(more = last))
        answer(
            "getPlayerInfoWbi",
            json<BaseResponse<PlayerInfoDataWrapper>>("""{"code":0,"data":{"last_play_cid":22}}""")
        )
        idle()
        state.onPlayInfo(playInfo(more = last))
        return state.video?.cid to fake.position / 1000
    }

    @Test
    fun startsWhereTheLinkSaysBeforeTheHistory() {
        val starts = mapOf(
            "" to (22L to 90L),
            "?p=1" to (11L to 0L),
            "?p=2" to (22L to 90L),
            "?p=3" to (33L to 0L),
            "?t=20" to (11L to 20L),
            "?p=2&t=0" to (22L to 0L),
            "?p=2&t=20" to (22L to 20L),
            "?p=3&t=20" to (33L to 20L)
        )
        assertEquals(starts, starts.mapValues { (link, _) -> startOf("video/av50$link") })
    }

    @Test
    fun wakesTheAppFirst() {
        home()
        controllerSaved()
        cast.castPlay(request("video/av50"))
        cast.phoneText("text")
        idle()
        assertNull(screen())
        comeBack()
        idle()
        assertEquals(50L, screen()?.coordinator?.video?.aid)
    }

    private fun controllerSaved() = assertTrue(activity.supportFragmentManager.isStateSaved)

    @Test
    fun linesUpVideos() {
        assertFalse(CastPlayback.playQueued(activity))
        cast.queue(request("video/av50"))
        assertEquals("nothing plays yet", 0, waiting())
        cast.queue(request("video/av60"))
        assertEquals("手机加入队列：av60", lastToast())
        val labels = mapOf(
            "video/BV1234567890" to "BV1234567890",
            "bangumi/play/ep7" to "ep7",
            "bangumi/play/ss8" to "ss8"
        )
        labels.keys.forEach { cast.queue(request(it)) }
        cast.queue(checkNotNull(CastRequest.fromShare("https://live.bilibili.com/9")))
        cast.queue(request("video/av10").also { it.title = "title" })
        val queue = cast.remoteState().getJSONArray("queue")
        assertEquals(
            listOf("av60") + labels.values + listOf("直播间 9", "title"),
            List(queue.length(), queue::getString)
        )
        cast.remote("drop", "1")
        cast.remote("drop", "9")
        cast.remote("jump", "-1")
        assertEquals(5, waiting())
        cast.remote("jump", "1")
        idle()
        assertEquals(7L, screen()?.coordinator?.video?.epid)
        assertFalse(CastPlayback.playQueued(null))
        assertTrue(CastPlayback.playQueued(activity))
        idle()
        assertEquals(60L, screen()?.coordinator?.video?.aid)
        assertEquals(3, waiting())
        home()
        assertFalse(CastPlayback.playQueued(activity))
        comeBack()
    }

    @Test
    fun controlsThePlayer() {
        start()
        fake.position = 50_000
        val steps = listOf(
            Triple("skip", "-10000", 40_000L),
            Triple("skip", "-90000", 0L),
            Triple("seek", "70000", 70_000L),
            Triple("seek", "-5", 0L)
        )
        for ((command, value, position) in steps) {
            cast.remote(command, value)
            assertEquals("$command $value", position, fake.position)
        }
        cast.remote("pause", "")
        assertFalse(fake.playWhenReady)
        cast.remote("play", "")
        assertTrue(fake.playWhenReady)
        fake.duration = C.TIME_UNSET
        cast.castSeek(9)
        assertEquals("not seekable", 0, fake.position)
        assertThrows(IllegalArgumentException::class.java) { cast.remote("other", "") }
        cast.remote("stop", "")
        idle()
        assertNull(screen())
        cast.remote("play", "")
        cast.castPause(true)
        cast.castSeek(1)
        cast.castStop()
    }

    @Test
    fun changesEpisodeAndSettings() {
        start(playInfo(more = ""","accept_quality":[80,64]"""))
        state.parts = json("""[{"cid":11},{"cid":12}]""")
        cast.remote("next", "")
        assertEquals(12L, state.video?.cid)
        cast.remote("previous", "")
        assertEquals(11L, state.video?.cid)
        state.onPlayInfo(playInfo(more = ""","accept_quality":[80,64]"""))
        cast.remote("quality", "1")
        assertEquals(VideoQuality.Q720P, state.requestedQuality)
        cast.remote("danmaku", "")
        verify(settings).dmEnableClick()
        val change = mock(OnPlayerSettingInnerChange::class.java)
        `when`(settings.onPlayerSettingInnerChange).thenReturn(change)
        cast.remote("speed", "1.5")
        verify(change).onPlaybackSpeedChange(1.5f)
        for (wrong in listOf("0.2", "4.1", "NaN")) {
            assertThrows(IllegalArgumentException::class.java) { cast.remote("speed", wrong) }
        }
    }

    @Test
    fun retriesFromThePhone() {
        open()
        page.showPlaybackRequestError("failed")
        assertEquals("STOPPED", status().first())
        val before = asked("getVideoPv").size
        cast.castPause(true)
        assertEquals(before, asked("getVideoPv").size)
        cast.castPause(false)
        assertEquals(before + 1, asked("getVideoPv").size)
        assertEquals("TRANSITIONING", status().first())
    }

    private fun crash(code: Int) {
        fake.state = Player.STATE_IDLE
        fake.each { onPlayerError(PlaybackException("test", null, code)) }
    }

    @Test
    fun goesOnFromThePhoneAfterAFailure() {
        start()
        crash(PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        assertEquals("STOPPED", status().first())
        val before = calls(player, "prepare").size
        cast.castPause(false)
        assertEquals(before + 1, calls(player, "prepare").size)
        crash(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        assertEquals("tries again by itself", "TRANSITIONING", status().first())
    }

    @Test
    fun playsAgainFromThePhoneAfterTheEnd() {
        start()
        fake.end()
        cast.castPause(false)
        assertEquals(1, calls(player, "seekToDefaultPosition").size)
    }

    @Test
    fun tellsThePhoneWhatHappens() {
        assertEquals(listOf("STOPPED", 0L, 0L), status())
        open()
        state.startPosition = 5000
        assertEquals(listOf("TRANSITIONING", 5000L, 0L), status())
        state.onPlayInfo(playInfo())
        fake.position = 6000
        fake.state = Player.STATE_BUFFERING
        assertEquals(listOf("TRANSITIONING", 6000L, 600_000L), status())
        fake.ready()
        assertEquals("PLAYING", status().first())
        page.player?.pause()
        assertEquals("PAUSED_PLAYBACK", status().first())
        fake.state = Player.STATE_ENDED
        fake.duration = C.TIME_UNSET
        assertEquals(listOf("STOPPED", 6000L, 0L), status())
        hide(true)
        assertEquals("PAUSED_PLAYBACK", status().first())
    }

    @Test
    fun describesThePlayerToThePhone() {
        val none = cast.remoteState()
        assertEquals(listOf("STOPPED", false), listOf(none["state"], none.has("live")))
        start(playInfo(more = ""","accept_quality":[80,64]"""))
        `when`(settings.dmEnable).thenReturn(true)
        `when`(settings.currentSpeed).thenReturn(1.25f)
        val plain = cast.remoteState()
        assertFalse(plain.has("quality") || plain.has("owner"))
        state.video = video(more = ""","pic":"p","owner":{"name":"owner"}""")
        `when`(settings.currentVideoQuality).thenReturn(VideoQuality.Q720P)
        val shown: JSONObject = cast.remoteState()
        val expected = mapOf(
            "queue" to "[]",
            "state" to "PLAYING",
            "position" to "0",
            "duration" to "600000",
            "title" to "video 1",
            "cover" to "p",
            "bvid" to "BV1",
            "owner" to "owner",
            "live" to "false",
            "danmaku" to "true",
            "speed" to "1.25",
            "quality" to VideoQuality.Q720P.showName
        )
        assertEquals(expected, expected.keys.associateWith { shown[it].toString() })
        val names = shown.getJSONArray("qualities")
        assertEquals(state.qualities.map { it.showName }, List(names.length(), names::getString))
        state.video = null
        assertFalse(cast.remoteState().has("title"))
    }

    @Test
    fun pausesAPlayerUnderAnotherScreen() {
        start()
        hide(true)
        page.playVideo(playInfo())
        cast.castStop()
        assertTrue("the screen on top stays", page.isAdded)
    }

    @Test
    fun typesWhereTheFocusIs() {
        cast.phoneText("words")
        idle()
        val search = checkNotNull(activity.supportFragmentManager.findFragmentByTag("search"))
        assertEquals("words", search.requireArguments().getString("keyword"))
        val field = EditText(activity)
        shadowOf(activity).setCurrentFocus(field)
        cast.phoneText("more")
        assertEquals("more", field.text.toString())
        assertEquals(4, field.selectionStart)
    }

    @Test
    fun typesIntoAnOpenPrompt() {
        var typed = ""
        activity.askForText("title", "") { typed = it }
        idle()
        cast.phoneText("words")
        idle()
        assertNull(activity.supportFragmentManager.findFragmentByTag("search"))
        val prompt = ShadowDialog.getLatestDialog() as AlertDialog
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("words", typed)
        cast.phoneText("later")
        idle()
        assertNotNull(activity.supportFragmentManager.findFragmentByTag("search"))
    }

    @Test
    fun saysWhatItCannotPlay() {
        cast.castUnsupported()
        assertEquals("投屏内容里没有视频编号，无法播放", lastToast())
        assertEquals(activity.inScreensaver(), cast.inScreensaver())
        val receiver: CastReceiver.Player = cast
        assertEquals("STOPPED", receiver.castStatus().state)
    }
}
