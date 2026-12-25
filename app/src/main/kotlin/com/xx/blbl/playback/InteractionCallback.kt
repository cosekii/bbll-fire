package com.xx.blbl.playback

import android.view.View
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse

/** Shows the choices of an interactive video. */
internal class InteractionCallback(
    private val state: PlaybackCoordinator,
    private val video: VideoModel
) : NetResultCallback<BaseResponse<InteractionModel>> {
    private val cid = video.cid

    override fun onFailure(error: Throwable?) = Unit

    override fun onResponse(value: BaseResponse<InteractionModel>?) {
        val interaction = value?.data ?: return
        if (state.video !== video || video.cid != cid) return
        state.interactive = true
        val choices = state.openPage?.interaction ?: return
        choices.visibility = View.VISIBLE
        choices.setCurrentCid(cid)
        choices.setModel(interaction)
    }
}
