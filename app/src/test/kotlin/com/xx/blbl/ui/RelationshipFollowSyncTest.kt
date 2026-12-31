package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.ui.dialog.OwnerDialog
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.RelationshipListFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FOLLOWING = "getFollowing"
private const val FOLLOWERS = "getFollower"
private const val MODIFY = "userRelationModify"
private const val EVENT = "userFollowChanged"

/** What following or unfollowing someone does to the relationship list underneath. */
class RelationshipFollowSyncTest : ListTest() {
    private fun openRelations(userId: String, type: Int): RelationshipListFragment = show(
        RelationshipListFragment().apply {
            arguments = bundleOf("userId" to userId, "type" to type)
        }
    )

    private fun answerUsers(method: String, vararg ids: String) {
        val list = ids.joinToString(",") { """{"mid":"$it","uname":"u$it"}""" }
        answer(method, json<BaseResponse<GetFollowUserWrapper>>("""{"data":{"list":[$list]}}"""))
        idle()
    }

    private fun RelationshipListFragment.ids() = rows.map { (it as UserInfoModel).mid }

    private fun answerModify(code: Int) {
        answer(MODIFY, json<BaseBaseResponse>("""{"code":$code,"message":"refused"}"""))
        idle()
    }

    @Test
    fun unfollowInUserSpaceDropsTheRowOnReturnWithoutReload() = signedIn {
        account.userId = 77
        val page = openRelations("77", 2)
        answerUsers(FOLLOWING, "5", "6")
        assertEquals(listOf("5", "6"), page.ids())

        page.list().row(0).performClick()
        idle()
        val space = activity.supportFragmentManager.fragments.last() as UserSpaceFragment
        assertTrue(page.isHidden)
        answer(
            "checkUserRelation",
            json<BaseResponse<CheckRelationModel>>("""{"data":{"attribute":2}}""")
        )
        idle()
        val button = space.list().row(0).findViewById<View>(R.id.button_follow)

        button.performClick()
        answerModify(22001)
        assertEquals("failed unfollow does not reload the list", 1, asked(FOLLOWING).size)

        button.performClick()
        answerModify(0)
        assertEquals("hidden unfollow does not reload page one", 1, asked(FOLLOWING).size)
        assertEquals(listOf("5", "6"), page.ids())

        activity.back()
        idle()
        assertFalse(page.isHidden)
        assertEquals(listOf("6"), page.ids())
        assertEquals(1, asked(FOLLOWING).size)
    }

    @Test
    fun ownerDialogAlreadyFollowedMarksButtonWithoutReloading() = signedIn {
        account.userId = 77
        val page = openRelations("77", 2)
        answerUsers(FOLLOWING, "5")
        val owner = json<OwnerModel>("""{"mid":"5","name":"Ann","face":"//f"}""")
        val dialog = OwnerDialog(activity, owner, video(2)) {}.apply {
            show()
            idle()
        }
        dialog.requireViewById<View>(R.id.button_follow).performClick()
        answerModify(22014)
        assertEquals(
            "22014 already followed counts as success without reloading a listed user",
            1,
            asked(FOLLOWING).size
        )
        val label = dialog.requireViewById<TextView>(R.id.text_follow).text.toString()
        assertEquals(text(R.string.followed), label)
        assertEquals(listOf("5"), page.ids())
        dialog.dismiss()
        idle()
    }

    @Test
    fun userFollowEventSkipsFollowersOtherPeopleAndOtherEvents() = signedIn {
        account.userId = 77
        openRelations("77", 1)
        answerUsers(FOLLOWERS, "5")
        ScreenEvents.post("$EVENT|5|0")
        idle()
        assertEquals("fans page skips", 1, asked(FOLLOWERS).size)
        assertEquals(0, asked(FOLLOWING).size)

        openRelations("5", 2)
        answerUsers(FOLLOWING, "8")
        ScreenEvents.post("$EVENT|5|0")
        idle()
        assertEquals("somebody else's following skips", 1, asked(FOLLOWING).size)

        val mine = openRelations("77", 2)
        answerUsers(FOLLOWING, "5")
        val ignored = listOf(
            "clickTab4",
            EVENT,
            "other|5|0",
            "$EVENT||0",
            "$EVENT|5|x",
            "$EVENT|9|0"
        )
        for (event in ignored) {
            ScreenEvents.post(event)
            idle()
        }
        assertEquals(
            "unrelated, invalid or unlisted unfollow does not reload",
            2,
            asked(FOLLOWING).size
        )
        assertEquals(listOf("5"), mine.ids())

        ScreenEvents.post("$EVENT|5|0")
        idle()
        assertEquals(emptyList<String>(), mine.ids())
        assertTrue(mine.showsStatus())
        assertEquals(2, asked(FOLLOWING).size)

        show(QuietPage())
        assertTrue(mine.isHidden)
        ScreenEvents.post("$EVENT|9|1")
        idle()
        assertEquals("new follow waits until back", 2, asked(FOLLOWING).size)
        leave()
        idle()
        assertEquals("new user reloads once back", 3, asked(FOLLOWING).size)
        answerUsers(FOLLOWING, "9")
        assertEquals(listOf("9"), mine.ids())
        assertFalse(mine.showsStatus())
    }
}
