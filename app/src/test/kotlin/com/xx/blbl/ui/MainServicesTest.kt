package com.xx.blbl.ui

import android.content.Intent
import android.os.PowerManager
import android.view.View
import com.xx.blbl.R
import com.xx.blbl.model.WbiImage
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.dialog.AccountDialog
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.screen.ScreenEvents
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPowerManager

/** The account, and the receiver that phones cast to. */
class MainServicesTest : ScreenTest() {
    private fun user(more: String = ""): BaseResponse<UserDetailInfoModel> = json(
        """{"code":0,"data":{"isLogin":true,"mid":7,"uname":"n","face":"","money":2.5,
        "vipStatus":1,"level_info":{"current_level":5},"vip_label":{"text":"大会员"}$more}}"""
    )

    private fun nobody(): BaseResponse<UserDetailInfoModel> =
        json("""{"code":-101,"data":{"isLogin":false}}""")

    private fun noData(): BaseResponse<UserDetailInfoModel> =
        json("""{"code":-101,"message":"账号未登录","data":null}""")

    private fun avatar(): View = activity.tabBar.findViewById(R.id.image_avatar)

    private fun login() = activity.supportFragmentManager.findFragmentByTag("signIn")

    @Test
    fun keepsTheAccount() {
        val events = ArrayList<String>()
        val listener = ScreenEvents.Listener { events += it }
        ScreenEvents.register(listener)
        answer(USER, user(""","wbi_img":{"img_url":"i","sub_url":"s"}"""))
        assertEquals(listOf("updateUserInfo"), events)
        assertTrue(account.signedIn)
        assertTrue(account.premiumMember)
        assertEquals(
            listOf(7L, "n", 5, "大会员"),
            account.run { listOf(userId, nickname, userLevel, vipLabel) }
        )
        assertEquals(2.5f, account.coinBalance, 0f)
        val saved = preferences.all
        assertEquals(
            listOf(7L, "n", "", 5, "大会员", 2.5f),
            listOf("user_mid", "nickname", "avatar", "user_level", "user_vip", "coinMoney")
                .map(saved::get)
        )
        assertEquals(1, asked("setWbiInfo").size)
        assertEquals(1, asked("getMainPage").size)
        ScreenEvents.unregister(listener)
    }

    @Test
    fun forgetsAnAccountThatSignedOut() {
        answer(USER, user())
        ScreenEvents.post("signIn")
        idle()
        assertEquals(2, asked(USER).size)
        val events = ArrayList<String>()
        val listener = ScreenEvents.Listener { events += it }
        ScreenEvents.register(listener)
        answer(USER, nobody())
        assertEquals(listOf("signOut"), events)
        assertFalse(account.signedIn)
        assertEquals(0L, preferences.getLong("user_mid", 1))
        assertEquals("only for an account", 1, asked("getMainPage").size)
        ScreenEvents.unregister(listener)
    }

    @Test
    fun keepsWbiKeysWhenNobodyIsSignedIn() {
        val guest = json<BaseResponse<UserDetailInfoModel>>(
            """{"code":-101,"message":"账号未登录","data":{"isLogin":false,"wbi_img":""" +
                """{"img_url":"https://i0.hdslb.com/bfs/wbi/abc.png",""" +
                """"sub_url":"https://i0.hdslb.com/bfs/wbi/def.png"}}}"""
        )
        answer(USER, guest)
        assertEquals(1, asked("setWbiInfo").size)
        assertEquals(
            "https://i0.hdslb.com/bfs/wbi/abc.png",
            (asked("setWbiInfo").single().single() as WbiImage).img_url
        )
        assertFalse(account.signedIn)
        assertEquals(0, asked("getMainPage").size)

        answer(USER, noData())
        assertEquals(1, asked("setWbiInfo").size)
    }

    @Test
    fun forgetsAnAccountWhenTheServerSaysNotLoggedIn() {
        answer(USER, noData())
        assertNull("a guest is not told their session expired", lastToast())
        assertFalse(account.signedIn)

        ScreenEvents.post("signIn")
        idle()
        answer(USER, user())
        assertTrue(account.signedIn)
        preferences.edit()
            .putInt("giveCoinNumber", 1)
            .putInt("imageQualityLevel", 116)
            .putInt("theme", 2)
            .commit()
        account.cache.write("recentSearch", arrayListOf("火幕"))
        account.cache.write("watchLaterCacheList", arrayListOf("cached"))
        val events = ArrayList<String>()
        val listener = ScreenEvents.Listener { events += it }
        ScreenEvents.register(listener)
        try {
            ScreenEvents.post("signIn")
            idle()
            answer(USER, noData())
            idle()
            assertEquals(listOf("signIn", "signOut", "clickTab0"), events)
            assertFalse(account.signedIn)
            assertEquals(0L, account.userId)
            assertEquals(0L, preferences.getLong("user_mid", -1))
            assertEquals(text(R.string.expired), lastToast())
            assertEquals(1, preferences.getInt("giveCoinNumber", 2))
            assertEquals(116, preferences.getInt("imageQualityLevel", 0))
            assertEquals(2, preferences.getInt("theme", 0))
            assertEquals(listOf("火幕"), account.cache.read("recentSearch"))
            assertNull("account lists are dropped", account.cache.read("watchLaterCacheList"))
            val current = resumed()
            current.tabBar.findViewById<View>(R.id.image_avatar).performClick()
            answer(USER, noData())
            idle()
            assertTrue(
                current.supportFragmentManager.findFragmentByTag("signIn") is QrLoginFragment
            )
        } finally {
            ScreenEvents.unregister(listener)
        }
    }

    @Test
    fun aFailureKeepsTheAccount() {
        account.signedIn = true
        fail(USER, IOException("no"))
        assertTrue(account.signedIn)
        assertEquals(text(R.string.no_connection), lastToast())
        ScreenEvents.post("signIn")
        answer(USER, null)
        assertTrue(account.signedIn)
        ScreenEvents.post("signIn")
        ScreenEvents.post("signIn")
        idle()
        assertEquals("one at a time", 3, asked(USER).size)
    }

    @Test
    fun theAvatarOpensTheAccountOnceItIsKnown() {
        avatar().performClick()
        idle()
        assertNull(dialog())
        assertNull(login())
        answer(USER, user())
        idle()
        assertTrue(dialog() is AccountDialog)
        checkNotNull(dialog()).dismiss()
        avatar().performClick()
        idle()
        assertTrue(dialog() is AccountDialog)
    }

    @Test
    fun theAvatarOpensTheLogin() {
        avatar().performClick()
        // The user goes on, so nothing may open later.
        activity.tabBar.clearFocus()
        activity.back()
        answer(USER, nobody())
        idle()
        assertNull(login())
        avatar().performClick()
        idle()
        assertTrue(login() is QrLoginFragment)
    }

    @Test
    fun aFailureOpensNothing() {
        avatar().performClick()
        fail(USER, IOException("no"))
        idle()
        assertNull(login())
        assertNull(dialog())
    }

    private fun power(): PowerManager = app.getSystemService(PowerManager::class.java)

    private fun broadcast(action: String) {
        app.sendBroadcast(Intent(action))
        idle(0)
    }

    private fun stopped(test: () -> Unit) {
        controller.pause().stop()
        test()
        controller.restart().start().resume()
        idle()
    }

    @Test
    fun receivesFromPhonesWhileItIsOpen() {
        val receiver = checkNotNull(activity.castReceiver())
        stopped {
            assertSame(receiver, activity.castReceiver())
            idle(1500)
            assertNull("another app is in front", activity.castReceiver())
        }
        assertNotNull(activity.castReceiver())
        stopped { assertNotNull(activity.castReceiver()) }
    }

    @Test
    fun receivesDuringTheScreensaver() {
        assertFalse(activity.inScreensaver())
        stopped {
            broadcast(Intent.ACTION_DREAMING_STARTED)
            assertTrue(activity.inScreensaver())
            idle(20_000)
            assertNotNull(activity.castReceiver())
            broadcast(Intent.ACTION_DREAMING_STOPPED)
            assertFalse(activity.inScreensaver())
            idle(4000)
            assertNotNull(activity.castReceiver())
            idle(1500)
            assertNull("another app came to the front", activity.castReceiver())
        }
    }

    @Test
    fun receivesWhileTheScreenIsOff() {
        shadowOf(power()).turnScreenOn(false)
        stopped {
            idle(20_000)
            assertNotNull(activity.castReceiver())
            shadowOf(power()).turnScreenOn(true)
            broadcast(Intent.ACTION_SCREEN_ON)
            idle(6000)
            assertNull(activity.castReceiver())
        }
    }

    @Test
    fun restartsTheReceiver() {
        val old = activity.castReceiver()
        activity.restartCastReceiver()
        assertNull(activity.castReceiver())
        idle(800)
        assertNotNull(activity.castReceiver())
        assertNotSame(old, activity.castReceiver())
        activity.restartCastReceiver()
        stopped {
            idle(800)
            assertNull("only while the app is on screen", activity.castReceiver())
        }
    }

    @Test
    fun runsAnActionWhenTheScreenIsBack() {
        var runs = 0
        stopped {
            activity.wake { runs++ }
            assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)
            assertEquals(0, runs)
        }
        assertEquals(1, runs)
        stopped { }
        assertEquals(1, runs)
        stopped {
            activity.wake { runs++ }
            idle(121_000)
        }
        assertEquals("too late", 1, runs)
    }

    @Test
    fun playsWhatAPhoneShared() {
        fun intent(text: String) = Intent().putExtra("com.amazon.extra.DIAL_PARAM", text)
        val start = Robolectric.buildActivity(MainActivity::class.java, intent("BV1xx411c7mD"))
        start.setup()
        waitFor("the video opens") {
            start.get().supportFragmentManager.findFragmentByTag("videoPlayer") != null
        }
        start.pause().stop().destroy()
        controller.newIntent(intent("no video at all"))
        waitFor("says so") { lastToast() == "投屏内容里没有视频编号，无法播放" }
        assertNull(activity.supportFragmentManager.findFragmentByTag("videoPlayer"))
        controller.newIntent(Intent())
        controller.newIntent(intent("BV1xx411c7mD"))
        waitFor("the video opens") {
            activity.supportFragmentManager.findFragmentByTag("videoPlayer") != null
        }
    }

    @Test
    fun theBackgroundRestsBehindAVideo() {
        val picture = activity.findViewById<View>(R.id.mainBackgroundImage)
        assertEquals(View.VISIBLE, picture.visibility)
        show(PlaybackFragment())
        assertEquals(View.GONE, picture.visibility)
        activity.supportFragmentManager.popBackStackImmediate()
        idle()
        assertEquals(View.VISIBLE, picture.visibility)
    }

    private companion object {
        const val USER = "getUserDetailInfo"
    }
}
