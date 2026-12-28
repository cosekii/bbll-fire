package com.xx.blbl.ui

import android.app.Dialog
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.LaterWatchWrapper
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.network.response.RecommendListDataModel
import com.xx.blbl.platform.Blocked
import com.xx.blbl.ui.card.cardWorker
import com.xx.blbl.ui.catalog.RankingFragment
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.home.RecommendedVideosFragment
import com.xx.blbl.ui.screen.BLOCKED
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.settings.SettingsFragment
import com.xx.blbl.ui.user.WatchLaterFragment
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowLooper

private const val HOT = "getHotVideos"
private const val WORDS = "屏蔽关键词"
private const val OWNERS = "屏蔽的 UP 主"

/** Videos that the user does not want to be offered, by a word of the title or by who made them. */
class BlockedTest : ListTest() {
    private fun row(id: Int, title: String = "video $id", by: Int = id) =
        """{"aid":$id,"bvid":"BV$id","title":"$title","owner":{"mid":"$by","name":"up $by"}}"""

    private fun list(rows: List<String>): BaseResponse<ListDataModel<VideoModel>> =
        json("""{"code":0,"data":{"list":$rows}}""")

    private fun block(words: String = "", owners: String = "") = preferences.edit()
        .putString("blockedWords", words).putString("blockedOwners", owners).commit()

    private fun hot(rows: List<String>) = show(PopularVideosFragment()).also {
        answer(HOT, list(rows))
        idle()
    }

    @Test
    fun leavesOutWordsAndOwners() {
        block("Spoiler，  剧透 ,", "7 up 7")
        val rows = listOf(row(1), row(2, "a SPOILER"), row(3, "无剧透"), row(4, by = 7), row(5))
        assertEquals(listOf("1", "5"), hot(rows).titles())
        val ranking = RankingFragment()
        ranking.arguments = bundleOf("model" to CategoryModel(1, "one"))
        show(ranking)
        answer("getRanking", list(rows))
        idle()
        assertEquals(listOf("1", "5"), ranking.titles())
        val recommended = show(RecommendedVideosFragment())
        val answer: BaseResponse<RecommendListDataModel<VideoModel>> =
            json("""{"code":0,"data":{"item":$rows}}""")
        answer("getRecommendVideos", answer)
        idle()
        assertEquals(listOf("1", "5"), recommended.titles())
    }

    @Test
    fun keepsWhatTheUserSaved() = signedIn {
        block("video")
        val page = show(WatchLaterFragment())
        val saved: BaseResponse<LaterWatchWrapper> =
            json("""{"code":0,"data":{"list":[${row(1)}]}}""")
        answer("getLaterWatch", saved)
        idle()
        assertEquals(listOf("1"), page.titles())
    }

    /** A page may bring nothing that shows, and then nothing scrolls to ask for the next one. */
    @Test
    fun goesOnAfterAHiddenPage() {
        block("bad")
        val page = hot((1..24).map { row(it, "bad") })
        assertEquals(2, asked(HOT).last()[0])
        answer(HOT, list((25..48).map { row(it) }))
        idle()
        assertFalse(page.showsStatus())
        assertEquals(24, page.rows.size)
    }

    @Test
    fun givesUpWhenEverythingIsHidden() {
        block("bad")
        val page = hot((1..24).map { row(it, "bad") })
        repeat(9) {
            if (page.loadingPage) answer(HOT, list((1..24).map { row(it, "bad") }))
            idle()
        }
        assertFalse(page.loadingPage)
        assertTrue(page.showsStatus())
        assertEquals("the last page asked for", 5, asked(HOT).last()[0])
    }

    @Test
    fun aRetryLooksAsFarAgain() {
        block("bad")
        val page = hot((1..24).map { row(it, "bad") })
        repeat(5) {
            if (page.loadingPage) answer(HOT, list((1..24).map { row(it, "bad") }))
            idle()
        }
        page.refresh()
        answer(HOT, list((1..24).map { row(it, "bad") }))
        idle()
        assertEquals(2, asked(HOT).last()[0])
    }

    @Test
    fun goesOnWhenAllThatShowsIsBlocked() {
        val page = hot((1..60).map { row(it, "bad") })
        assertEquals(1, asked(HOT).last()[0])
        Blocked.words = listOf("bad")
        val slow = CountDownLatch(1)
        cardWorker.execute { slow.await() }
        ScreenEvents.post(BLOCKED)
        ShadowLooper.idleMainLooper() // idle() would wait for the worker.
        slow.countDown()
        idle()
        assertEquals(2, asked(HOT).last()[0])
        answer(HOT, list((61..84).map { row(it) }))
        idle()
        assertFalse(page.showsStatus())
        assertEquals(24, page.rows.size)
    }

    private fun PagedListFragment<*>.offers(position: Int): List<String> {
        list().row(position).performLongClick()
        idle()
        val menu = (dialog() as AlertDialog).listView
        return List(menu.count) { "${menu.adapter.getItem(it)}" }
    }

    @Test
    fun namesAnOwnerWithoutANameByNumber() {
        val page = hot(listOf("""{"aid":1,"title":"one","owner":{"mid":"3"}}"""))
        assertEquals("不再推荐“3”的视频", page.offers(0).last())
    }

    @Test
    fun aLongPressBlocksTheOwner() {
        val page = hot(listOf(row(1), row(2, by = 9), row(3, by = 9), row(4)))
        assertEquals(listOf("稍后观看", "不再推荐“up 9”的视频"), page.offers(1))
        (dialog() as AlertDialog).listView.performItemClick(null, 1, 1)
        idle()
        page.shows(1, 4)
        assertEquals("9 up 9", preferences.getString("blockedOwners", ""))
        page.refresh()
        answer(HOT, list(listOf(row(5, by = 9), row(6))))
        idle()
        page.shows(6)
        assertFalse("nobody to block", hot(listOf(plain(1))).offers(0).size > 1)
    }

    @Test
    fun anOwnerWithoutANameCanBeBlocked() {
        Blocked.add(OwnerModel().apply { mid = "3" })
        assertEquals(listOf("2"), hot(listOf(row(1, by = 3), row(2))).titles())
    }

    private fun Dialog.views() = checkNotNull(window).decorView.all()

    private fun SettingsFragment.lines(): RecyclerView =
        requireView().findViewById(R.id.recyclerViewSetting)

    private fun SettingsFragment.line(title: String): View = lines().run {
        (0 until checkNotNull(adapter).itemCount).map { row(it) }
            .first { it.label(R.id.text_title) == title }
    }

    private fun SettingsFragment.write(title: String, words: String) {
        line(title).performClick()
        idle()
        val dialog = dialog() as AlertDialog
        dialog.views().filterIsInstance<EditText>().single().setText(words)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
    }

    @Test
    fun findsSpacedOutChineseWords() {
        fun hides(text: String, word: String) = Blocked.hasAny(text, listOf(word))
        assertTrue(hides("愚 人 节\u3000快 乐", "愚人节"))
        assertTrue(hides("愚人节快乐", "愚人节 快乐"))
        assertTrue(hides("第 八 季 P V 流出", "八季pv"))
        assertFalse("English words end at a space", hides("she llama", "hell"))
        assertFalse(hides("愚人", "愚人节"))
    }

    @Test
    fun danmakuHasWordsOfItsOwn() {
        val settings = show(SettingsFragment())
        settings.requireView().findViewById<View>(R.id.button_setting_dm).performClick()
        idle()
        settings.write("弹幕屏蔽词", "剧透、 前方")
        assertEquals("剧透，前方", settings.line("弹幕屏蔽词").label(R.id.text_sub))
        assertEquals(listOf("剧透", "前方"), Blocked.danmakuWords)
        assertEquals(emptyList<String>(), Blocked.words)
    }

    /** The list was loaded before the user went to the settings. */
    @Test
    fun aNewWordCountsAtOnce() {
        val page = hot(listOf(row(1), row(2, "剧透"), row(3)))
        show(SettingsFragment()).write(WORDS, "剧透")
        leave()
        idle()
        page.shows(1, 3)
    }

    @Test
    fun theSettingsChangeBoth() {
        val settings = show(SettingsFragment())
        assertEquals("无", settings.line(WORDS).label(R.id.text_sub))
        settings.line(OWNERS).performClick()
        idle()
        assertNull("nobody to choose from", dialog())
        settings.write(WORDS, "剧透, 开箱")
        assertEquals("剧透，开箱", settings.line(WORDS).label(R.id.text_sub))

        block(owners = "7 up 7\n8 up 8")
        settings.refresh()
        idle()
        assertEquals("2 位", settings.line(OWNERS).label(R.id.text_sub))
        settings.line(OWNERS).performClick()
        idle()
        val options = checkNotNull(dialog()).views().filterIsInstance<RecyclerView>().single()
        assertEquals("up 7", options.row(0).label(R.id.text_view_primary))
        options.row(0).performClick()
        idle()
        assertEquals("8 up 8", preferences.getString("blockedOwners", ""))
        assertEquals("1 位", settings.line(OWNERS).label(R.id.text_sub))
    }
}
