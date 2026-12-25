@file:Suppress("UNCHECKED_CAST")

package com.xx.blbl.playback

import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.live.LivePlayUrlDataModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.adapter.RelatedVideosAdapter
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.view.interaction.InteractionVideoHandleView

/*
 * What the tests call by its Kotlin name, for the replaced Java version.
 * Only a build with -PjavaOnly compiles this file.
 */

internal enum class MediaKind { VIDEO, SERIES, LIVE }

internal var PlaybackCoordinator.kind: MediaKind
    get() = MediaKind.entries[f12278V]
    set(value) {
        f12278V = value.ordinal
    }

internal val PlaybackCoordinator.qualities: ArrayList<VideoQuality>
    get() = f12265H as ArrayList<VideoQuality>

internal var PlaybackCoordinator.collection: UgcSeriesModel?
    get() = d
    set(value) {
        d = value
    }

internal var PlaybackCoordinator.seriesEpisodes: List<EpisodeModel>?
    get() = e as List<EpisodeModel>?
    set(value) {
        e = value
    }

internal var PlaybackCoordinator.parts: List<VideoPvModel>?
    get() = f12287c
    set(value) {
        f12287c = value
    }

internal var PlaybackCoordinator.seriesType: Int
    get() = f12279W
    set(value) {
        f12279W = value
    }

internal var PlaybackCoordinator.startEpisode: Int
    get() = f12290e0
    set(value) {
        f12290e0 = value
    }

internal var PlaybackCoordinator.shownEpisode: Int
    get() = f12280X
    set(value) {
        f12280X = value
    }

internal var PlaybackCoordinator.related: List<VideoModel>?
    get() = f12272P as List<VideoModel>?
    set(value) {
        f12272P = value
    }

internal var PlaybackCoordinator.playlist: List<VideoModel>?
    get() = f12273Q as List<VideoModel>?
    set(value) {
        f12273Q = value
    }

internal var PlaybackCoordinator.autoplay: Boolean
    get() = f12282Z
    set(value) {
        f12282Z = value
    }

internal var PlaybackCoordinator.startPosition: Long
    get() = f12289d0
    set(value) {
        f12289d0 = value
    }

internal var PlaybackCoordinator.interactive: Boolean
    get() = f12306t0
    set(value) {
        f12306t0 = value
    }

internal var PlaybackCoordinator.lastChoice: Long
    get() = f12309v0
    set(value) {
        f12309v0 = value
    }

internal var PlaybackCoordinator.watching: String
    get() = f12303q0
    set(value) {
        f12303q0 = value
    }

internal var PlaybackCoordinator.audioQualities: ArrayList<AudioQuality>
    get() = f12266I as ArrayList<AudioQuality>
    set(value) {
        f12266I = value
    }

internal var PlaybackCoordinator.videoQuality: VideoQuality
    get() = f12268K
    set(value) {
        f12268K = value
    }

internal var PlaybackCoordinator.requestedQuality: VideoQuality
    get() = f12297k0
    set(value) {
        f12297k0 = value
    }

internal var PlaybackCoordinator.preferredAudio: AudioQuality
    get() = f12269L
    set(value) {
        f12269L = value
    }

internal var PlaybackCoordinator.playingAudio: AudioQuality
    get() = f12288c0
    set(value) {
        f12288c0 = value
    }

internal var PlaybackCoordinator.speed: Float
    get() = f12271O
    set(value) {
        f12271O = value
    }

internal var PlaybackCoordinator.subtitles: List<SubtitleInfoModel>?
    get() = f12291f as List<SubtitleInfoModel>?
    set(value) {
        f12291f = value
    }

internal var PlaybackCoordinator.subtitle: Int
    get() = f12264G
    set(value) {
        f12264G = value
    }

internal var PlaybackCoordinator.danmakuSegment: Int
    get() = f12277U
    set(value) {
        f12277U = value
    }

internal var PlaybackCoordinator.nextPreviewed: Boolean
    get() = f12281Y
    set(value) {
        f12281Y = value
    }

internal var PlaybackCoordinator.danmakuComplete: Boolean
    get() = f12315y0
    set(value) {
        f12315y0 = value
    }

internal var PlaybackCoordinator.exitAfterPlay: Boolean
    get() = f12284a0
    set(value) {
        f12284a0 = value
    }

internal var PlaybackCoordinator.showProgressBar: Boolean
    get() = f12292f0
    set(value) {
        f12292f0 = value
    }

internal var PlaybackCoordinator.showDanmakuSwitch: Boolean
    get() = f12293g0
    set(value) {
        f12293g0 = value
    }

internal var PlaybackCoordinator.danmakuWeight: Int
    get() = f12294h0
    set(value) {
        f12294h0 = value
    }

internal var PlaybackCoordinator.colorfulDanmaku: Boolean
    get() = f12295i0
    set(value) {
        f12295i0 = value
    }

internal var PlaybackCoordinator.seekSeconds: Int
    get() = f12296j0
    set(value) {
        f12296j0 = value
    }

internal var PlaybackCoordinator.subtitlesByDefault: Boolean
    get() = f12299m0
    set(value) {
        f12299m0 = value
    }

internal var PlaybackCoordinator.showDebug: Boolean
    get() = f12300n0
    set(value) {
        f12300n0 = value
    }

internal var PlaybackCoordinator.showSeekButtons: Boolean
    get() = o0
    set(value) {
        o0 = value
    }

internal var PlaybackCoordinator.showNextPrevious: Boolean
    get() = f12302p0
    set(value) {
        f12302p0 = value
    }

internal var PlaybackCoordinator.subtitleSize: Float
    get() = f12305s0
    set(value) {
        f12305s0 = value
    }

internal fun PlaybackCoordinator.loadLiveStreams() = network().getLiveUrl(
    checkNotNull(video).aid,
    liveQuality,
    PlayerMetadataCallback(this, 0) as NetResultCallback<BaseResponse<LivePlayUrlDataModel>>
)

@Suppress("ktlint:standard:function-naming")
internal fun LiveChatCallback(state: PlaybackCoordinator, video: VideoModel) =
    PlaybackMetadataCallback(state, video, 0)

internal val PlaybackFragment.isOpen get() = q()

internal val PlaybackFragment.mainActivity get() = h()

internal var PlaybackFragment.exiting: Boolean
    get() = f9697K0
    set(value) {
        f9697K0 = value
    }

internal var PlaybackFragment.interaction: InteractionVideoHandleView?
    get() = f9693F0
    set(value) {
        f9693F0 = value
    }

internal var PlaybackFragment.relatedAdapter: RelatedVideosAdapter?
    get() = f9706y0
    set(value) {
        f9706y0 = value
    }

internal fun PlaybackFragment.playVideo(info: PlayInfoModel?) = Y(info)

internal fun PlaybackFragment.playLive() = Z()

internal fun PlaybackFragment.saveProgress() = a0()

internal fun PlaybackFragment.selectAudio(quality: AudioQuality) = d0(quality)

internal fun PlaybackFragment.showDanmaku(lines: List<Any>, reset: Boolean) = e0(lines, reset)

internal fun PlaybackFragment.showSubtitles(subtitles: ArrayList<SubtitleInfoModel>) = i0(subtitles)

internal fun PlaybackFragment.showError(message: String?) = j0(message)

internal fun PlaybackFragment.showRelated(show: Boolean) = l0(show)

internal fun PlaybackFragment.showRelatedButton(show: Boolean) = m0(show)

internal fun PlaybackFragment.showSubtitleButton(show: Boolean) = n0(show)

internal fun PlaybackFragment.showDetails() = q0()

internal val PlaybackCoordinator.openedAt get() = f12304r0

internal var WebSocketEcho.onDmListener: WebSocketEcho.DmListener?
    get() = error("write only")
    set(value) = setOnDmListener(value)

internal var WebSocketEcho.onLost: Runnable?
    get() = error("write only")
    set(value) = setOnLost(value)

internal fun InteractionVideoHandleView.askAt(position: Long) = f(position)

internal fun InteractionVideoHandleView.askAtEnd() = d()
