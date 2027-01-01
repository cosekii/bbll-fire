package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.user.SignOutModel
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.FavoriteFoldersFragment
import com.xx.blbl.ui.user.HistoryFragment
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val USER = "getUserDetailInfo"
private const val HISTORY = "getHistory"
private const val FOLDERS = "getFavoriteFolders"

/** Two made-up accounts: 7 (A) signed in, 5 (B) put aside. A's answers arrive after leaving A. */
class AccountSwitchReplayTest : ListTest() {
    private val environment get() = AppController.environment()
    private val address = "https://api.bilibili.com/x".toHttpUrl()

    private fun signIn(id: Long) {
        val cookies = listOf("SESSDATA", "bili_jct").map {
            Cookie.Builder().name(it).value("$it-$id").domain("bilibili.com")
                .expiresAt(Long.MAX_VALUE).build()
        }
        environment.cookieJar().saveFromResponse(address, cookies)
        ScreenEvents.post("signIn")
        known(id)
    }

    private fun user(id: Long): BaseResponse<UserDetailInfoModel> =
        json("""{"data":{"isLogin":true,"mid":$id,"uname":"user $id","face":"f$id"}}""")

    private fun known(id: Long) {
        answer(USER, user(id))
        idle()
    }

    private fun nobody() {
        answer(USER, json<BaseResponse<UserDetailInfoModel>>("""{"data":{"isLogin":false}}"""))
        idle()
    }

    private fun sent() = environment.cookieJar().loadForRequest(address).map { it.value }.sorted()

    private fun of(id: Long) = listOf("SESSDATA-$id", "bili_jct-$id")

    /** Account 5 (B) put aside, account 7 (A) in use. */
    private fun twoAccounts() {
        nobody()
        signIn(5)
        openAccountOptions()
        chooseRow(text(R.string.add_account), after = true)
        assertFalse(account.signedIn)
        nobody()
        resumed().back()
        idle()
        signIn(7)
        assertEquals(listOf(5L), account.otherAccounts.all().map { it.first })
    }

    private fun openAccountOptions() {
        resumed().tabBar.findViewById<View>(R.id.image_avatar).performClick()
        idle()
        val switch = dialog()?.findViewById<View>(R.id.button_switch_account)
        if (switch != null) {
            switch.performClick()
            idle()
        }
    }

    private fun options(): RecyclerView = checkNotNull(dialog()).findViewById(R.id.recyclerView)

    private fun optionNames(): List<String> = options().run {
        List(checkNotNull(adapter).itemCount) {
            row(it).findViewById<TextView>(R.id.text_view_primary).text.toString()
        }
    }

    /** Clicks an account row; without [after], the late answers can arrive before recreate runs. */
    private fun chooseRow(name: String, after: Boolean) {
        val row = options().row(optionNames().indexOf(name))
        row.performClick()
        if (after) idle()
    }

    private fun switchTo(name: String, id: Long) {
        openAccountOptions()
        chooseRow(name, after = true)
        known(id)
    }

    private fun signOut() {
        resumed().tabBar.findViewById<View>(R.id.image_avatar).performClick()
        idle()
        checkNotNull(dialog()).findViewById<View>(R.id.button_sign_out).performClick()
        answer("signOut", json<BaseResponse<SignOutModel>>("""{"code":0}"""))
    }

    private fun allFragments(): List<Fragment> {
        fun visit(list: List<Fragment>): List<Fragment> =
            list.flatMap { listOf(it) + visit(it.childFragmentManager.fragments) }
        return visit(resumed().supportFragmentManager.fragments)
    }

    private fun history() = allFragments().filterIsInstance<HistoryFragment>()
        .filter { it.isAdded && !it.isHidden }.last()

    private fun folders() = allFragments().filterIsInstance<FavoriteFoldersFragment>()
        .filter { it.isAdded && !it.isHidden }.last()

    private fun folderRows(id: Int): BaseResponse<FavoriteFoldersWrapper> = json(
        """{"code":0,"data":{"list":[{"id":$id,"title":"folder $id","media_count":0}]}}"""
    )

    private fun historyTitles(page: PagedListFragment<*> = history()) =
        page.rows.filterIsInstance<HistoryVideoModel>().map { it.title }

    private fun folderTitles(page: PagedListFragment<*> = folders()) =
        page.rows.filterIsInstance<FavoriteFolderModel>().map { it.title }

    private fun shownTexts() = resumed().window.decorView.all().filterIsInstance<TextView>()
        .map { "${it.text}" }.toSet()

    private fun drainIo() {
        val page = allFragments().filterIsInstance<BaseScreenFragment>().first()
        val done = CountDownLatch(1)
        page.runIo { done.countDown() }
        assertTrue("cache thread answered", done.await(5, TimeUnit.SECONDS))
        idle()
    }

    @Suppress("UNCHECKED_CAST")
    private fun callbackAt(method: String, index: Int) =
        asked(method)[index].last() as NetResultCallback<Any?>

    private fun failFrom(method: String, index: Int) {
        asked(method).indices.drop(index).forEach {
            callbackAt(method, it).onFailure(IOException("offline"))
        }
        idle()
    }

    @Test
    fun lateHistoryAndFoldersAfterSignOutNeverShowOrCache() {
        twoAccounts()
        resumed().selectTab(4)
        idle()
        answer(HISTORY, watched(listOf(entry(70))))
        answer(FOLDERS, folderRows(700))
        idle()
        drainIo()
        assertEquals(listOf("video 70"), historyTitles())
        assertEquals(listOf("folder 700"), folderTitles())

        ScreenEvents.post("keyMenuPress")
        idle()
        val lateHistory = callback(HISTORY)
        val lateFolders = callback(FOLDERS)
        signOut()
        // They arrive after the account was cleared, while recreate has not destroyed the views yet.
        lateHistory.onResponse(watched(listOf(entry(99))))
        lateFolders.onResponse(folderRows(999))

        assertTrue("history stays on the sign-in prompt", history().showsStatus())
        assertTrue("folders stay on the sign-in prompt", folders().showsStatus())
        assertTrue(historyTitles().isEmpty())
        assertTrue(folderTitles().isEmpty())

        idle()
        nobody()
        drainIo()
        assertNull("late history not written to disk", account.cache.read("historyCacheList"))
        assertNull("late folders not written to disk", account.cache.read("collectionCacheList"))

        // From signed out (owner 0, no recreate) into B, whose network is offline.
        switchTo("user 5", 5)
        val historyFrom = asked(HISTORY).size
        val foldersFrom = asked(FOLDERS).size
        resumed().selectTab(4)
        idle()
        failFrom(HISTORY, historyFrom)
        failFrom(FOLDERS, foldersFrom)
        assertTrue("B does not see A's late history", historyTitles().isEmpty())
        assertTrue("B does not see A's late folders", folderTitles().isEmpty())
        assertFalse("video 99" in shownTexts())
        assertFalse("folder 999" in shownTexts())

        // Signing back into A afterwards still loads A's own data.
        signIn(7)
        resumed().selectTab(4)
        idle()
        assertEquals(of(7), sent())
        assertEquals(7L, asked(FOLDERS).last()[0])
        answer(HISTORY, watched(listOf(entry(71))))
        answer(FOLDERS, folderRows(701))
        idle()
        drainIo()
        assertEquals(listOf("video 71"), historyTitles())
        assertEquals(listOf("folder 701"), folderTitles())
    }

    @Test
    fun lateHistoryAndFoldersOfHiddenPagesDoNotLeakIntoB() {
        twoAccounts()
        val hiddenHistory = show(HistoryFragment())
        val hiddenFolders = show(FavoriteFoldersFragment())
        show(QuietPage())
        assertTrue(hiddenHistory.isHidden && hiddenFolders.isHidden)
        val historyFrom = asked(HISTORY).size
        val foldersFrom = asked(FOLDERS).size
        val aHistory = callbackAt(HISTORY, historyFrom - 1)
        val aFolders = callbackAt(FOLDERS, foldersFrom - 1)

        openAccountOptions()
        chooseRow("user 5", after = false)
        // B is already the state, but the activity has not been recreated yet.
        assertEquals(5L, account.userId)
        aHistory.onResponse(watched(listOf(entry(98))))
        aFolders.onResponse(folderRows(998))

        assertTrue(hiddenHistory.rows.isEmpty())
        assertTrue(hiddenFolders.rows.isEmpty())

        idle()
        known(5)
        drainIo()
        assertNull(account.cache.read("historyCacheList"))
        assertNull(account.cache.read("collectionCacheList"))

        // B opens its own lists offline: nothing of A's pages may appear.
        val bHistoryFrom = asked(HISTORY).size
        val bFoldersFrom = asked(FOLDERS).size
        resumed().selectTab(4)
        idle()
        failFrom(HISTORY, bHistoryFrom)
        failFrom(FOLDERS, bFoldersFrom)
        assertTrue(historyTitles().isEmpty())
        assertTrue(folderTitles().isEmpty())
        assertFalse("video 98" in shownTexts())
        assertFalse("folder 998" in shownTexts())
    }

    @Test
    fun aCacheWriteStillQueuedWhenSwitchingDoesNotLandUnderB() {
        twoAccounts()
        resumed().selectTab(4)
        idle()
        answer(HISTORY, watched(listOf(entry(70))))
        answer(FOLDERS, folderRows(700))
        idle()
        drainIo()

        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        history().runIo {
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
        }
        assertTrue("cache thread is busy", entered.await(5, TimeUnit.SECONDS))
        try {
            ScreenEvents.post("keyMenuPress")
            idle()
            // A's fresh answers arrive before the switch; their disk writes queue behind the slow IO.
            answer(HISTORY, watched(listOf(entry(72))))
            answer(FOLDERS, folderRows(702))
            assertEquals(listOf("video 72"), historyTitles())

            switchTo("user 5", 5)
        } finally {
            release.countDown()
        }
        drainIo()
        val historyFrom = asked(HISTORY).size
        val foldersFrom = asked(FOLDERS).size
        failFrom(HISTORY, historyFrom)
        failFrom(FOLDERS, foldersFrom)

        assertEquals(5L, account.userId)
        assertTrue("B's list has no A rows", historyTitles().isEmpty())
        assertTrue("B's folders have no A folders", folderTitles().isEmpty())
        assertFalse("video 72" in shownTexts())
        assertFalse("folder 702" in shownTexts())
        assertNull("A's history file was not recreated", account.cache.read("historyCacheList"))
        assertNull("A's folder file was not recreated", account.cache.read("collectionCacheList"))
    }

    @Test
    fun switchingBackToARestoresA() {
        twoAccounts()
        resumed().selectTab(4)
        idle()
        switchTo("user 5", 5)
        resumed().selectTab(4)
        idle()
        answer(HISTORY, watched(listOf(entry(50))))
        answer(FOLDERS, folderRows(500))
        idle()
        drainIo()
        assertEquals(listOf("video 50"), historyTitles())

        switchTo("user 7", 7)
        resumed().selectTab(4)
        idle()
        assertTrue(account.signedIn)
        assertEquals(7L, account.userId)
        assertEquals(of(7), sent())
        assertEquals(7L, asked(FOLDERS).last()[0])
        answer(HISTORY, watched(listOf(entry(77))))
        answer(FOLDERS, folderRows(777))
        idle()
        drainIo()

        assertEquals(listOf("video 77"), historyTitles())
        assertEquals(listOf("folder 777"), folderTitles())
        assertFalse("video 50" in shownTexts())
        assertFalse("folder 500" in shownTexts())
    }
}
