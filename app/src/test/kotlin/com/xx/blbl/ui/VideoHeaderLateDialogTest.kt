package com.xx.blbl.ui

import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.ui.catalog.VideoDetailFragment
import com.xx.blbl.ui.navigation.ScreenNavigator
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** VideoReactions popups on a video detail page do not outlive it or cover another video. */
class VideoHeaderLateDialogTest : ListTest() {
    @Before
    fun signIn() {
        account.signedIn = true
        account.userId = 6L
    }

    @After
    fun signOut() {
        account.signedIn = false
        account.userId = 0L
        account.showVideoDetails = false
    }

    private fun shown(video: VideoModel = video()): VideoDetailFragment {
        val page = show(
            VideoDetailFragment().apply { arguments = bundleOf("model" to video) }
        )
        answer(
            "getVideoDetail",
            json<BaseResponse<VideoDetailModel>>("""{"code":0,"data":{"View":{"title":"t"}}}""")
        )
        idle()
        return page
    }

    private fun VideoDetailFragment.head(): View {
        list().scrollToPosition(0)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(0)).itemView
    }

    private fun VideoDetailFragment.press(id: Int) {
        head().findViewById<View>(id).performClick()
        idle()
    }

    private fun VideoDetailFragment.hold(id: Int) {
        head().findViewById<View>(id).performLongClick()
        idle()
    }

    private fun folderAnswer() = json<BaseResponse<FavoriteFoldersWrapper>>(
        """{"code":0,"data":{"list":[{"id":77,"title":"a","fav_state":0},
            {"id":78,"title":"b","fav_state":0}]}}"""
    )

    private fun okResponse() = json<BaseResponse<Any>>("""{"code":0}""")

    private fun AlertDialog.accept() {
        getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
    }

    private fun AlertDialog.refuse() {
        getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
    }

    @Test
    fun coinChooserClosesWhenDetailPageLeaves() {
        shown().hold(R.id.button_coin)
        val chooser = dialog() as AlertDialog
        assertTrue(chooser.isShowing)

        leave()
        idle()

        assertFalse("coin chooser closed with the detail page", chooser.isShowing)
        assertEquals("no coin given after leaving detail", 0, asked("giveCoin").size)
    }

    @Test
    fun coinChooserClosesWhenAnotherVideoOpensOverDetail() {
        val page = shown(video(1))
        page.hold(R.id.button_coin)
        val chooser = dialog() as AlertDialog
        assertTrue(chooser.isShowing)

        ScreenNavigator.openVideo(activity, video(2), false)
        idle()

        assertTrue("detail covered by the next player", page.isHidden)
        assertFalse("coin chooser closed when another video opened", chooser.isShowing)
        assertEquals(0, asked("giveCoin").size)
    }

    @Test
    fun foldersAnswerAfterLeavingDetailOpensNoDialog() {
        shown().hold(R.id.button_favorite)
        assertEquals(1, asked("getFavoriteFolders").size)

        leave()
        idle()
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNull("no folder chooser over the previous page", dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun keepAnswerAfterLeavingDetailWritesNoCollection() {
        shown().press(R.id.button_favorite)
        assertEquals(1, asked("getFavoriteFolders").size)

        leave()
        idle()
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNull(dialog())
        assertEquals("no collection write after leaving detail", 0, asked("collection").size)
    }

    @Test
    fun foldersAnswerOverAnotherVideoStaysQuietAndPageWorksOnReturn() {
        account.showVideoDetails = true
        val first = shown(video(1))
        first.hold(R.id.button_favorite)
        assertEquals(1, asked("getFavoriteFolders").size)

        ScreenNavigator.openVideo(activity, video(2), true)
        idle()
        assertTrue("second video detail covers the first", first.isHidden)
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNull("first video's chooser does not pop over the second video", dialog())
        assertEquals(0, asked("collection").size)

        leave()
        idle()
        assertFalse("back returns to the first detail page", first.isHidden)
        first.hold(R.id.button_favorite)
        assertEquals(2, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        val chooser = dialog()
        assertNotNull("choosing again on the visible page still opens the chooser", chooser)
        (chooser as AlertDialog).refuse()
        assertEquals("cancelling on return writes nothing", 0, asked("collection").size)
    }

    @Test
    fun keepAnswerOverAnotherVideoWritesNoCollection() {
        val first = shown(video(1))
        first.press(R.id.button_favorite)
        assertEquals(1, asked("getFavoriteFolders").size)

        ScreenNavigator.openVideo(activity, video(2), false)
        idle()
        assertTrue(first.isHidden)
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertEquals(
            "no collection write while another video is on top",
            0,
            asked("collection").size
        )
        assertNull(dialog())
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun staleFolderAnswersDoNotDisturbNewerRequestOnSamePage() {
        account.showVideoDetails = true
        val first = shown(video(1))
        first.hold(R.id.button_favorite)
        val stale = asked("getFavoriteFolders").last().last() as NetResultCallback<Any?>

        ScreenNavigator.openVideo(activity, video(2), true)
        idle()
        leave()
        idle()
        assertFalse(first.isHidden)

        val toast = lastToast()
        first.hold(R.id.button_favorite)
        assertEquals(2, asked("getFavoriteFolders").size)
        stale.onFailure(IOException())
        stale.onResponse(folderAnswer())
        idle()

        assertEquals("no toast from the old failed request", toast, lastToast())
        assertNull("no chooser from the old answer", dialog())
        first.hold(R.id.button_favorite)
        assertEquals("new request still loading", 2, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        (dialog() as AlertDialog).refuse()
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun currentDetailChoosesCoinsAndFoldersAndCancelWritesNothing() {
        val page = shown()
        page.hold(R.id.button_coin)
        var chooser = dialog() as AlertDialog
        chooser.listView.performItemClick(null, 0, 0)
        idle()
        chooser.accept()
        assertEquals(1, asked("giveCoin").last()[2])
        answer("giveCoin", okResponse())
        idle()

        page.hold(R.id.button_coin)
        chooser = dialog() as AlertDialog
        chooser.refuse()
        assertEquals("cancelled coin chooser sends nothing", 1, asked("giveCoin").size)

        page.hold(R.id.button_favorite)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        chooser = dialog() as AlertDialog
        assertTrue(chooser.isShowing)
        chooser.accept()
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        answer("collection", okResponse())
        idle()

        val before = asked("collection").size
        page.hold(R.id.button_favorite)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        (dialog() as AlertDialog).refuse()
        assertEquals("cancelled folder chooser sends nothing", before, asked("collection").size)
    }
}
