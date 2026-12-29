@file:Suppress("DEPRECATION")

package com.xx.blbl.ui

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.favorite.FolderDetailModel
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.FavoriteFolderDetailWrapper
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.dialog.AccountDialog
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.FavoriteFolderFragment
import com.xx.blbl.ui.user.FavoriteFoldersFragment
import com.xx.blbl.ui.user.FollowedSeriesFragment
import com.xx.blbl.ui.user.HistorySearchFragment
import com.xx.blbl.ui.user.MyLibraryFragment
import com.xx.blbl.ui.user.SubscriptionsFragment
import java.io.IOException
import java.util.ArrayList
import java.util.Collections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FOLDERS = "getFavoriteFolders"
private const val COVER = "getFavoriteDetail"
private const val FOLDER = "getFavoriteFolderDetail"
private const val SUBSCRIPTIONS = "getSubscriptions"
private const val SERIES = "getMyFollowingSeries"

/** What the account collected: folders, their videos and the followed series. */
class LibraryTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private fun folders(vararg folders: String) {
        val answer = """{"data":{"list":${folders.toList()}}}"""
        answer(FOLDERS, json<BaseResponse<FavoriteFoldersWrapper>>(answer))
        idle()
    }

    private fun folder(id: Int, count: Int) =
        """{"id":$id,"title":"folder $id","media_count":$count}"""

    @Test
    fun showsTheFolders() = signedIn {
        account.userId = 77
        preferences.edit().putString("fav1", "//kept").commit()
        val page = show(FavoriteFoldersFragment())
        assertEquals(77L, asked(FOLDERS).last()[0])
        assertEquals(4, (page.list().layoutManager as GridLayoutManager).spanCount)
        folders(folder(1, 3), folder(2, 5), folder(3, 0))
        val list = page.list()
        val cards = List(3) { list.row(it) }.map {
            it.label(R.id.textView) to it.label(R.id.text_sub)
        }
        assertEquals(
            listOf("folder 1" to "3个内容", "folder 2" to "5个内容", "folder 3" to "0个内容"),
            cards
        )
        assertEquals("only one cover is missing", listOf(2L), asked(COVER).map { it[0] })
        answer(
            COVER,
            json<BaseResponse<FolderDetailModel>>("""{"data":{"id":2,"cover":"//new"}}""")
        )
        idle()
        assertEquals("//new", preferences.getString("fav2", ""))
        list.row(1).performClick()
        idle()
        val folder = (opened as FavoriteFolderFragment).requireArguments()
        assertEquals("2, folder 2", "${folder.get("id")}, ${folder.get("title")}")
    }

    @Test
    fun keepsTheFoldersForTheNextStart() = signedIn {
        val page = show(FavoriteFoldersFragment())
        folders(folder(1, 0))
        page.followsEvents(
            FOLDERS,
            "signIn",
            "updateUserInfo",
            "signOut",
            "clickTab4",
            "clickTopTab0",
            "keyMenuPress"
        )
        leave()
        idle()
        val again = show(FavoriteFoldersFragment())
        waitFor("shows the kept list") { again.list().adapter?.itemCount == 1 }
        answer(FOLDERS, json<BaseResponse<FavoriteFoldersWrapper>>("{}"))
        idle()
        assertEquals(1, again.list().adapter?.itemCount)
        fail(FOLDERS, IOException())
        idle()
        assertFalse("the kept list stays", again.showsStatus())
        assertTrue(checkNotNull(again.listAdapter).loadFailed())
        again.reloadContent()
        folders(folder(4, 0), folder(5, 0))
        assertFalse(again.showsStatus())
        assertEquals("folder 4", again.list().row(0).label(R.id.textView))
        account.signedIn = false
        val sent = asked(FOLDERS).size
        again.reloadContent()
        assertTrue(again.showsStatus())
        assertEquals(sent, asked(FOLDERS).size)
    }

    private fun subscriptions(more: Boolean, vararg rows: String) {
        val answer = """{"data":{"has_more":$more,"list":${rows.toList()}}}"""
        answer(SUBSCRIPTIONS, json<BaseResponse<SubscriptionsResponse>>(answer))
        idle()
    }

    private fun subscription(id: Int, type: Int, state: Int = 0) =
        """{"id":$id,"mid":5,"type":$type,"state":$state,"title":"row $id","media_count":3}"""

    @Test
    fun opensWhatTheUserSubscribedTo() = signedIn {
        account.userId = 77
        val page = show(SubscriptionsFragment())
        assertEquals(listOf<Any?>(77L, 1, 20), asked(SUBSCRIPTIONS).last().dropLast(1))
        subscriptions(true, subscription(7, 21), subscription(8, 21, state = 1))
        assertEquals("the server tells of more", 2, asked(SUBSCRIPTIONS).last()[1])
        subscriptions(false, subscription(9, 11))
        assertFalse(page.hasMore())
        val list = page.list()
        assertEquals("without the one that is gone", 2, page.rows.size)
        val card = list.row(0)
        assertEquals("row 7" to "3个视频", card.label(R.id.textView) to card.label(R.id.text_sub))
        card.performClick()
        idle()
        val collection = asked("getCollectionVideos").last()[0] as CollectionModel
        assertEquals(5L to 7L, collection.mid to collection.season_id)
        assertEquals("row 7", opened.requireView().label(R.id.text_main_title))
        leave()
        list.row(1).performClick()
        idle()
        val folder = opened as FavoriteFolderFragment
        assertEquals(9L, asked(FOLDER).last()[0])
        saved(1..2)
        folder.list().row(0).performLongClick()
        idle()
        assertNull("someone else's folder offers no removal", dialog())
    }

    @Test
    fun subscriptionsFollowTheAccount() = signedIn {
        val page = show(SubscriptionsFragment())
        subscriptions(false)
        assertTrue(page.showsStatus())
        page.followsEvents(
            SUBSCRIPTIONS,
            "signIn",
            "updateUserInfo",
            "signOut",
            "clickTab4",
            "clickTopTab5"
        )
        account.signedIn = false
        val sent = asked(SUBSCRIPTIONS).size
        page.reloadContent()
        assertTrue(page.showsStatus())
        assertEquals(sent, asked(SUBSCRIPTIONS).size)
    }

    private fun openFolder() = show(
        FavoriteFolderFragment().apply { arguments = bundleOf("id" to 8L, "title" to "music") }
    )

    private fun saved(ids: Iterable<Int>, more: String = "") {
        val list = ids.map { """{"id":$it,"type":2,"title":"video $it"$more}""" }
        answer(
            FOLDER,
            json<BaseResponse<FavoriteFolderDetailWrapper>>("""{"data":{"medias":$list}}""")
        )
        idle()
    }

    @Test
    fun loadsTheVideosOfAFolder() = signedIn {
        val page = openFolder()
        assertEquals("music", page.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any?>(8L, 1, 20), asked(FOLDER).last().dropLast(1))
        saved(1..20, ""","cover":"//c"""")
        assertEquals("//c", preferences.getString("fav8", ""))
        assertTrue(page.list().row(0).isFocused)
        page.list().scrollToPosition(19)
        idle()
        assertEquals(2, asked(FOLDER).last()[1])
        fail(FOLDER, IOException())
        idle()
        assertFalse(page.showsStatus())
        assertEquals(1, page.pageNumber)
        page.loadPage(++page.pageNumber)
        saved(21..22)
        assertEquals((1..22).map { "$it" }, page.titles())
        assertFalse(page.hasMore())
        page.reloadContent()
        saved(emptyList())
        assertTrue(page.showsStatus())
        page.reloadContent()
        fail(FOLDER, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        saved(1..2)
        assertFalse(page.showsStatus())
        page.refresh()
        fail(FOLDER, IOException())
        idle()
        assertFalse("what it shows stays", page.showsStatus())
        page.followsEvents(FOLDER, "signIn", "updateUserInfo", "signOut", "clickTab4")
        assertTrue(remove(page, 1))
        val sent = (asked("postForm").last()[0] as Array<*>).joinToString()
        assertEquals("x/v3/fav/resource/batch-del, resources, 2:2, media_id, 8", sent)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(listOf("1"), page.titles())
    }

    @Test
    fun describesASavedVideo() = signedIn {
        val page = openFolder()
        val counts = ""","cnt_info":{"play":12345,"danmaku":6}"""
        saved(1..2, """$counts,"duration":65,"fav_time":1500000000""")
        val card = page.list().row(0)
        assertEquals(
            listOf("video 1", "收藏于：" + DisplayFormat.ago(1_500_000_000), "1.2万", "6", "01:05"),
            card.texts()
        )
        assertEquals(listOf(false), card.shown(R.id.image_avatar))
        page.reloadContent()
        saved(1..3)
        assertEquals(listOf(null, null, null), page.list().row(0).texts().drop(2))
        for (mode in 0..3) {
            account.continuationMode = mode
            page.list().row(1).performClick()
            idle()
            val list = (opened as PlaybackFragment).arguments?.getSerializable("list")
            val after = (list as ArrayList<*>?)?.size
            leave()
            idle()
            if (after != null) {
                assertEquals("the ones after it", 1, after)
                page.list().row(2).performClick()
                idle()
                assertEquals(false, (opened as PlaybackFragment).arguments?.containsKey("list"))
                return@signedIn
            }
        }
        assertTrue("no mode plays the list", false)
    }

    private fun followed(ids: Iterable<Int>) {
        val list = ids.map { """{"season_id":$it,"title":"s$it","progress":"p"}""" }
        answer(
            SERIES,
            json<BaseResponse<MyFollowingResponseWrapper>>("""{"data":{"list":$list}}""")
        )
        idle()
    }

    private fun FollowedSeriesFragment.names() = rows.map { (it as SeriesModel).title }

    private fun openSeries(type: Int) =
        show(FollowedSeriesFragment().apply { arguments = bundleOf("type" to type) })

    @Test
    fun anOlderListNeverReplacesANewerOne() = signedIn {
        val page = openSeries(2)
        val written = Collections.synchronizedList(mutableListOf<String>())
        page.runIo {
            Thread.sleep(200)
            written += "older"
        }
        page.runIo { written += "newer" }
        waitFor("both are written") { written.size == 2 }
        assertEquals(listOf("older", "newer"), written)
    }

    @Test
    fun loadsTheFollowedSeries() = signedIn {
        account.userId = 77
        val page = openSeries(2)
        assertEquals(listOf<Any?>(2, 1, 20, 77L), asked(SERIES).last().dropLast(1))
        assertEquals(6, page.spanCount())
        followed(1..20)
        page.list().scrollToPosition(19)
        idle()
        assertEquals(2, asked(SERIES).last()[1])
        followed(21..21)
        assertEquals((1..21).map { "s$it" }, page.names())
        assertFalse(page.hasMore())
        val card = page.list().row(2)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, card.layoutParams.width)
        card.performClick()
        idle()
        val series = (opened as SeriesDetailFragment).requireArguments()
        assertEquals("3, s3", "${series.get("seasonId")}, ${series.get("title")}")
        leave()
        idle()
        page.followsEvents(SERIES, "clickTab4", "updateUserInfo", "signIn", "signOut")
        page.reloadContent()
        followed(1..2)
        assertTrue(remove(page, 1))
        val sent = (asked("postForm").last()[0] as Array<*>).joinToString()
        assertEquals("pgc/web/follow/del, season_id, 2", sent)
        page.reloadContent()
        followed(emptyList())
        assertTrue(page.showsStatus())
        leave()
        idle()

        val again = openSeries(2)
        waitFor("shows the kept list") { again.names() == listOf("s1", "s2") }
        fail(SERIES, IOException())
        idle()
        assertEquals("DOWN tries again", true, again.hasMore())
        assertFalse(again.showsStatus())
        leave()
        idle()
        val anime = openSeries(1)
        idle()
        assertTrue("each kind has a list of its own", anime.rows.isEmpty())
        fail(SERIES, IOException())
        idle()
        assertTrue(anime.showsStatus())
    }

    /** Loads [page] to its end from a server that closes the gap when a row is removed. */
    private fun removeWhileLoading(
        page: PagedListFragment<*>,
        request: String,
        send: (List<Int>) -> Unit,
        ids: () -> List<Int>
    ) {
        val left = (1..85).toMutableList()
        var served = asked(request).size - 1

        fun serve() {
            while (served < asked(request).size) {
                val number = asked(request)[served++][1] as Int
                send(left.drop((number - 1) * 20).take(20))
            }
        }

        fun toTheEnd() {
            page.list().scrollToPosition(page.rows.lastIndex)
            idle()
        }

        fun remove(position: Int) {
            left -= ids()[position]
            assertTrue(remove(page, position))
            answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
            idle()
        }
        serve()
        remove(1)
        toTheEnd()
        fail(request, IOException())
        served = asked(request).size
        idle()
        page.list().scrollToPosition(0)
        idle()
        toTheEnd()
        serve()
        assertEquals("after the first page", left.take(ids().size), ids())
        repeat(21) { remove(0) }
        repeat(8) {
            toTheEnd()
            serve()
        }
        assertEquals(left, ids())
        assertFalse(page.hasMore())
    }

    @Test
    fun removingSkipsNothing() = signedIn {
        val folder = openFolder()
        removeWhileLoading(folder, FOLDER, { saved(it) }) { folder.titles().map { it.toInt() } }
        val series = openSeries(1)
        removeWhileLoading(series, SERIES, ::followed) {
            series.rows.map { (it as SeriesModel).season_id.toInt() }
        }
    }

    @Test
    fun strangersAreAskedToSignIn() {
        for (page in listOf(FollowedSeriesFragment(), FavoriteFolderFragment())) {
            show(page)
            assertTrue(page.showsStatus())
            page.reloadContent()
            idle()
            assertTrue(opened is QrLoginFragment)
        }
        assertTrue(asked(SERIES).isEmpty() && asked(FOLDER).isEmpty())
    }

    private fun library(): Triple<MyLibraryFragment, TabLayout, ViewPager> {
        val page = show(MyLibraryFragment())
        val view = page.requireView()
        return Triple(page, view.findViewById(R.id.tabLayout), view.findViewById(R.id.viewPager))
    }

    @Test
    fun hasATabForEveryList() = signedIn {
        val (page, tabs, pager) = library()
        val names = listOf(
            R.string.history,
            R.string.collection,
            R.string.following_animation,
            R.string.following_series,
            R.string.later_watch,
            R.string.subscriptions
        ).map(::text)
        assertEquals(names, List(tabs.tabCount) { "${tabs.getTabAt(it)?.text}" })
        assertEquals(0, pager.currentItem)
        val sent = asked("getHistory").size
        tabs.getTabAt(0)?.select()
        idle()
        assertEquals("choosing the open tab loads it again", sent + 1, asked("getHistory").size)
        ScreenEvents.post("signIn")
        val avatar: View = page.requireView().findViewById(R.id.image_avatar)
        avatar.performClick()
        idle()
        assertTrue(dialog() is AccountDialog)
        dialog()?.dismiss()
        leave()
        idle()
        preferences.edit().putInt("defaultStartPage", 6).commit()
        assertEquals(2, library().third.currentItem)
    }

    @Test
    fun theAvatarOfAStrangerLeadsToTheSignIn() {
        val (page, _, _) = library()
        val before = activity.supportFragmentManager.fragments.size
        page.requireView().findViewById<View>(R.id.image_avatar).performClick()
        idle()
        assertEquals(before + 1, activity.supportFragmentManager.fragments.size)
    }

    @Test
    fun asksWhatToSearchTheHistoryFor() {
        val button = { opened.requireView().findViewById<View>(R.id.button_search_history) }
        library()
        assertFalse("nothing to search", button().isShown)
        leave()
        signedIn {
            library()
            assertTrue(button().isShown)

            fun search(words: String) {
                button().performClick()
                idle()
                val prompt = dialog() as AlertDialog
                val field = checkNotNull(prompt.window).decorView.all()
                    .filterIsInstance<EditText>().single()
                field.setText(words)
                field.onEditorAction(EditorInfo.IME_NULL)
                assertTrue(prompt.isShowing)
                field.onEditorAction(EditorInfo.IME_ACTION_DONE)
                idle()
            }
            search(" ")
            assertTrue(opened is MyLibraryFragment)
            search(" cat ")
            assertTrue(opened is HistorySearchFragment)
            assertEquals("cat", opened.arguments?.getString("keyword"))
        }
    }
}
