package com.xx.blbl.ui

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.platform.Look
import com.xx.blbl.playback.MediaHosts
import com.xx.blbl.ui.catalog.VideoDetailFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.search.ClassicSearchFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import java.net.ServerSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DETAIL = "getVideoDetail"
private const val LONG_AGO = 1_577_880_000

/** The page of one video. */
@Suppress("DEPRECATION")
class VideoDetailTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private val known = video(more = ""","pic":"//known"""")

    private fun open(vararg arguments: Pair<String, Any?> = arrayOf("model" to known)) =
        show(VideoDetailFragment().apply { this.arguments = bundleOf(*arguments) })

    private fun answerDetail(view: String, more: String = "") {
        val body = """{"code":0,"data":{"View":{"aid":1,"title":"Title"$view}$more}}"""
        answer(DETAIL, json<BaseResponse<VideoDetailModel>>(body))
        idle()
    }

    private fun shown(view: String, more: String = "", page: VideoDetailFragment = open()) =
        page.also { answerDetail(view, more) }

    private fun VideoDetailFragment.line(position: Int): View {
        list().scrollToPosition(position)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(position)).itemView
    }

    private fun VideoDetailFragment.lines() = checkNotNull(list().adapter).itemCount

    private fun View.cards(): RecyclerView = findViewById(R.id.recyclerView)

    private fun View.titles(id: Int = R.id.textView) = cards().run {
        List(checkNotNull(adapter).itemCount) { row(it).label(id) }
    }

    private fun View.choose(position: Int) {
        cards().row(position).performClick()
        idle()
    }

    private fun VideoDetailFragment.press(button: Int) {
        line(0).findViewById<View>(button).performClick()
        idle()
    }

    private fun VideoDetailFragment.hold(button: Int) {
        line(0).findViewById<View>(button).performLongClick()
        idle()
    }

    /** The buttons that show what the user did with the video. */
    private fun VideoDetailFragment.done(): List<Boolean> {
        val pink = app.getColor(R.color.pink)
        return listOf(R.id.button_like, R.id.button_coin, R.id.button_favorite).map {
            val icon: android.widget.ImageView = line(0).findViewById(it)
            icon.imageTintList?.defaultColor == pink
        }
    }

    private fun played() = (opened as PlaybackFragment).requireArguments()

    private fun playedVideo() = (played().getSerializable("model") as VideoModel)
        .run { listOf<Any?>(aid, bvid, cid, progress) }

    private fun state(code: Int, data: String = "null"): BaseResponse<Any> =
        json("""{"code":$code,"message":"refused","data":$data}""")

    /** The button that plays has the focus, so the servers are needed soon. */
    @Test
    fun connectsToTheMediaServersWhenItOpens() = ServerSocket(0).use { server ->
        server.soTimeout = 5000
        MediaHosts.remember(listOf("http://127.0.0.1:${server.localPort}/v"))
        open()
        val request = server.accept().getInputStream().bufferedReader().readLine()
        preferences.edit().remove("mediaHosts").commit()
        assertEquals("HEAD / HTTP/1.1", request)
    }

    @Test
    fun describesTheVideo() {
        val page = shown(
            ""","pubdate":$LONG_AGO,"desc":"About it","owner":{"mid":"3","name":"owner"},
            "stat":{"view":123456,"danmaku":20,"like":3,"coin":4,"favorite":5}"""
        )
        assertEquals(listOf(1L, "BV1"), asked(DETAIL).last().take(2))
        val head = page.line(0)
        assertEquals("Title", head.label(R.id.text_title))
        assertEquals("About it", head.label(R.id.text_description))
        assertEquals("owner", head.label(R.id.text_name))
        val facts = checkNotNull(head.label(R.id.text_subtitle)).lines()
        assertTrue(facts[0], facts[0].contains("2020年01月01日"))
        assertTrue(facts[0], facts[0].endsWith(app.getString(R.string.dm_, "20")))
        assertEquals(
            listOf(R.string.like_ to "3", R.string.coin_ to "4", R.string.favorite_ to "5")
                .joinToString(" · ") { app.getString(it.first, it.second) },
            facts[1]
        )
        assertEquals(1, page.lines())
        assertEquals("not signed in", 0, asked("hasLike").size)
        page.press(R.id.button_uploader)
        assertTrue(opened is UserSpaceFragment)
        assertEquals("3", opened.requireArguments().getString("mid"))
    }

    @Test
    fun opensAnyoneWhoMadeTheVideo() {
        val page = shown(
            ""","owner":{"mid":"3","name":"Ann"},"staff":[
            {"mid":"3","title":"UP主","name":"Ann"},{"mid":"4","title":"剪辑","name":"Bob"}]"""
        )
        assertEquals("Ann 等 2 人", page.line(0).label(R.id.text_name))
        page.press(R.id.button_uploader)
        val list = (dialog() as AlertDialog).listView
        assertEquals("UP主：Ann, 剪辑：Bob", List(2, list.adapter::getItem).joinToString())
        list.performItemClick(null, 1, 1)
        idle()
        assertEquals("4", opened.requireArguments().getString("mid"))
    }

    @Test
    fun hidesWhatIsMissing() {
        val now = System.currentTimeMillis() / 1000
        val page = shown("")
        assertEquals(null, page.line(0).label(R.id.text_description))
        assertEquals(null, page.line(0).label(R.id.text_subtitle))
        page.press(R.id.button_uploader)
        assertTrue("nobody to show", page.isVisible)
        page.reloadContent()
        answerDetail(""","pubdate":$now,"stat":{}""")
        assertFalse("年" in checkNotNull(page.line(0).label(R.id.text_subtitle)))
    }

    @Test
    fun findsTheVideoByEitherNumber() {
        for (number in listOf(""""aid":170001""", """"bvid":"BV17x411w7KC"""")) {
            open("model" to json<VideoModel>("{$number}"))
            assertEquals(listOf(170001L, "BV17x411w7KC"), asked(DETAIL).last().take(2))
        }
    }

    @Test
    fun playsTheVideoOrItsList() {
        var page = shown("")
        page.press(R.id.button_play)
        assertEquals(listOf<Any?>(1L, "BV1", 11L, 0L), playedVideo())
        assertFalse(played().containsKey("list"))
        page = shown("", page = open("model" to known, "list" to arrayListOf(video(2), video(3))))
        page.press(R.id.button_play)
        val after = opened.requireArguments().getSerializable("list") as List<*>
        assertEquals(listOf(2L, 3L), after.map { (it as VideoModel).aid })
    }

    private val refused =
        checkNotNull(ApiFailure.fromResponse(json<BaseBaseResponse>("""{"code":-412}""")))

    @Test
    fun aRefusedPageStillPlays() {
        val page = open()
        fail(DETAIL, refused)
        idle()
        assertEquals("video 1", page.line(0).label(R.id.text_title))
        assertNotEquals(null, lastToast())
        page.press(R.id.button_play)
        assertTrue(opened is PlaybackFragment)
        val unknown = open("model" to json<VideoModel>("""{"aid":9}"""))
        fail(DETAIL, refused)
        idle()
        assertEquals(0, unknown.lines())
        assertTrue(unknown.showsStatus())
    }

    @Test
    fun loadsAgainAfterAFailure() {
        val page = open()
        fail(DETAIL, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        assertFalse(page.showsStatus())
        answerDetail("")
        assertEquals("Title", page.line(0).label(R.id.text_title))
    }

    private val parts = ""","pages":[{"cid":11,"part":"one"},
        {"cid":12,"part":"two","first_frame":"//f"},{"cid":13,"part":""}]"""

    @Test
    fun choosesAPart() {
        assertEquals("one part", 1, shown(""","pages":[{"cid":11}]""").lines())
        known.progress = 9
        val page = shown(parts)
        assertEquals(2, page.lines())
        val lane = page.line(1)
        assertEquals(text(R.string.choose_episode), lane.label(R.id.top_title))
        assertEquals(listOf("one", "two", null), lane.titles(R.id.text_title))
        val playing = List(3) { lane.cards().row(it).shown(R.id.icon_play).single() }
        assertEquals(listOf(true, false, false), playing)
        lane.choose(0)
        assertEquals("goes on", listOf<Any?>(1L, "BV1", 11L, 9L), playedVideo())
        leave()
        idle()
        page.line(1).choose(1)
        assertEquals("from the start", listOf<Any?>(1L, "BV1", 12L, 0L), playedVideo())
    }

    @Test
    fun followsWhatThePlayerShowed() {
        val page = shown(parts)
        for (event in listOf("playUgc|2|12|5", "playUgc|1|x|5", "playUgc|1|12", "other")) {
            ScreenEvents.post(event)
        }
        ScreenEvents.post("playUgc|1|13|5000")
        idle()
        assertTrue(page.line(1).cards().row(2).shown(R.id.icon_play).single())
        assertFalse(page.line(1).cards().row(0).shown(R.id.icon_play).single())
        page.press(R.id.button_play)
        assertEquals(listOf<Any?>(1L, "BV1", 13L, 5000L), playedVideo())
    }

    private fun episode(id: Int) =
        """{"cid":${id + 10},"bvid":"BV$id","arc":{"id":$id,"bvid":"BV$id","title":"part $id"}}"""

    @Test
    fun collectionLaneOrderButtonStaysInsideSafeRightMargin() {
        val season = ""","ugc_season":{"title":"All","sections":[{"episodes":
            [${episode(1)},${episode(2)},${episode(3)}]}]}"""
        val lane = shown(season).line(1)
        val order = lane.findViewById<View>(R.id.button_order)
        val label = lane.findViewById<View>(R.id.text_order)
        val title = lane.findViewById<View>(R.id.top_title)
        val loc = IntArray(2)
        order.getLocationOnScreen(loc)
        val orderLeft = loc[0]
        val gap = activity.window.decorView.width - (loc[0] + order.width)
        title.getLocationOnScreen(loc)
        assertTrue("VD lane order gap $gap not in 80..96", gap in 80..96)
        assertTrue("order overlaps title", orderLeft >= loc[0] + title.width)
        assertEquals(0, order.paddingEnd % 8)
        assertEquals(0, (label.layoutParams as ViewGroup.MarginLayoutParams).marginStart % 8)
    }

    @Test
    fun showsTheCollection() {
        val season = ""","ugc_season":{"title":"All","sections":[{"episodes":
            [${episode(1)},${episode(2)},${episode(3)},{"cid":5}]}]}"""
        val page = shown(season)
        val lane = page.line(1)
        assertEquals("All", lane.label(R.id.top_title))
        val newest = listOf("part 3", "part 2", "part 1")
        assertEquals(newest, lane.titles())
        lane.choose(2)
        assertEquals(text(R.string.series_already_open), lastToast())
        val order: View = lane.findViewById(R.id.button_order)
        order.performClick()
        idle()
        assertEquals(newest.reversed(), lane.titles().take(3))
        assertEquals(text(R.string.positive_sequence), lane.label(R.id.text_order))
        lane.choose(1)
        assertEquals(listOf<Any?>(2L, "BV2", 12L, 0L), playedVideo())
        assertEquals(1, shown(""","ugc_season":{"sections":[]}""").lines())
    }

    @Test
    fun showsRelatedVideos() {
        val related = ""","Related":[{"aid":7,"bvid":"BV7","title":"seven","duration":65,
            "owner":{"name":"Ann"},"stat":{"view":20000,"danmaku":3}},
            {"aid":8,"title":"eight","bangumi":{"long_title":"story","cover":"//c"}}]"""
        val page = shown(parts, related)
        assertEquals(3, page.lines())
        val lane = page.line(2)
        assertEquals(text(R.string.related_video), lane.label(R.id.top_title))
        assertEquals(listOf("seven", "story"), lane.titles())
        val card = lane.cards().row(0)
        assertEquals(account.displayWidth / 5, card.layoutParams.width)
        assertEquals(listOf("2万", "3", "01:05"), card.texts().drop(2))
        lane.choose(0)
        assertEquals(7L, playedVideo()[0])
        assertEquals(1, shown("", ""","Related":[]""").lines())
        preferences.edit().putString("blockedWords", "seven").commit()
        assertEquals(listOf("story"), shown(parts, related).line(2).titles())
    }

    @Test
    fun opensATag() {
        val tags = """{"tag_id":4,"tag_name":"cats","tag_type":"old_channel"},
            {"tag_id":5,"tag_name":"dogs","tag_type":"new_channel"},
            {"tag_name":"a","tag_type":"topic"},{"tag_name":"b","tag_type":"bgm"}"""
        val page = shown("", ""","Tags":[$tags]""")

        fun tags(): List<TextView> {
            val box: ViewGroup = page.line(0).findViewById(R.id.view_flex_layout)
            return List(box.childCount) { box.getChildAt(it) as TextView }
        }
        assertEquals(listOf("cats", "dogs"), tags().map { "${it.text}" })
        assertEquals(Look.px(30).toFloat(), tags()[0].textSize)
        assertEquals(0, (tags()[0].layoutParams as ViewGroup.MarginLayoutParams).rightMargin % 8)
        assertEquals(0, tags()[0].paddingEnd % 8)
        for ((position, name) in listOf("cats", "dogs").withIndex()) {
            tags()[position].performClick()
            idle()
            assertTrue(opened is ClassicSearchFragment)
            assertEquals(name, opened.requireArguments().getString("keyword"))
            leave()
            idle()
        }
    }

    @Test
    fun skipsAnEmptyTagBox() {
        val page = shown("")
        val head = page.line(0)
        val box: ViewGroup = head.findViewById(R.id.view_flex_layout)
        assertFalse(box.isFocusable)
        val play = head.findViewById<View>(R.id.button_play)
        assertNotEquals(box, play.focusSearch(View.FOCUS_UP))

        val tags = """{"tag_id":4,"tag_name":"cats","tag_type":"old_channel"}"""
        page.reloadContent()
        answerDetail("", ""","Tags":[$tags]""")
        val withTags: ViewGroup = page.line(0).findViewById(R.id.view_flex_layout)
        assertEquals(1, withTags.childCount)
        assertTrue(withTags.getChildAt(0).isFocusable)
        page.reloadContent()
        answerDetail("")
        assertEquals(0, page.line(0).findViewById<ViewGroup>(R.id.view_flex_layout).childCount)
    }

    @Test
    fun growsHeaderButtonsWhenFocused() {
        Look.reduceMotion = false
        Look.focus = Look.SHADOW
        val head = shown("").line(0)
        val ids = listOf(
            R.id.button_play,
            R.id.button_uploader,
            R.id.button_like,
            R.id.button_coin,
            R.id.button_favorite
        )
        for (id in ids) {
            val button = head.findViewById<View>(id)
            button.requestFocus()
            idle()
            assertTrue("$id not grown", button.scaleX > 1f)
        }
        head.findViewById<View>(R.id.button_play).requestFocus()
        idle()
        for (id in ids.filter { it != R.id.button_play }) {
            assertEquals(1f, head.findViewById<View>(id).scaleX, 0f)
        }
    }

    private fun answerStates(liked: Int, coins: Int, kept: Boolean) {
        answer("hasLike", json<BaseResponse<Int>>("""{"data":$liked}"""))
        answer(
            "hasGiveCoin",
            json<BaseResponse<CheckGiveCoinModel>>("""{"data":{"multiply":$coins}}""")
        )
        answer(
            "hasCollection",
            json<BaseResponse<CheckFavoriteModel>>("""{"data":{"favoured":$kept}}""")
        )
        idle()
    }

    @Test
    fun showsWhatTheUserDid() = signedIn {
        val page = shown("")
        assertEquals(listOf(1L, "BV1"), asked("hasLike").last().take(2))
        answerStates(1, 2, true)
        assertEquals(listOf(true, true, true), page.done())
        page.press(R.id.button_coin)
        assertEquals("a coin was given", 0, asked("giveCoin").size)
        answerStates(0, 0, false)
        assertEquals(listOf(false, false, false), page.done())
        for (check in listOf("hasLike", "hasGiveCoin", "hasCollection")) {
            answer(check, null)
            fail(check, IOException())
        }
        assertEquals("says nothing", null, lastToast())
    }

    @Test
    fun likesAndKeeps() = signedIn {
        val page = shown("")
        page.press(R.id.button_like)
        assertEquals(listOf<Any?>(1L, "BV1", 1), asked("like").last().dropLast(1))
        answer("like", state(0))
        assertEquals(listOf(true, false, false), page.done())
        page.press(R.id.button_like)
        assertEquals(2, asked("like").last()[2])
        answer("like", state(65004))
        assertTrue("refused" in lastToast().orEmpty())
        assertEquals(listOf(true, false, false), page.done())
        answer("like", state(0))
        assertEquals(listOf(false, false, false), page.done())
        page.press(R.id.button_favorite)
        val folder = """{"data":{"list":[{"id":77,"title":"a","fav_state":1}]}}"""
        answer("getFavoriteFolders", json<BaseResponse<FavoriteFoldersWrapper>>(folder))
        assertEquals(listOf<Any?>(1L, true, "77"), asked("collection").last().dropLast(1))
        answer("collection", state(0))
        assertEquals(listOf(false, false, true), page.done())
        page.press(R.id.button_favorite)
        answer("getFavoriteFolders", json<BaseResponse<FavoriteFoldersWrapper>>(folder))
        assertEquals(false, asked("collection").last()[1])
        fail("collection", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
    }

    @Test
    fun givesCoins() = signedIn {
        val page = shown("")
        page.press(R.id.button_coin)
        assertEquals(listOf<Any?>(1L, "BV1", 2), asked("giveCoin").last().dropLast(1))
        answer("giveCoin", state(34005))
        assertTrue("refused" in lastToast().orEmpty())
        assertEquals(listOf(false, false, false), page.done())
        page.hold(R.id.button_coin)
        val dialog = dialog() as AlertDialog
        dialog.listView.performItemClick(null, 0, 0)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals(1, asked("giveCoin").last()[2])
        answer("giveCoin", state(0))
        assertEquals("a coin is a like too", listOf(true, true, false), page.done())
    }

    @Test
    fun keepingNeedsAnAccount() {
        account.signedIn = false
        shown("").press(R.id.button_favorite)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(0, asked("getFavoriteFolders").size)
    }

    @Test
    fun choosesFolders() = signedIn {
        account.userId = 6
        val page = shown("")
        page.hold(R.id.button_favorite)
        assertEquals(6L, asked("getFavoriteFolders").last()[0])
        fail("getFavoriteFolders", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        answer("getFavoriteFolders", json<BaseResponse<FavoriteFoldersWrapper>>("""{"data":{}}"""))
        assertEquals(null, dialog())
        val folders = """{"data":{"list":[{"id":31,"title":"a"},{"id":32,"title":"b"}]}}"""
        answer("getFavoriteFolders", json<BaseResponse<FavoriteFoldersWrapper>>(folders))
        idle()
        val dialog = dialog() as AlertDialog
        dialog.listView.performItemClick(null, 1, 1)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals(listOf<Any?>(1L, true, "31,32"), asked("collection").last().dropLast(1))
        answer("collection", state(0))
        assertEquals(listOf(false, false, true), page.done())
    }
}
