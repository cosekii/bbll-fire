package com.xx.blbl.playback

import android.app.Dialog
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.dialog.OwnerDialog
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.dialog.VideoInfoDialog
import com.xx.blbl.ui.dialog.promptField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.verify
import org.robolectric.shadows.ShadowDialog

/** What the buttons of the player open and do. */
class PageDialogTest : PageTest() {
    private val dialog: Dialog? get() = ShadowDialog.getLatestDialog()

    private val owned = video(more = ""","owner":{"mid":"3","name":"owner"}""")

    private fun startOwned() {
        start()
        state.video = owned
    }

    private fun closeDialog() {
        checkNotNull(dialog).dismiss()
        idle()
    }

    private fun closed(open: () -> Unit): Boolean {
        ShadowDialog.reset()
        open()
        return dialog == null
    }

    @Test
    fun pausesWhileTheOwnerIsShown() {
        startOwned()
        buttons.onButtonClick(1)
        assertTrue(dialog is OwnerDialog)
        assertFalse(fake.playWhenReady)
        closeDialog()
        assertTrue(fake.playWhenReady)
        page.player?.pause()
        buttons.onMenuDown()
        assertTrue(dialog is OwnerDialog)
        closeDialog()
        assertFalse("it was paused before", fake.playWhenReady)
    }

    @Test
    fun choosesAmongThoseWhoMadeTheVideo() {
        start()
        state.video = video(
            more = ""","owner":{"mid":"3","name":"Ann"},"staff":[
            {"mid":"3","title":"UP主","name":"Ann"},{"mid":"4","title":"剪辑","name":"Bob"}]"""
        )
        for (playing in listOf(true, false)) {
            if (!playing) page.player?.pause()
            buttons.onButtonClick(1)
            assertFalse(fake.playWhenReady)
            closeDialog()
            assertEquals("chose nobody", playing, fake.playWhenReady)
            buttons.onButtonClick(1)
            (dialog as AlertDialog).listView.performItemClick(null, 1, 1)
            idle()
            assertTrue(dialog is OwnerDialog)
            assertEquals("Bob", dialog?.findViewById<TextView>(R.id.text_name)?.text)
            assertFalse(fake.playWhenReady)
            closeDialog()
            assertEquals(playing, fake.playWhenReady)
        }
    }

    @Test
    fun goesOnOnlyWhenThePageIsShown() {
        startOwned()
        buttons.onButtonClick(1)
        hide(true)
        hide(false)
        assertFalse(fake.playWhenReady)
        // Hidden with a player, as another screen opens over the dialog.
        val change = activity.supportFragmentManager.beginTransaction().hide(page)
        page.playVideo(playInfo())
        change.commitNow()
        closeDialog()
        assertNull(page.player)
    }

    @Test
    fun playsAnotherVideoOfTheOwner() {
        startOwned()
        buttons.onButtonClick(1)
        val shown = dialog as OwnerDialog
        val videos = """{"data":{"archives":[{"aid":9,"cid":99}]}}"""
        answer("getUserDynamic", json<BaseResponse<UserDynamicResponse>>(videos))
        idle()
        assertSame(owned, state.video)
        val list = checkNotNull(shown.findViewById<RecyclerView>(R.id.recyclerView))
        val card = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
        card.findViewById<View>(R.id.click_view).performClick()
        idle()
        assertEquals(9L, state.video?.aid)
        assertFalse(shown.isShowing)
        assertEquals(0, fake.items)
        assertFalse("the old video stays silent", fake.playWhenReady)
        assertEquals(9L, asked("getVideoPv").last().first())
    }

    @Test
    fun showsNoOwnerWithoutOne() {
        start()
        assertTrue(closed { buttons.onButtonClick(1) })
        state.video = null
        assertTrue(
            closed { for (button in listOf(-1, 0, 1, 2, 6, 9)) buttons.onButtonClick(button) }
        )
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun opensTheActions() {
        startOwned()
        buttons.onButtonClick(2)
        assertTrue(dialog is VideoActionsDialog)
        for (request in listOf("hasLike", "hasCollection", "hasGiveCoin")) {
            assertEquals(request, listOf<Any?>(1L, "BV1"), asked(request).single().dropLast(1))
        }
        assertFalse(fake.playWhenReady)
        closeDialog()
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun goesOnAfterSendingDanmaku() {
        startOwned()
        state.settings.signedIn = true
        page.player?.seekTo(5000)
        buttons.onButtonClick(2)
        checkNotNull(dialog).requireViewById<View>(R.id.button_send_danmaku).performClick()
        idle()
        checkNotNull(promptField).setText("hello")
        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        val form = (asked("postForm").single()[0] as Array<*>).toList()
        assertEquals("5000", form[form.indexOf("progress") + 1])
        assertFalse(fake.playWhenReady)
        answer("postForm", BaseBaseResponse())
        idle()
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun opensInformationAndComments() {
        startOwned()
        buttons.onButtonClick(-1)
        assertTrue(dialog is VideoInfoDialog)
        assertEquals("video 1", checkNotNull(dialog).findViewById<TextView>(R.id.text_title).text)
        buttons.onButtonClick(6)
        assertTrue(dialog is CommentsPanel)
        assertTrue("both leave the video playing", fake.playWhenReady)
    }

    @Test
    fun startsFromTheBeginningAgain() {
        start(position = 5000)
        page.player?.pause()
        buttons.onButtonClick(5)
        assertEquals(0, fake.position)
        assertEquals(0, state.startPosition)
        assertTrue(fake.playWhenReady)
        verify(view).showController()
        state.kind = MediaKind.LIVE
        fake.position = 7
        buttons.onButtonClick(5)
        assertEquals(7, fake.position)
    }

    @Test
    fun leavesWithTheExitButton() {
        start()
        buttons.onButtonClick(4)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
        buttons.onButtonClick(4)
    }

    private val parts =
        """[{"cid":11,"part":"one"},{"cid":12,"part":"two"},{"cid":13,"part":"three"}]"""

    private fun rows() = checkNotNull(dialog).findViewById<RecyclerView>(R.id.recyclerView)

    private fun groups() = checkNotNull(dialog).findViewById<ViewGroup>(R.id.episode_groups)

    private fun draw(list: RecyclerView = rows()) {
        val size = View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        list.measure(size, size)
        list.layout(0, 0, 2000, 2000)
    }

    private fun titles(id: Int = R.id.text_title): List<String> {
        val list = rows()
        draw(list)
        return List(checkNotNull(list.adapter).itemCount) {
            val row = checkNotNull(list.findViewHolderForAdapterPosition(it))
            row.itemView.requireViewById<TextView>(id).text.toString()
        }
    }

    private fun choose(index: Int) {
        draw()
        val row = checkNotNull(rows().findViewHolderForAdapterPosition(index))
        row.itemView.requireViewById<View>(R.id.click_view).performClick()
        idle()
    }

    @Test
    fun choosesAPart() {
        start()
        state.parts = json(parts)
        buttons.onButtonClick(0)
        assertFalse(fake.playWhenReady)
        val shown = checkNotNull(dialog)
        assertEquals("video 1", shown.findViewById<TextView>(R.id.top_title).text)
        assertEquals(listOf("one", "two", "three"), titles())
        assertEquals(listOf("1、", "2、", "3、"), titles(R.id.text_number))
        assertEquals(View.GONE, (groups().parent as View).visibility)
        assertEquals(1, (rows().layoutManager as GridLayoutManager).spanCount)
        choose(1)
        assertEquals(12L, state.video?.cid)
        assertFalse(shown.isShowing)
        assertFalse("the old part stays silent", fake.playWhenReady)
    }

    @Test
    fun goesOnWithoutAChoice() {
        start()
        state.parts = json(parts)
        buttons.onButtonClick(0)
        closeDialog()
        assertTrue(fake.playWhenReady)
        assertEquals(11L, state.video?.cid)
    }

    @Test
    fun showsManyPartsInTwoColumns() {
        start()
        state.parts = json(List(6) { """{"cid":${it + 10},"part":"p$it"}""" }.toString())
        buttons.onButtonClick(0)
        assertEquals(2, (rows().layoutManager as GridLayoutManager).spanCount)
    }

    @Test
    fun choosesFromTheGroupsOfACollection() {
        start()
        state.parts = json("""[{"cid":11,"part":"one"}]""")
        state.collection = json<UgcSeriesModel>(
            """{"title":"collection","sections":[
            {"title":" first ","episodes":[{"aid":3,"cid":33,"title":"a"}]},
            {"title":"second","episodes":[{"aid":4,"cid":44,"title":"b"},
                {"aid":1,"cid":11,"title":"c"}]}]}"""
        )
        buttons.onMenuDown()
        assertEquals("collection", checkNotNull(dialog).findViewById<TextView>(R.id.top_title).text)
        val names = List(groups().childCount) { groups().getChildAt(it) as TextView }
        assertEquals(View.VISIBLE, (groups().parent as View).visibility)
        assertEquals(listOf("first", "second"), names.map { it.text.toString() })
        assertEquals(listOf(false, true), names.map { it.isSelected })
        assertEquals(listOf("b", "c"), titles())
        names[0].onFocusChangeListener.onFocusChange(names[0], true)
        assertEquals(listOf(true, false), names.map { it.isSelected })
        assertEquals(listOf("a"), titles())
        val shown = rows().adapter
        names[0].onFocusChangeListener.onFocusChange(names[0], true)
        names[1].onFocusChangeListener.onFocusChange(names[1], false)
        assertSame("the same group", shown, rows().adapter)
        names[0].performClick()
        choose(0)
        assertEquals(listOf(3L, 33L), listOf(state.video?.aid, state.video?.cid))
    }

    @Test
    fun choosesAnEpisode() {
        start()
        state.kind = MediaKind.SERIES
        assertTrue("no episodes yet", closed { buttons.onMenuDown() })
        assertTrue(fake.playWhenReady)
        state.seriesEpisodes = json(
            """[{"cid":11,"title":"1","long_title":"one","show_title":"第1话 one"},
            {"cid":12,"title":"2","long_title":"","show_title":"2","badge":"会员","id":5}]"""
        )
        buttons.onMenuDown()
        assertEquals(listOf("第1话 one", "(会员)2"), titles())
        assertEquals("the names have numbers", listOf("", ""), titles(R.id.text_number))
        choose(1)
        assertEquals(5L, state.video?.epid)
    }

    @Test
    fun opensNothingForALiveRoom() {
        startLive()
        state.video?.let { it.owner = owned.owner }
        assertTrue(closed { buttons.onMenuDown() })
    }

    @Test
    fun movesToTheNeighbours() {
        start()
        state.parts = json(parts)
        checkNotNull(state.video).cid = 12
        buttons.onPrevious()
        assertEquals(11L, state.video?.cid)
        buttons.onNext()
        buttons.onNext()
        assertEquals(13L, state.video?.cid)
    }

    @Test
    fun tellsTheRemoteWhatPlays() {
        open(json<VideoModel>("""{"aid":1,"cid":11,"title":"t","owner":{"name":"o"},"pic":"p"}"""))
        org.mockito.Mockito.mockConstruction(RemoteSession::class.java).use { sessions ->
            state.onPlayInfo(playInfo())
            val session = sessions.constructed().single()
            page.updateEpisodeHeader()
            val (title, owner, cover) = calls(session, "describe").last()
            assertEquals(listOf<Any?>("t", "o"), listOf(title, owner))
            assertTrue((cover as String).startsWith("http"))
            state.video = video(2)
            page.updateEpisodeHeader()
            assertEquals(listOf("video 2", null, null), calls(session, "describe").last())
            home()
            verify(session).release()
        }
    }
}
