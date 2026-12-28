package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.xx.blbl.R
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FollowGroup
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.ui.user.RelationshipListFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The groups that the user put the people they follow into. */
class FollowGroupsTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private fun people(type: Int) = show(
        RelationshipListFragment().apply {
            arguments = bundleOf("userId" to "5", "type" to type)
        }
    )

    private fun RelationshipListFragment.ids() = rows.map { (it as UserInfoModel).mid }

    private fun everybody(ids: Iterable<Int>) {
        val list = ids.map { """{"mid":"$it"}""" }
        val answer = """{"data":{"list":$list}}"""
        answer("getFollowing", json<BaseResponse<GetFollowUserWrapper>>(answer))
        idle()
    }

    @Test
    fun showsOneGroupOfThoseTheUserFollows() {
        val groups = "getFollowGroups"
        val members = "getFollowGroup"
        val button = { opened.requireView().findViewById<TextView>(R.id.button_group) }
        account.userId = 6
        people(2)
        assertFalse("somebody else's groups are not shown", button().isShown)
        account.userId = 5
        people(1)
        assertFalse("followers have no groups", button().isShown)
        val page = people(2)
        everybody(1..50)

        fun choose(position: Int) {
            button().performClick()
            button().performClick()
            val close = """{"tagid":-10,"name":"close","count":51}"""
            val rows = """$close,{"tagid":9,"name":"b","count":0}"""
            answer(groups, json<BaseResponse<List<FollowGroup>>>("""{"data":[$rows]}"""))
            idle()
            val list = (dialog() as AlertDialog).listView
            assertEquals(
                listOf(text(R.string.all_groups), "close（51）", "b（0）"),
                List(list.count) { "${list.getItemAtPosition(it)}" }
            )
            list.performItemClick(list.getChildAt(position), position, position.toLong())
            idle()
        }

        fun group(ids: Iterable<Int>) {
            val list = ids.map { """{"mid":"$it","uname":"u$it"}""" }
            answer(members, json<BaseResponse<List<UserInfoModel>>>("""{"data":$list}"""))
            idle()
        }
        button().performClick()
        fail(groups, IOException())
        idle()
        assertEquals(50, page.rows.size)
        val sent = asked(groups).size
        choose(1)
        assertEquals("one request for two presses", sent + 1, asked(groups).size)
        assertEquals("close", "${button().text}")
        assertTrue("the others are gone at once", page.rows.isEmpty())
        assertEquals(listOf<Any?>(-10L, 1), asked(members).last().dropLast(1))
        group(1..50)
        page.list().scrollToPosition(49)
        idle()
        assertEquals(listOf<Any?>(-10L, 2), asked(members).last().dropLast(1))
        group(51..51)
        assertEquals((1..51).map { "$it" }, page.ids())
        assertFalse(page.hasMore())
        choose(2)
        fail(members, IOException())
        idle()
        assertTrue(page.showsStatus())
        choose(2)
        group(emptyList())
        assertTrue(page.showsStatus())
        choose(0)
        everybody(1..3)
        assertFalse(page.showsStatus())
        assertEquals(listOf("1", "2", "3"), page.ids())
        assertEquals(text(R.string.all_groups), "${button().text}")
    }

    @Test
    fun asksForTheGroupsAgainAfterLeavingThePage() {
        account.userId = 5
        val page = people(2)
        page.requireView().findViewById<View>(R.id.button_group).performClick()
        activity.supportFragmentManager.run {
            beginTransaction().detach(page).commitNow()
            beginTransaction().attach(page).commitNow()
        }
        idle()
        val sent = asked("getFollowGroups").size
        page.requireView().findViewById<View>(R.id.button_group).performClick()
        assertEquals(sent + 1, asked("getFollowGroups").size)
    }
}
