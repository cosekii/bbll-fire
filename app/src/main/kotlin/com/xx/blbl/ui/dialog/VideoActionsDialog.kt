package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.UiSupport

/** Likes, gives coins to and keeps the running video. Holding a button asks for more. */
class VideoActionsDialog(context: Context, video: VideoModel) :
    PanelDialog(context, R.layout.dialog_action) {
    private val reactions = VideoReactions(getContext(), video, ::show)
    private val coin: View = part(R.id.button_coin)
    private val keep: View = part(R.id.button_collection)

    init {
        onClick(part(R.id.button_like), reactions::like)
        onClick(coin, reactions::giveCoin)
        onClick(keep, reactions::keep)
        onClick(part(R.id.button_triple), reactions::doAll)
        for (button in listOf(coin, keep)) button.setOnLongClickListener(::askForMore)
        reactions.check()
    }

    private fun onClick(button: View, action: () -> Unit) = button.setOnClickListener {
        if (AppController.state().signedIn) {
            action()
        } else {
            UiSupport.toast(context, context.getString(R.string.need_sign_in))
        }
    }

    private fun askForMore(button: View): Boolean {
        if (button === coin) reactions.chooseCoins() else reactions.chooseFolders()
        return true
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        val button = currentFocus?.takeIf { it === coin || it === keep }
        val center = keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
        if (button != null && center) return askForMore(button)
        return super.onKeyLongPress(keyCode, event)
    }

    private fun show(now: VideoReactions) {
        show(now.liked, R.id.icon_like, R.id.text_like, R.string.like, R.string.liked_)
        show(now.coined, R.id.icon_coin, R.id.text_coin, R.string.give_coin, R.string.give_coin_)
        show(
            now.kept,
            R.id.icon_collection,
            R.id.text_collection,
            R.string.collection,
            R.string.collection_
        )
    }

    private fun show(done: Boolean, icon: Int, label: Int, before: Int, after: Int) {
        UiSupport.tint(part(icon), done)
        part<TextView>(label).setText(if (done) after else before)
    }
}
