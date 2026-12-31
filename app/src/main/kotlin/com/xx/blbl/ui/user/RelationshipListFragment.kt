package com.xx.blbl.ui.user

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FollowGroup
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenResult

private const val PAGE = 50

/** The followers of a user, or those that the user follows. */
class RelationshipListFragment : PagedListFragment<UserInfoModel>() {
    private val user get() = arguments?.getString("userId") ?: "0"
    private val followers get() = arguments?.getInt("type") == 1

    /** The group that shows; null for everybody. */
    private var group: FollowGroup? = null
    private var askingForGroups = false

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
        askingForGroups = false
        val button: TextView = checkNotNull(screenView).findViewById(R.id.button_group)
        button.isVisible = !followers && user == "${applicationState().userId}"
        group?.let { button.text = it.name }
        button.setOnClickListener { askForGroups(button) }
    }

    private fun askForGroups(button: TextView) {
        if (askingForGroups) return
        askingForGroups = true
        AppController.network().getFollowGroups(
            ScreenResult.bind(
                this,
                { answer: BaseResponse<List<FollowGroup>> ->
                    askingForGroups = false
                    chooseGroup(button, answer.data.orEmpty())
                },
                {
                    askingForGroups = false
                    UiSupport.toast(requireContext(), RequestMessages.error(requireContext(), it))
                }
            )
        )
    }

    private fun chooseGroup(button: TextView, groups: List<FollowGroup>) {
        val all = getString(R.string.all_groups)
        val names = listOf(all) + groups.map { "${it.name}（${it.count}）" }
        val now = groups.indexOfFirst { it.tagid == group?.tagid } + 1
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.follow_group)
            .setSingleChoiceItems(names.toTypedArray(), now) { dialog, position ->
                dialog.dismiss()
                group = groups.getOrNull(position - 1)
                button.text = group?.name ?: all
                listAdapter?.replaceItems(emptyList())
                showContent()
                refresh()
            }
            .show()
    }

    override fun followChangeEvent() = USER_FOLLOW_CHANGED

    override fun followChangeApplies() = !followers && user == "${applicationState().userId}"

    override fun followRowId(item: UserInfoModel) = item.mid

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        val group = group
        if (group != null) {
            load(page, {
                AppController.network().getFollowGroup(group.tagid, page, it)
            }) { users: List<UserInfoModel>? ->
                showItems(page, users, users.orEmpty().size >= PAGE)
            }
            return
        }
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
