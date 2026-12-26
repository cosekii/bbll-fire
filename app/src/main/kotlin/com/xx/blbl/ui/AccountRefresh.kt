package com.xx.blbl.ui

import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.dialog.AccountDialog
import com.xx.blbl.ui.screen.ScreenEvents

/** Asks who is signed in, keeps it for the other pages and shows it in the bar. */
internal class AccountRefresh(private val activity: MainActivity) {
    private val state = AppController.state()
    private val network = AppController.network()
    private var running = false
    private var openLater = false
    private val gone get() = activity.isFinishing || activity.isDestroyed

    /** Opens the account or the login, once it is known which. */
    fun open() {
        if (running) openLater = true else openNow()
    }

    fun cancelOpen() {
        openLater = false
    }

    private fun openNow() {
        if (gone) return
        if (state.signedIn) AccountDialog(activity).show() else activity.showLogin()
    }

    fun showInBar() {
        if (!gone) activity.tabBar.setAccount(state.signedIn, state.avatar)
    }

    fun refresh() {
        if (running) return
        running = true
        val answer = answer<BaseResponse<UserDetailInfoModel>>({ error ->
            finish(false)
            if (!gone) {
                val text = RequestMessages.error(activity, error)
                Toasts.makeText(activity, text, Toast.LENGTH_SHORT).show()
            }
        }) { response ->
            val user = response?.data
            if (gone || user == null) finish(false) else show(user)
        }
        network.getUserDetailInfo(answer)
    }

    private fun finish(known: Boolean) {
        running = false
        val open = known && openLater
        openLater = false
        if (open) openNow()
    }

    private fun show(user: UserDetailInfoModel) {
        user.wbi_img?.let(network::setWbiInfo)
        if (user.isLogin) keep(user) else state.clearAccount()
        showInBar()
        ScreenEvents.post(if (user.isLogin) "updateUserInfo" else "signOut")
        finish(true)
        if (!user.isLogin) return
        network.getMainPage()
        findDefaultFolder()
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
        Look.prefs(activity).edit {
            putLong("user_mid", state.userId)
            putString("nickname", state.nickname)
            putString("avatar", state.avatar)
            putInt("user_level", state.userLevel)
            putString("user_vip", state.vipLabel)
            putFloat("coinMoney", state.coinBalance)
        }
    }

    private fun findDefaultFolder() {
        val answer = answer<BaseResponse<FavoriteFoldersWrapper>>({
            Log.w("BBLL", "Could not refresh default favorite folder", it)
        }) { response ->
            val first = response?.data?.list?.firstOrNull()
            if (!gone && first != null) {
                state.defaultFavoriteId = first.id
                Look.prefs(activity).edit { putLong("defaultFavoriteId", first.id) }
            }
        }
        network.getFavoriteFolders(state.userId, answer)
    }
}
