package com.xx.blbl.ui.dialog

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.VideoCard
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.USER_FOLLOW_CHANGED
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

private const val FOLLOWED = 2
private const val FRIENDS = 6

/** The refusal to follow twice, which happens when the relation could not be read. */
internal const val ALREADY_FOLLOWED = 22014

/** The videos of the [owner] of the one that is [playing]. [open] gets the chosen one. */
class OwnerDialog(
    context: Context,
    private val owner: OwnerModel,
    private val playing: VideoModel?,
    open: (VideoModel) -> Unit
) : PanelDialog(context, R.layout.dialog_owner_detail) {
    private val network = AppController.network()
    private val user = owner.mid.orEmpty()
    private val list: RecyclerView = part(R.id.recyclerView)
    private val videos = CardAdapter(::oneLineCard) { _, video, _ -> open(video) }
    private val grid = WrapContentGirdLayoutManager(context, 3)
    private var page = 1
    private var loading = false

    private var follows = false

    init {
        part<TextView>(R.id.text_name).text = owner.name
        ImageLoader.loadAvatar(owner.face.orEmpty(), part(R.id.image_avatar))
        part<View>(R.id.button_follow).setOnClickListener { change(!follows) }
        videos.setHasLoadMoreRow(false)
        grid.downAtEnd = Runnable(::load)
        list.adapter = videos
        list.layoutManager = grid
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0 && grid.findLastVisibleItemPosition() >= videos.itemCount - 12) load()
            }
        })
        RecyclerFocus.catchUpIn(this)
        load()
        network.checkUserRelation(
            user,
            answer { response: BaseResponse<CheckRelationModel>? ->
                if (response?.code == 0) showRelation(response.data?.attribute ?: 0)
            }
        )
    }

    private fun load() {
        if (loading) return
        loading = true
        val waits: View = part(R.id.progressBar)
        if (page == 1) waits.isVisible = true

        fun finish() {
            loading = false
            waits.isVisible = false
        }
        network.getUserDynamic(
            user,
            page,
            20,
            answer({
                finish()
                say(RequestMessages.error(this.context, it))
            }) { response: BaseResponse<UserDynamicResponse>? ->
                finish()
                response?.data?.archives?.let(::show)
            }
        )
    }

    private fun show(more: List<VideoModel>) {
        if (page++ == 1) {
            videos.replaceItems(more)
            val at = more.indexOfLast { it.aid == playing?.aid || it.bvid == playing?.bvid }
            RecyclerFocus.request(list, if (at >= 0) at else more.lastIndex)
        } else {
            videos.appendItems(more)
        }
        if (more.isEmpty()) grid.downAtEnd = null
    }

    private fun showRelation(relation: Int) {
        val followed = relation == FOLLOWED || relation == FRIENDS
        follows = followed
        val color = AppCompatResources.getColorStateList(
            context,
            if (followed) R.color.tv_text_sub else R.color.tv_text
        )
        part<ImageView>(R.id.icon_follow).run {
            setImageResource(if (followed) R.drawable.icon_check else R.drawable.icon_plus)
            imageTintList = color
        }
        part<TextView>(R.id.text_follow).run {
            setTextColor(color)
            setText(
                when (relation) {
                    FRIENDS -> R.string.follow_as_friend
                    FOLLOWED -> R.string.followed
                    else -> R.string.follow
                }
            )
        }
    }

    private var busy = false

    private fun change(follow: Boolean) {
        if (!AppController.state().signedIn) {
            say(context.getString(R.string.need_sign_in))
            return
        }
        if (busy) return
        busy = true
        network.userRelationModify(
            user,
            if (follow) 1 else 2,
            answer({ error ->
                busy = false
                say(RequestMessages.error(context, error))
            }) { response: BaseBaseResponse? ->
                busy = false
                if (response?.code == 0 || (response?.code == ALREADY_FOLLOWED && follow)) {
                    showRelation(if (follow) FOLLOWED else 0)
                    ScreenEvents.post("$USER_FOLLOW_CHANGED|$user|${if (follow) 1 else 0}")
                } else {
                    say(RequestMessages.error(context, ApiFailure.fromResponse(response)))
                }
            }
        )
    }

    private fun say(message: String) = UiSupport.toast(context, message)
}

/** Smaller than on a page, so that more rows fit. */
private fun oneLineCard(parent: ViewGroup) = VideoCard(parent).apply {
    itemView.findViewById<TextView>(R.id.textView).run {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(30).toFloat())
        setLines(1)
    }
}
