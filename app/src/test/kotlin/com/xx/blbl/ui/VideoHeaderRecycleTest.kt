package com.xx.blbl.ui

import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Folder answers of a detached or replaced VideoHeader neither write nor pop after leaving. */
class VideoHeaderRecycleTest : ListTest() {
    private val detailBody = """{"code":0,"data":{"View":{"title":"t","pages":[
        {"cid":11,"part":"one"},{"cid":12,"part":"two"}],"ugc_season":{"title":"s","sections":[
        {"episodes":[{"cid":11,"arc":{"aid":1,"bvid":"BV1","title":"p1"}},
        {"cid":12,"arc":{"aid":2,"bvid":"BV2","title":"p2"}}]}]}},
        "Related":[{"aid":7,"bvid":"BV7","title":"seven"},{"aid":8,"bvid":"BV8","title":"eight"}]}}"""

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
        val page = show(VideoDetailFragment().apply { arguments = bundleOf("model" to video) })
        answerDetail()
        assertEquals(4, page.list().adapter?.itemCount)
        return page
    }

    private fun answerDetail() {
        answer("getVideoDetail", json<BaseResponse<VideoDetailModel>>(detailBody))
        idle()
    }

    private fun VideoDetailFragment.head(): View {
        list().scrollToPosition(0)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(0)).itemView
    }

    private fun VideoDetailFragment.holdFavorite() {
        head().findViewById<View>(R.id.button_favorite).performLongClick()
        idle()
    }

    private fun VideoDetailFragment.pressFavorite() {
        head().findViewById<View>(R.id.button_favorite).performClick()
        idle()
    }

    /** Scrolls until row 0 is detached from the list and position 0 has no holder. */
    private fun scrollAway(page: VideoDetailFragment) {
        val first = page.head()
        val list = page.list()
        val last = checkNotNull(list.adapter).itemCount - 1
        repeat(10) {
            if (list.findViewHolderForAdapterPosition(0) != null) {
                list.scrollToPosition(last)
                list.scrollBy(0, 3000)
                idle()
            }
        }
        assertNull("row 0 holder not found", list.findViewHolderForAdapterPosition(0))
        assertNull("row 0 view detached", first.parent)
    }

    private fun folderAnswer() = json<BaseResponse<FavoriteFoldersWrapper>>(
        """{"code":0,"data":{"list":[{"id":77,"title":"a","fav_state":1},
            {"id":78,"title":"b","fav_state":1}]}}"""
    )

    private fun okResponse() = json<BaseResponse<Any>>("""{"code":0}""")

    private fun pendingFolders(): NetResultCallback<Any?> {
        assertEquals(1, asked("getFavoriteFolders").size)
        return callback("getFavoriteFolders")
    }

    private fun AlertDialog.accept() {
        getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
    }

    @Test
    fun longPressAnswerAfterScrollingAwayAndLeavingOpensNoDialog() {
        val page = shown()
        page.holdFavorite()
        val pending = pendingFolders()
        assertEquals(1, asked("getFavoriteFolders").size)

        scrollAway(page)
        leave()
        idle()
        pending.onResponse(folderAnswer())
        idle()

        assertNull("no chooser on the page after back", dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun singleTapAnswerAfterScrollingAwayAndLeavingWritesNoCollection() {
        val page = shown()
        page.pressFavorite()
        val pending = pendingFolders()

        scrollAway(page)
        leave()
        idle()
        pending.onResponse(folderAnswer())
        idle()

        assertEquals(
            "no collection write after scrolling header away and leaving",
            0,
            asked("collection").size
        )
        assertNull(dialog())
    }

    @Test
    fun failedFolderAnswerAfterScrollingAwayAndLeavingShowsNoToast() {
        val page = shown()
        page.holdFavorite()
        val pending = pendingFolders()
        val toast = lastToast()

        scrollAway(page)
        leave()
        idle()
        pending.onFailure(IOException())
        idle()

        assertEquals(toast, lastToast())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun longPressAnswerAfterScrollingAwayOverPlayerOpensNoDialog() {
        val page = shown(video(1))
        page.holdFavorite()
        val pending = pendingFolders()

        scrollAway(page)
        ScreenNavigator.openVideo(activity, video(2), false)
        idle()
        assertTrue(page.isHidden)
        pending.onResponse(folderAnswer())
        idle()

        assertNull("no chooser over the player", dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun singleTapAnswerAfterScrollingAwayOverNextVideoWritesNoCollection() {
        account.showVideoDetails = true
        val first = shown(video(1))
        first.pressFavorite()
        val pending = pendingFolders()

        scrollAway(first)
        ScreenNavigator.openVideo(activity, video(2), true)
        idle()
        assertTrue(first.isHidden)
        pending.onResponse(folderAnswer())
        idle()

        assertEquals(0, asked("collection").size)
        assertNull(dialog())
    }

    @Test
    fun removeFromFoldersAnswerAfterScrollingAwayAndLeavingOpensNoDialog() {
        val page = shown()
        answer(
            "hasCollection",
            json<BaseResponse<CheckFavoriteModel>>("""{"data":{"favoured":true}}""")
        )
        idle()
        page.pressFavorite()
        val pending = pendingFolders()

        scrollAway(page)
        leave()
        idle()
        pending.onResponse(folderAnswer())
        idle()

        assertNull(dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun folderAnswerAfterScrollingAwayAndActivityStopStaysQuiet() {
        val page = shown()
        page.holdFavorite()
        val pending = pendingFolders()

        scrollAway(page)
        controller.pause().stop()
        idle()
        pending.onResponse(folderAnswer())
        idle()

        assertNull(dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun folderAnswerAfterScrollingAwayAndReloadContentOpensNoDialog() {
        val page = shown()
        page.holdFavorite()
        val pending = pendingFolders()

        scrollAway(page)
        page.reloadContent()
        idle()
        answerDetail()
        pending.onResponse(folderAnswer())
        idle()

        assertNull(dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun folderAnswerOfReplacedHeaderDoesNotWriteOrPop() {
        val page = shown()
        page.holdFavorite()
        val pending = pendingFolders()

        page.reloadContent()
        idle()
        answerDetail()
        pending.onResponse(folderAnswer())
        idle()

        assertNull("old chooser does not pop after content reload", dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun detachedHeaderDropsPendingFolderAnswerAndNextChoiceSucceedsOnce() {
        val page = shown()
        page.holdFavorite()
        val stale = pendingFolders()

        scrollAway(page)
        stale.onResponse(folderAnswer())
        idle()
        assertNull("a detached header does not open its chooser", dialog())
        assertEquals(0, asked("collection").size)

        page.holdFavorite()
        assertEquals(2, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        (dialog() as AlertDialog).accept()
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        assertEquals(1, asked("collection").size)
        answer("collection", okResponse())
        idle()
        assertEquals(1, asked("collection").size)
    }

    @Test
    fun scrollingAwayClosesOpenFolderChooserWithoutWriting() {
        val page = shown()
        page.holdFavorite()
        answer("getFavoriteFolders", folderAnswer())
        idle()
        val chooser = dialog() as AlertDialog
        assertTrue(chooser.isShowing)

        scrollAway(page)

        assertFalse("detaching closes the open chooser", chooser.isShowing)
        assertNull(dialog())
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun favouriteSucceedsOnceAfterScrollingAwayOverNextVideoAndBack() {
        account.showVideoDetails = true
        val first = shown(video(1))
        first.holdFavorite()
        val stale = pendingFolders()

        scrollAway(first)
        ScreenNavigator.openVideo(activity, video(2), true)
        idle()
        assertTrue(first.isHidden)
        stale.onResponse(folderAnswer())
        idle()
        assertNull(dialog())
        assertEquals(0, asked("collection").size)

        leave()
        idle()
        assertFalse(first.isHidden)
        first.holdFavorite()
        assertEquals(2, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        (dialog() as AlertDialog).accept()
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        assertEquals(1, asked("collection").size)
        answer("collection", okResponse())
        idle()
        assertEquals(1, asked("collection").size)
    }

    @Test
    fun normalLongPressChoosesOnceAndWritesOnce() {
        val page = shown()
        page.holdFavorite()
        assertEquals(1, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        val chooser = dialog() as AlertDialog
        assertTrue(chooser.isShowing)
        chooser.accept()
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        assertEquals(1, asked("collection").size)
        answer("collection", okResponse())
        idle()
        assertFalse(chooser.isShowing)
        assertEquals(1, asked("collection").size)
    }

    @Test
    fun normalSingleTapKeepsOnceWithoutDialog() {
        val page = shown()
        page.pressFavorite()
        assertEquals(1, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        assertEquals(1, asked("collection").size)
        assertNull(dialog())
        answer("collection", okResponse())
        idle()
        assertEquals(1, asked("collection").size)
    }
}
