package com.xx.blbl.ui.user

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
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

    /** The latest follow state per user id while this page cannot show it yet. */
    private val pendingFollows = mutableMapOf<String, Boolean>()

    override fun onMessageEvent(event: String) {
        val parts = event.split('|')
        if (
            parts.size != 3 || parts[0] != USER_FOLLOW_CHANGED || followers ||
            user != "${applicationState().userId}" || parts[1].isEmpty()
        ) {
            return
        }
        val followed = when (parts[2]) {
            "1" -> true
            "0" -> false
            else -> return
        }
        pendingFollows[parts[1]] = followed
        if (!isHidden && isResumed) applyFollows(returning = false)
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (!hidden && applyFollows(returning = true)) return
        super.screenHiddenChanged(hidden)
    }

    override fun screenResumed() {
        super.screenResumed()
        if (!isHidden) applyFollows(returning = false)
    }

    /** Drops the unfollowed rows on return, or reloads once when a new user is not listed yet. */
    private fun applyFollows(returning: Boolean): Boolean {
        if (pendingFollows.isEmpty()) return false
        val changes = HashMap(pendingFollows)
        pendingFollows.clear()
        val adapter = listAdapter ?: return false
        val listed = adapter.items.filterIsInstance<UserInfoModel>()
        if (changes.any { (id, followed) -> followed && listed.none { it.mid == id } }) {
            refresh()
            return false
        }
        val gone = listed.filter { changes[it.mid.orEmpty()] == false }
        if (gone.isEmpty()) return false
        val list = recyclerView
        val root = generateSequence<Fragment>(this) { it.parentFragment }.last().view
        val anchor =
            if (returning) root?.getTag(R.id.container) as? View else list?.focusedChild
        val oldPos =
            anchor?.let { list?.findContainingViewHolder(it)?.bindingAdapterPosition } ?: -1
        gone.forEach(::dropItem)
        if (oldPos >= 0) {
            if (returning) root?.setTag(R.id.container, null)
            adapter.lastFocusedItem = null
            list?.let { RecyclerFocus.request(it, minOf(oldPos, adapter.items.lastIndex)) }
        }
        return true
    }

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
