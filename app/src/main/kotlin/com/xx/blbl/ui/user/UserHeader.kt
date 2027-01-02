package com.xx.blbl.ui.user

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.TvMotion
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.dialog.ALREADY_FOLLOWED
import com.xx.blbl.ui.dialog.askForText
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.ScreenEvents

const val USER_FOLLOW_CHANGED = "userFollowChanged"
private const val FOLLOWED = 2
private const val FRIENDS = 6
private const val PLAIN_THEME = 3

/** Who a user is, and the button that follows them. */
class UserHeader(
    parent: ViewGroup,
    private val user: String,
    name: String?,
    avatar: String?,
    focused: (View) -> Unit
) : RecyclerView.ViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.cell_user_space_top, parent, false)
) {
    private val context = itemView.context
    private val picture: ImageView = itemView.findViewById(R.id.image_avatar)
    private val title: TextView = itemView.findViewById(R.id.text_title)
    private val sign: TextView = itemView.findViewById(R.id.text_subtitle)
    private val follow: Button = itemView.findViewById(R.id.button_follow)
    private val collections: View = itemView.findViewById(R.id.button_collections)
    private val posts: View = itemView.findViewById(R.id.button_posts)
    private val search: View = itemView.findViewById(R.id.button_search)
    val years: TextView = itemView.findViewById(R.id.button_years)

    private var follows = false

    init {
        // The header reaches past the side padding of the list.
        itemView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            leftMargin = -Look.px(60)
            rightMargin = -Look.px(60)
        }
        title.text = name
        // ClassicsTheme draws its own picture behind the page and has no opaque scrim colour.
        itemView.findViewById<View>(R.id.image_top).isInvisible =
            Look.prefs(context).getInt("theme", 1) == PLAIN_THEME
        if (!avatar.isNullOrEmpty()) ImageLoader.loadAvatar(avatar, picture)
        follow.setOnClickListener { change(!follows) }
        collections.setOnClickListener { ScreenNavigator.openCollections(context, user) }
        posts.setOnClickListener { ScreenNavigator.openPosts(context, user) }
        search.setOnClickListener { askWhatToFind() }
        for (button in listOf(follow, posts, collections, search, years)) {
            button.setOnFocusChangeListener { view, hasFocus ->
                TvMotion.focus(view, hasFocus)
                if (hasFocus) focused(view)
            }
            if (button.isFocused) TvMotion.focus(button, true)
        }
    }

    fun load() {
        val network = AppController.network()
        network.checkUserRelation(
            user,
            answer { it: BaseResponse<CheckRelationModel>? ->
                if (it?.code == 0) showRelation(it.data?.attribute ?: 0)
            }
        )
        network.getUserSpace(
            user,
            answer { it: BaseResponse<UserSpaceInfo>? -> it?.data?.let(::show) }
        )
        network.getCollections(
            user,
            1,
            1,
            answer { it: BaseResponse<CollectionsResponse>? ->
                collections.isVisible = (it?.data?.items_lists?.page?.total ?: 0) > 0
            }
        )
    }

    private fun askWhatToFind() {
        val name = title.text.toString()
        context.askForText(context.getString(R.string.search_videos_of, name), "") {
            if (it.isNotEmpty()) ScreenNavigator.openUserSearch(context, user, name, it)
        }
    }

    private fun show(info: UserSpaceInfo) {
        info.face?.ifEmpty { null }?.let { ImageLoader.loadAvatar(it, picture) }
        info.top_photo?.ifEmpty { null }?.let {
            Glide.with(context.applicationContext).load(it)
                .into(itemView.findViewById(R.id.image_top))
        }
        info.name?.ifEmpty { null }?.let(title::setText)
        info.sign?.ifEmpty { null }?.let {
            sign.text = it
            sign.isVisible = true
        }
    }

    private fun showRelation(relation: Int) {
        val followed = relation == FOLLOWED || relation == FRIENDS
        follows = followed
        // Bilibili gives the account only the posts of those it follows.
        posts.isVisible = followed
        follow.setText(
            when (relation) {
                FRIENDS -> R.string.follow_as_friend
                FOLLOWED -> R.string.followed
                else -> R.string.follow
            }
        )
        follow.setBackgroundResource(
            if (followed) R.drawable.button_common_2 else R.drawable.button_common
        )
    }

    private var busy = false

    private fun change(follow: Boolean) {
        if (!AppController.state().signedIn) {
            say(context.getString(R.string.need_sign_in))
            return
        }
        if (busy) return
        busy = true
        AppController.network().userRelationModify(
            user,
            if (follow) 1 else 2,
            answer({ error ->
                busy = false
                say(RequestMessages.error(context, error))
            }) { result: BaseBaseResponse? ->
                busy = false
                if (result?.code == 0 || (follow && result?.code == ALREADY_FOLLOWED)) {
                    showRelation(if (follow) FOLLOWED else 0)
                    ScreenEvents.post("$USER_FOLLOW_CHANGED|$user|${if (follow) 1 else 0}")
                } else {
                    say(RequestMessages.error(context, ApiFailure.fromResponse(result)))
                }
            }
        )
    }

    private fun say(message: String) = UiSupport.toast(context, message)
}
