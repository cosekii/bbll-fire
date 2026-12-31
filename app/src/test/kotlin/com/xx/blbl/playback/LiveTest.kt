package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.R
import com.xx.blbl.model.dm.DmModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.view.exoplayer.MyPlayerSettingView
import java.io.IOException
import java.net.SocketException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.shadows.ShadowLooper

class LiveTest : PlaybackTest() {
    private val settings = mock(MyPlayerSettingView::class.java)
    private val streams = """"durl":[{"url":"https://l"}],"quality_description":[{"qn":400}]"""

    private fun response(text: String) = json<BaseResponse<Any>>(text)

    private inline fun <reified T> data(text: String, code: Int = 0): BaseResponse<T> =
        json("""{"code":$code,"data":$text}""")

    private fun room(title: String = "room"): VideoModel =
        json("""{"aid":6,"title":"$title","redirect_url":"https://live.bilibili.com/6"}""")

    private fun enter(title: String = "room") {
        `when`(playerView.settings()).thenReturn(settings)
        play(room(title))
    }

    private fun roomInfo(status: Int) =
        data<com.xx.blbl.model.live.LiveRoomModel>("""{"live_status":$status,"title":"now"}""")

    private fun urls(playing: Int) =
        data<com.xx.blbl.model.live.LivePlayUrlDataModel>("""{"current_qn":$playing,$streams}""")

    @Test
    fun asksForTheStreamOfARoomOnAir() {
        enter("")
        assertEquals(MediaKind.LIVE, state.kind)
        assertEquals(6L, asked("getLiveRoom").single().first())
        answer("getLiveRoom", roomInfo(1))
        assertEquals("now", playing.title)
        assertEquals(listOf<Any?>(6L, 10000), asked("getLiveUrl").single().dropLast(1))
        answer("getLiveUrl", urls(10000))
        verify(settings).setLiveQualities(state.liveQualities, 10000)
        verify(page).playLive()
        assertEquals(1, state.liveStreams?.size)
        assertEquals(10000, state.liveQuality)
    }

    @Test
    fun triesTheStreamWithoutAnAnswerAboutTheRoom() {
        enter()
        answer("getLiveRoom", null)
        enter()
        fail("getLiveRoom", IOException())
        assertEquals(2, asked("getLiveUrl").size)
        assertEquals("room", playing.title)
    }

    @Test
    fun asksForTheStreamAndTheRoomTogether() {
        enter("")
        answer("getLiveUrl", urls(10000))
        verify(page, never()).playLive()
        answer("getLiveRoom", roomInfo(1))
        verify(page).playLive()
        assertEquals("now", playing.title)
    }

    @Test
    fun ignoresTheStreamOfARoomOffAir() {
        enter()
        val late = callback("getLiveUrl")
        answer("getLiveRoom", roomInfo(0))
        late.onResponse(urls(10000))
        enter()
        answer("getLiveUrl", urls(10000))
        answer("getLiveRoom", roomInfo(0))
        verify(page, never()).playLive()
        verify(page, times(2)).showLiveOffAir()
    }

    @Test
    fun ignoresTheStreamOfAPageThatIsGone() {
        enter()
        answer("getLiveUrl", urls(10000))
        `when`(page.isOpen).thenReturn(false)
        answer("getLiveRoom", roomInfo(1))
        verify(page, never()).playLive()
    }

    @Test
    fun saysThatARoomIsOffAir() {
        enter()
        answer("getLiveRoom", roomInfo(0))
        verify(page).showLiveOffAir()
        for (status in 0..1) {
            enter()
            state.video = video()
            answer("getLiveRoom", roomInfo(status))
        }
        enter()
        `when`(page.isOpen).thenReturn(false)
        answer("getLiveRoom", roomInfo(0))
        verify(page).showLiveOffAir()
        verify(page, never()).playLive()
    }

    @Test
    fun tellsWhenThePickedQualityIsRefused() {
        enter()
        answer("getLiveRoom", roomInfo(1))
        answer("getLiveUrl", urls(400))
        assertEquals(400, state.liveQuality)
        assertTrue("nobody picked it", shown("toast").isEmpty())
        for (user in listOf(0L, 5L)) {
            state.settings.userId = user
            state.liveQuality = 10000
            state.liveQualityPicked = true
            state.loadLiveStreams()
            answer("getLiveUrl", urls(400))
            assertEquals(false, state.liveQualityPicked)
        }
        val messages = listOf("没拿到这个画质，登录后再试", "B 站没有给这个画质")
        assertEquals(messages, shown("toast").map { it.single() })
    }

    @Test
    fun saysWhyTheStreamWasRefused() {
        enter()
        answer("getLiveRoom", roomInfo(1))
        answer("getLiveUrl", response("""{"code":-1,"message":"closed"}"""))
        assertEquals("the player says it", null, lastToast())
        assertEquals("closed（-1）", shown("showError").single().single())
        state.loadLiveStreams()
        answer("getLiveUrl", null)
        assertEquals(text(R.string.net_error), shown("showError").last().single())
        state.loadLiveStreams()
        fail("getLiveUrl", IOException())
        val error = shown("showPlaybackRequestError").single().single()
        assertEquals(text(R.string.no_connection), error)
        `when`(page.retryStart(any())).thenReturn(true)
        state.loadLiveStreams()
        fail("getLiveUrl", SocketException())
        assertEquals(1, shown("showPlaybackRequestError").size)
    }

    /** Picks two qualities in a row; [late] answers the first request after the second. */
    private fun pickTwice(late: NetResultCallback<Any?>.() -> Unit) {
        enter()
        answer("getLiveRoom", roomInfo(1))
        state.liveQuality = 400
        state.loadLiveStreams()
        val first = callback("getLiveUrl")
        state.liveQuality = 250
        state.loadLiveStreams()
        answer("getLiveUrl", urls(250))
        first.late()
    }

    @Test
    fun playsTheQualityThatWasPickedLast() {
        pickTwice { onResponse(urls(400)) }
        assertEquals(listOf(250), calls(settings, "setLiveQualities").map { it.last() })
        verify(page).playLive()
    }

    @Test
    fun ignoresTheFailureOfAnEarlierPick() {
        pickTwice { onFailure(IOException()) }
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    @Test
    fun answersTheQualityPickedInThePlayer() {
        enter()
        state.loadLiveStreams()
        answer("getLiveUrl", urls(250))
        assertEquals(250, state.liveQuality)
        state.loadLiveStreams()
        state.video = video()
        answer("getLiveUrl", urls(150))
        assertEquals("another room", 250, state.liveQuality)
    }

    /** Gives the connections that the test makes. */
    private fun withChat(test: (List<WebSocketEcho>) -> Unit) {
        enter()
        `when`(page.liveChatGeneration()).thenReturn(3)
        `when`(page.acceptsLiveChat(3, 6)).thenReturn(true)
        mockConstruction(WebSocketEcho::class.java).use { test(it.constructed()) }
    }

    private val chatRoom = """{"token":"token","host_list":[{"host":"chat","wss_port":443}]}"""

    private fun chat(text: String) = data<com.xx.blbl.network.response.ChatRoomWrapper>(text)

    @Test
    fun connectsToTheChat() = withChat { sockets ->
        val old = mock(WebSocketEcho::class.java)
        state.liveChat = old
        LiveChatCallback(state, playing).onResponse(chat(chatRoom))
        verify(old).release()
        val socket = sockets.single()
        assertSame(socket, state.liveChat)
        verify(socket).run("wss://chat:443/sub", "token", 6, 0)
        val lost = ArgumentCaptor.forClass(Runnable::class.java)
        verify(socket).onLost = lost.capture()
        lost.value.run()
        verify(page).liveChatLost(3, 6)
    }

    @Test
    fun showsWhatThePeopleInTheChatWrite() = withChat { sockets ->
        LiveChatCallback(state, playing).onResponse(chat(chatRoom))
        val listener = ArgumentCaptor.forClass(WebSocketEcho.DmListener::class.java)
        verify(sockets.single()).onDmListener = listener.capture()
        `when`(playerView.currentDmTimeMs).thenReturn(1000)

        fun send(mode: Int, text: String = "hello") {
            val line = DmModel()
            line.content = text
            line.mode = mode
            line.color = 7
            listener.value.onDm(line)
            ShadowLooper.idleMainLooper()
        }
        state.blockedDanmaku = listOf("剧透")
        listOf(1, 4, 5, 6).forEach { send(it) }
        send(1, "前方剧透")
        val lines = calls(playerView, "addOneDm").map { it.single() as DanmakuItemData }
        assertEquals(listOf(1, 4, 5, 1), lines.map { it.mode })
        assertEquals("hello", lines[0].content)
        assertEquals(1500L, lines[0].position)
        `when`(page.acceptsLiveChat(anyLong(), anyLong())).thenReturn(false)
        send(1)
        `when`(page.acceptsLiveChat(anyLong(), anyLong())).thenReturn(true)
        page.playerView = null
        send(1)
        state.fragmentReference.clear()
        send(1)
        assertEquals(4, calls(playerView, "addOneDm").size)
    }

    @Test
    fun retriesTheChatWhenTheServerRefusesIt() = withChat { sockets ->
        LiveChatCallback(state, playing).onResponse(
            data<com.xx.blbl.network.response.ChatRoomWrapper>("null", code = -352)
        )
        assertTrue(sockets.isEmpty())
        assertNull(state.liveChat)
        verify(page).liveChatLost(3, 6)
    }

    /** The engine shows only one of the lines that share an id. */
    @Test
    fun tellsLinesOfTheSameMomentApart() = withChat { sockets ->
        LiveChatCallback(state, playing).onResponse(chat(chatRoom))
        val listener = ArgumentCaptor.forClass(WebSocketEcho.DmListener::class.java)
        verify(sockets.single()).onDmListener = listener.capture()
        repeat(100) { listener.value.onDm(DmModel().apply { content = "$it" }) }
        ShadowLooper.idleMainLooper()
        val lines = calls(playerView, "addOneDm").map { it.single() as DanmakuItemData }
        assertEquals(100, lines.map { it.danmakuId }.toSet().size)
    }

    @Test
    fun staysWithoutAChatThatCannotBeReached() = withChat {
        val request = LiveChatCallback(state, playing)
        request.onResponse(null)
        request.onResponse(chat("null"))
        request.onResponse(chat("""{"token":"token"}"""))
        request.onResponse(chat("""{"token":"token","host_list":[]}"""))
        request.onResponse(chat("""{"token":"","host_list":[{"host":"chat"}]}"""))
        `when`(page.acceptsLiveChat(3, 6)).thenReturn(false)
        request.onResponse(chat(chatRoom))
        assertNull(state.liveChat)
        request.onFailure(IOException())
        verify(page).liveChatLost(3, 6)
        `when`(page.isOpen).thenReturn(false)
        request.onFailure(IOException())
        request.onResponse(chat(chatRoom))
        verify(page).liveChatLost(3, 6)
    }
}
