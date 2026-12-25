package com.xx.blbl.ui.user

import android.view.View
import android.widget.ImageView
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.dialog.AccountDialog
import com.xx.blbl.ui.screen.TabScreenFragment

private val PAGES = listOf(
    R.string.history,
    R.string.collection,
    R.string.following_animation,
    R.string.following_series,
    R.string.later_watch
)

/** The settings number the pages of the whole app; these start here. */
private const val FIRST_PAGE = 4

/** The lists of the account. */
class MyLibraryFragment : TabScreenFragment() {
    private var avatar: ImageView? = null

    override fun layoutResource() = R.layout.fragment_me

    override fun bindScreen(view: View) {
        avatar = view.findViewById<ImageView>(R.id.image_avatar).also {
            it.setOnClickListener { openAccount() }
        }
        showAvatar()
        val names = PAGES.mapIndexed { page, name -> CategoryModel(page, getString(name)) }
        val pager = showPages(view, 3, names)
        showTabs(view, pager, "clickTopTab")
        val start = Look.prefs(requireContext()).getInt("defaultStartPage", 1)
        pager.currentItem = maxOf(0, start - FIRST_PAGE)
    }

    private fun openAccount() {
        if (applicationState().signedIn) {
            AccountDialog(requireContext()).show()
        } else {
            hostActivity()?.showLogin()
        }
    }

    private fun showAvatar() {
        val view = avatar ?: return
        val picture = applicationState().avatar.orEmpty()
        if (!applicationState().signedIn) {
            ImageLoader.loadDefaultAvatar(view)
        } else if (picture.isNotEmpty()) {
            ImageLoader.loadAvatar(picture, view, true)
        }
    }

    override fun onMessageEvent(event: String) {
        if (event == "signIn" || event == "updateUserInfo") showAvatar()
    }

    override fun releaseScreenView() {
        avatar = null
        super.releaseScreenView()
    }
}
