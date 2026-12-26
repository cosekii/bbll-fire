package com.xx.blbl.state

import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.platform.CacheFacade
import java.io.File

/** The account and the choices that several pages read. */
class AppState {
    private val preferences = AppController.instance().getSharedPreferences("BLBL", 0)

    val cache = CacheFacade(File(AppController.instance().cacheDir, "BBLLCache"))

    var avatar: String? = preferences.getString("avatar", "")

    var nickname: String? = preferences.getString("nickname", "")

    var vipLabel: String? = preferences.getString("user_vip", "")

    var userId = preferences.getLong("user_mid", 0)

    var userLevel = preferences.getInt("user_level", 0)

    var coinBalance = preferences.getFloat("coinMoney", 0f)

    // Until the account refresh says otherwise; it can fail when the network is not up yet.
    var signedIn = userId != 0L

    var premiumMember = false

    var defaultFavoriteId = preferences.getLong("defaultFavoriteId", 0)

    var continuationMode = preferences.getInt("continuationPlayType", 0)

    var imageQuality = preferences.getInt("imageQualityLevel", 1)

    var showVideoDetails = preferences.getBoolean("showVideoDetail", false)

    var simpleRemoteKeys = preferences.getBoolean("simpleKeyPress", false)

    var displayWidth = 1920

    var displayHeight = 1080

    fun clearAccount() {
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
        AppController.clearCookies()
    }
}
