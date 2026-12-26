@file:Suppress("DEPRECATION")

package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.channel.ChannelVideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.network.response.GetVideoByChannelWrapper
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.catalog.ChannelVideosFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.user.RelationshipListFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VIDEOS = "getUserDynamic"
private const val RELATION = "checkUserRelation"
private const val SPACE = "getUserSpace"
private const val FOLLOW = "userRelationModify"
private const val CHANNEL = "getVideosByNewChannel"

/** The page of a user, the lists of users and the videos under a tag. */
class PeopleTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private fun space() = show(
        UserSpaceFragment().apply {
            arguments = bundleOf("mid" to "5", "name" to "Ann", "avatar" to "//a")
        }
    )

    private fun videos(ids: Iterable<Int>) {
        val answer = """{"data":{"archives":${ids.map(::plain)}}}"""
        answer(VIDEOS, json<BaseResponse<UserDynamicResponse>>(answer))
        idle()
    }

    private fun UserSpaceFragment.titles(rows: IntRange) =
        rows.map { list().row(it).label(R.id.textView)?.removePrefix("video ") }

    private val UserSpaceFragment.button get() =
        list().row(0).findViewById<TextView>(R.id.button_follow)

    private fun relation(attribute: Int) {
        val answer = """{"data":{"attribute":$attribute}}"""
        answer(RELATION, json<BaseResponse<CheckRelationModel>>(answer))
        idle()
    }

    @Test
    fun showsAUserAboveTheVideos() {
        val page = space()
        assertEquals(listOf<Any?>("5", 1, 20), asked(VIDEOS).last().dropLast(1))
        videos(1..20)
        val layout = page.list().layoutManager as GridLayoutManager
        assertEquals(listOf(4, 1), listOf(0, 1).map(layout.spanSizeLookup::getSpanSize))
        val header = page.list().row(0)
        assertEquals("Ann", header.label(R.id.text_title))
        assertEquals(null, header.label(R.id.text_subtitle))
        val info = """{"data":{"name":"Anna","sign":"hello","face":"//f","top_photo":"//t"}}"""
        answer(SPACE, json<BaseResponse<UserSpaceInfo>>(info))
        idle()
        assertEquals("Anna", header.label(R.id.text_title))
        assertEquals("hello", header.label(R.id.text_subtitle))
        assertEquals((1..20).map { "$it" }, page.titles(1..20))
        assertEquals(2, asked(VIDEOS).last()[1])
        fail(VIDEOS, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        page.list().scrollToPosition(0)
        idle()
        page.list().scrollToPosition(20)
        idle()
        assertEquals("tries the same page again", 2, asked(VIDEOS).last()[1])
        videos(21..22)
        assertEquals(listOf("20", "21", "22"), page.titles(20..22))
        val sent = asked(VIDEOS).size
        videos(emptyList())
        page.list().scrollToPosition(0)
        page.list().scrollToPosition(22)
        idle()
        assertEquals("that was the end", sent, asked(VIDEOS).size)
    }

    @Test
    fun followsAUser() {
        val page = space()
        videos(1..1)
        page.button.performClick()
        assertTrue("before the relation is known", asked(FOLLOW).isEmpty())
        relation(0)
        assertEquals(text(R.string.follow), "${page.button.text}")
        page.button.performClick()
        assertEquals(listOf<Any?>("5", 1), asked(FOLLOW).last().dropLast(1))
        answer(FOLLOW, json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(text(R.string.followed), "${page.button.text}")
        page.button.performClick()
        assertEquals(2, asked(FOLLOW).last()[1])
        fail(FOLLOW, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        answer(FOLLOW, json<BaseBaseResponse>("""{"code":22,"message":"not now"}"""))
        idle()
        assertEquals("not now（22）", lastToast())
        assertEquals(text(R.string.followed), "${page.button.text}")
        relation(6)
        assertEquals(text(R.string.follow_as_friend), "${page.button.text}")
        fail(RELATION, IOException())
        fail(SPACE, IOException())
        idle()
        assertEquals("Ann", page.list().row(0).label(R.id.text_title))
    }

    @Test
    fun opensAVideoOfAUser() {
        val page = space()
        fail(VIDEOS, IOException())
        idle()
        assertTrue(page.showsStatus())
        val sent = asked(SPACE).size
        page.reloadContent()
        videos(1..3)
        assertFalse(page.showsStatus())
        assertTrue("asks who it is again", asked(SPACE).size > sent)
        relation(2)
        assertEquals(text(R.string.followed), "${page.button.text}")
        val card = page.list().row(2)
        card.requestFocus()
        card.performClick()
        idle()
        assertTrue(opened is PlaybackFragment)
        assertEquals(2L, (opened.arguments?.getSerializable("model") as VideoModel).aid)
        leave()
        idle()
        assertTrue("the focus comes back", card.isFocused)
        val back: View = page.requireView().findViewById(R.id.button_back_1)
        back.performClick()
        idle()
        assertFalse(page.isAdded)
    }

    private fun people(type: Int) = show(
        RelationshipListFragment().apply {
            arguments = bundleOf("userId" to "5", "type" to type)
        }
    )

    private fun users(request: String, ids: Iterable<Int>) {
        val list = ids.map { """{"mid":"$it","uname":"u$it","sign":"s$it","face":"//$it"}""" }
        answer(request, json<BaseResponse<GetFollowUserWrapper>>("""{"data":{"list":$list}}"""))
        idle()
    }

    private fun RelationshipListFragment.ids() = rows.map { (it as UserInfoModel).mid }

    @Test
    fun listsTheFollowers() {
        val request = "getFollower"
        val page = people(1)
        assertEquals(text(R.string.my_follower), page.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>("5", 1), asked(request).last().dropLast(1))
        assertEquals(8, page.spanCount())
        users(request, 1..50)
        page.list().scrollToPosition(49)
        idle()
        assertEquals(2, asked(request).last()[1])
        val busy = ApiFailure.fromResponse(json<BaseBaseResponse>("""{"code":-502}"""))
        fail(request, checkNotNull(busy))
        idle()
        assertEquals(1, page.pageNumber)
        assertTrue("DOWN tries again", page.hasMore())
        page.loadPage(++page.pageNumber)
        users(request, 51..52)
        assertEquals((1..52).map { "$it" }, page.ids())
        assertTrue("a short page may be followed by another", page.hasMore())
        page.loadPage(++page.pageNumber)
        users(request, emptyList())
        assertFalse(page.hasMore())
        val card = page.list().row(1)
        assertEquals("u2" to "s2", card.label(R.id.textView) to card.label(R.id.text_sub))
        card.performClick()
        idle()
        val user = (opened as UserSpaceFragment).requireArguments()
        assertEquals("2, u2, //2", listOf("mid", "name", "avatar").joinToString { "${user[it]}" })
    }

    @Test
    fun saysWhyAListOfPeopleIsHidden() {
        val request = "getFollowing"
        val page = people(2)
        assertEquals(text(R.string.my_following), page.requireView().label(R.id.text_main_title))
        val refusal = """{"code":22115,"message":"private"}"""
        answer(request, json<BaseResponse<GetFollowUserWrapper>>(refusal))
        idle()
        assertTrue(page.showsStatus())
        assertTrue(page.requireView().label(R.id.text_error).orEmpty().startsWith("private"))
        page.reloadContent()
        users(request, emptyList())
        assertTrue(page.showsStatus())
        page.reloadContent()
        fail(request, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        users(request, 1..3)
        assertFalse(page.showsStatus())
        assertFalse(page.hasMore())
    }

    private fun tagged(ids: Iterable<Int>, offset: String) {
        val list = ids.map {
            """{"bvid":"BV1GJ411x7h7","name":"video $it","author_id":"4","author_name":"Bob",
            "duration":"3:20","view_count":"1万","danmaku":12345}"""
        }
        val answer = """{"data":{"offset":"$offset","list":$list}}"""
        answer(CHANNEL, json<BaseResponse<GetVideoByChannelWrapper>>(answer))
        idle()
    }

    @Test
    fun showsTheVideosUnderATag() {
        val page = show(
            ChannelVideosFragment().apply {
                arguments = bundleOf("title" to "cats", "tagId" to 9L)
            }
        )
        assertEquals("cats", page.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>(9L, "", 30), asked(CHANNEL).last().dropLast(1))
        tagged(1..30, "next")
        val card = page.list().row(0)
        assertEquals(listOf("video 1", "Bob", "1万", "1.2万", "3:20"), card.texts())
        page.list().scrollToPosition(29)
        idle()
        assertEquals("next", asked(CHANNEL).last()[1])
        fail(CHANNEL, IOException())
        idle()
        assertFalse(page.showsStatus())
        page.loadPage(++page.pageNumber)
        tagged(31..32, "last")
        assertEquals((1..32).map { "video $it" }, page.rows.map { (it as ChannelVideoModel).name })
        page.list().row(1).performClick()
        idle()
        val video = opened.arguments?.getSerializable("model") as VideoModel
        assertEquals("80433022, BV1GJ411x7h7, video 2", video.run { "$aid, $bvid, $title" })
        assertEquals("4, Bob", video.owner?.run { "$mid, $name" })
        leave()
        idle()
        page.reloadContent()
        assertEquals("", asked(CHANNEL).last()[1])
        fail(CHANNEL, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        tagged(1..1, "")
        assertFalse(page.showsStatus())
    }
}
