package com.xx.blbl.ui.dialog

import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.settings.TvSettingsDialog

/** Shows the account in use, or else the ways to sign in. */
internal fun MainActivity.openAccount() {
    val state = AppController.state()
    when {
        state.signedIn -> AccountDialog(this).show()
        state.otherAccounts.all().isEmpty() -> showLogin()
        else -> chooseAccount()
    }
}

/** Changes to another account that is still signed in, or adds one. */
internal fun MainActivity.chooseAccount() {
    val state = AppController.state()
    val current = listOf(state.nickname.orEmpty()).filter { state.signedIn }
    val others = state.otherAccounts.all()
    TvSettingsDialog(this, getString(R.string.switch_account)).choose(
        current + others.map { it.second } + getString(R.string.add_account),
        current.size - 1,
        "方向键选择 · 确认切换 · 返回取消"
    ) { position ->
        val chosen = position - current.size
        if (chosen in others.indices) {
            state.useAccount(others[chosen].first)
            ScreenEvents.post("signIn")
        } else if (chosen == others.size) {
            val leaving = state.signedIn
            if (leaving) state.leaveAccount()
            // First, because the event makes the pages anew, the login among them.
            showLogin()
            if (leaving) ScreenEvents.post("signOut")
        }
    }
}
