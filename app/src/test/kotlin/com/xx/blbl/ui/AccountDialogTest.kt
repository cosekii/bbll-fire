package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.model.user.SignOutModel
import com.xx.blbl.model.user.UserStatModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.dialog.AccountDialog
import com.xx.blbl.ui.user.RelationshipListFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who is signed in, and the way out. */
class AccountDialogTest : ListTest() {
    private val opened get() = activity.supportFragmentManager.fragments.last()

    private fun open(): AccountDialog {
        account.signedIn = true
        account.userId = 5
        account.nickname = "Ann"
        account.userLevel = 6
        account.coinBalance = 12.5f
        return AccountDialog(activity).apply { show() }
    }

    private fun AccountDialog.text(id: Int) = requireViewById<TextView>(id).text.toString()

    private fun AccountDialog.press(id: Int) {
        requireViewById<View>(id).performClick()
        idle()
    }

    @Test
    fun showsTheAccount() {
        account.vipLabel = "VIP"
        val dialog = open()
        assertEquals(
            listOf("Ann", "VIP", "LV6", "硬币数：12.5"),
            listOf(R.id.text_name, R.id.text_vip, R.id.text_level, R.id.text_coin)
                .map { dialog.text(it) }
        )
        val counts = listOf(R.id.text_following, R.id.text_follower, R.id.text_dynamic)
        for (count in counts) assertTrue("–" in dialog.text(count))
        fail("getUserStat", IOException())
        answer("getUserStat", null)
        for (count in counts) assertTrue("–" in dialog.text(count))
        val stats = """{"data":{"following":3,"follower":4,"dynamic_count":5}}"""
        answer("getUserStat", json<BaseResponse<UserStatModel>>(stats))
        assertEquals(
            listOf(
                app.getString(R.string.following_count_, 3L),
                app.getString(R.string.follower_count_, 4L),
                app.getString(R.string.dynamic_count_, 5L)
            ),
            counts.map { dialog.text(it) }
        )
        account.vipLabel = ""
        assertFalse(open().requireViewById<View>(R.id.text_vip).isShown)
    }

    @Test
    fun opensThePagesOfTheAccount() {
        open().press(R.id.button_view_space)
        assertTrue(opened is UserSpaceFragment)
        assertEquals(null, dialog())
        assertEquals("5", opened.requireArguments().getString("mid"))
        open().press(R.id.text_following)
        assertTrue(opened is RelationshipListFragment)
        val following = opened.requireArguments().toString()
        open().press(R.id.text_follower)
        assertTrue(opened is RelationshipListFragment)
        assertTrue(following != opened.requireArguments().toString())
    }

    private fun signOut(code: Int) {
        val answer = """{"code":$code,"message":"refused"}"""
        answer("signOut", json<BaseResponse<SignOutModel>>(answer))
        idle()
    }

    @Test
    fun signsOut() {
        val dialog = open()
        dialog.press(R.id.button_sign_out)
        fail("signOut", IOException())
        val offline = app.getString(R.string.sign_out_failed, text(R.string.no_connection))
        assertEquals(offline, lastToast())
        signOut(-1)
        assertTrue("refused" in lastToast().orEmpty())
        assertTrue(account.signedIn && dialog.isShowing)
        signOut(0)
        assertFalse(account.signedIn || dialog.isShowing)
        open().press(R.id.button_sign_out)
        signOut(-101)
        assertFalse("the server had ended the session", account.signedIn)
    }
}
