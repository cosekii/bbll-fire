package com.xx.blbl.playback

import android.app.Dialog
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.SleepTimer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

/** Coin and folder choosers of VideoReactions do not outlive the page or the video. */
class ReactionDialogLeaveTest : PageTest() {
    @Before
    fun signIn() {
        AppController.state().signedIn = true
        AppController.state().userId = 6L
    }

    @After
    fun signOut() {
        ShadowDialog.reset()
        AppController.state().signedIn = false
        AppController.state().userId = 0L
    }

    private fun latest(): Dialog? = ShadowDialog.getLatestDialog()

    private fun assertNoDialog() {
        val dialog = latest()
        assertTrue("no dialog should be showing, was $dialog", dialog == null || !dialog.isShowing)
    }

    private fun openMore(): VideoActionsDialog {
        start()
        ShadowDialog.reset()
        buttons.onButtonClick(2)
        idle()
        return latest() as VideoActionsDialog
    }

    private fun Dialog.press(id: Int) {
        requireViewById<View>(id).performClick()
        idle()
    }

    private fun Dialog.hold(id: Int) {
        requireViewById<View>(id).performLongClick()
        idle()
    }

    private fun folderAnswer() = json<BaseResponse<FavoriteFoldersWrapper>>(
        """{"code":0,"data":{"list":[{"id":77,"title":"a","fav_state":0},
            {"id":78,"title":"b","fav_state":0}]}}"""
    )

    private fun okResponse() = json<BaseResponse<Any>>("""{"code":0}""")

    private fun switchVideo() {
        val next = json<UgcEpisodeModel>("""{"aid":2,"bvid":"BV2","cid":22,"title":"next"}""")
        state.playEpisode(next)
        idle()
        assertEquals(2L, state.video?.aid)
    }

    private fun AlertDialog.accept() {
        getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
    }

    private fun AlertDialog.refuse() {
        getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
    }

    @Test
    fun coinChooserClosesWhenCastStopLeavesPage() {
        val more = openMore()
        more.hold(R.id.button_coin)
        val chooser = latest() as AlertDialog
        assertTrue(chooser.isShowing)

        CastPlayback(activity).castStop()
        idle()

        assertFalse(page.isOpen)
        assertFalse(more.isShowing)
        assertFalse("coin chooser closed with the page", chooser.isShowing)
        assertEquals("no coin given after leaving", 0, asked("giveCoin").size)
    }

    @Test
    fun coinChooserClosesWhenEpisodeSleepLeavesPage() {
        val more = openMore()
        more.hold(R.id.button_coin)
        val chooser = latest() as AlertDialog
        assertTrue(chooser.isShowing)

        page.sleep.select(SleepTimer.EPISODE)
        fake.end()
        idle()

        assertFalse(page.isOpen)
        assertFalse("coin chooser closed when episode sleep left", chooser.isShowing)
        assertEquals(0, asked("giveCoin").size)
    }

    @Test
    fun coinChooserClosesWhenVideoChanges() {
        val more = openMore()
        more.hold(R.id.button_coin)
        val chooser = latest() as AlertDialog
        assertTrue(chooser.isShowing)

        switchVideo()

        assertFalse("old actions panel closed on video switch", more.isShowing)
        assertFalse("coin chooser closed on video switch", chooser.isShowing)
        assertEquals("no coin given to a stale video", 0, asked("giveCoin").size)
    }

    @Test
    fun foldersAnswerAfterBackLeaveOpensNoDialog() {
        openMore().hold(R.id.button_collection)
        assertEquals(1, asked("getFavoriteFolders").size)

        activity.back()
        idle()
        assertFalse(page.isOpen)
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNoDialog()
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun foldersAnswerAfterCastStopOpensNoDialog() {
        openMore().hold(R.id.button_collection)
        assertEquals(1, asked("getFavoriteFolders").size)

        CastPlayback(activity).castStop()
        idle()
        assertFalse(page.isOpen)
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNoDialog()
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun keepAnswerAfterLeavingPlayerSendsNoCollection() {
        openMore().press(R.id.button_collection)
        assertEquals(1, asked("getFavoriteFolders").size)

        CastPlayback(activity).castStop()
        idle()
        assertFalse(page.isOpen)
        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNoDialog()
        assertEquals("no collection write from a late answer", 0, asked("collection").size)
    }

    @Test
    fun foldersAnswerAfterDismissingMoreOpensNoDialog() {
        val more = openMore()
        more.hold(R.id.button_collection)
        more.dismiss()
        idle()
        assertFalse(more.isShowing)
        assertTrue(page.isOpen)

        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNoDialog()
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun keepAnswerAfterDismissingMoreSendsNoCollection() {
        val more = openMore()
        more.press(R.id.button_collection)
        more.dismiss()
        idle()
        assertFalse(more.isShowing)

        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertEquals("closing more panel drops its pending keep", 0, asked("collection").size)
        assertNoDialog()
    }

    @Test
    fun foldersAnswerAfterSwitchingVideoOpensNoDialog() {
        openMore().hold(R.id.button_collection)
        switchVideo()

        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertNoDialog()
        assertEquals(0, asked("collection").size)
    }

    @Test
    fun keepAnswerAfterSwitchingVideoSendsNoCollection() {
        openMore().press(R.id.button_collection)
        switchVideo()

        answer("getFavoriteFolders", folderAnswer())
        idle()

        assertEquals(
            "no collection write for the video before the switch",
            0,
            asked("collection").size
        )
        assertNoDialog()
    }

    @Test
    fun coinWriteCallbackAfterLeavingOpensNoDialogAndWritesOnce() {
        openMore().press(R.id.button_coin)
        assertEquals(1, asked("giveCoin").size)

        CastPlayback(activity).castStop()
        idle()
        assertFalse(page.isOpen)
        answer("giveCoin", okResponse())
        idle()

        assertNoDialog()
        assertEquals(
            "a confirmed coin is not repeated or turned into a dialog",
            1,
            asked("giveCoin").size
        )
    }

    @Test
    fun currentVideoChoosesCoinsAndFoldersAndCancelWritesNothing() {
        val more = openMore()
        more.hold(R.id.button_coin)
        var chooser = latest() as AlertDialog
        chooser.listView.performItemClick(null, 0, 0)
        idle()
        chooser.accept()
        assertEquals(1, asked("giveCoin").last()[2])
        answer("giveCoin", okResponse())
        idle()

        more.hold(R.id.button_coin)
        chooser = latest() as AlertDialog
        chooser.refuse()
        assertEquals("cancelled coin chooser sends nothing", 1, asked("giveCoin").size)

        more.hold(R.id.button_collection)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        chooser = latest() as AlertDialog
        assertTrue(chooser.isShowing)
        chooser.accept()
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        answer("collection", okResponse())
        idle()

        val before = asked("collection").size
        more.hold(R.id.button_collection)
        answer("getFavoriteFolders", folderAnswer())
        idle()
        (latest() as AlertDialog).refuse()
        assertEquals("cancelled folder chooser sends nothing", before, asked("collection").size)
    }
}
