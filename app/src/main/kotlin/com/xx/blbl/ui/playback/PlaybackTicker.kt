package com.xx.blbl.ui.playback

import android.view.animation.AnimationUtils
import androidx.annotation.OptIn
import androidx.core.view.isVisible
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.xx.blbl.R
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.network.DanmakuSegment
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.playback.DanmakuSegmentCallback
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.ui.settings.ExtraSettings
import com.xx.blbl.ui.view.exoplayer.HeatBarView

/** What happens along with the position of a video, twice a second. */
internal class PlaybackTicker(private val page: PlaybackFragment) : Runnable {
    private val state get() = page.coordinator
    private val handler get() = page.playbackHandler
    private var playingTicks = 0
    private var heatCid = 0L
    private var heatTimes: FloatArray? = null

    fun start() {
        stop()
        handler.postDelayed(this, 100)
    }

    fun stop() = handler.removeCallbacks(this)

    override fun run() {
        if (!page.isPlaybackActive) return
        page.recovery.watchDecoder()
        page.player?.takeIf { it.isPlaying }?.let(::tick)
        handler.postDelayed(this, 500)
    }

    private fun tick(player: ExoPlayer) {
        val position = player.currentPosition
        val duration = player.duration
        page.recovery.watchStall(position)
        page.recovery.followLive(player)
        if (duration > 0) showProgress(position, duration)
        skipClip(player, position)
        // Every 15 s, so a killed app or a power cut loses little.
        if (++playingTicks % 30 == 0) {
            page.progress.keep(player)
            page.progress.heartbeat(0)
        }
        val next = (position + 1000) / DANMAKU_SEGMENT_MS >= state.danmakuSegment
        if (state.kind != MediaKind.LIVE && !state.danmakuComplete && next) {
            state.danmakuSegment++
            loadDanmaku()
        }
        if (duration > 0 && duration - position < 12_000) previewNext()
        showSubtitle(position)
        if (state.interactive) page.interaction?.askAt(position)
    }

    private fun showProgress(position: Long, duration: Long) {
        if (state.showProgressBar) {
            page.views?.progress?.let {
                it.max = duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                it.progress = position.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            }
        }
        heatTimes?.let { page.playerView?.setHeat(it, duration) }
        heatTimes = null
    }

    fun loadDanmaku() {
        val video = state.video ?: return
        val answer = DanmakuSegmentCallback(state, video)
        val segment = state.danmakuSegment
        state.requests.start {
            state.requests.ask<DanmakuSegment> {
                state.network().getVideoCommentWbi(video.cid, video.aid, segment, it)
            }.fold(answer::onResponse, answer::onFailure)
        }
    }

    fun loadHeat(cid: Long) {
        if (cid == heatCid) return
        heatCid = cid
        heatTimes = null
        page.playerView?.setHeat(null, 0)
        if (!ExtraSettings.enabled(ExtraSettings.HEAT)) return
        Thread({
            val times = HeatBarView.load(cid)
            handler.post { if (cid == heatCid) heatTimes = times }
        }, "heat-bar").start()
    }

    /** Each clip is skipped once, so going back into it plays it. */
    @OptIn(UnstableApi::class)
    private fun skipClip(player: ExoPlayer, position: Long) {
        val clips = state.playInfo?.clips ?: return
        if (state.kind != MediaKind.SERIES || !ExtraSettings.enabled(ExtraSettings.SKIP)) return
        val clip = clips.find {
            it.clipType in SKIPPED && position >= it.start * 1000 && position < it.end * 1000 - 1000
        } ?: return
        clips.remove(clip)
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo((clip.end * 1000).toLong())
        player.setSeekParameters(MediaSources.NEAR_KEYFRAME)
        page.toast(SKIPPED.getValue(clip.clipType.orEmpty()))
    }

    fun syncSubtitle() {
        if (!page.isPlaybackActive) return
        showSubtitle(page.player?.currentPosition ?: 0L)
    }

    private fun showSubtitle(position: Long) {
        val view = page.views?.subtitle ?: return
        if (page.playerView?.isSeekLayerShowing == true) {
            view.isVisible = false
            return
        }
        val lines = state.subtitleLines.orEmpty().filter {
            it.from * 1000 < position && it.to * 1000 >= position
        }
        view.isVisible = lines.isNotEmpty()
        if (lines.isNotEmpty()) view.text = lines.joinToString("\n") { it.content.orEmpty() }
    }

    private fun previewNext() {
        val mode = state.settings.continuationMode
        val stops = state.interactive || mode == ContinuationPlayEnum.Disable.order
        if (state.nextPreviewed || state.autoNextCancelled || stops) return
        state.nextPreviewed = true
        val list = when (mode) {
            ContinuationPlayEnum.CurrentList.order -> state.playlist
            ContinuationPlayEnum.Recommend.order -> state.related
            else -> null
        }.takeIf { state.kind == MediaKind.VIDEO && state.autoplay }
        val next = state.adjacentEpisode(1) ?: list?.firstOrNull()
        state.prepareNext(next)
        when (next) {
            is VideoModel -> announce(next.title, next.pic)
            is EpisodeModel -> announce(next.fullTitle)
            is VideoPvModel -> announce(next.part)
            is UgcEpisodeModel -> announce(next.title, next.arc?.pic)
        }
    }

    private fun announce(title: String?, cover: String? = null) {
        val views = page.views ?: return
        views.nextTitle.text = title
        views.nextCover.isVisible = !cover.isNullOrEmpty()
        if (!cover.isNullOrEmpty()) ImageLoader.loadThumbnail(cover, views.nextCover)
        showNext(true)
        handler.postDelayed({ showNext(false) }, 5000)
    }

    private fun showNext(show: Boolean) {
        val view = page.views?.next ?: return
        if (view.isVisible == show) return
        view.isVisible = show
        val animation = if (show) R.anim.slide_in_to_right else R.anim.slide_out_to_right
        view.startAnimation(AnimationUtils.loadAnimation(view.context, animation))
    }

    /** Cancels this part's auto-next and hides its preview; the next part starts fresh. */
    fun cancelNext() {
        showNext(false)
        state.cancelAutoNext()
    }

    private companion object {
        const val DANMAKU_SEGMENT_MS = 360_000

        val SKIPPED = mapOf("CLIP_TYPE_OP" to "已跳过片头", "CLIP_TYPE_ED" to "已跳过片尾")
    }
}
