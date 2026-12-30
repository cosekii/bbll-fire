package com.xx.blbl.ui.screen

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.LaterWatchWrapper
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.ui.ScreenTest
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.user.WatchLaterFragment
import java.io.IOException
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOT = "getHotVideos"
private const val LATER = "getLaterWatch"

/** What every page and every list of pages does. */
class ScreensTest : ScreenTest() {
    private fun videos(from: Int, count: Int) = List(count) { video(from + it.toLong()) }

    private fun hot(from: Int, count: Int) = BaseResponse<ListDataModel<VideoModel>>().apply {
        data = json<ListDataModel<VideoModel>>("{}").apply {
            list = ArrayList(videos(from, count))
        }
    }

    private fun later(count: Int): BaseResponse<LaterWatchWrapper> {
        val list = (1..count).joinToString { """{"aid":$it,"title":"video $it"}""" }
        return json("""{"code":0,"data":{"list":[$list]}}""")
    }

    /** The home page behind asks for the same list. */
    private var askedBefore = 0

    private fun showHot(): PopularVideosFragment {
        val page = show(PopularVideosFragment())
        askedBefore = asked(HOT).size - 1
        return page
    }

    private fun pages() = asked(HOT).drop(askedBefore).map { it[0] }

    private fun PagedListFragment<*>.adapter() = checkNotNull(listAdapter)

    private fun PagedListFragment<*>.titles() =
        adapter().items.map { (it as VideoModel).title.orEmpty().removePrefix("video ") }

    private fun PagedListFragment<*>.message() =
        requireView().findViewById<TextView>(R.id.text_error).takeIf { it.isShown }?.text

    private fun PagedListFragment<*>.retry(): TextView =
        requireView().findViewById(R.id.button_retry)

    private fun PagedListFragment<*>.down() {
        val row = list().row(adapter().items.size - 1)
        row.requestFocus()
        assertEquals(row, row.focusSearch(View.FOCUS_DOWN))
        idle()
    }

    @Test
    fun loadsPagesWhileTheListScrolls() {
        val page = showHot()
        assertEquals(listOf(1), pages())
        assertTrue(page.loadingPage)
        answer(HOT, hot(1, 24))
        idle()
        assertEquals(24, page.titles().size)
        assertNull(page.message())
        assertEquals(1, pages().size)
        page.list().scrollToPosition(20)
        idle()
        assertEquals(listOf(1, 2), pages())
        // Nothing more is asked while that one runs.
        page.list().scrollToPosition(24)
        idle()
        assertEquals(2, pages().size)
        answer(HOT, hot(25, 3))
        idle()
        assertEquals((1..27).map { "$it" }, page.titles())
        assertEquals("the last page has no loading row", 27, page.adapter().itemCount)
        page.list().scrollToPosition(26)
        idle()
        assertEquals(2, pages().size)
        page.returnToTopNavigation()
        idle()
        assertEquals(0, (page.listLayout as LinearLayoutManager).findFirstVisibleItemPosition())
    }

    @Test
    fun downOnTheLastRowAsksAgain() {
        val page = showHot()
        answer(HOT, hot(1, 24))
        idle()
        page.list().scrollToPosition(20)
        idle()
        fail(HOT, IOException())
        idle()
        assertTrue(page.adapter().loadFailed())
        assertEquals(24, page.titles().size)
        page.down()
        assertEquals(listOf(1, 2, 2), pages())
        assertFalse(page.adapter().loadFailed())
        page.down()
        assertEquals("one at a time", 3, pages().size)
    }

    @Test
    fun saysWhyAPageIsEmpty() {
        val page = showHot()
        fail(HOT, IOException())
        idle()
        assertTrue(page.showsStatus())
        val failure = page.message().toString()
        assertTrue(failure.isNotEmpty())
        assertEquals("once is enough", null, lastToast())
        assertTrue(page.retry().isFocused)
        page.retry().performClick()
        idle()
        assertEquals(listOf(1, 1), pages())
        answer(HOT, json<BaseResponse<Any>>("""{"code":-412,"message":"no"}"""))
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        answer(HOT, hot(1, 0))
        idle()
        assertEquals(text(R.string.empty), page.message().toString())
        page.reloadContent()
        answer(HOT, hot(1, 2))
        idle()
        assertFalse(page.showsStatus())
        assertEquals(listOf("1", "2"), page.titles())
    }

    @Test
    fun ignoresAnswersForAClosedPage() {
        val page = showHot()
        val late = callback(HOT)
        activity.back()
        idle()
        assertNull(page.screenView)
        assertNull(page.listAdapter)
        late.onResponse(hot(1, 3))
        late.onFailure(IOException())
        idle()
        assertNull(page.listAdapter)
        assertNull(lastToast())
    }

    @Test
    fun answersMayComeFromAnotherThread() {
        val page = showHot()
        val answer = callback(HOT)
        thread { answer.onResponse(hot(1, 2)) }.join()
        assertEquals(0, page.titles().size)
        idle()
        assertEquals(2, page.titles().size)
    }

    @Test
    fun asksForTheAccount() {
        account.signedIn = false
        val page = show(WatchLaterFragment())
        assertEquals(text(R.string.need_sign_in), page.message().toString())
        assertEquals(text(R.string.sign_in), page.retry().text.toString())
        assertEquals(0, asked(LATER).size)
        page.retry().performClick()
        idle()
        assertTrue(activity.supportFragmentManager.fragments.last() is QrLoginFragment)
        activity.back()
        account.signedIn = true
        page.retry().performClick()
        idle()
        assertEquals(1, asked(LATER).size)
        fail(LATER, IOException())
        idle()
        assertEquals(text(R.string.retry), page.retry().text.toString())
    }

    /** Whichever comes first, the failure or the saved list. */
    @Test
    fun keepsTheSavedListOffline() {
        account.signedIn = true
        account.cache.write("watchLaterCacheList", ArrayList(videos(1, 3)))
        val page = show(WatchLaterFragment())
        fail(LATER, IOException())
        waitFor("the saved list") { page.titles().size == 3 && page.adapter().loadFailed() }
        assertFalse(page.showsStatus())
        page.down()
        assertEquals(2, asked(LATER).size)
        answer(LATER, later(2))
        idle()
        assertEquals(listOf("1", "2"), page.titles())
        waitFor("saves the new list") {
            (account.cache.read("watchLaterCacheList") as? List<*>)?.size == 2
        }
    }

    private fun WatchLaterFragment.remove(position: Int): AlertDialog {
        assertTrue(list().row(position).performLongClick())
        idle()
        return dialog() as AlertDialog
    }

    @Test
    fun removesARow() {
        account.signedIn = true
        val page = show(WatchLaterFragment())
        answer(LATER, later(2))
        idle()
        page.remove(1).getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
        assertEquals(0, asked("postForm").size)
        page.remove(1).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        val form = (asked("postForm").single()[0] as Array<*>).toList()
        assertEquals(listOf("x/v2/history/toview/del", "aid", "2"), form)
        answer("postForm", json<BaseBaseResponse>("""{"code":-1,"message":"no"}"""))
        idle()
        assertEquals(2, page.titles().size)
        val refused = lastToast()
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("已移除", lastToast())
        assertTrue(refused != lastToast())
        waitFor("one row left") { page.titles() == listOf("1") }
        page.remove(0).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(text(R.string.empty), page.message().toString())
    }

    /** A page with a title bar and a list under it. */
    class HeaderPage : BaseScreenFragment() {
        val seen = mutableListOf<String>()

        override fun layoutResource() = R.layout.fragment_base_list

        override fun hasToolbar() = true

        override fun bindScreen(view: View) = Unit

        override fun onMessageEvent(event: String) {
            seen += event
        }
    }

    @Test
    fun showsTheTitleAndLeaves() {
        val page = show(HeaderPage())
        val root = page.requireView()
        page.setScreenTitle("title")
        assertEquals("title", root.findViewById<TextView>(R.id.text_main_title).text.toString())
        assertTrue(root.findViewById<View>(R.id.top_bar).isShown)
        page.setLoading(true)
        assertTrue(root.findViewById<View>(R.id.loading_progress_bar).isShown)
        page.setLoading(false)
        assertFalse(root.findViewById<View>(R.id.loading_progress_bar).isShown)
        page.showError(null)
        assertEquals("", root.findViewById<TextView>(R.id.text_error).text.toString())
        ScreenEvents.post("a")
        thread { ScreenEvents.post("b") }.join()
        idle()
        assertEquals(listOf("a", "b"), page.seen)
        ScreenEvents.register(page)
        activity.back()
        idle()
        assertFalse(page.isAdded)
        ScreenEvents.post("c")
        page.setScreenTitle("gone")
        page.setLoading(true)
        page.showContent()
        assertEquals("registered once and gone with its page", 2, page.seen.size)
    }

    @Test
    fun theFocusWaitsForTheContentAndFollowsIt() {
        val page = show(HeaderPage())
        val root = page.requireView()
        val park = root.findViewById<View>(R.id.view_park)
        val list = page.list()
        assertTrue("while the page loads the focus waits on the parking spot", park.isFocused)
        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = HeaderRows()
        idle()
        page.showContent()
        idle()
        assertTrue("loaded: the focus lands on the first row to press", list.row(0).isFocused)
        assertFalse("the parking spot does not trap later keys", park.isFocusable)
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun backLeavesWhileThePageIsStillLoading() {
        val page = show(HeaderPage())
        assertTrue(page.requireView().findViewById<View>(R.id.view_park).isFocused)
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun aFocusTheUserMovedIsNotStolen() {
        val page = show(HeaderPage())
        val list = page.list()
        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = HeaderRows()
        idle()
        val row = list.row(3)
        row.requestFocus()
        page.showContent()
        idle()
        assertTrue("the row the user chose keeps the focus", row.isFocused)
    }

    @Test
    fun aChoiceBeforeTheAnswerIsNotStolen() {
        val page = show(HeaderPage())
        val group = page.requireView().findViewById<View>(R.id.button_group)
        group.isVisible = true
        group.requestFocus()
        idle()
        val list = page.list()
        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = HeaderRows()
        idle()
        page.showContent()
        idle()
        assertTrue("a button the user chose keeps the focus", group.isFocused)
    }

    @Test
    fun theTitleStartsAtTheScreenEdge() {
        val page = show(HeaderPage())
        val title = page.requireView().findViewById<TextView>(R.id.text_main_title)
        val margin = (title.layoutParams as ViewGroup.MarginLayoutParams).marginStart
        assertEquals(app.resources.getDimensionPixelSize(R.dimen.px80), margin)
    }

    private inner class HeaderRows : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 40

        override fun onCreateViewHolder(parent: ViewGroup, type: Int) = object :
            RecyclerView.ViewHolder(
                View(activity).apply {
                    minimumHeight = 300
                    isFocusable = true
                }
            ) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
    }
}
