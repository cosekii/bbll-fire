package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.AllDynamicResponse
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FollowingResponse
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.home.DynamicFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowToast

private const val FOLLOWS = "getFollowing"
private const val EVERYBODY = "getAllDynamic"
private const val ONE = "getUserDynamic"

/** The newest videos of the uploaders one follows. */
class DynamicTest : ListTest() {
    private val DynamicFragment.authors: RecyclerView
        get() = requireView().findViewById(R.id.recyclerViewLeft)
    private val DynamicFragment.videos: RecyclerView
        get() = requireView().findViewById(R.id.recyclerViewRight)

    private fun RecyclerView.names(id: Int) =
        List(checkNotNull(adapter).itemCount) { row(it).label(id) }

    private fun DynamicFragment.names() = authors.names(R.id.text_name)

    private fun DynamicFragment.titles() =
        videos.names(R.id.textView).map { it.orEmpty().removePrefix("video ").toIntOrNull() }

    private fun DynamicFragment.chosen() =
        List(checkNotNull(authors.adapter).itemCount) { authors.row(it) }
            .indexOfFirst { it.isSelected && it.shown(R.id.indicator).single() }

    private val everybody get() = listOf(R.string.all_dynamic, R.string.all_posts).map(::text)

    private fun recent(vararg ids: Int) {
        val items = ids.map {
            """{"user_profile":{"info":{"uid":"$it","uname":"author $it","face":"//f"}}}"""
        }
        answer(FOLLOWS, json<BaseResponse<FollowingResponse>>("""{"data":{"items":$items}}"""))
        idle()
    }

    private fun follows(vararg ids: Int) {
        val items = ids.map { """{"mid":"$it","uname":"author $it"}""" }
        answer(FOLLOWS, json<BaseResponse<GetFollowUserWrapper>>("""{"data":{"list":$items}}"""))
        idle()
    }

    private fun all(ids: IntRange, offset: Long = 0) {
        val data = """{"data":{"items":${ids.map(::plain)},"offset":$offset}}"""
        answer(EVERYBODY, json<BaseResponse<AllDynamicResponse>>(data))
        idle()
    }

    private fun one(ids: IntRange) {
        val data = """{"data":{"archives":${ids.map(::plain)}}}"""
        answer(ONE, json<BaseResponse<UserDynamicResponse>>(data))
        idle()
    }

    private fun sent(request: String) = asked(request).last().dropLast(1)

    private fun open() = show(DynamicFragment())

    private fun DynamicFragment.choose(author: Int) {
        authors.row(author).performClick()
        idle()
    }

    /** The layout cannot ask for it before Android 12. */
    @Test
    fun theAuthorListKeepsItsRoundCorners() = assertTrue(open().authors.clipToOutline)

    @Test
    fun asksToSignIn() {
        val page = open()
        assertTrue(page.showsStatus())
        assertEquals(0, asked(FOLLOWS).size)
        account.signedIn = true
        page.reloadContent()
        assertFalse(page.showsStatus())
        assertEquals(1, asked(FOLLOWS).size)
    }

    @Test
    fun showsEverybodyFirst() = signedIn {
        val page = open()
        recent(1, 2)
        assertEquals(everybody + listOf("author 1", "author 2"), page.names())
        assertEquals(0, page.chosen())
        assertEquals(listOf<Any?>(1, null), sent(EVERYBODY))
        all(1..3, offset = 55)
        assertEquals(listOf(1, 2, 3), page.titles())
        page.videos.row(1).performClick()
        idle()
        assertTrue(activity.supportFragmentManager.fragments.last() is PlaybackFragment)
    }

    @Test
    fun loadsMoreVideos() = signedIn {
        val page = open()
        recent(1)
        all(1..30, offset = 55)
        assertEquals("not yet", 1, asked(EVERYBODY).size)
        page.videos.row(29)
        assertEquals(listOf<Any?>(2, 55L), sent(EVERYBODY))
        page.videos.row(0)
        page.videos.row(29)
        assertEquals("one at a time", 2, asked(EVERYBODY).size)
        fail(EVERYBODY, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        assertFalse("what it shows stays", page.showsStatus())
        page.videos.row(0)
        page.videos.row(29)
        assertEquals("the same page again", listOf<Any?>(2, 55L), sent(EVERYBODY))
        all(30..32, offset = 66)
        assertEquals("one video once", (1..32).toList(), page.titles())
        page.videos.row(0)
        page.videos.row(31)
        assertEquals(listOf<Any?>(3, 66L), sent(EVERYBODY))
        all(1..0)
        val count = asked(EVERYBODY).size
        page.videos.row(0)
        page.videos.row(31)
        assertEquals("that was the end", count, asked(EVERYBODY).size)
    }

    @Test
    fun showsOneAuthor() = signedIn {
        val page = open()
        recent(1, 2)
        val late = callback(EVERYBODY)
        page.choose(3)
        assertEquals(3, page.chosen())
        assertEquals(listOf<Any?>("2", 1, 20), sent(ONE))
        one(7..9)
        late.onResponse(json<BaseResponse<AllDynamicResponse>>("""{"data":{"items":[]}}"""))
        idle()
        assertEquals(listOf(7, 8, 9), page.titles())
        page.choose(0)
        assertEquals(0, page.chosen())
        assertEquals(listOf<Any?>(1, null), sent(EVERYBODY))
        fail(EVERYBODY, IOException())
        idle()
        assertFalse(page.showsStatus())
        assertEquals(text(R.string.no_connection), lastToast())
    }

    @Test
    fun addsEveryOtherFollow() = signedIn {
        account.userId = 5
        val page = open()
        recent(1, 2)
        all(1..3)
        assertEquals("as the list is short", listOf<Any?>("5", 1), sent(FOLLOWS))
        follows(2, 3)
        assertEquals(listOf("author 1", "author 2", "author 3"), page.names().drop(2))
        assertEquals(listOf<Any?>("5", 2), sent(FOLLOWS))
        fail(FOLLOWS, IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        page.choose(4)
        assertEquals("3", sent(ONE)[0])
    }

    private val refused =
        checkNotNull(ApiFailure.fromResponse(json<BaseBaseResponse>("""{"code":-412}""")))

    /** The list of all follows may work when the short one is refused. */
    @Test
    fun goesOnWithoutTheShortList() = signedIn {
        val page = open()
        fail(FOLLOWS, refused)
        idle()
        assertEquals(1, sent(FOLLOWS)[1])
        assertEquals(0, asked(EVERYBODY).size)
        follows(4)
        assertEquals(1, asked(EVERYBODY).size)
        all(1..2)
        assertEquals(listOf(1, 2), page.titles())
        assertEquals("author 4", page.names()[2])
        page.reloadContent()
        answer(FOLLOWS, json<BaseResponse<FollowingResponse>>("""{"data":{}}"""))
        idle()
        assertEquals(1, sent(FOLLOWS)[1])
        page.reloadContent()
        answer(FOLLOWS, json<BaseResponse<FollowingResponse>>("""{"code":-101,"message":"no"}"""))
        idle()
        assertEquals(1, sent(FOLLOWS)[1])
    }

    @Test
    fun saysWhyThereIsNothing() = signedIn {
        val page = open()
        fail(FOLLOWS, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        assertFalse(page.showsStatus())
        recent(1)
        ShadowToast.reset()
        fail(EVERYBODY, IOException())
        idle()
        assertTrue(page.showsStatus())
        assertEquals("once is enough", null, lastToast())
        page.reloadContent()
        fail(FOLLOWS, refused)
        fail(FOLLOWS, IOException())
        idle()
        assertTrue(page.showsStatus())
    }

    @Test
    fun showsTheAuthorsOfLastTime() = signedIn {
        open()
        recent(1, 2)
        waitFor("saves them") { account.cache.read("dynamicUserCacheList") != null }
        leave()
        idle()
        val page = open()
        waitFor("shows them") { page.names().size == 4 }
        assertEquals("author 2", page.names()[3])
    }

    @Test
    fun aNewAuthorListKeepsTheFocus() = signedIn {
        val page = open()
        recent(1, 2, 3)
        all(1..3)
        follows()
        page.authors.row(3).requestFocus()
        page.reloadContent()
        recent(4, 2)
        val focused = checkNotNull(page.authors.focusedChild)
        assertEquals(3, page.authors.getChildAdapterPosition(focused))
        assertEquals("author 2", page.names()[3])
    }

    @Test
    fun aRefreshStartsWithTheNewest() = signedIn {
        val page = open()
        recent(1)
        all(1..3, offset = 55)
        page.reloadContent()
        page.choose(0)
        all(1..30, offset = 66)
        page.videos.row(29)
        assertEquals(listOf<Any?>(2, 66L), sent(EVERYBODY))
        recent(1)
        assertEquals(listOf<Any?>(1, null), sent(EVERYBODY))
    }

    @Test
    fun aLateFailureKeepsTheSignInPrompt() = signedIn {
        val page = open()
        account.signedIn = false
        page.reloadContent()
        fail(FOLLOWS, IOException())
        idle()
        val message = page.requireView().findViewById<TextView>(R.id.text_error)
        assertEquals(text(R.string.need_sign_in), message.text)
    }

    @Test
    fun loadsAgain() = signedIn {
        val page = open()
        recent(1)
        all(1..3)
        page.followsEvents(FOLLOWS, "signIn", "updateUserInfo", "clickTab2", "keyMenuPress")
        val card = page.videos.row(2)
        card.requestFocus()
        show(QuietPage())
        leave()
        idle()
        assertTrue(card.isFocused)
    }
}
