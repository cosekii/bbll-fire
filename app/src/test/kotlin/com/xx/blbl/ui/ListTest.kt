package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.HistoryListResponse
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** For pages that show a list. */
abstract class ListTest : ScreenTest() {
    @After
    fun resetSettings() {
        account.continuationMode = 0
    }

    protected fun plain(id: Int) = """{"aid":$id,"bvid":"BV$id","title":"video $id"}"""

    protected fun watched(rows: List<String>): BaseResponse<HistoryListResponse> =
        json("""{"code":0,"data":{"list":$rows}}""")

    protected fun entry(id: Int, more: String = "", business: String = "archive") =
        """{"title":"video $id","view_at":$id,"kid":${id + 500},
        "history":{"oid":$id,"cid":1,"business":"$business"}$more}"""

    protected val PagedListFragment<*>.rows get() = checkNotNull(listAdapter).items

    protected fun PagedListFragment<*>.titles() = rows.map {
        val title = (it as? VideoModel)?.title ?: (it as HistoryVideoModel).title
        title.orEmpty().removePrefix("video ")
    }

    protected fun PagedListFragment<*>.shows(vararg titles: Any) =
        waitFor("shows ${titles.toList()}") { titles() == titles.map { "$it" } }

    protected fun PagedListFragment<*>.focused(): String? {
        val list = list()
        val row = list.focusedChild ?: return null
        return titles().getOrNull(list.getChildAdapterPosition(row))
    }

    protected fun PagedListFragment<*>.hasMore() =
        checkNotNull(listAdapter).run { itemCount > items.size }

    protected fun View.label(id: Int) =
        findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    protected fun View.texts() = listOf(
        R.id.textView,
        R.id.textView_owner,
        R.id.text_play_count,
        R.id.text_danmaku_count,
        R.id.text_duration
    ).map { label(it) }

    protected fun View.shown(vararg ids: Int) =
        ids.map { findViewById<View>(it).visibility == View.VISIBLE }

    protected fun leave() = activity.onBackPressed()

    protected fun signedIn(test: () -> Unit) {
        account.signedIn = true
        test()
    }

    /** The events that load a page again. */
    protected fun BaseScreenFragment.followsEvents(request: String, vararg events: String) {
        for (event in events) {
            val sent = asked(request).size
            ScreenEvents.post(event)
            idle()
            assertEquals(event, sent + 1, asked(request).size)
        }
        val sent = asked(request).size
        ScreenEvents.post("clickTab9")
        show(QuietPage())
        events.forEach(ScreenEvents::post)
        idle()
        assertEquals("not while it is hidden", sent, asked(request).size)
        leave()
        idle()
        assertTrue(isVisible)
    }

    class QuietPage : BaseScreenFragment() {
        override fun layoutResource() = R.layout.fragment_base_list

        override fun bindScreen(view: View) = Unit
    }

    protected fun remove(page: PagedListFragment<*>, position: Int): Boolean {
        page.list().row(position).performLongClick()
        idle()
        val dialog = dialog() as AlertDialog? ?: return false
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        return true
    }
}
