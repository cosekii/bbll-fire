package com.xx.blbl.ui.view.exoplayer

import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.data.DataSource
import com.kuaishou.akdanmaku.ecs.component.filter.DanmakuFilters
import com.kuaishou.akdanmaku.ecs.component.filter.SimpleDanmakuFilter
import com.kuaishou.akdanmaku.render.TypedDanmakuRenderer
import com.kuaishou.akdanmaku.ui.DanmakuPlayer
import com.kuaishou.akdanmaku.ui.DanmakuView
import com.xx.blbl.R
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.playback.DanmakuBridge
import java.util.concurrent.Semaphore

private const val SETTLE_MS = 1_000L

/** The danmaku over the video. There is no engine while it is off: it would work every frame. */
internal class PlayerDanmaku(
    private val view: DanmakuView,
    private val settings: MyPlayerSettingView
) {
    /** Hides modes. The user's own danmaku have none here, or they would seem not to be sent. */
    private val types = object : SimpleDanmakuFilter<Int>(DanmakuFilters.FILTER_TYPE_TYPE, false) {
        override fun filterField(data: DanmakuItemData) =
            if (data.danmakuStyle == DanmakuItemData.DANMAKU_STYLE_SELF_SEND) 0 else data.mode
    }
    private val config = DanmakuConfig().apply { dataFilter = listOf(types) }
    private val received = ArrayList<DanmakuItemData>()
    private var engine: DanmakuPlayer? = null
    private var running = false
    private val freeze = Runnable { drawOn(null) }

    var player: Player? = null

    val time get() = engine?.getCurrentTimeMs() ?: 0

    init {
        configure()
    }

    /** Starts without the danmaku of the last video. */
    fun reset() {
        received.clear()
        create()
    }

    fun change(update: DanmakuConfig.() -> Unit) {
        if (config.visibility != settings.dmEnable) return switch()
        configure()
        config.update()
        engine?.updateConfig(config)
        draw()
    }

    private fun switch() {
        create()
        val player = player ?: return
        engine?.updateData(received)
        seekTo(player.currentPosition)
        if (player.isPlaying) start()
    }

    private fun configure() {
        types.allow(DanmakuItemData.DANMAKU_MODE_CENTER_TOP, settings.dmAllowTop)
        types.allow(DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM, settings.dmAllowBottom)
        val duration = PlayerUiLogic.danmakuDuration(settings.dmSpeed)
        config.durationMs = duration
        config.rollingDurationMs = duration
        config.textSizeScale = PlayerUiLogic.danmakuTextScale(settings.dmTextSize)
        config.alpha = settings.dmAlpha
        config.screenPart = PlayerUiLogic.danmakuArea(settings.dmScreenArea)
        config.visibility = settings.dmEnable
    }

    private fun SimpleDanmakuFilter<Int>.allow(mode: Int, allowed: Boolean) =
        if (allowed) removeFilterItem(mode) else addFilterItem(mode)

    private fun create() {
        release()
        configure()
        if (!config.visibility) return
        val renderer = TypedDanmakuRenderer(PremiumDanmakuRenderer())
        ContextCompat.getDrawable(view.context, R.drawable.icon_video_up)?.let {
            renderer.registerRenderer(DanmakuItemData.DANMAKU_STYLE_ICON_UP, UpIconRenderer(it))
        }
        engine = DanmakuPlayer(renderer, DataSource()).also { created ->
            created.bindView(view)
            player?.let { created.updatePlaySpeed(it.playbackParameters.speed) }
            created.updateConfig(config)
        }
    }

    /** AkDanmaku 1.0.3 leaves both of its threads, and their bitmaps, behind on release. */
    fun release() {
        val engine = engine ?: return
        view.removeCallbacks(freeze)
        running = false
        engine.release()
        try {
            // Its action thread waits here for a draw that never comes after release.
            val draw = DanmakuPlayer::class.java.getDeclaredField("drawSemaphore")
            draw.isAccessible = true
            (draw.get(engine) as Semaphore).release()
            // Kotlin cannot name what the library calls internal.
            val inner = engine.javaClass.getMethod("getEngine\$library_release").invoke(engine)
            val context = inner.javaClass.getMethod("getContext\$library_release").invoke(inner)
            val cache = context.javaClass.getMethod("getCacheManager").invoke(context)
            cache.javaClass.getMethod("requestRelease").invoke(cache)
        } catch (error: ReflectiveOperationException) {
            PlaybackLog.print("danmaku thread left running: $error")
        }
        this.engine = null
        view.danmakuPlayer = null
        view.invalidate()
    }

    fun send(item: DanmakuItemData) {
        engine?.send(item)
    }

    fun add(items: List<DanmakuItemData>) {
        val thinned = DanmakuBridge.thin(items)
        received += thinned
        engine?.updateData(thinned)
        draw()
    }

    fun start() {
        engine?.start(config)
        running = true
        draw()
    }

    fun pause() {
        engine?.pause()
        running = false
        draw()
    }

    fun seekTo(position: Long) {
        engine?.seekTo(position.coerceAtLeast(0))
        draw()
    }

    /** Draws while the danmaku move. Paused, it draws only long enough to show a change. */
    private fun draw() {
        view.removeCallbacks(freeze)
        drawOn(view)
        if (!running) view.postDelayed(freeze, SETTLE_MS)
    }

    /** Paused or not, AkDanmaku 1.0.3 draws every frame. Without a view it waits for one. */
    private fun drawOn(target: DanmakuView?) {
        val engine = engine ?: return
        try {
            val field = DanmakuPlayer::class.java.getDeclaredField("danmakuView")
            field.isAccessible = true
            field.set(engine, target)
        } catch (error: ReflectiveOperationException) {
            PlaybackLog.print("danmaku keep drawing: $error")
        }
        target?.invalidate()
    }

    fun setSpeed(speed: Float) {
        engine?.updatePlaySpeed(speed)
    }
}
