package com.xx.blbl.playback

import com.xx.blbl.R
import com.xx.blbl.model.live.LivePlayUrlDataModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.ui.dialog.VideoActionPresenter
import com.xx.blbl.ui.playback.PlaybackFragment

/**
 * [liveUrlAnswer] for PlaybackFragment, which is still Java. The number chose between several
 * answers there and is always 0 now.
 */
class PlayerMetadataCallback(
    state: PlaybackCoordinator,
    @Suppress("UNUSED_PARAMETER") number: Int
) : NetResultCallback<BaseResponse<LivePlayUrlDataModel>> by state.liveUrlAnswer()

/** Starts the live stream, in the quality that Bilibili gives. */
internal fun PlaybackCoordinator.liveUrlAnswer():
    NetResultCallback<BaseResponse<LivePlayUrlDataModel>> =
    answer(
        RequestedVideo(this)::samePart,
        failed = { page, error ->
            if (!page.retryStart(error)) {
                page.showPlaybackRequestError(RequestMessages.error(page.requireContext(), error))
            }
        },
        done = { page, response ->
            response?.data?.let { onLiveStreams(page, it) }
            if (response?.code != 0) {
                if (!settings.premiumMember) {
                    context?.let {
                        VideoActionPresenter.toast(it, it.getString(R.string.play_fail_vip))
                    }
                }
                val failure = ApiFailure.fromResponse(response)
                page.j0(RequestMessages.error(page.requireContext(), failure))
            }
        }
    )

private fun PlaybackCoordinator.onLiveStreams(page: PlaybackFragment, live: LivePlayUrlDataModel) {
    liveStreams = live.durl ?: return
    liveQualities = live.quality_description
    // A room gives less than asked for when signed out.
    if (live.current_qn in 1 until liveQuality) {
        liveQuality = live.current_qn
        if (liveQualityPicked) {
            page.toast(
                if (settings.userId == 0L) "没拿到这个画质，登录后再试" else "B 站没有给这个画质"
            )
        }
    }
    liveQualityPicked = false
    page.playerView.settings().setLiveQualities(liveQualities, live.current_qn)
    page.Z()
}
