package com.xx.blbl.ui

import android.widget.TextView
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The follow button on a user's page before signing in. */
class UserFollowTest : ListTest() {
    @Test
    fun signedOutFollowAsksToSignInWithoutSendingRequest() {
        account.signedIn = false
        val page = show(
            UserSpaceFragment().apply {
                arguments = bundleOf("mid" to "5", "name" to "Ann", "avatar" to "//a")
            }
        )
        val button = page.list().row(0).findViewById<TextView>(R.id.button_follow)
        button.performClick()
        idle()
        assertTrue("no relation request while signed out", asked("userRelationModify").isEmpty())
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(text(R.string.follow), button.text.toString())
    }

    @Test
    fun followIsSentOnceWhileItIsOnItsWay() {
        account.signedIn = true
        val page = show(
            UserSpaceFragment().apply {
                arguments = bundleOf("mid" to "5", "name" to "Ann", "avatar" to "//a")
            }
        )
        val button = page.list().row(0).findViewById<TextView>(R.id.button_follow)
        button.performClick()
        button.performClick()
        assertEquals("one follow on its way", 1, asked("userRelationModify").size)
        assertEquals(1, asked("userRelationModify").last()[1])
        assertEquals(text(R.string.follow), button.text.toString())
        answer("userRelationModify", json<BaseBaseResponse>("""{"code":0}"""))
        assertEquals(text(R.string.followed), button.text.toString())
        button.performClick()
        button.performClick()
        assertEquals("one unfollow on its way", 2, asked("userRelationModify").size)
        assertEquals(2, asked("userRelationModify").last()[1])
        fail("userRelationModify", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        assertEquals(text(R.string.followed), button.text.toString())
        button.performClick()
        assertEquals("can retry after failure", 3, asked("userRelationModify").size)
        answer("userRelationModify", json<BaseBaseResponse>("""{"code":0}"""))
        assertEquals(text(R.string.follow), button.text.toString())
    }
}
