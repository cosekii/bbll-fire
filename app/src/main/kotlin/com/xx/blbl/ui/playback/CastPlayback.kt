package com.xx.blbl.ui.playback

import android.os.Bundle
import android.widget.EditText
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.cast.CastRequest
import com.xx.blbl.platform.Toasts
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.dialog.promptField
import com.xx.blbl.ui.search.ClassicSearchFragment
import org.json.JSONArray
import org.json.JSONObject

/** Lets the phone's cast controls drive the normal player page. */
class CastPlayback(private val activity: MainActivity) : CastReceiver.Player {
    private val pages get() = activity.supportFragmentManager
    private val page get() = pages.findFragmentByTag("videoPlayer") as PlaybackFragment?
    private val away get() = pages.isStateSaved

    override fun castPlay(request: CastRequest) {
        if (away) return activity.wake { castPlay(request) }
        castStop()
        val player = PlaybackFragment()
        player.arguments = Bundle().apply {
            putSerializable("model", request.toVideo())
            putLong("progress", request.startMs)
            putInt("startEpisode", request.part)
            putBoolean("resume", request.resume)
            putBoolean("anyPart", request.anyPart)
        }
        activity.showScreen(player, "videoPlayer")
        toast("收到手机投放")
    }

    override fun queue(request: CastRequest) {
        // A video sent a moment ago may still be on its way to the screen.
        if (!away) activity.supportFragmentManager.executePendingTransactions()
        if (page == null) return castPlay(request)
        QUEUE += request
        toast("手机加入队列：${label(request)}")
    }

    private fun label(request: CastRequest) = when {
        request.title.isNotEmpty() -> request.title
        request.bvid.isNotEmpty() -> request.bvid
        request.episode > 0 -> "ep${request.episode}"
        request.season > 0 -> "ss${request.season}"
        request.room > 0 -> "直播间 ${request.room}"
        else -> "av${request.aid}"
    }

    override fun remote(command: String, value: String) {
        if (command == "drop" || command == "jump") {
            val index = value.toInt()
            if (index !in QUEUE.indices) return
            val chosen = QUEUE.removeAt(index)
            if (command == "jump") castPlay(chosen)
            return
        }
        val page = page ?: return
        val settings = page.playerView?.settings() ?: return
        val state = page.coordinator
        when (command) {
            "play" -> castPause(false)

            "pause" -> castPause(true)

            "seek" -> castSeek(value.toLong().coerceAtLeast(0))

            "skip" -> page.player?.let {
                castSeek((it.currentPosition + value.toLong()).coerceAtLeast(0))
            }

            "next" -> state.playNext(true)

            "previous" -> state.playEpisode(state.adjacentEpisode(-1))

            "stop" -> castStop()

            "quality" -> page.loader.chooseQuality(value.toInt())

            "speed" -> {
                val speed = value.toFloat()
                require(speed in .25f..4f)
                settings.onPlayerSettingInnerChange.onPlaybackSpeedChange(speed)
            }

            "danmaku" -> settings.dmEnableClick()

            else -> throw IllegalArgumentException(command)
        }
    }

    override fun remoteState(): JSONObject {
        val status = castStatus()
        val json = JSONObject()
            .put("queue", JSONArray(QUEUE.map(::label)))
            .put("state", status.state)
            .put("position", status.positionMs)
            .put("duration", status.durationMs)
        val page = page ?: return json
        val settings = page.playerView?.settings() ?: return json
        val state = page.coordinator
        state.video?.let {
            json.put("title", it.title).put("cover", it.pic).put("bvid", it.bvid)
                .put("owner", it.owner?.name)
        }
        return json.put("live", state.kind == MediaKind.LIVE)
            .put("qualities", JSONArray(state.qualities.map { it.showName }))
            .put("danmaku", settings.dmEnable)
            .put("speed", settings.currentSpeed)
            .put("quality", settings.currentVideoQuality?.showName)
    }

    override fun inScreensaver() = activity.inScreensaver()

    override fun castUnsupported() = toast("投屏内容里没有视频编号，无法播放")

    override fun phoneText(text: String) {
        if (away) return
        val focus = promptField ?: activity.currentFocus
        if (focus is EditText) {
            focus.setText(text)
            focus.setSelection(focus.length())
            return
        }
        val search = ClassicSearchFragment()
        search.arguments = Bundle().apply { putString("keyword", text) }
        activity.showScreen(search, "search")
    }

    private fun toast(text: String) = Toasts.makeText(activity, text, Toast.LENGTH_SHORT).show()

    @OptIn(UnstableApi::class)
    override fun castPause(pause: Boolean) {
        val page = page ?: return
        when {
            pause -> page.player?.pause()
            page.loaded() -> Util.handlePlayButtonAction(page.player)
            else -> page.retry()
        }
    }

    override fun castSeek(positionMs: Long) {
        page?.player?.takeIf { it.isCurrentMediaItemSeekable }?.seekTo(positionMs)
    }

    override fun castStop() {
        val page = page ?: return
        if (away) return
        // Only leave the player when it is on top; a screen opened from it stays usable.
        if (page.isVisible) page.leave() else page.player?.pause()
    }

    override fun castStatus(): CastReceiver.Status {
        val page = page ?: return CastReceiver.Status("STOPPED", 0, 0)
        val player = page.player
        if (player == null || !page.loaded()) {
            val name = when {
                page.isHidden -> "PAUSED_PLAYBACK"
                page.recovery.failed -> "STOPPED"
                else -> "TRANSITIONING"
            }
            return CastReceiver.Status(name, page.coordinator.startPosition, 0)
        }
        val name = when {
            player.playbackState == Player.STATE_ENDED -> "STOPPED"
            player.playbackState == Player.STATE_IDLE && page.recovery.failed -> "STOPPED"
            !player.playWhenReady -> "PAUSED_PLAYBACK"
            player.playbackState == Player.STATE_READY -> "PLAYING"
            else -> "TRANSITIONING"
        }
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0
        return CastReceiver.Status(name, player.currentPosition, duration)
    }

    companion object {
        /** Videos that phones lined up; they play before anything else. Main thread only. */
        private val QUEUE = ArrayList<CastRequest>()

        /** Starts the next video from phones, if there is one. */
        fun playQueued(activity: MainActivity?): Boolean {
            if (QUEUE.isEmpty() || activity == null ||
                activity.supportFragmentManager.isStateSaved
            ) {
                return false
            }
            val next = QUEUE.removeAt(0)
            // The player that asks for it is about to be closed.
            activity.window.decorView.post { CastPlayback(activity).castPlay(next) }
            return true
        }
    }
}
