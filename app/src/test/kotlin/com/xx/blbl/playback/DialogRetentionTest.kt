package com.xx.blbl.playback

import android.app.Dialog
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.dialog.OwnerDialog
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.EpisodePicker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

/** Closed dialogs that switched an episode or a person must not pile up on the open page. */
class DialogRetentionTest : PageTest() {
    private val partsJson =
        """[{"cid":11,"part":"one"},{"cid":12,"part":"two"},{"cid":13,"part":"three"}]"""

    @After
    fun resetDialogs() {
        ShadowDialog.reset()
    }

    private fun held(): Set<Dialog> = get(page, "dialogs")

    private fun closedHeld() = held().count { !it.isShowing }

    private fun draw(list: RecyclerView) {
        val size = View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        list.measure(size, size)
        list.layout(0, 0, 2000, 2000)
    }

    @Test
    fun partSwitchesDoNotRetainClosedPickers() {
        start()
        state.parts = json(partsJson)
        val counts = mutableListOf<Int>()
        for (round in 0 until ROUNDS) {
            buttons.onButtonClick(0)
            val shown = checkNotNull(ShadowDialog.getLatestDialog())
            assertTrue("picker shown in round $round", shown is EpisodePicker && shown.isShowing)
            assertFalse(fake.playWhenReady)
            val index = round % 2 + 1
            val list = shown.requireViewById<RecyclerView>(R.id.recyclerView)
            draw(list)
            val row = checkNotNull(list.findViewHolderForAdapterPosition(index))
            row.itemView.requireViewById<View>(R.id.click_view).performClick()
            idle()
            assertFalse("picker dismissed in round $round", shown.isShowing)
            assertEquals(11L + index, state.video?.cid)
            assertFalse("the old part stays silent", fake.playWhenReady)
            assertNull(page.episodePicker)
            counts += closedHeld()
        }
        println("RETAINED_CLOSED picker $counts")
        assertEquals("closed pickers still held per round", List(ROUNDS) { 0 }, counts)
        assertTrue("all dialogs closed after each switch", held().isEmpty())
    }

    @Suppress("DEPRECATION")
    @Test
    fun staffPicksDoNotRetainClosedChoiceOrOwnerDialogs() {
        start()
        state.video = video(
            more = ""","owner":{"mid":"3","name":"Ann"},"staff":[
            {"mid":"3","title":"UP主","name":"Ann"},{"mid":"4","title":"剪辑","name":"Bob"}]"""
        )
        val afterPick = mutableListOf<Int>()
        val afterClose = mutableListOf<Int>()
        for (round in 0 until ROUNDS) {
            val playing = round % 2 == 0
            if (playing) page.player?.play() else page.player?.pause()
            if (playing) buttons.onButtonClick(1) else buttons.onMenuDown()
            val choice = checkNotNull(ShadowDialog.getLatestDialog()) as AlertDialog
            assertTrue(choice.isShowing)
            assertFalse("staff chooser pauses playback", fake.playWhenReady)
            choice.listView.performItemClick(null, 1, 1)
            idle()
            assertFalse("chooser closed after picking staff", choice.isShowing)
            val ownerDialog = checkNotNull(ShadowDialog.getLatestDialog())
            assertTrue(ownerDialog is OwnerDialog && ownerDialog.isShowing)
            assertFalse("OwnerDialog pauses again", fake.playWhenReady)
            afterPick += closedHeld()
            ownerDialog.onBackPressed()
            idle()
            assertFalse(ownerDialog.isShowing)
            assertEquals("resumes only when it played before", playing, fake.playWhenReady)
            afterClose += closedHeld()
        }
        println("RETAINED_CLOSED staffAfterPick $afterPick")
        println("RETAINED_CLOSED staffAfterClose $afterClose")
        assertEquals("closed choosers held after pick", List(ROUNDS) { 0 }, afterPick)
        assertEquals(
            "closed choosers held after OwnerDialog closed",
            List(ROUNDS) { 0 },
            afterClose
        )
        assertTrue(held().isEmpty())
    }

    @Test
    fun ownerVideoSwitchesDoNotRetainClosedOwnerDialogs() {
        start()
        state.video = video(more = ""","owner":{"mid":"3","name":"owner"}""")
        val counts = mutableListOf<Int>()
        for (round in 0 until ROUNDS) {
            buttons.onButtonClick(1)
            val shown = checkNotNull(ShadowDialog.getLatestDialog()) as OwnerDialog
            assertTrue(shown.isShowing)
            assertFalse(fake.playWhenReady)
            val aid = 100L + round
            val videos = """{"data":{"archives":[
                {"aid":$aid,"cid":${aid + 100},"owner":{"mid":"3","name":"owner"}}]}}"""
            answer("getUserDynamic", json<BaseResponse<UserDynamicResponse>>(videos))
            idle()
            val list = shown.requireViewById<RecyclerView>(R.id.recyclerView)
            draw(list)
            val card = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
            card.requireViewById<View>(R.id.click_view).performClick()
            idle()
            assertFalse("OwnerDialog closed in round $round", shown.isShowing)
            assertEquals(aid, state.video?.aid)
            assertFalse("the old video stays silent", fake.playWhenReady)
            counts += closedHeld()
        }
        println("RETAINED_CLOSED ownerVideo $counts")
        assertEquals("closed OwnerDialogs still held per round", List(ROUNDS) { 0 }, counts)
        assertTrue(held().isEmpty())
    }

    @Suppress("DEPRECATION")
    @Test
    fun cancelKeepsFocusAndResumeAndLeavingStillClosesDialogs() {
        open(
            Bundle().apply {
                putSerializable(
                    "model",
                    video(more = ""","owner":{"mid":"3","name":"owner"}""")
                )
            },
            useFakeView = false
        )
        state.parts = json(partsJson)
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(500)
        val view = checkNotNull(page.playerView)
        view.showController()
        view.appController.setShown(true, R.id.button_choose_episode, R.id.button_up_info)
        idle(100)

        val episodeButton = view.appController.findViewById<View>(R.id.button_choose_episode)
        assertTrue(episodeButton.requestFocus())
        idle(100)
        assertTrue(episodeButton.performClick())
        idle(200)
        val picker = checkNotNull(ShadowDialog.getLatestDialog())
        assertTrue(picker is EpisodePicker && picker.isShowing)
        assertFalse(fake.playWhenReady)
        picker.onBackPressed()
        idle(300)
        assertFalse(picker.isShowing)
        assertTrue("cancelled picker resumes playback", fake.playWhenReady)
        assertTrue("focus returns to episode button", episodeButton.isFocused)
        assertEquals(0, closedHeld())

        val upButton = view.appController.findViewById<View>(R.id.button_up_info)
        assertTrue(upButton.requestFocus())
        idle(100)
        assertTrue(upButton.performClick())
        idle(200)
        val owner = checkNotNull(ShadowDialog.getLatestDialog())
        assertTrue(owner is OwnerDialog && owner.isShowing)
        assertFalse(fake.playWhenReady)
        owner.onBackPressed()
        idle(300)
        assertFalse(owner.isShowing)
        assertTrue("cancelled owner dialog resumes playback", fake.playWhenReady)
        assertTrue("focus returns to owner button", upButton.isFocused)
        assertEquals(0, closedHeld())

        // Switch once through the picker, then leave with another picker still open.
        buttons.onButtonClick(0)
        val first = checkNotNull(ShadowDialog.getLatestDialog())
        val list = first.requireViewById<RecyclerView>(R.id.recyclerView)
        draw(list)
        val row = checkNotNull(list.findViewHolderForAdapterPosition(1))
        row.itemView.requireViewById<View>(R.id.click_view).performClick()
        idle()
        assertFalse(first.isShowing)

        buttons.onButtonClick(0)
        val openPicker = checkNotNull(ShadowDialog.getLatestDialog())
        assertTrue(openPicker.isShowing)
        CastPlayback(activity).castStop()
        idle(300)
        assertFalse("page left", page.isOpen)
        assertFalse("open picker closed on leave", openPicker.isShowing)
        assertFalse("leaving does not restart playback", fake.playWhenReady)
        assertEquals(0, closedHeld())
    }

    private companion object {
        const val ROUNDS = 10
    }
}
