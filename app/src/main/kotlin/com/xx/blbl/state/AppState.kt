package com.xx.blbl.state

import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.platform.CacheFacade
import java.io.File

/** The account and the choices that several pages read. */
class AppState {
    private val preferences = AppController.instance().getSharedPreferences("BLBL", 0)

    val cache = CacheFacade(File(AppController.instance().cacheDir, "BBLLCache"))

    val otherAccounts = OtherAccounts(AppController.instance())

    var avatar: String? = preferences.getString("avatar", "")

    var nickname: String? = preferences.getString("nickname", "")

    var vipLabel: String? = preferences.getString("user_vip", "")

    /** Bumped before cached lists are cleared, so late answers and writes of an old account drop. */
    @Volatile var accountEpoch = 0
        private set

    var userId = preferences.getLong("user_mid", 0)
        set(value) {
            if (field != value) accountEpoch++
            field = value
        }

    var userLevel = preferences.getInt("user_level", 0)

    var coinBalance = preferences.getFloat("coinMoney", 0f)

    // Until the account refresh says otherwise; it can fail when the network is not up yet.
    var signedIn = userId != 0L

    var premiumMember = false

    var continuationMode = preferences.getInt("continuationPlayType", 0)

    var imageQuality = preferences.getInt("imageQualityLevel", 1)

    var showVideoDetails = preferences.getBoolean("showVideoDetail", false)

    var simpleRemoteKeys = preferences.getBoolean("simpleKeyPress", false)

    var displayWidth = 1920

    var displayHeight = 1080

    /** What to say when this account does not get the quality with this code, or null. */
    fun qualityNeeds(code: Int): Int? = when {
        code > VideoQuality.Q1080P.code && !premiumMember -> R.string.change_resolution_need_vip
        code > VideoQuality.Q720P.code && !signedIn -> R.string.change_resolution_need_login
        else -> null
    }

    fun clearAccount() {
        accountEpoch++
        // Also called on each start without an account, whose cached pages are worth keeping.
        if (userId != 0L) cache.clearAccount()
        avatar = ""
        nickname = ""
        vipLabel = ""
        userId = 0
        userLevel = 0
        coinBalance = 0f
        signedIn = false
        premiumMember = false
        preferences.edit {
            putLong("user_mid", 0)
            putString("nickname", "")
            putString("avatar", "")
            putInt("user_level", 0)
            putString("user_vip", "")
            remove("cookies")
        }
        AppController.environment().clearCookies()
    }

    /** Puts the account aside. It stays signed in, for [useAccount]. */
    fun leaveAccount() {
        if (userId != 0L) {
            val cookies = AppController.environment().cookieStore().loadAll()
            otherAccounts.keep(userId, nickname.orEmpty(), cookies)
        }
        clearAccount()
    }

    /** Changes to one of [otherAccounts]. The account refresh fills in the rest. */
    fun useAccount(id: Long) {
        val name = otherAccounts.all().toMap()[id] ?: return
        leaveAccount()
        AppController.environment().useCookies(otherAccounts.cookies(id))
        userId = id
        nickname = name
        signedIn = true
        preferences.edit(commit = true) {
            putLong("user_mid", id)
            putString("nickname", name)
        }
        otherAccounts.forget(id)
    }
}
