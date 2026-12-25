package com.xx.blbl.playback

import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.ui.playback.PlaybackFragment

/** What was playing when a request went out, to recognize answers that come too late. */
internal class RequestedVideo(private val state: PlaybackCoordinator) {
    private val video: VideoModel? = state.video
    val cid = video?.cid ?: 0

    fun sameVideo() = state.video === video

    fun samePart() = sameVideo() && sameCid()

    fun sameCid() = state.video?.cid == cid
}

/** A callback that is called only while the player page is open and the answer is [wanted]. */
internal fun <T> PlaybackCoordinator.answer(
    wanted: () -> Boolean,
    failed: (PlaybackFragment, Throwable?) -> Unit = { _, _ -> },
    done: (PlaybackFragment, T?) -> Unit
) = object : NetResultCallback<T> {
    override fun onFailure(error: Throwable?) {
        openPage?.takeIf { wanted() }?.let { failed(it, error) }
    }

    override fun onResponse(value: T?) {
        openPage?.takeIf { wanted() }?.let { done(it, value) }
    }
}
