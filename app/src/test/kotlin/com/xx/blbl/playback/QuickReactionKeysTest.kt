package com.xx.blbl.playback

import android.app.Dialog
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.common.CollectionResultModel
import com.xx.blbl.model.common.GiveCoinResultModel
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.playback.CastPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Clean-picture long-press OK opens the four-tile quick reaction panel. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class QuickReactionKeysTest : PageTest() {
    private val answered = mutableMapOf<String, Int>()
    private var favoured = false
    private val methods = listOf("hasLike", "hasGiveCoin", "hasCollection", "like", "giveCoin") +
        listOf("getFavoriteFolders", "collection", "comments")
    private val folders = """{"list":[{"id":77,"fav_state":0},{"id":78,"fav_state":0}]}"""

    private fun pv() = checkNotNull(page.playerView)

    private fun bar() = pv().appController

    private fun topDialog(): Dialog? = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }

    private fun dialogFocus(d: Dialog): View? = d.currentFocus ?: d.window?.decorView?.findFocus()

    private fun activityFocus(): View? = activity.currentFocus ?: pv().findFocus()

    private fun label(d: Dialog, id: Int) = d.findViewById<TextView>(id).text.toString()

    private fun isClean(): Boolean = !pv().settings().isShowing && !bar().isShown &&
        ShadowDialog.getShownDialogs().none { it.isShowing } &&
        activityFocus() === pv() && page.isAdded

    private fun isQuick(d: Dialog?): Boolean {
        val like = d?.takeIf { it.isShowing }?.findViewById<View>(R.id.button_like) ?: return false
        val comments = d.findViewById<View>(R.id.button_comments) ?: return false
        return like.parent === comments.parent
    }

    private fun requireQuick(): Dialog {
        val d = topDialog()
        assertTrue("quick panel should be showing, was ${trace()}", isQuick(d))
        return checkNotNull(d)
    }

    private fun trace() =
        "bar=${bar().isShown} set=${pv().settings().isShowing} play=${fake.playWhenReady}"

    private fun tick(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(80L, left)
            if (players.isNotEmpty() && fake.playWhenReady) fake.position += step
            idle(step)
            left -= step
        }
    }

    private fun startVod() {
        AppController.state().signedIn = true
        AppController.state().userId = 123L
        preferences.edit().putInt("giveCoinNumber", 2).commit()
        val extra = ",\"owner\":{\"mid\":\"3\",\"name\":\"UP\"}"
        val args = Bundle().apply { putSerializable("model", video(101, 1011, extra)) }
        open(args, useFakeView = false)
        state.startPosition = 50_000L
        state.onPlayInfo(playInfo())
        fake.ready()
        fake.position = 50_000L
        fake.playWhenReady = true
        tick(600)
        cleanPicture()
    }

    private fun cleanPicture() {
        var guard = 0
        while (!isClean() && guard++ < 12) {
            val d = topDialog()
            when {
                d != null -> dialogKey(d, KeyEvent.KEYCODE_BACK)
                pv().settings().isShowing -> pv().settings().onBack()
                else -> pv().hideController()
            }
            tick(300)
        }
        bar().show()
        tick(500)
        bar().findViewById<View>(R.id.button_play).requestFocus()
        bar().navigate(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        tick(100)
        pv().hideController()
        tick(1100)
        if (activityFocus() !== pv()) pv().requestFocus()
        tick(100)
        assertTrue("prep did not reach clean picture: ${trace()}", isClean())
        methods.forEach { answered[it] = asked(it).size }
    }

    private fun dispatch(key: Int, action: Int) = activity.dispatchKeyEvent(KeyEvent(action, key))

    private fun tapActivity(key: Int) {
        dispatch(key, KeyEvent.ACTION_DOWN)
        dispatch(key, KeyEvent.ACTION_UP)
        tick(120)
    }

    private fun dialogKey(d: Dialog, key: Int) {
        d.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        d.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        tick(120)
    }

    private fun holdOk(key: Int = KeyEvent.KEYCODE_DPAD_CENTER) {
        dispatch(key, KeyEvent.ACTION_DOWN)
        tick(ViewConfiguration.getLongPressTimeout() + 100L)
        dispatch(key, KeyEvent.ACTION_UP)
        tick(120)
    }

    private fun focusStep(dir: Int) {
        val d = topDialog()
        if (d != null || pv().settings().isShowing) {
            val base = checkNotNull(d?.let { dialogFocus(it) } ?: activityFocus())
            val next = checkNotNull(base.focusSearch(dir))
            next.requestFocus()
            tick(80)
        } else {
            val code = when (dir) {
                View.FOCUS_UP -> KeyEvent.KEYCODE_DPAD_UP
                View.FOCUS_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                View.FOCUS_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                else -> KeyEvent.KEYCODE_DPAD_RIGHT
            }
            tapActivity(code)
        }
    }

    private fun pressKey(key: Int) {
        val d = topDialog()
        if (d != null) dialogKey(d, key) else tapActivity(key)
    }

    private fun doStep(token: String) {
        when (token) {
            "长按OK" -> holdOk()
            "UP" -> focusStep(View.FOCUS_UP)
            "DOWN" -> focusStep(View.FOCUS_DOWN)
            "LEFT" -> focusStep(View.FOCUS_LEFT)
            "RIGHT" -> focusStep(View.FOCUS_RIGHT)
            "OK" -> pressKey(KeyEvent.KEYCODE_DPAD_CENTER)
            "BACK" -> pressKey(KeyEvent.KEYCODE_BACK)
            else -> error("unknown step $token")
        }
    }

    private fun measure(ops: List<String>): List<String> {
        cleanPicture()
        val done = mutableListOf<String>()
        for (op in ops) {
            doStep(op)
            answerNew()
            done += op
        }
        var guard = 0
        while (!isClean() && guard++ < 5) {
            doStep("BACK")
            answerNew()
            done += "BACK"
        }
        return done
    }

    @Suppress("UNCHECKED_CAST")
    private fun respond(method: String, index: Int, body: Any?) {
        (asked(method)[index].last() as NetResultCallback<Any?>).onResponse(body)
    }

    private fun answerNew(only: String? = null) {
        repeat(5) {
            var did = false
            for (m in methods) {
                if (only != null && m != only) continue
                val from = answered[m] ?: 0
                val to = asked(m).size
                for (i in from until to) {
                    respond(m, i, bodyFor(m))
                    did = true
                }
                answered[m] = to
            }
            tick(60)
            if (!did) return
        }
    }

    private fun bodyFor(method: String): Any? = when (method) {
        "hasLike" -> json<BaseResponse<Int>>("""{"code":0,"data":0}""")
        "hasGiveCoin" -> json<BaseResponse<CheckGiveCoinModel>>(base("""{"multiply":0}"""))
        "hasCollection" -> json<BaseResponse<CheckFavoriteModel>>(favBody())
        "giveCoin" -> json<BaseResponse<GiveCoinResultModel>>(base("{}"))
        "collection" -> json<BaseResponse<CollectionResultModel>>(base("{}"))
        "getFavoriteFolders" -> json<BaseResponse<FavoriteFoldersWrapper>>(base(folders))
        "comments" -> json<BaseResponse<CommentPage>>("""{"code":0,"data":{"replies":[]}}""")
        else -> json<BaseResponse<Int>>("""{"code":0,"data":1}""")
    }

    private fun base(data: String) = """{"code":0,"data":$data}"""

    private fun favBody() = base("""{"favoured":$favoured}""")

    private fun openPendingKeep(): Dialog {
        startVod()
        val before = asked("getFavoriteFolders").size
        holdOk()
        requireQuick().findViewById<View>(R.id.button_collection).performClick()
        tick(50)
        assertEquals(before + 1, asked("getFavoriteFolders").size)
        return requireQuick()
    }

    @Test
    fun likeFromCleanPictureTakesThreeKeysBackToClean() {
        startVod()
        val keys = measure(listOf("长按OK", "OK"))
        assertEquals(1, asked("like").size)
        assertEquals(1, asked("like").last()[2])
        assertTrue("video kept playing through quick like, ${trace()}", fake.playWhenReady)
        assertEquals(listOf("长按OK", "OK", "BACK"), keys)
        assertTrue("clean: ${trace()}", isClean())
    }

    @Test
    fun coinFromCleanPictureTakesFourKeysBackToClean() {
        startVod()
        val keys = measure(listOf("长按OK", "RIGHT", "OK"))
        assertEquals(1, asked("giveCoin").size)
        assertEquals(2, asked("giveCoin").last()[2])
        assertTrue(fake.playWhenReady)
        assertEquals(listOf("长按OK", "RIGHT", "OK", "BACK"), keys)
        assertTrue("clean: ${trace()}", isClean())
    }

    @Test
    fun keepFromCleanPictureTakesFiveKeysBackToClean() {
        startVod()
        val keys = measure(listOf("长按OK", "RIGHT", "RIGHT", "OK"))
        assertEquals(1, asked("collection").size)
        assertEquals(true, asked("collection").last()[1])
        assertEquals("77", asked("collection").last()[2])
        assertTrue(fake.playWhenReady)
        assertEquals(listOf("长按OK", "RIGHT", "RIGHT", "OK", "BACK"), keys)
        assertTrue("clean: ${trace()}", isClean())
    }

    @Test
    fun commentsFromCleanPictureTakeSixKeysBackToClean() {
        startVod()
        val before = asked("comments").size
        val keys = measure(listOf("长按OK", "RIGHT", "RIGHT", "RIGHT", "OK"))
        assertTrue("comments requested: ${trace()}", asked("comments").size > before)
        assertEquals(listOf("长按OK", "RIGHT", "RIGHT", "RIGHT", "OK", "BACK"), keys)
        assertTrue("clean: ${trace()}", isClean())
    }

    @Test
    fun danmakuIsStillFourKeysAndMenuPathsDoNotGrow() {
        startVod()
        val dmBefore = pv().settings().dmEnable
        val dmKeys = measure(listOf("UP", "RIGHT", "OK"))
        assertEquals(listOf("UP", "RIGHT", "OK", "BACK"), dmKeys)
        assertTrue(pv().settings().dmEnable != dmBefore)
        assertTrue(isClean())
        cleanPicture()
        tapActivity(KeyEvent.KEYCODE_MENU)
        tick(200)
        assertTrue("MENU opens settings as before", pv().settings().isShowing)
        tapActivity(KeyEvent.KEYCODE_BACK)
        tick(300)
        assertTrue("BACK leaves settings to clean picture", isClean())
    }

    @Test
    fun shortPressOkStillShowsBarAndPausesAndBarOkIsUnchanged() {
        startVod()
        assertTrue(fake.playWhenReady)
        tapActivity(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue("short OK shows bar, ${trace()}", bar().isShown)
        assertFalse("short OK pauses on release", fake.playWhenReady)
        assertFalse("short OK does not open quick panel", isQuick(topDialog()))
        tick(500)
        assertEquals(R.id.button_play, bar().findFocus()?.id)
        tapActivity(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue("second OK on bar toggles play again", fake.playWhenReady)
        holdOk()
        assertFalse("hold while bar visible does not open quick panel", isQuick(topDialog()))
    }

    @Test
    fun quickPanelLabelsUpdateKeepsPanelOpenAndNeverGivesCoinTwice() {
        startVod()
        holdOk()
        val q = requireQuick()
        assertEquals(R.id.button_like, dialogFocus(q)?.id)
        assertEquals(text(R.string.like), label(q, R.id.text_like))
        dialogKey(q, KeyEvent.KEYCODE_DPAD_CENTER)
        answerNew()
        assertEquals(1, asked("like").size)
        assertEquals(text(R.string.liked_), label(q, R.id.text_like))
        assertFalse("bar stays hidden", bar().isShown)
        focusStep(View.FOCUS_RIGHT)
        dialogKey(q, KeyEvent.KEYCODE_DPAD_CENTER)
        answerNew()
        assertEquals(1, asked("giveCoin").size)
        assertEquals(text(R.string.give_coin_), label(q, R.id.text_coin))
        dialogKey(q, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("already coined is not charged twice", 1, asked("giveCoin").size)
        focusStep(View.FOCUS_RIGHT)
        dialogKey(q, KeyEvent.KEYCODE_DPAD_CENTER)
        answerNew()
        assertEquals(1, asked("getFavoriteFolders").size)
        assertEquals(1, asked("collection").size)
        assertEquals(text(R.string.collection_), label(q, R.id.text_collection))
        dialogKey(q, KeyEvent.KEYCODE_BACK)
        assertTrue("one BACK from quick panel reaches clean: ${trace()}", isClean())
    }

    @Test
    fun failuresLeavePanelOpenWithOldStateAndSignedOutToasts() {
        startVod()
        holdOk()
        val q = requireQuick()
        dialogKey(q, KeyEvent.KEYCODE_DPAD_CENTER)
        val fail = json<BaseResponse<Int>>("""{"code":-404}""")
        respond("like", asked("like").lastIndex, fail)
        tick(150)
        assertEquals(text(R.string.like), label(q, R.id.text_like))
        assertTrue(q.isShowing)
        dialogKey(q, KeyEvent.KEYCODE_BACK)
        assertTrue(isClean())
        AppController.state().signedIn = false
        holdOk()
        val q2 = requireQuick()
        val names = listOf("like", "giveCoin", "getFavoriteFolders")
        val callsBefore = names.map { asked(it).size }
        for (id in listOf(R.id.button_like, R.id.button_coin, R.id.button_collection)) {
            q2.findViewById<View>(id).performClick()
            tick(100)
            assertEquals(text(R.string.need_sign_in), lastToast())
        }
        assertEquals(callsBefore, names.map { asked(it).size })
        dialogKey(q2, KeyEvent.KEYCODE_BACK)
        assertTrue(isClean())
    }

    @Test
    fun unkeepAcrossManyFoldersOpensChooserAndBackReturnsToQuickThenClean() {
        favoured = true
        startVod()
        holdOk()
        answerNew()
        val q = requireQuick()
        assertEquals(text(R.string.collection_), label(q, R.id.text_collection))
        focusStep(View.FOCUS_RIGHT)
        focusStep(View.FOCUS_RIGHT)
        dialogKey(q, KeyEvent.KEYCODE_DPAD_CENTER)
        answerNew(only = "getFavoriteFolders")
        val chooser = topDialog()
        assertTrue("folder chooser opened for multi-folder unkeep", chooser is AlertDialog)
        dialogKey(checkNotNull(chooser), KeyEvent.KEYCODE_BACK)
        assertTrue("cancelling chooser keeps quick panel open", q.isShowing)
        assertEquals(0, asked("collection").size)
        dialogKey(q, KeyEvent.KEYCODE_BACK)
        assertTrue("BACK after chooser reaches clean picture: ${trace()}", isClean())
    }

    @Test
    fun liveAndSettingsDoNotOfferQuickPanelAndOtherKeysCancelHold() {
        startVod()
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
        tick(100)
        tapActivity(KeyEvent.KEYCODE_MENU)
        tick(ViewConfiguration.getLongPressTimeout() + 300L)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        tick(200)
        assertTrue("settings open after MENU during hold", pv().settings().isShowing)
        assertFalse(isQuick(topDialog()))
        assertTrue("MENU during hold does not pause video", fake.playWhenReady)
        pv().settings().onBack()
        tick(300)
        assertTrue(isClean())
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
        tick(80)
        tapActivity(KeyEvent.KEYCODE_DPAD_RIGHT)
        tick(ViewConfiguration.getLongPressTimeout() + 300L)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        tick(200)
        assertFalse(isQuick(topDialog()))
        assertTrue("other key during hold does not pause video", fake.playWhenReady)
        pv().showHideSettingView(true)
        tick(300)
        holdOk()
        assertFalse(isQuick(topDialog()))
        assertTrue(pv().settings().isShowing)
        pv().settings().onBack()
        tick(300)
        startLive()
        tick(600)
        pv().hideController()
        tick(1100)
        pv().requestFocus()
        tick(100)
        val names = listOf("like", "giveCoin", "getFavoriteFolders")
        val before = names.map { asked(it).size }
        holdOk()
        assertFalse("live never opens quick panel", isQuick(topDialog()))
        assertEquals(before, names.map { asked(it).size })
    }

    @Test
    fun switchingVideoOrLeavingPageClosesQuickAndIgnoresLateFolderAnswer() {
        val q = openPendingKeep()
        val next = json<UgcEpisodeModel>("""{"aid":202,"bvid":"BV202","cid":2022,"title":"next"}""")
        state.playEpisode(next)
        tick(200)
        assertFalse("quick panel closed on video switch", q.isShowing)
        answerNew(only = "getFavoriteFolders")
        assertEquals("late folder answer after switch writes nothing", 0, asked("collection").size)
        val q2 = openPendingKeep()
        CastPlayback(activity).castStop()
        tick(300)
        assertFalse("quick panel closed when page left", q2.isShowing)
        answerNew(only = "getFavoriteFolders")
        assertEquals("late folder answer after leaving writes nothing", 0, asked("collection").size)
        assertTrue(topDialog() == null)
    }

    @Test
    fun detachDuringHoldCancelsBothTimerAndReleaseAction() {
        startVod()
        val parent = pv().parent as ViewGroup
        val index = parent.indexOfChild(pv())
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
        tick(80)
        parent.removeView(pv())
        tick(ViewConfiguration.getLongPressTimeout() + 300L)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        tick(300)
        assertFalse(isQuick(topDialog()))
        assertTrue("detached view never ran short press pause", fake.playWhenReady)
        parent.addView(pv(), index)
    }

    @Test
    fun repeatHoldDownAfterTimeoutDoesNotOpenTwiceOrPauseOnRelease() {
        startVod()
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
        tick(ViewConfiguration.getLongPressTimeout() + 80L)
        val repeat = KeyEvent(1, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 1)
        activity.dispatchKeyEvent(repeat)
        tick(80)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        tick(200)
        val q = requireQuick()
        assertTrue("video still plays after long OK release", fake.playWhenReady)
        assertFalse("bar not popped by long OK release", bar().isShown)
        dialogKey(q, KeyEvent.KEYCODE_BACK)
        assertTrue(isClean())
        holdOk(KeyEvent.KEYCODE_ENTER)
        dialogKey(requireQuick(), KeyEvent.KEYCODE_BACK)
        assertTrue(isClean())
        tapActivity(KeyEvent.KEYCODE_ENTER)
        assertTrue(bar().isShown && !fake.playWhenReady)
    }
}
