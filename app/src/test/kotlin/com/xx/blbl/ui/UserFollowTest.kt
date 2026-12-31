package com.xx.blbl.ui

import android.widget.TextView
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.ui.user.UserSpaceFragment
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
}
