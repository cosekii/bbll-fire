package com.xx.blbl.ui.user

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 50

/** The followers of a user, or those that the user follows. */
class RelationshipListFragment : PagedListFragment<UserInfoModel>() {
    private val user get() = arguments?.getString("userId") ?: "0"
    private val followers get() = arguments?.getInt("type") == 1

    override fun hasToolbar() = true

    override fun spanCount() = 8

    override fun createAdapter() = CardAdapter(::UserCard) { context, user, _ ->
        ScreenNavigator.openUserSpace(
            context,
            user.mid.orEmpty(),
            user.uname.orEmpty(),
            user.face.orEmpty()
        )
    }

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(getString(if (followers) R.string.my_follower else R.string.my_following))
        setHasMore(false)
    }

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        load(page, {
            val network = AppController.network()
            if (followers) {
                network.getFollower(user, page, it)
            } else {
                network.getFollowing(user, page, it)
            }
        }, { error ->
            // Bilibili shows other people's lists only in part, or not at all. Its negative codes
            // ask to try later.
            if (error is ApiFailure && error.code > 0) setHasMore(false)
            if (page == 1) showNetworkError()
        }) { answer: GetFollowUserWrapper? ->
            val users = answer?.list.orEmpty()
            // Later pages leave out some users, so only an empty one is the end.
            showItems(page, users, if (page == 1) users.size >= PAGE else users.isNotEmpty())
        }
    }
}

private class UserCard(parent: ViewGroup) : Card<UserInfoModel>(parent, R.layout.cell_user) {
    override fun bind(item: UserInfoModel) = itemView.showUser(item.face, item.uname, item.sign)
}

/** Fills a `cell_user`. */
internal fun View.showUser(avatar: String?, name: String?, sign: String?) {
    ImageLoader.loadAvatar(avatar.orEmpty(), findViewById(R.id.imageView))
    findViewById<TextView>(R.id.textView).text = name
    findViewById<TextView>(R.id.text_sub).text = sign
}
