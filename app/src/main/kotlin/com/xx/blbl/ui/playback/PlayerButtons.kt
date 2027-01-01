package com.xx.blbl.ui.playback

import android.graphics.Color
import android.view.View
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.util.UnstableApi
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.R
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.dialog.DanmakuStyle
import com.xx.blbl.ui.dialog.OwnerDialog
import com.xx.blbl.ui.dialog.QuickReactionDialog
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.dialog.VideoInfoDialog
import com.xx.blbl.ui.dialog.ownerChoice
import com.xx.blbl.ui.view.exoplayer.OnPlayerSettingChange
import com.xx.blbl.ui.view.exoplayer.OnVideoSettingChangeListener

/** The buttons around the video. */
internal class PlayerButtons(private val page: PlaybackFragment) : OnVideoSettingChangeListener {
    private val state get() = page.coordinator

    override fun onButtonClick(button: Int) {
        val video = state.video
        when (button) {
            EPISODES -> chooseEpisode()

            RELATED -> page.showRelated(true)

            REPLAY -> replay()

            OWNER -> showOwner()

            ACTIONS -> video?.let {
                val position = page.player?.currentPosition ?: 0
                page.pauseFor(
                    VideoActionsDialog(page.requireContext(), it, position, page.sleep, ::showSent)
                )
            }

            COMMENTS -> openComments()

            INFORMATION -> video?.let { page.own(VideoInfoDialog(page.requireContext(), it)) }
        }
    }

    /** Bilibili sends the danmaku of a video in parts, so the new one would not come by itself. */
    private fun showSent(text: String, style: DanmakuStyle) {
        val view = page.playerView ?: return
        view.addOneDm(
            DanmakuItemData(
                System.currentTimeMillis(),
                view.currentDmTimeMs + 500,
                text,
                style.mode,
                25,
                style.color or Color.BLACK,
                0,
                DanmakuItemData.DANMAKU_STYLE_SELF_SEND,
                0,
                null,
                0
            )
        )
    }

    override fun onMenuDown() {
        if (state.kind == MediaKind.SERIES || state.collection != null) {
            chooseEpisode()
        } else if (state.kind == MediaKind.VIDEO) {
            showOwner()
        }
    }

    private var quickOpen = false

    internal fun canQuickReact() =
        state.video != null && state.kind != MediaKind.LIVE && page.isOpen &&
            page.views?.next?.visibility != View.VISIBLE

    @OptIn(UnstableApi::class)
    internal fun quickReactions() {
        val video = state.video ?: return
        val view = page.playerView ?: return
        if (quickOpen || !canQuickReact() || view.appController.isVisible) return
        quickOpen = true
        val dialog = QuickReactionDialog(page.requireContext(), video, ::openComments)
        page.own(dialog) {
            quickOpen = false
            if (!view.appController.isVisible && page.isOpen) view.requestFocus()
        }
        dialog.findViewById<View>(R.id.button_like)?.requestFocus()
    }

    private fun openComments() = state.video?.let { comments(it.aid) }

    private fun comments(aid: Long) {
        val view = page.playerView
        val origin = view?.rootView?.findFocus()
        val bar = view?.appController
        val fromBar = origin != null && bar != null &&
            generateSequence(origin) { it.parent as? View }.contains(bar)
        page.own(CommentsPanel(page.requireContext(), aid)) {
            if (view == null) return@own
            if (fromBar) view.showController()
            if (origin?.isShown == true && origin.requestFocus()) return@own
            if (fromBar) view.appController.restoreActionFocus() else view.requestFocus()
        }
    }

    private fun replay() {
        val player = page.player
        if (player == null || state.kind == MediaKind.LIVE) return
        state.startPosition = 0
        player.seekTo(0)
        player.play()
        page.playerView?.showController()
    }

    private fun chooseEpisode() {
        if (!page.isOpen || state.video == null) return
        val groups = state.episodeGroups(page.getString(R.string.choose_video_part))
        if (groups.isEmpty()) return
        val picker = EpisodePicker(page, groups)
        page.episodePicker = picker
        page.pauseFor(picker)
        picker.fill()
    }

    private fun showOwner() {
        val video = state.video
        val owner = video?.owner
        if (!page.isOpen || owner == null) return
        val staff = video.staff.orEmpty()
        if (staff.size < 2) return showOwner(owner, video)
        val playing = page.player?.playWhenReady == true
        lateinit var choice: AlertDialog
        choice = page.requireContext().ownerChoice(staff) {
            page.forget(choice)
            // The next dialog pauses it again, and goes on with it when it closes.
            if (playing) page.player?.play()
            showOwner(it, video)
        }
        page.pauseFor(choice)
    }

    private fun showOwner(owner: OwnerModel, video: VideoModel) {
        lateinit var dialog: OwnerDialog
        dialog = OwnerDialog(page.requireContext(), owner, video) {
            state.leaveVideo()
            page.forget(dialog)
            state.video = it
            state.loadVideoDetails()
            dialog.dismiss()
        }
        page.pauseFor(dialog)
    }

    override fun onLiveQualityChange(quality: Int) {
        if (state.video == null) return
        state.liveQualityPicked = true
        page.recovery.askLive(quality)
    }

    override fun onNext() = state.playNext(true)

    override fun onPrevious() = state.playEpisode(state.adjacentEpisode(-1))

    override fun onPlay() = page.retry()

    override fun onPlaySpeedChange(speed: Float) {
        state.speed = speed
    }

    override fun onAspectRatioChange(ratio: Int) {
        page.playerView?.setResizeMode(ratio)
    }

    override fun onAudioChange(index: Int) = page.loader.chooseAudio(index)

    override fun onResolutionChange(index: Int) = page.loader.chooseQuality(index)

    override fun onSubtitleChange(index: Int) = state.chooseSubtitle(index)

    override fun onVideoCodecChange(index: Int) = page.loader.chooseCodec(index)

    /** The same choices in the settings, which close after one. */
    val settings = object : OnPlayerSettingChange {
        override fun onAudioChange(index: Int) = closing { page.loader.chooseAudio(index) }

        override fun onSubtitleChange(index: Int) = closing { state.chooseSubtitle(index) }

        override fun onVideoCodecChange(index: Int) = closing { page.loader.chooseCodec(index) }

        override fun onVideoQualityChange(index: Int) = closing { page.loader.chooseQuality(index) }

        private fun closing(choose: () -> Unit) {
            choose()
            page.playerView?.showHideSettingView(false)
        }
    }

    /** As the player's controls number them. */
    private companion object {
        const val INFORMATION = -1
        const val EPISODES = 0
        const val OWNER = 1
        const val ACTIONS = 2
        const val RELATED = 3
        const val REPLAY = 5
        const val COMMENTS = 6
    }
}
