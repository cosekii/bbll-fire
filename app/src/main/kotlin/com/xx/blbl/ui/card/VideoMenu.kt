package com.xx.blbl.ui.card

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchItemModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.VideoModelMapper
import com.xx.blbl.platform.answer
import com.xx.blbl.platform.fillIds
import com.xx.blbl.ui.screen.ScreenEvents

/** The user put a video aside. */
const val PUT_ASIDE = "putAside"

/** The video of a list item. Series, people and live rooms have none. */
private fun videoOf(item: Any?) = when {
    item is VideoModel -> item
    item is SearchItemModel && item.roomid == 0L -> VideoModelMapper.fromSearch(item)
    else -> null
}?.apply { fillIds() }?.takeIf { it.aid != 0L }

/** Offers to watch the video of [item] later, and [more]. False if there is nothing to offer. */
fun offerActions(context: Context, item: Any?, vararg more: Pair<String, () -> Unit>): Boolean {
    val video = videoOf(item)
    val later = video?.let { context.getString(R.string.later_watch) to { putAside(context, it) } }
    val actions = listOfNotNull(later, *more)
    if (actions.isEmpty()) return false
    AlertDialog.Builder(context)
        .setTitle(video?.title)
        .setItems(actions.map { it.first }.toTypedArray()) { _, index -> actions[index].second() }
        .show()
    return true
}

private fun putAside(context: Context, video: VideoModel) {
    fun done(error: Throwable?) {
        if (error == null) ScreenEvents.post(PUT_ASIDE)
        val message = error?.let { RequestMessages.error(context, it) } ?: "已加入稍后观看"
        UiSupport.toast(context, message)
    }
    if (!AppController.state().signedIn) {
        return UiSupport.toast(context, context.getString(R.string.need_sign_in))
    }
    AppController.network().postForm(
        arrayOf("x/v2/history/toview/add", "aid", "${video.aid}"),
        answer(::done) { response: BaseBaseResponse? -> done(ApiFailure.fromResponse(response)) }
    )
}
