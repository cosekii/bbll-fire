package com.xx.blbl.ui

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.dialog.OwnerDialog
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val VIDEOS = "getUserDynamic"
private const val FOLLOW = "userRelationModify"

/** The videos of the uploader, over the player. */
class OwnerDialogTest : ListTest() {
    private val owner = json<OwnerModel>("""{"mid":"3","name":"Ann","face":"//f"}""")

    private val chosen = mutableListOf<Long>()

    @Before
    fun signIn() {
        account.signedIn = true
    }

    private fun open(playing: VideoModel = video(2)) =
        OwnerDialog(activity, owner, playing) { chosen += it.aid }.apply {
            show()
            idle()
        }

    private fun page(ids: IntRange) {
        val data = """{"data":{"archives":${ids.map(::plain)}}}"""
        answer(VIDEOS, json<BaseResponse<UserDynamicResponse>>(data))
        idle(1000)
    }

    private val OwnerDialog.list get() = requireViewById<RecyclerView>(R.id.recyclerView)

    private fun OwnerDialog.scrollDown() {
        list.scrollBy(0, 5000)
        idle()
    }

    private fun OwnerDialog.focused() = list.focusedChild?.let(list::getChildAdapterPosition)

    private fun OwnerDialog.waits() = requireViewById<View>(R.id.progressBar).isShown

    private fun OwnerDialog.follow() = requireViewById<View>(R.id.text_follow).rootView
        .label(R.id.text_follow)

    private fun relation(state: Int) {
        answer(
            "checkUserRelation",
            json<BaseResponse<CheckRelationModel>>("""{"data":{"attribute":$state}}""")
        )
        idle()
    }

    private fun changed(code: Int) {
        answer(FOLLOW, json<BaseBaseResponse>("""{"code":$code,"message":"refused"}"""))
        idle()
    }

    @Test
    fun startsAtTheVideoThatPlays() {
        val dialog = open()
        assertEquals("Ann", dialog.list.rootView.label(R.id.text_name))
        assertEquals(listOf<Any?>("3", 1, 20), asked(VIDEOS).last().dropLast(1))
        assertTrue(dialog.waits())
        page(1..5)
        assertFalse(dialog.waits())
        assertEquals(1, dialog.focused())
        dialog.list.row(3).findViewById<View>(R.id.click_view).performClick()
        assertEquals(listOf(4L), chosen)
        val other = open(video(99))
        page(1..5)
        assertEquals("the last one of the page", 4, other.focused())
    }

    @Test
    fun loadsMorePages() {
        val dialog = open()
        page(1..20)
        dialog.scrollDown()
        assertEquals(2, asked(VIDEOS).last()[1])
        fail(VIDEOS, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        dialog.list.row(0)
        dialog.scrollDown()
        assertEquals("again", 2, asked(VIDEOS).last()[1])
        page(21..40)
        assertEquals(40, dialog.list.adapter?.itemCount)
        dialog.scrollDown()
        assertEquals(3, asked(VIDEOS).last()[1])
        page(1..0)
        assertEquals(40, dialog.list.adapter?.itemCount)
    }

    @Test
    fun followsWithoutKnowingTheRelation() {
        for (refused in listOf(true, false)) {
            val dialog = open()
            if (refused) {
                val answer = """{"code":-352,"message":"-352"}"""
                answer("checkUserRelation", json<BaseResponse<CheckRelationModel>>(answer))
            } else {
                fail("checkUserRelation", IOException())
            }
            val button = dialog.requireViewById<View>(R.id.button_follow)
            button.performClick()
            assertEquals(listOf<Any?>("3", 1), asked(FOLLOW).last().dropLast(1))
            changed(22014)
            assertEquals("was followed before", text(R.string.followed), dialog.follow())
            assertEquals("nothing to complain about", null, lastToast())
            button.performClick()
            assertEquals(2, asked(FOLLOW).last()[1])
        }
    }

    @Test
    fun asksToSignInBeforeFollowing() {
        account.signedIn = false
        val dialog = open()
        val button = dialog.requireViewById<View>(R.id.button_follow)
        relation(0)
        button.performClick()
        button.performClick()
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals("no follow or unfollow is sent", 0, asked(FOLLOW).size)
        assertEquals(text(R.string.follow), dialog.follow())
        account.signedIn = true
        button.performClick()
        assertEquals("not locked by the refused click", 1, asked(FOLLOW).size)
        assertEquals(listOf<Any?>("3", 1), asked(FOLLOW).last().dropLast(1))
    }

    @Test
    fun dialogFollowIsSentOnceWhileItIsOnItsWay() {
        account.signedIn = true
        val dialog = open()
        relation(0)
        val button = dialog.requireViewById<View>(R.id.button_follow)
        button.performClick()
        button.performClick()
        assertEquals("one follow on its way", 1, asked(FOLLOW).size)
        assertEquals(1, asked(FOLLOW).last()[1])
        assertEquals(text(R.string.follow), dialog.follow())
        changed(22014)
        assertEquals(text(R.string.followed), dialog.follow())
        button.performClick()
        button.performClick()
        assertEquals("one unfollow on its way", 2, asked(FOLLOW).size)
        assertEquals(2, asked(FOLLOW).last()[1])
        changed(-101)
        assertEquals(text(R.string.expired), lastToast())
        assertEquals(text(R.string.followed), dialog.follow())
        button.performClick()
        assertEquals("can retry after refusal", 3, asked(FOLLOW).size)
        changed(0)
        assertEquals(text(R.string.follow), dialog.follow())
    }

    @Test
    fun followsAndUnfollows() {
        val dialog = open()
        val button = dialog.requireViewById<View>(R.id.button_follow)
        fail("checkUserRelation", IOException())
        assertEquals("says nothing", null, lastToast())
        relation(6)
        assertEquals(text(R.string.follow_as_friend), dialog.follow())
        relation(0)
        assertEquals(text(R.string.follow), dialog.follow())
        button.performClick()
        assertEquals(listOf<Any?>("3", 1), asked(FOLLOW).last().dropLast(1))
        changed(22001)
        assertTrue("refused" in lastToast().orEmpty())
        assertEquals(text(R.string.follow), dialog.follow())
        changed(0)
        assertEquals(text(R.string.followed), dialog.follow())
        button.performClick()
        assertEquals(2, asked(FOLLOW).last()[1])
        fail(FOLLOW, IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        changed(0)
        assertEquals(text(R.string.follow), dialog.follow())
    }
}
