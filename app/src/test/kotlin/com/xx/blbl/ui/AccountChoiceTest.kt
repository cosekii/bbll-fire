package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.SignOutModel
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.state.AppState
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.dialog.AccountDialog
import com.xx.blbl.ui.dialog.chooseAccount
import com.xx.blbl.ui.screen.ScreenEvents
import java.io.IOException
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val USER = "getUserDetailInfo"

/** Several accounts, of which one is in use. */
class AccountChoiceTest : ListTest() {
    /** Another one after each change of the account. */
    private val screen get() = resumed()
    private val environment get() = AppController.environment()
    private val address = "https://api.bilibili.com/x".toHttpUrl()

    /** What the server sets when somebody signs in. */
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

    /** The account whose cookies go with a request. */
    private fun sent() = environment.cookieJar().loadForRequest(address).map { it.value }.sorted()

    private fun of(id: Long) = listOf("SESSDATA-$id", "bili_jct-$id")

    private fun others() = account.otherAccounts.all().map { it.first }

    private fun avatar() {
        screen.tabBar.findViewById<View>(R.id.image_avatar).performClick()
        idle()
    }

    private fun options(): RecyclerView = checkNotNull(dialog()).findViewById(R.id.recyclerView)

    private fun names() = options().run {
        List(checkNotNull(adapter).itemCount) {
            row(it).findViewById<TextView>(R.id.text_view_primary).text.toString()
        }
    }

    private fun choose(name: String) {
        if (dialog() == null) avatar()
        (dialog() as? AccountDialog)?.requireViewById<View>(R.id.button_switch_account)
            ?.performClick()
        idle()
        options().row(names().indexOf(name)).performClick()
        idle()
    }

    private fun login() = screen.supportFragmentManager.findFragmentByTag("signIn")

    /** Account 5 set aside, 7 in use. */
    private fun two() {
        nobody()
        signIn(5)
        choose(text(R.string.add_account))
        assertTrue(login() is QrLoginFragment)
        assertFalse(account.signedIn)
        assertEquals(emptyList<String>(), sent())
        nobody()
        screen.back()
        signIn(7)
        assertEquals(listOf(5L), others())
        assertEquals(of(7), sent())
    }

    @Test
    fun changesTheAccount() {
        two()
        account.cache.write("historyCacheList", "of 7")
        avatar()
        checkNotNull(dialog()).findViewById<View>(R.id.button_switch_account).performClick()
        idle()
        assertEquals(listOf("user 7", "user 5", text(R.string.add_account)), names())
        choose("user 5")
        assertEquals(of(5), sent())
        assertTrue(account.signedIn)
        assertEquals("", account.avatar)
        assertNull(account.cache.read("historyCacheList"))
        assertEquals(listOf(7L), others())
        assertEquals("after a restart too", 5L, AppState().userId)
        assertEquals(of(5), environment.cookieStore().loadAll().map { it.value }.sorted())
        known(5)
        assertEquals("f5", account.avatar)
        choose("user 5")
        assertEquals("the one in use", listOf(7L), others())
        assertEquals("never signs out", 0, asked("signOut").size)
    }

    /** The pages that are not on the screen do not hear that the account changed. */
    @Test
    fun noPageKeepsTheListsOfTheAccountBefore() {
        two()
        screen.selectTab(4)
        idle()
        answer("getHistory", watched(listOf(entry(70))))
        idle()
        assertTrue("video 70" in shownTexts())
        screen.selectTab(0)
        idle()
        choose("user 5")
        known(5)
        screen.selectTab(4)
        idle()
        assertFalse("video 70" in shownTexts())
        answer("getHistory", watched(listOf(entry(50))))
        idle()
        assertTrue("video 50" in shownTexts())
    }

    private fun shownTexts() = screen.window.decorView.all().filterIsInstance<TextView>()
        .map { "${it.text}" }.toSet()

    @Test
    fun anOlderAnswerDoesNotBringTheAccountBack() {
        two()
        ScreenEvents.post("signIn")
        val older = callback(USER)
        // The page of the user does not wait for the answer, as the avatar does.
        screen.chooseAccount()
        idle()
        choose("user 5")
        older.onResponse(user(7))
        idle()
        assertEquals(5L, account.userId)
        fail(USER, IOException())
        idle()
        assertEquals(5L, account.userId)
        assertTrue(account.signedIn)
    }

    @Test
    fun anOlderAnswerDoesNotSignOut() {
        nobody()
        signIn(5)
        choose(text(R.string.add_account))
        screen.back()
        idle()
        screen.chooseAccount()
        idle()
        choose("user 5")
        val asked = asked(USER).size
        nobody()
        assertEquals("asks about the new one", asked + 1, asked(USER).size)
        assertEquals(of(5), sent())
        known(5)
        assertEquals("f5", account.avatar)
    }

    @Test
    fun comesBackAfterLeavingTheLogin() {
        nobody()
        signIn(5)
        choose(text(R.string.add_account))
        nobody()
        screen.back()
        idle()
        avatar()
        assertEquals(listOf("user 5", text(R.string.add_account)), names())
        choose("user 5")
        assertEquals(5L, account.userId)
        assertEquals(of(5), sent())
        assertEquals(emptyList<Long>(), others())
    }

    @Test
    fun saysThatALoginHasExpired() {
        two()
        choose("user 5")
        nobody()
        assertEquals(text(R.string.expired), lastToast())
        assertFalse(account.signedIn)
        assertEquals(emptyList<String>(), sent())
        assertEquals(listOf(7L), others())
    }

    @Test
    fun signingInAnewReplacesTheOldLogin() {
        two()
        choose(text(R.string.add_account))
        nobody()
        screen.back()
        signIn(5)
        assertEquals(listOf(7L), others())
        assertEquals(emptyList<Cookie>(), account.otherAccounts.cookies(5))
    }

    @Test
    fun signingOutKeepsTheOthers() {
        two()
        avatar()
        checkNotNull(dialog()).findViewById<View>(R.id.button_sign_out).performClick()
        answer("signOut", json<BaseResponse<SignOutModel>>("""{"code":0}"""))
        idle()
        assertFalse(account.signedIn)
        assertEquals(emptyList<String>(), sent())
        nobody()
        choose("user 5")
        assertEquals(of(5), sent())
        assertEquals(emptyList<Long>(), others())
    }
}
