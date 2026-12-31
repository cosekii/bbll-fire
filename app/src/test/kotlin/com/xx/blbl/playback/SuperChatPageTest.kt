package com.xx.blbl.playback

import android.os.SystemClock
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.live.ChatHostUrlModel
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ChatRoomWrapper
import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.response.SuperChatUser
import com.xx.blbl.network.response.SuperChatWrapper
import com.xx.blbl.ui.playback.PlaybackFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.MockedConstruction
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.`when`

/** SuperChat cards on the real player page, with a fake network and fake rooms. */
class SuperChatPageTest : PageTest() {
    internal fun sc(
        id: Long,
        price: Long = 30,
        name: String? = "虚构观众$id",
        text: String? = "虚构留言内容 $id",
        start: Long = 0,
        end: Long = 0
    ) = SuperChatModel().apply {
        this.id = id
        this.price = price
        user_info = name?.let { SuperChatUser().apply { uname = it } }
        message = text
        start_time = start
        end_time = end
        time = 60
    }

    private fun history(items: List<SuperChatModel?>?, code: Int = 0) =
        BaseResponse<SuperChatWrapper>().apply {
            this.code = code
            data = SuperChatWrapper().apply { list = items }
        }

    private fun chatRoom() = BaseResponse<ChatRoomWrapper>().apply {
        code = 0
        data = ChatRoomWrapper().apply {
            token = "token"
            host_list = listOf(
                ChatHostUrlModel().apply {
                    host = "chat.example"
                    wss_port = 443
                }
            )
        }
    }

    private fun box() = find<LinearLayout>(R.id.super_chat)

    private fun cardText(index: Int, id: Int): String =
        box().getChildAt(index).findViewById<android.widget.TextView>(id).text.toString()

    private fun shownNames() = (0 until box().childCount).map { cardText(it, R.id.super_chat_name) }

    private fun enterLive() {
        startLive()
        `when`(settings.dmEnable).thenReturn(true)
        val requests = asked("getSuperChatList")
        assertTrue("history must be asked on entering live", requests.isNotEmpty())
        assertEquals(listOf<Any?>(6L), requests.last().dropLast(1))
    }

    private fun scSender(socket: WebSocketEcho): (SuperChatModel) -> Unit {
        val calls = calls(socket, "setOnSuperChat")
        assertTrue("socket should listen to SuperChat", calls.isNotEmpty())
        @Suppress("UNCHECKED_CAST")
        return calls.last().last() as (SuperChatModel) -> Unit
    }

    private fun delSender(socket: WebSocketEcho): (List<Long>) -> Unit {
        val calls = calls(socket, "setOnSuperChatDelete")
        assertTrue("socket should listen to SuperChat deletes", calls.isNotEmpty())
        @Suppress("UNCHECKED_CAST")
        return calls.last().last() as (List<Long>) -> Unit
    }

    private fun withLiveSocket(test: (WebSocketEcho) -> Unit) {
        mockConstruction(WebSocketEcho::class.java).use { made: MockedConstruction<WebSocketEcho> ->
            enterLive()
            answer("getLiveChatRoomUrl", chatRoom())
            assertEquals(1, made.constructed().size)
            test(made.constructed().single())
        }
    }

    @Test
    fun historyShowsOnlyTheNewestTwoAndNeverBackfillsOthers() {
        withLiveSocket { socket ->
            // Server list is not in chronological order; newest two are start_time 500 and 400.
            // All end_time values are in the past: validity comes from the server list.
            answer(
                "getSuperChatList",
                history(
                    listOf(
                        sc(101, name = "较早一", start = 1_700_000_100, end = 1),
                        sc(102, name = "最新一", start = 1_700_000_500, end = 1),
                        sc(103, name = "次新二", start = 1_700_000_400, end = 1),
                        sc(104, name = "较早三", start = 1_700_000_200, end = 1),
                        sc(105, name = "最旧五", start = 1_700_000_050, end = 1),
                        null
                    )
                )
            )
            idle()
            assertTrue(box().isVisible)
            assertEquals(2, box().childCount)
            assertEquals(listOf("最新一", "次新二"), shownNames())
            assertEquals("¥30", cardText(0, R.id.super_chat_price))
            assertEquals("虚构留言内容 102", cardText(0, R.id.super_chat_message))

            scSender(socket)(sc(102, name = "最新一", start = 1_700_000_500))
            idle()
            assertEquals("live duplicate of history shows once", listOf("最新一", "次新二"), shownNames())

            idle(10_600)
            assertFalse("older history is never played back later", box().isVisible)
            assertEquals(0, box().childCount)

            scSender(socket)(sc(106, name = "新实时", start = 1_700_001_000))
            idle()
            assertEquals(listOf("新实时"), shownNames())
        }
    }

    @Test
    fun liveMessagesArriveThroughSocketAndShowOnCards() {
        withLiveSocket { socket ->
            val nowSec = System.currentTimeMillis() / 1000
            scSender(socket)(sc(910, name = "实时甲", price = 50, end = nowSec + 60))
            scSender(socket)(sc(911, name = "实时乙", end = nowSec + 60))
            idle()
            assertTrue(box().isVisible)
            assertEquals(2, box().childCount)
            assertEquals("实时甲", cardText(0, R.id.super_chat_name))
            assertEquals("¥50", cardText(0, R.id.super_chat_price))
            assertEquals("实时乙", cardText(1, R.id.super_chat_name))

            scSender(socket)(sc(912, name = "实时丙"))
            idle()
            delSender(socket)(listOf(911L))
            idle()
            assertEquals(
                "withdraw slot 1 promotes queued third",
                listOf("实时甲", "实时丙"),
                shownNames()
            )
            delSender(socket)(listOf(910L, 912L))
            idle()
            assertFalse(box().isVisible)
            assertEquals(0, box().childCount)
        }
    }

    @Test
    fun liveFirstThenHistoryOnlyShowsOnceAndExpiresAfterTenSeconds() {
        withLiveSocket { socket ->
            val nowSec = System.currentTimeMillis() / 1000
            scSender(socket)(sc(201, name = "实时先到", end = nowSec + 3))
            idle()
            answer(
                "getSuperChatList",
                history(
                    listOf(
                        sc(201, name = "实时先到", end = nowSec + 3),
                        sc(202, name = "六十秒", end = nowSec + 60)
                    )
                )
            )
            idle()
            assertEquals(2, box().childCount)
            assertEquals(listOf("实时先到", "六十秒"), shownNames())

            val before = SystemClock.elapsedRealtime()
            idle(3_400)
            assertTrue("clock must advance", SystemClock.elapsedRealtime() - before >= 3_000)
            assertEquals("server 3s does not cut it short", listOf("实时先到", "六十秒"), shownNames())

            idle(7_500)
            assertFalse("both expire after 10s, not 60s", box().isVisible)
            assertEquals(0, box().childCount)
        }
    }

    @Test
    fun cardsDisappearCompletelyAfterTenSeconds() {
        enterLive()
        val nowSec = System.currentTimeMillis() / 1000
        answer(
            "getSuperChatList",
            history(listOf(sc(301, end = nowSec + 1), sc(302, end = nowSec + 3_600)))
        )
        idle()
        assertEquals(2, box().childCount)
        idle(1_600)
        assertEquals("1s server duration ignored", 2, box().childCount)
        idle(9_000)
        assertFalse(box().isVisible)
        assertEquals(0, box().childCount)
    }

    @Test
    fun withdrawalBeforeHistoryOrLiveStillBlocksTheMessage() {
        withLiveSocket { socket ->
            // Withdrawal arrives before getSuperChatList answers.
            delSender(socket)(listOf(1201L, 1202L))
            idle()
            assertFalse(box().isVisible)
            answer(
                "getSuperChatList",
                history(
                    listOf(
                        sc(1202, name = "撤回二", start = 1_700_000_400),
                        sc(1201, name = "撤回一", start = 1_700_000_500),
                        sc(1203, name = "较旧三", start = 1_700_000_300)
                    )
                )
            )
            idle()
            assertFalse("withdrawn ids never show from late history", box().isVisible)
            assertEquals(0, box().childCount)

            scSender(socket)(sc(1201, name = "撤回一"))
            idle()
            assertEquals("withdrawn id never shows from live either", 0, box().childCount)

            scSender(socket)(sc(1204, name = "正常新留言"))
            idle()
            assertEquals(listOf("正常新留言"), shownNames())
        }
    }

    @Test
    fun reconnectingSameRoomKeepsSeenIdsAndOnlyNewOnesShow() {
        enterLive()
        page.chat.superChat(sc(701, name = "已播一"))
        answer("getSuperChatList", history(listOf(sc(702, name = "已播二"))))
        idle()
        assertEquals(listOf("已播一", "已播二"), shownNames())

        // Same-room request() calls close() first: shown ids must not replay.
        page.chat.request()
        assertEquals(0, box().childCount)
        answer("getSuperChatList", history(listOf(sc(701, name = "已播一"), sc(702, name = "已播二"))))
        idle()
        assertFalse("same-room reconnect must not replay shown ids", box().isVisible)
        assertEquals(0, box().childCount)
        page.chat.superChat(sc(703, name = "重连后新留言"))
        idle()
        assertEquals(listOf("重连后新留言"), shownNames())

        // Lost-socket reconnect after the 5s timer.
        val generation = page.liveChatGeneration()
        val beforeLost = asked("getSuperChatList").size
        page.liveChatLost(generation, 6L)
        idle(4_900)
        assertEquals(beforeLost, asked("getSuperChatList").size)
        idle(200)
        assertEquals(beforeLost + 1, asked("getSuperChatList").size)
        answer("getSuperChatList", history(listOf(sc(703, name = "重连后新留言"), sc(704, name = "四"))))
        idle()
        assertEquals("703 shown before reconnect, 704 is new", listOf("四"), shownNames())
    }

    @Test
    fun switchingRoomsClearsCardsAndIgnoresLateHistory() {
        enterLive()
        answer(
            "getSuperChatList",
            history(listOf(sc(401), sc(402)))
        )
        idle()
        assertEquals(2, box().childCount)
        val oldHistory = callback("getSuperChatList")

        state.video = video(7).apply { redirect_url = "https://live.bilibili.com/7" }
        page.chat.request()
        assertEquals(0, box().childCount)
        assertFalse(box().isVisible)
        assertEquals(listOf<Any?>(7L), asked("getSuperChatList").last().dropLast(1))

        oldHistory.onResponse(history(listOf(sc(499))))
        idle()
        assertEquals("late history of the old room is ignored", 0, box().childCount)
        assertFalse(box().isVisible)

        answer("getSuperChatList", history(listOf(sc(401), sc(405))))
        idle()
        assertEquals("switching rooms clears seen ids", listOf("虚构观众401", "虚构观众405"), shownNames())
    }

    @Test
    fun hidingStoppingAndDestroyingClearCards() {
        enterLive()
        val container = box()
        answer("getSuperChatList", history(listOf(sc(501))))
        idle()
        assertEquals(1, container.childCount)

        hide(true)
        assertEquals(0, container.childCount)
        assertFalse(container.isVisible)
        val before = asked("getSuperChatList").size
        hide(false)
        assertTrue(asked("getSuperChatList").size > before)
        answer("getSuperChatList", history(listOf(sc(502))))
        idle()
        assertEquals(1, container.childCount)

        home()
        assertEquals(0, container.childCount)
        assertFalse(container.isVisible)

        comeBack()
        page.chat.request()
        answer("getSuperChatList", history(listOf(sc(503))))
        idle()
        assertEquals(1, container.childCount)
        activity.supportFragmentManager.beginTransaction().remove(page).commitNowAllowingStateLoss()
        assertEquals(0, container.childCount)
        assertFalse(container.isVisible)
    }

    @Test
    fun eventsFromAnOldChatAreIgnoredAfterClosing() {
        withLiveSocket { socket ->
            scSender(socket)(sc(601))
            idle()
            assertEquals(1, box().childCount)
            hide(true)
            scSender(socket)(sc(602))
            delSender(socket)(listOf(601L))
            idle()
            assertEquals(0, box().childCount)
            assertFalse(box().isVisible)
        }
    }

    @Test
    fun turningDanmakuOffHidesCardsAndBackOnShowsOnlyUnexpiredOnes() {
        enterLive()
        answer(
            "getSuperChatList",
            history(listOf(sc(701, name = "十秒甲"), sc(702, name = "十秒乙")))
        )
        idle()
        assertTrue(box().isVisible)
        assertEquals(2, box().childCount)

        `when`(settings.dmEnable).thenReturn(false)
        idle(400)
        assertFalse("cards hidden when danmaku is off", box().isVisible)
        idle(1_600)

        `when`(settings.dmEnable).thenReturn(true)
        idle(400)
        assertTrue("unexpired cards come back", box().isVisible)
        assertEquals(listOf("十秒甲", "十秒乙"), shownNames())

        `when`(settings.dmEnable).thenReturn(false)
        idle(7_800)
        `when`(settings.dmEnable).thenReturn(true)
        idle(400)
        assertFalse("cards past 10s never come back", box().isVisible)
        assertEquals(0, box().childCount)
    }

    @Test
    fun badHistoryAnswersDoNotShowOrCrash() {
        enterLive()
        answer("getSuperChatList", history(listOf(sc(801)), code = -352))
        fail("getSuperChatList", IOException("offline"))
        answer("getSuperChatList", null)
        answer("getSuperChatList", BaseResponse<SuperChatWrapper>().apply { code = 0 })
        answer("getSuperChatList", history(emptyList()))
        idle()
        assertFalse(box().isVisible)
        assertEquals(0, box().childCount)
    }

    @Test
    fun noRequestsWhenNotLiveOrWithoutRoomOrView() {
        startLive()
        val before = asked("getSuperChatList").size
        state.kind = MediaKind.VIDEO
        page.chat.request()
        state.kind = MediaKind.LIVE
        state.video = null
        page.chat.request()
        assertEquals(before, asked("getSuperChatList").size)

        val bare: PlaybackFragment = PlaybackFragment()
        bare.chat.superChat(sc(1))
        bare.chat.superChatDelete(listOf(1L))
    }
}
