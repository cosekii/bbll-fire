package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer

private const val WHITE = 0xFFFFFF

/**
 * Likes, gives coins to and keeps the running video, and sends danmaku to it at [positionMs].
 * Holding a button asks for more. [sent] gets the text that Bilibili took.
 */
class VideoActionsDialog(
    context: Context,
    private val video: VideoModel,
    private val positionMs: Long,
    private val sent: (String) -> Unit
) : PanelDialog(context, R.layout.dialog_action) {
    private val reactions = VideoReactions(getContext(), video, ::show)
    private val coin: View = part(R.id.button_coin)
    private val keep: View = part(R.id.button_collection)

    /** What could not be sent, to try again. */
    private var draft = ""

    init {
        onClick(part(R.id.button_like), reactions::like)
        onClick(coin, reactions::giveCoin)
        onClick(keep, reactions::keep)
        onClick(part(R.id.button_triple), reactions::doAll)
        onClick(part(R.id.button_send_danmaku), ::write)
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

    private fun write() = context.askForText(context.getString(R.string.send_danmaku), draft) {
        if (it.isNotEmpty()) send(it)
    }

    private fun send(text: String) {
        draft = text

        fun done(error: Throwable?) {
            if (error != null) {
                return UiSupport.toast(context, "弹幕没有发出去：" + RequestMessages.error(context, error))
            }
            draft = ""
            sent(text)
            dismiss()
        }
        val now = System.currentTimeMillis()
        val request = listOf(
            "x/v2/dm/post", "type", 1, "oid", video.cid, "aid", video.aid, "bvid", video.bvid,
            "msg", text, "progress", positionMs, "mode", 1, "fontsize", 25, "color", WHITE,
            // Without the time in microseconds Bilibili allows one danmaku in 90 seconds, not in 5.
            "pool", 0, "rnd", now * 1000
        )
        AppController.network().postForm(
            request.map { "$it" }.toTypedArray(),
            answer(::done) { response: BaseBaseResponse? ->
                done(ApiFailure.fromResponse(response))
            }
        )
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
