package com.xx.blbl.ui

import com.xx.blbl.R
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.ui.user.HistoryFragment
import com.xx.blbl.ui.user.MyLibraryFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HISTORY = "getHistory"

/** An answer that comes late must not take the focus from where the user is by now. */
class FocusTest : ListTest() {
    private fun focused() = activity.window.decorView.findFocus()

    @Test
    fun aHiddenPageThatFails() = signedIn {
        val page = show(HistoryFragment())
        val top = show(MainActivityTest.ButtonsPage())
        top.buttons[1].requestFocus()
        fail(HISTORY, IOException())
        idle()
        assertTrue(page.showsStatus())
        assertEquals(top.buttons[1], focused())
        leave()
        idle()
        assertEquals("something on the page has it", true, focused()?.isShown)
    }

    @Test
    fun aPageBesideThatFails() = signedIn {
        val page = show(MyLibraryFragment())
        val avatar = focused()
        assertEquals(R.id.image_avatar, avatar?.id)
        fail("getFavoriteFolders", IOException())
        idle()
        assertEquals(avatar, focused())
        fail(HISTORY, IOException())
        idle()
        val open = page.childFragmentManager.fragments.first { it is HistoryFragment }
        assertEquals("on screen it may", open.view?.findViewById(R.id.button_retry), focused())
    }

    @Test
    fun aRemovalAfterTheUserMovedOn() = signedIn {
        val page = show(HistoryFragment())
        answer(HISTORY, watched((9 downTo 1).map { entry(it) }))
        idle()
        for ((next, expected) in listOf(6 to "3", 1 to "6")) {
            page.list().row(1).requestFocus()
            assertTrue(remove(page, 1))
            page.list().row(next).requestFocus()
            answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
            idle()
            assertEquals(expected, page.focused())
        }
    }
}
