package com.xx.blbl.ui

import android.widget.Toast
import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.dialog.openAccount
import com.xx.blbl.ui.screen.ScreenEvents

/** Asks who is signed in, keeps it for the other pages and shows it in the bar. */
internal class AccountRefresh(private val activity: MainActivity) {
    private val state = AppController.state()
    private val network = AppController.network()
    private var running = false
    private var openLater = false

    /** Whose lists the pages show. */
    private var owner = state.userId
    private val gone get() = activity.isFinishing || activity.isDestroyed

    /** Opens the account or the login, once it is known which. */
    fun open() {
        if (running) openLater = true else openNow()
    }

    fun cancelOpen() {
        openLater = false
    }

    private fun openNow() {
        if (!gone) activity.openAccount()
    }

    fun showInBar() {
        if (gone) return
        activity.tabBar.setAccount(state.signedIn, state.avatar)
        val before = owner
        owner = state.userId
        // The pages behind do not hear of it, and would keep the lists of the account before.
        if (before != 0L && before != owner) activity.recreate()
    }

    fun refresh() {
        if (running) return
        running = true
        val asked = state.userId
        val answer = answer<BaseResponse<UserDetailInfoModel>>({ error ->
            if (asked != state.userId) return@answer askAgain()
            finish(false)
            if (!gone) {
                val text = RequestMessages.error(activity, error)
                Toasts.makeText(activity, text, Toast.LENGTH_SHORT).show()
            }
        }) { response ->
            if (asked != state.userId) return@answer askAgain()
            val user = response?.data
            if (gone) {
                finish(false)
            } else if (response?.code == -101) {
                user?.wbi_img?.let(network::setWbiInfo)
                expire()
            } else if (user == null) {
                finish(false)
            } else {
                show(user)
            }
        }
        network.getUserDetailInfo(answer)
    }

    /** The answer was about the account before. */
    private fun askAgain() {
        running = false
        if (!gone) refresh()
    }

    private fun finish(known: Boolean) {
        running = false
        val open = known && openLater
        openLater = false
        if (open) openNow()
    }

    private fun show(user: UserDetailInfoModel) {
        user.wbi_img?.let(network::setWbiInfo)
        if (!user.isLogin) {
            expire()
            return
        }
        keep(user)
        showInBar()
        ScreenEvents.post("updateUserInfo")
        finish(true)
        network.getMainPage()
    }

    private fun expire() {
        if (state.userId != 0L) UiSupport.toast(activity, activity.getString(R.string.expired))
        state.clearAccount()
        showInBar()
        ScreenEvents.post("signOut")
        finish(true)
    }

    private fun keep(user: UserDetailInfoModel) {
        state.signedIn = true
        state.premiumMember = user.vipStatus == 1
        state.userId = user.mid
        state.nickname = user.uname
        state.avatar = user.face
        state.coinBalance = user.money
        user.level_info?.let { state.userLevel = it.current_level }
        user.vip_label?.let { state.vipLabel = it.text }
        // Signed in anew instead of chosen.
        state.otherAccounts.forget(user.mid)
        Look.prefs(activity).edit {
            putLong("user_mid", state.userId)
            putString("nickname", state.nickname)
            putString("avatar", state.avatar)
            putInt("user_level", state.userLevel)
            putString("user_vip", state.vipLabel)
            putFloat("coinMoney", state.coinBalance)
        }
    }
}
