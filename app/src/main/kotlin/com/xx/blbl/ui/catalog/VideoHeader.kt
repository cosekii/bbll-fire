package com.xx.blbl.ui.catalog

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.google.android.flexbox.FlexboxLayout
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.TagModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.TvMotion
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.dialog.VideoReactions
import com.xx.blbl.ui.dialog.ownerChoice
import com.xx.blbl.ui.navigation.ScreenNavigator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What a [video] is, and what the user can do with it. */
class VideoHeader(parent: ViewGroup, video: VideoModel, play: (View) -> Unit, focused: () -> Unit) :
    Card<VideoDetailModel>(parent, R.layout.cell_video_detail_head) {
    private val context = itemView.context
    private val reactions = VideoReactions(context, video) {
        UiSupport.tint(like, it.liked)
        UiSupport.tint(coin, it.coined)
        UiSupport.tint(keep, it.kept)
        describeActions()
    }
    private val like: ImageView = itemView.findViewById(R.id.button_like)
    private val coin: ImageView = itemView.findViewById(R.id.button_coin)
    private val keep: ImageView = itemView.findViewById(R.id.button_favorite)
    private val caption: TextView = itemView.findViewById(R.id.action_caption)
    private val tags: FlexboxLayout = itemView.findViewById(R.id.view_flex_layout)

    private val globalFocus = ViewTreeObserver.OnGlobalFocusChangeListener { _, _ ->
        showCaption()
    }
    private val attach = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) {
            view.viewTreeObserver.addOnGlobalFocusChangeListener(globalFocus)
        }

        override fun onViewDetachedFromWindow(view: View) {
            view.viewTreeObserver.removeOnGlobalFocusChangeListener(globalFocus)
        }
    }

    init {
        val playButton: View = itemView.findViewById(R.id.button_play)
        val owner: View = itemView.findViewById(R.id.button_uploader)
        // The avatar lines up with the cover; the focus pill reaches past it.
        owner.translationX = -Look.px(15).toFloat()
        playButton.setOnClickListener(play)
        owner.setOnClickListener {
            val staff = video.staff.orEmpty()
            if (staff.size > 1) {
                context.ownerChoice(staff, ::openSpace).show()
            } else {
                video.owner?.let(::openSpace)
            }
        }
        like.setOnClickListener { reactions.like() }
        coin.setOnClickListener { reactions.giveCoin() }
        keep.setOnClickListener { reactions.keep() }
        coin.setOnLongClickListener {
            reactions.chooseCoins()
            true
        }
        keep.setOnLongClickListener {
            reactions.chooseFolders()
            true
        }
        for (button in listOf<View>(playButton, owner, like, coin, keep)) {
            button.onFocusChangeListener = View.OnFocusChangeListener { view, hasFocus ->
                TvMotion.focus(view, hasFocus)
                showCaption()
                if (hasFocus) focused()
            }
            if (button.isFocused) TvMotion.focus(button, true)
        }
        itemView.addOnAttachStateChangeListener(attach)
        describeActions()
    }

    private fun describeActions() {
        describe(like, reactions.liked, R.string.liked_, R.string.like)
        describe(coin, reactions.coined, R.string.give_coin_, R.string.give_coin)
        describe(keep, reactions.kept, R.string.collection_, R.string.collection)
        showCaption()
    }

    private fun describe(button: View, active: Boolean, done: Int, plain: Int) {
        button.contentDescription = context.getString(if (active) done else plain)
    }

    private fun showCaption() {
        val active = listOf(like, coin, keep).firstOrNull { it.isFocused }
        caption.isVisible = active != null
        if (active != null) {
            caption.text = active.contentDescription
            caption.post { centreCaptionUnder() }
        }
    }

    private fun centreCaptionUnder() {
        val active = listOf(like, coin, keep).firstOrNull { it.isFocused } ?: return
        caption.translationX = active.left + active.width / 2f - caption.width / 2f
    }

    private fun openSpace(user: OwnerModel) = ScreenNavigator.openUserSpace(
        context,
        user.mid.orEmpty(),
        user.name.orEmpty(),
        user.face.orEmpty()
    )

    override fun bind(item: VideoDetailModel) {
        val view = item.view ?: return
        val cover: ImageView = itemView.findViewById(R.id.image_cover)
        Glide.with(context.applicationContext)
            .load(ImageLoader.thumbnailRequest(view.pic.orEmpty(), true))
            .placeholder(R.mipmap.default_video)
            .transform(CenterCrop(), RoundedCorners(Look.px(15)))
            .into(cover)
        itemView.findViewById<TextView>(R.id.text_title).text = view.title
        show(R.id.text_subtitle, view.facts())
        show(R.id.text_description, view.desc)
        view.owner?.let {
            itemView.findViewById<TextView>(R.id.text_name).text = view.ownerNames()
            ImageLoader.loadAvatar(it.face.orEmpty(), itemView.findViewById(R.id.image_avatar))
        }
        showTags(item.tag.orEmpty())
        describeActions()
        if (AppController.state().signedIn) reactions.check()
    }

    private fun show(id: Int, text: String?) = itemView.findViewById<TextView>(id).run {
        isVisible = !text.isNullOrEmpty()
        this.text = text
    }

    private fun VideoModel.facts(): String? {
        val counts = stat ?: return null

        fun count(label: Int, number: Long) = context.getString(label, DisplayFormat.count(number))
        val date = context.getString(R.string.publish_at, date(pubdate * 1000))
        val views = count(R.string.view_, counts.view)
        val danmaku = count(R.string.dm_, counts.danmaku)
        val likes = count(R.string.like_, counts.like)
        val coins = count(R.string.coin_, counts.coin)
        val favorites = count(R.string.favorite_, counts.favorite)
        return "$date · $views · $danmaku\n$likes · $coins · $favorites"
    }

    private fun date(millis: Long): String {
        val year = { time: Long ->
            Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.YEAR)
        }
        val now = System.currentTimeMillis()
        val pattern = if (year(millis) == year(now)) "MM月dd日 HH:mm" else "yyyy年MM月dd日 HH:mm"
        return SimpleDateFormat(pattern, Locale.CHINA).format(Date(millis))
    }

    private fun showTags(all: List<TagModel>) {
        tags.removeAllViews()
        for (tag in all) {
            if (tag.tag_type == "topic" || tag.tag_type == "bgm") continue
            val margins = FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
            margins.setMargins(0, 0, Look.px(20), Look.px(15))
            tags.addView(tagButton(tag), margins)
        }
    }

    private fun tagButton(tag: TagModel) = TextView(context).apply {
        text = tag.tag_name
        setTextColor(AppCompatResources.getColorStateList(context, R.color.tv_text))
        setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(26).toFloat())
        setPadding(Look.px(20), Look.px(10), Look.px(20), Look.px(10))
        setBackgroundResource(R.drawable.button_common)
        isFocusable = true
        setOnClickListener { ScreenNavigator.openTag(context, tag) }
    }
}
