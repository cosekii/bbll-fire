package com.xx.blbl.ui

import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchItemModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.ui.card.offerActions
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.search.SearchFragment
import com.xx.blbl.ui.user.WatchLaterFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

private const val LATER = "getLaterWatch"

/** What a long press on a video offers. */
class VideoMenuTest : SearchPageTest() {
    private fun View.hold(): AlertDialog? {
        performLongClick()
        idle()
        return dialog() as AlertDialog?
    }

    private fun AlertDialog.names() = List(listView.count) { "${listView.adapter.getItem(it)}" }

    private fun AlertDialog.choose(position: Int) {
        listView.performItemClick(null, position, position.toLong())
        idle()
    }

    private fun hot(video: String) = show(PopularVideosFragment()).also {
        answer(
            "getHotVideos",
            json<BaseResponse<ListDataModel<VideoModel>>>("""{"code":0,"data":{"list":[$video]}}""")
        )
        idle()
    }.list().row(0)

    private fun search(item: String) =
        show(SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }).run {
            answerAll("video" to listOf(item))
            found().row(0)
        }

    @Test
    fun putsAVideoAside() = signedIn {
        val menu = checkNotNull(hot(plain(7)).hold())
        assertEquals(listOf("稍后观看"), menu.names())
        menu.choose(0)
        val request = (asked("postForm").last()[0] as Array<*>).toList()
        assertEquals(listOf("x/v2/history/toview/add", "aid", "7"), request)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("已加入稍后观看", lastToast())
    }

    @Test
    fun theOpenListLoadsAgain() = signedIn {
        show(WatchLaterFragment())
        val before = asked(LATER).size
        show(QuietPage()) // The list lies under the page where the user chooses.
        offerActions(activity, VideoModel().apply { aid = 7 })
        idle()
        (dialog() as AlertDialog).choose(0)
        fail("postForm", IOException())
        idle()
        assertEquals("nothing changed", before, asked(LATER).size)
        offerActions(activity, VideoModel().apply { aid = 7 })
        idle()
        (dialog() as AlertDialog).choose(0)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(before + 1, asked(LATER).size)
    }

    @Test
    fun saysWhyItCouldNot() = signedIn {
        val card = hot(plain(7))
        checkNotNull(card.hold()).choose(0)
        answer("postForm", json<BaseBaseResponse>("""{"code":90001,"message":"列表已满"}"""))
        idle()
        assertEquals(true, "列表已满" in lastToast().orEmpty())
        checkNotNull(card.hold()).choose(0)
        fail("postForm", IOException())
        idle()
        assertEquals("网络连接失败，请检查网络后重试", lastToast())
    }

    @Test
    fun needsAnAccount() {
        checkNotNull(hot(plain(7)).hold()).choose(0)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(0, asked("postForm").size)
    }

    @Test
    fun aSearchResultToo() = signedIn {
        val menu = checkNotNull(search(item(3)).hold())
        assertEquals(listOf("稍后观看"), menu.names())
        menu.choose(0)
        assertEquals("3", (asked("postForm").last()[0] as Array<*>)[2])
    }

    @Test
    fun notALiveRoom() = signedIn {
        val room = SearchItemModel().apply {
            roomid = 8
            aid = 8
        }
        assertFalse(offerActions(activity, room))
        assertNull("without a number", hot("""{"title":"one"}""").hold())
    }
}
