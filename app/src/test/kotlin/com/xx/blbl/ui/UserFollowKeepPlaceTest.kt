package com.xx.blbl.ui

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.ui.dialog.OwnerDialog
import com.xx.blbl.ui.user.RelationshipListFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FOLLOWING = "getFollowing"
private const val MODIFY = "userRelationModify"

/** Unfollowing someone from a loaded relationship list keeps the list's place and its focus. */
class UserFollowKeepPlaceTest : ListTest() {
    private var served = 0

    private fun openList(): RelationshipListFragment = show(
        RelationshipListFragment().apply {
            arguments = bundleOf("userId" to "77", "type" to 0)
        }
    )

    @Suppress("UNCHECKED_CAST")
    private fun serveUsers(all: List<String>) {
        while (served < asked(FOLLOWING).size) {
            val call = asked(FOLLOWING)[served++]
            val page = call[1] as Int
            val slice = all.drop((page - 1) * 50).take(50)
            val rows = slice.joinToString(",") { """{"mid":"$it","uname":"u$it"}""" }
            val body = json<BaseResponse<GetFollowUserWrapper>>("""{"data":{"list":[$rows]}}""")
            (call.last() as NetResultCallback<Any?>).onResponse(body)
        }
        idle()
    }

    private fun loadThreePages(page: RelationshipListFragment, all: List<String>) {
        serveUsers(all)
        assertEquals(50, page.rows.size)
        for (expected in listOf(2, 3)) {
            page.list().scrollToPosition(page.rows.lastIndex)
            idle()
            serveUsers(all)
            assertEquals(expected, page.pageNumber)
        }
        assertEquals(150, page.rows.size)
        assertEquals(1, pageOnes())
    }

    private fun pageOnes() = asked(FOLLOWING).count { it[1] == 1 }

    private fun RelationshipListFragment.ids() = rows.map { (it as UserInfoModel).mid }

    private fun RelationshipListFragment.focusedPos() =
        list().run { focusedChild?.let(::getChildAdapterPosition) ?: -1 }

    private fun openSpace(page: RelationshipListFragment, position: Int): Button {
        val row = page.list().row(position)
        row.requestFocus()
        idle()
        assertEquals(position, page.focusedPos())
        row.performClick()
        idle()
        assertTrue(page.isHidden)
        answer(
            "checkUserRelation",
            json<BaseResponse<CheckRelationModel>>("""{"code":0,"data":{"attribute":2}}""")
        )
        idle()
        val space = activity.supportFragmentManager.fragments.last() as UserSpaceFragment
        return space.list().row(0).findViewById(R.id.button_follow)
    }

    private fun toggle(button: View) {
        button.performClick()
        idle()
    }

    private fun answerModify(code: Int) {
        answer(MODIFY, json<BaseBaseResponse>("""{"code":$code,"message":"refused"}"""))
        idle()
    }

    @Test
    fun unfollowOnPageThreeDropsOnlyThatRowAndKeepsFocusAndPages() = signedIn {
        account.userId = 77
        val page = openList()
        val all = (100..260).map { "$it" }
        loadThreePages(page, all)
        val before = page.ids()
        val target = 110
        assertEquals("210", before[target])

        val button = openSpace(page, target)
        toggle(button)
        answerModify(22001)
        assertEquals("a failed unfollow leaves every row", before, page.ids())
        assertEquals(1, pageOnes())

        toggle(button)
        answerModify(0)
        assertEquals("no page-one request is sent while away", 1, pageOnes())
        assertEquals("list is unchanged until returning", before, page.ids())

        activity.back()
        idle()
        assertFalse(page.isHidden)
        assertEquals(before - "210", page.ids())
        assertEquals("focus is on the row that moved up", target, page.focusedPos())
        assertEquals("211", page.ids()[page.focusedPos()])
        assertEquals(1, pageOnes())
        assertFalse(page.showsStatus())
    }

    @Test
    fun unfollowThenRefollowKeepsRowInPlaceAndFocus() = signedIn {
        account.userId = 77
        val page = openList()
        val all = (100..260).map { "$it" }
        loadThreePages(page, all)
        val before = page.ids()
        val target = 112

        val button = openSpace(page, target)
        toggle(button)
        answerModify(0)
        assertEquals(text(R.string.follow), button.text.toString())
        toggle(button)
        answerModify(0)
        assertEquals(text(R.string.followed), button.text.toString())
        assertEquals(listOf(2, 1), asked(MODIFY).map { it[1] })

        activity.back()
        idle()
        assertFalse(page.isHidden)
        assertEquals("cancel then refollow leaves every row in place", before, page.ids())
        assertEquals(target, page.focusedPos())
        assertEquals(1, pageOnes())
    }

    @Test
    fun unfollowFailureKeepsListAndFocusUnchanged() = signedIn {
        account.userId = 77
        val page = openList()
        val all = (100..260).map { "$it" }
        loadThreePages(page, all)
        val before = page.ids()
        val target = 103

        val button = openSpace(page, target)
        toggle(button)
        fail(MODIFY, IOException())
        idle()
        toggle(button)
        answerModify(22001)
        assertEquals(text(R.string.followed), button.text.toString())

        activity.back()
        idle()
        assertEquals(before, page.ids())
        assertEquals(target, page.focusedPos())
        assertEquals(1, pageOnes())
        assertFalse(page.showsStatus())
    }

    @Test
    fun removingTheLastRowFocusesTheNewLastRow() = signedIn {
        account.userId = 77
        val page = openList()
        serveUsers(listOf("101", "102", "103"))
        assertEquals(3, page.rows.size)
        assertFalse(page.hasMore())

        val button = openSpace(page, 2)
        toggle(button)
        answerModify(0)
        activity.back()
        idle()

        assertEquals(listOf("101", "102"), page.ids())
        assertEquals(1, page.focusedPos())
        assertFalse(page.showsStatus())
        assertEquals(1, asked(FOLLOWING).size)
    }

    @Test
    fun removingTheOnlyRowShowsTheEmptyStateWithoutReloading() = signedIn {
        account.userId = 77
        val page = openList()
        serveUsers(listOf("101"))

        val button = openSpace(page, 0)
        toggle(button)
        answerModify(0)
        activity.back()
        idle()

        assertTrue(page.rows.isEmpty())
        assertTrue(page.showsStatus())
        val label = page.requireView().findViewById<TextView>(R.id.text_error).text.toString()
        assertEquals(text(R.string.empty), label)
        assertEquals(1, asked(FOLLOWING).size)
    }

    @Test
    fun ownerDialogUnfollowDropsTheRowWithoutReload() = signedIn {
        account.userId = 77
        val page = openList()
        serveUsers(listOf("101", "102"))
        val owner = json<OwnerModel>("""{"mid":"101","name":"Ann"}""")
        val dialog = OwnerDialog(activity, owner, video(2)) {}.apply {
            show()
            idle()
        }
        answer(
            "checkUserRelation",
            json<BaseResponse<CheckRelationModel>>("""{"code":0,"data":{"attribute":2}}""")
        )
        idle()
        dialog.requireViewById<View>(R.id.button_follow).performClick()
        answerModify(0)
        assertEquals(listOf("102"), page.ids())
        assertEquals(1, asked(FOLLOWING).size)
        dialog.dismiss()
        idle()
    }
}
