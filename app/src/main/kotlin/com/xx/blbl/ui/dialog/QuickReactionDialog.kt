package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.View
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.UiSupport

/** Four reactions reachable without the control bar; the panel stays open until BACK. */
class QuickReactionDialog(context: Context, video: VideoModel, private val onComments: () -> Unit) :
    PanelDialog(context, R.layout.dialog_quick_reactions) {
    private val reactions = VideoReactions(getContext(), video, ::show)

    init {
        part<View>(R.id.button_like).setOnClickListener { reactions.like() }
        part<View>(R.id.button_coin).setOnClickListener { reactions.giveCoin() }
        part<View>(R.id.button_collection).setOnClickListener { reactions.keep() }
        part<View>(R.id.button_comments).setOnClickListener {
            dismiss()
            onComments()
        }
        reactions.check()
    }

    override fun onStop() {
        super.onStop()
        reactions.dismiss()
    }

    private fun show(now: VideoReactions) {
        mark(now.liked, R.id.icon_like, R.id.text_like, R.string.like, R.string.liked_)
        mark(now.coined, R.id.icon_coin, R.id.text_coin, R.string.give_coin, R.string.give_coin_)
        mark(
            now.kept,
            R.id.icon_collection,
            R.id.text_collection,
            R.string.collection,
            R.string.collection_
        )
    }

    private fun mark(done: Boolean, icon: Int, label: Int, before: Int, after: Int) {
        UiSupport.tint(part(icon), done)
        part<TextView>(label).setText(if (done) after else before)
    }
}
