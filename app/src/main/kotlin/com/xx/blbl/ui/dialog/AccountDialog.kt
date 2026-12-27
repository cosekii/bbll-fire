package com.xx.blbl.ui.dialog

import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isGone
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.SignOutModel
import com.xx.blbl.model.user.UserStatModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.ScreenEvents

private const val NOT_SIGNED_IN = -101

/** The signed-in account, its pages and signing out. */
class AccountDialog(activity: MainActivity) : PanelDialog(activity, R.layout.dialog_user_info) {
    private val state = AppController.state()
    private val network = AppController.network()
    private val following: TextView = part(R.id.text_following)
    private val followers: TextView = part(R.id.text_follower)
    private val posts: TextView = part(R.id.text_dynamic)

    init {
        ImageLoader.loadAvatar(state.avatar.orEmpty(), part(R.id.image_avatar))
        part<TextView>(R.id.text_name).text = state.nickname
        part<TextView>(R.id.text_vip).run {
            text = state.vipLabel
            isGone = state.vipLabel.isNullOrEmpty()
        }
        part<TextView>(R.id.text_level).text =
            getContext().getString(R.string.level_, state.userLevel)
        part<TextView>(R.id.text_coin).text =
            getContext().getString(R.string.coin_number_, state.coinBalance)
        showCounts()

        val user = "${state.userId}"
        part<View>(R.id.button_sign_out).setOnClickListener { signOut() }
        opens(part(R.id.button_switch_account)) { activity.chooseAccount() }
        opens(part(R.id.button_view_space)) {
            ScreenNavigator.openUserSpace(
                context,
                user,
                state.nickname.orEmpty(),
                state.avatar.orEmpty()
            )
        }
        opens(following) { ScreenNavigator.openRelationships(0, context, user) }
        opens(followers) { ScreenNavigator.openRelationships(1, context, user) }
    }

    private fun opens(button: View, page: () -> Unit) = button.setOnClickListener {
        dismiss()
        page()
    }

    private fun showCounts() {
        // Until the counts arrive, or if they never do.
        for (count in listOf(following, followers, posts)) {
            count.text = count.text.toString().replace("%d", "–")
        }
        network.getUserStat(
            answer { response: BaseResponse<UserStatModel>? ->
                response?.data?.let {
                    following.text = context.getString(R.string.following_count_, it.following)
                    followers.text = context.getString(R.string.follower_count_, it.follower)
                    posts.text = context.getString(R.string.dynamic_count_, it.dynamic_count)
                }
            }
        )
    }

    private fun signOut() = network.signOut(
        answer(::sayFailure) { response: BaseResponse<SignOutModel>? ->
            // The server may have ended this session already.
            if (response?.code == 0 || response?.code == NOT_SIGNED_IN) {
                state.clearAccount()
                ScreenEvents.post("signOut")
                ScreenEvents.post("updateUserInfo")
                dismiss()
            } else {
                sayFailure(ApiFailure.fromResponse(response))
            }
        }
    )

    private fun sayFailure(error: Throwable?) {
        val reason = RequestMessages.error(context, error)
        val message = context.getString(R.string.sign_out_failed, reason)
        Toasts.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
