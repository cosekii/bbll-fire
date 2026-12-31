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
        end: Long = 0
    ) = SuperChatModel().apply {
        this.id = id
        this.price = price
        user_info = name?.let { SuperChatUser().apply { uname = it } }
        message = text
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
    fun historyShowsAtMostTwoAndLiveDuplicateAndWithdrawalFollowRules() {
        withLiveSocket { socket ->
            val nowSec = System.currentTimeMillis() / 1000
            answer(
                "getSuperChatList",
                history(
                    listOf(
                        sc(101, name = "历史一号", text = "第一条历史留言", end = nowSec + 60),
                        sc(102, name = "历史二号", end = nowSec + 60),
                        sc(103, name = "排队三号", end = nowSec + 60),
                        sc(104, name = "过期留言", end = nowSec - 5)
                    )
                )
            )
            idle()
            assertTrue(box().isVisible)
            assertEquals(2, box().childCount)
            assertEquals("历史一号", cardText(0, R.id.super_chat_name))
            assertEquals("¥30", cardText(0, R.id.super_chat_price))
            assertEquals("第一条历史留言", cardText(0, R.id.super_chat_message))
            assertEquals("历史二号", cardText(1, R.id.super_chat_name))

            // The same message arriving live after history must not appear twice.
            scSender(socket)(sc(101, name = "历史一号", end = nowSec + 60))
            idle()
            assertEquals(2, box().childCount)
            assertEquals("历史一号", cardText(0, R.id.super_chat_name))

            // Withdraw the first card: the queued third card takes its place at once.
            delSender(socket)(listOf(101L))
            idle()
            assertEquals(2, box().childCount)
            assertEquals("历史二号", cardText(0, R.id.super_chat_name))
            assertEquals("排队三号", cardText(1, R.id.super_chat_name))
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

            delSender(socket)(listOf(911L))
            idle()
            assertEquals(1, box().childCount)
            delSender(socket)(listOf(910L))
            idle()
            assertFalse(box().isVisible)
            assertEquals(0, box().childCount)
        }
    }

    @Test
    fun liveFirstThenHistoryOnlyShowsOnceAndExpiresOnTime() {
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
            assertEquals("实时先到", cardText(0, R.id.super_chat_name))
            assertEquals("六十秒", cardText(1, R.id.super_chat_name))

            val before = SystemClock.elapsedRealtime()
            idle(3_400)
            assertTrue("clock must advance", SystemClock.elapsedRealtime() - before >= 3_000)
            assertEquals(1, box().childCount)
            assertEquals("六十秒", cardText(0, R.id.super_chat_name))
        }
    }

    @Test
    fun cardsDisappearCompletelyWhenAllExpired() {
        enterLive()
        val nowSec = System.currentTimeMillis() / 1000
        answer(
            "getSuperChatList",
            history(listOf(sc(301, end = nowSec + 1), sc(302, end = nowSec + 1)))
        )
        idle()
        assertEquals(2, box().childCount)
        idle(1_600)
        assertFalse(box().isVisible)
        assertEquals(0, box().childCount)
    }

    @Test
    fun switchingRoomsClearsCardsAndIgnoresLateHistory() {
        enterLive()
        val nowSec = System.currentTimeMillis() / 1000
        answer(
            "getSuperChatList",
            history(listOf(sc(401, end = nowSec + 60), sc(402, end = nowSec + 60)))
        )
        idle()
        assertEquals(2, box().childCount)
        val oldHistory = callback("getSuperChatList")

        state.video = video(7).apply { redirect_url = "https://live.bilibili.com/7" }
        page.chat.request()
        assertEquals(0, box().childCount)
        assertFalse(box().isVisible)
        assertEquals(listOf<Any?>(7L), asked("getSuperChatList").last().dropLast(1))

        oldHistory.onResponse(history(listOf(sc(499, end = nowSec + 60))))
        idle()
        assertEquals("late history of the old room is ignored", 0, box().childCount)
        assertFalse(box().isVisible)
    }

    @Test
    fun hidingStoppingAndDestroyingClearCards() {
        enterLive()
        val container = box()
        val nowSec = System.currentTimeMillis() / 1000
        answer("getSuperChatList", history(listOf(sc(501, end = nowSec + 60))))
        idle()
        assertEquals(1, container.childCount)

        hide(true)
        assertEquals(0, container.childCount)
        assertFalse(container.isVisible)
        val before = asked("getSuperChatList").size
        hide(false)
        assertTrue(asked("getSuperChatList").size > before)
        answer("getSuperChatList", history(listOf(sc(502, end = nowSec + 60))))
        idle()
        assertEquals(1, container.childCount)

        home()
        assertEquals(0, container.childCount)
        assertFalse(container.isVisible)

        comeBack()
        page.chat.request()
        answer("getSuperChatList", history(listOf(sc(503, end = nowSec + 60))))
        idle()
        assertEquals(1, container.childCount)
        activity.supportFragmentManager.beginTransaction().remove(page).commitNowAllowingStateLoss()
        assertEquals(0, container.childCount)
        assertFalse(container.isVisible)
    }

    @Test
    fun eventsFromAnOldChatAreIgnoredAfterClosing() {
        withLiveSocket { socket ->
            val nowSec = System.currentTimeMillis() / 1000
            scSender(socket)(sc(601, end = nowSec + 60))
            idle()
            assertEquals(1, box().childCount)
            hide(true)
            scSender(socket)(sc(602, end = nowSec + 60))
            delSender(socket)(listOf(601L))
            idle()
            assertEquals(0, box().childCount)
            assertFalse(box().isVisible)
        }
    }

    @Test
    fun turningDanmakuOffHidesCardsAndBackOnShowsOnlyUnexpiredOnes() {
        enterLive()
        val nowSec = System.currentTimeMillis() / 1000
        answer(
            "getSuperChatList",
            history(
                listOf(
                    sc(701, name = "长留言", end = nowSec + 60),
                    sc(702, name = "短留言", end = nowSec + 2)
                )
            )
        )
        idle()
        assertTrue(box().isVisible)
        assertEquals(2, box().childCount)

        `when`(settings.dmEnable).thenReturn(false)
        idle(400)
        assertFalse("cards hidden when danmaku is off", box().isVisible)
        idle(3_000)
        assertFalse(box().isVisible)

        `when`(settings.dmEnable).thenReturn(true)
        idle(400)
        assertTrue(box().isVisible)
        assertEquals(1, box().childCount)
        assertEquals("长留言", cardText(0, R.id.super_chat_name))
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
