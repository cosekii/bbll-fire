package com.xx.blbl.ui.dialog

import android.app.Dialog
import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.playback.SleepTimer

private val PLACES = listOf(
    "滚动" to DanmakuItemData.DANMAKU_MODE_ROLLING,
    "顶部" to DanmakuItemData.DANMAKU_MODE_CENTER_TOP,
    "底部" to DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM
)

/** From the palette of the web player. */
private val COLORS = listOf(
    "白色" to 0xFFFFFF,
    "红色" to 0xFE0302,
    "橙色" to 0xFF7204,
    "黄色" to 0xFFD302,
    "绿色" to 0x00CD00,
    "蓝色" to 0x4266BE,
    "紫色" to 0xCC0273
)

/** The look of sent danmaku, kept until the app closes. */
class DanmakuStyle(internal val place: Int, internal val hue: Int) {
    val mode get() = PLACES[place].second
    val color get() = COLORS[hue].second

    override fun toString() = "样式：${PLACES[place].first}、${COLORS[hue].first}"
}

private var style = DanmakuStyle(0, 0)

/**
 * Likes, gives coins to and keeps the running video, and sends danmaku to it at [positionMs].
 * Holding a button asks for more. [sent] gets what Bilibili took.
 */
class VideoActionsDialog internal constructor(
    context: Context,
    private val video: VideoModel,
    private val positionMs: Long,
    private val sleep: SleepTimer? = null,
    private val sent: (String, DanmakuStyle) -> Unit
) : PanelDialog(context, R.layout.dialog_action) {
    private val reactions = VideoReactions(getContext(), video, ::show)
    private val coin: View = part(R.id.button_coin)
    private val keep: View = part(R.id.button_collection)
    private val sleepRow: View = part(R.id.button_sleep_timer)
    private val sleepValue: TextView = part(R.id.text_sleep_value)

    /** What could not be sent, to try again. */
    private var draft = ""
    private var sending = false
    private val children = mutableListOf<Dialog>()

    init {
        onClick(part(R.id.button_like), reactions::like)
        onClick(coin, reactions::giveCoin)
        onClick(keep, reactions::keep)
        onClick(part(R.id.button_triple), reactions::doAll)
        onClick(part(R.id.button_send_danmaku), ::write)
        for (button in listOf(coin, keep)) button.setOnLongClickListener(::askForMore)
        sleepRow.setOnClickListener {
            sleep?.showChoices(live = false) {
                refreshSleep()
                sleepRow.post { focusSleepRow() }
            }
        }
        refreshSleep()
        reactions.check()
    }

    private fun refreshSleep() {
        val text = sleep?.status.orEmpty()
        sleepValue.text = text
        sleepValue.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun focusSleepRow() {
        if (isShowing) sleepRow.requestFocus()
    }

    private fun onClick(button: View, action: () -> Unit) = button.setOnClickListener {
        if (AppController.state().signedIn) {
            action()
        } else {
            UiSupport.toast(context, context.getString(R.string.need_sign_in))
        }
    }

    private fun write() = child(
        context.askForText(
            context.getString(R.string.send_danmaku),
            draft,
            "$style" to ::chooseStyle
        ) {
            if (it.isNotEmpty()) send(it)
        }
    )

    private fun chooseStyle(text: String) {
        draft = text
        choose("弹幕位置", PLACES, style.place) { place ->
            choose("弹幕颜色", COLORS, style.hue) { hue ->
                style = DanmakuStyle(place, hue)
                write()
            }
        }
    }

    /** BACK returns to the text. */
    private fun choose(
        title: String,
        options: List<Pair<String, Int>>,
        now: Int,
        done: (Int) -> Unit
    ) = child(
        AlertDialog.Builder(context)
            .setTitle(title)
            .setSingleChoiceItems(options.map { it.first }.toTypedArray(), now) { dialog, index ->
                dialog.dismiss()
                done(index)
            }
            .setOnCancelListener { write() }
            .show()
    )

    private fun send(text: String) {
        if (sending) return
        sending = true
        draft = text
        val look = style

        fun done(error: Throwable?) {
            sending = false
            if (error != null) {
                return UiSupport.toast(context, "弹幕没有发出去：" + RequestMessages.error(context, error))
            }
            draft = ""
            sent(text, look)
            dismiss()
        }
        val now = System.currentTimeMillis()
        val request = listOf(
            "x/v2/dm/post", "type", 1, "oid", video.cid, "aid", video.aid, "bvid", video.bvid,
            "msg", text, "progress", positionMs, "mode", look.mode,
            "fontsize", 25, "color", look.color,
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

    override fun onStop() {
        super.onStop()
        children.forEach { it.dismiss() }
        children.clear()
        reactions.dismiss()
    }

    private fun <T : Dialog> child(dialog: T): T = dialog.also { children += it }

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
