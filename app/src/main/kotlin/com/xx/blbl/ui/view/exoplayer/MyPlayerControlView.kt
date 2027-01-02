package com.xx.blbl.ui.view.exoplayer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.ui.PlayerControlView
import com.xx.blbl.R
import com.xx.blbl.platform.TvMotion
import java.util.Locale

/** Media3's controls plus the app's remote navigation and actions. */
@SuppressLint("ViewConstructor")
@OptIn(UnstableApi::class)
class MyPlayerControlView(context: Context, attributes: AttributeSet) :
    PlayerControlView(
        ContextThemeWrapper(context, R.style.RecoveryPlayerControl),
        attributes,
        0,
        attributes
    ) {
    private val playButton: ImageView = findViewById(R.id.button_play)
    private val danmakuButton: ImageView = findViewById(R.id.button_dm_switch)
    private val repeatButton: ImageView = findViewById(R.id.button_repeat)
    private val timeBar: RoundTimeBar = findViewById(R.id.exo_progress)
    private val caption: TextView = findViewById(R.id.tv_player_action_text)
    private val navigator = PlayerFocusNavigator(this)
    private val defaultFocusable = isFocusable
    private val defaultFocusability = descendantFocusability
    private var live = false
    private var pendingKey = 0
    private val focusAgain = Runnable {
        val focused = (parent as? View)?.isFocused == true
        if (isAttachedToWindow && isVisible && focused) focusForKey(pendingKey)
    }
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = update()
    }

    internal var videoSettings: OnVideoSettingChangeListener? = null

    /** DOWN on the buttons shows the related videos. */
    var relatedShortcut = true
    internal var stepMs by timeBar::stepMs
    internal var qualityLabel = ""
        set(value) {
            field = value
            updateSummary()
        }

    init {
        bind(R.id.button_play) { dispatchPlayPause() }
        bind(R.id.button_previous) { videoSettings?.onPrevious() }
        bind(R.id.button_next) { videoSettings?.onNext() }
        bind(R.id.button_rewind) { player?.seekBack() }
        bind(R.id.button_fast_forward) { player?.seekForward() }
        bind(R.id.button_repeat) {
            player?.let {
                val once = it.repeatMode == Player.REPEAT_MODE_ONE
                it.repeatMode = if (once) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                updateRepeatButton(it)
            }
        }
        val actions = mapOf(
            R.id.text_title to -1,
            R.id.button_choose_episode to 0,
            R.id.button_up_info to 1,
            R.id.button_more to 2,
            R.id.button_related to 3,
            R.id.button_restart to 5,
            R.id.button_comments to 6
        )
        for ((button, action) in actions) bind(button) { videoSettings?.onButtonClick(action) }
        rearmTimeoutAfterShow()
    }

    /** The bar stays VISIBLE through Media3's hide animation; it must not take focus meanwhile. */
    override fun hide() {
        val hadFocus = hasFocus()
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        super.hide()
        if (hadFocus) (parent as? View)?.requestFocus()
    }

    override fun show() {
        isFocusable = defaultFocusable
        descendantFocusability = defaultFocusability
        super.show()
    }

    @Suppress("DEPRECATION") // Its replacement is in PlayerView, whose own controls are off.
    private fun rearmTimeoutAfterShow() {
        // Media3 drops timeout changes made during the show animation; apply them once fully shown.
        addVisibilityListener {
            if (isFullyVisible) setShowTimeoutMs(showTimeoutMs)
        }
    }

    internal fun bind(id: Int, onClick: () -> Unit) {
        val button = findViewById<View>(id)
        button.setOnClickListener { onClick() }
        button.setOnFocusChangeListener { _, focused ->
            if (id == R.id.text_title) return@setOnFocusChangeListener
            TvMotion.focus(button, focused)
            if (focused && button.contentDescription != null) {
                caption.text = button.contentDescription
                centreCaptionUnder(button)
            }
        }
    }

    private fun centreCaptionUnder(button: View) = caption.post {
        val at = Rect(0, 0, button.width, 0)
        offsetDescendantRectToMyCoords(button, at)
        val row = Rect()
        offsetDescendantRectToMyCoords(caption.parent as View, row)
        caption.translationX = maxOf(0f, at.centerX() - row.left - caption.width / 2f)
    }

    override fun setPlayer(player: Player?) {
        this.player?.removeListener(listener)
        super.setPlayer(player)
        player?.addListener(listener)
        update()
    }

    private fun update() {
        updatePlayButton()
        updateSummary()
        val player = player
        timeBar.isEnabled =
            player?.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) == true
        setShown(player?.playbackState == Player.STATE_BUFFERING, R.id.loading_progress_bar)
    }

    private fun updatePlayButton() {
        val player = player
        val playing = player != null && player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
        playButton.setImageResource(if (playing) R.drawable.icon_pause else R.drawable.icon_play)
        playButton.contentDescription =
            context.getString(if (playing) R.string.pause else R.string.play)
        if (playButton.hasFocus()) caption.text = playButton.contentDescription
        player?.let(::updateRepeatButton)
    }

    private fun updateRepeatButton(player: Player) {
        val once = player.repeatMode == Player.REPEAT_MODE_ONE
        repeatButton.setImageResource(
            if (once) R.drawable.icon_loop_one_play else R.drawable.icon_order_all_play
        )
        labelButton(
            repeatButton,
            context.getString(if (once) R.string.repeat_cancel else R.string.repeat_one)
        )
    }

    private fun updateSummary() {
        val speed = "%.2f".format(Locale.ROOT, player?.playbackParameters?.speed ?: 1f)
        val parts = listOf(qualityLabel, "${speed.removeSuffix("0")}×")
        findViewById<TextView>(R.id.tv_player_summary).text =
            if (live) qualityLabel else parts.filter { it.isNotEmpty() }.joinToString(" · ")
    }

    internal fun showDanmakuOn(on: Boolean) {
        danmakuButton.setImageResource(
            if (on) R.drawable.icon_dm_enable else R.drawable.icon_dm_disable
        )
        labelButton(
            danmakuButton,
            context.getString(if (on) R.string.dm_close else R.string.dm_open)
        )
    }

    private fun labelButton(button: View, label: String) {
        if (button.contentDescription.toString() == label) return
        button.contentDescription = label
        if (button.hasFocus()) {
            caption.text = label
            centreCaptionUnder(button)
        }
    }

    internal fun dispatchPlayPause() {
        val player = player
        if (player == null || player.mediaItemCount == 0 || player.playerError != null) {
            videoSettings?.onPlay()
        } else {
            Util.handlePlayPauseButtonAction(player)
            updatePlayButton()
        }
    }

    @Suppress("DEPRECATION") // Its replacement is in PlayerView, whose own controls are off.
    internal fun attach(preview: SeekPreviewView, onVisibilityChange: (Int) -> Unit) {
        preview.attach(timeBar, listOf(findViewById(R.id.view_title), findViewById(R.id.exo_time)))
        addVisibilityListener { visibility ->
            if (visibility == VISIBLE) preview.prepare()
            onVisibilityChange(visibility)
        }
    }

    internal fun restoreActionFocus() = navigator.enter()

    fun requestPlayPauseFocus() {
        playButton.requestFocus()
    }

    private fun focusForKey(key: Int) {
        when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT ->
                if (live) navigator.enter() else timeBar.requestFocus()

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> requestPlayPauseFocus()

            else -> navigator.enter()
        }
    }

    /** For a key that was pressed while none of the controls had the focus. */
    internal fun onFirstKey(key: Int) {
        focusForKey(key)
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            playButton.performClick()
        }
        deferKeyFocus(key)
    }

    /**
     * Media3 also has a progress-only state whose action row appears after a show animation. Tries
     * again only while the focus is still on the player, without repeating the button's action.
     */
    private fun deferKeyFocus(key: Int) {
        removeCallbacks(focusAgain)
        pendingKey = key
        postOnAnimation(focusAgain)
        postDelayed(focusAgain, 300)
    }

    /** Whether none of the buttons has the focus. */
    internal fun lacksFocus() = !hasFocus() || findFocus() === this

    internal fun navigate(event: KeyEvent): Boolean {
        val handled = navigator.navigate(event, relatedShortcut && !live)
        if (handled && event.action == KeyEvent.ACTION_DOWN && lacksFocus()) {
            deferKeyFocus(event.keyCode)
        }
        return handled
    }

    internal fun setShown(shown: Boolean, vararg ids: Int) {
        val hidFocused = !shown && isShown && ids.any { findViewById<View>(it).hasFocus() }
        for (id in ids) findViewById<View>(id).visibility = if (shown) VISIBLE else GONE
        if (hidFocused) navigator.enter()
    }

    /** A live stream has no length, no place to seek to and one speed. */
    internal fun setLive(live: Boolean) {
        this.live = live
        setShown(live, R.id.button_live_settings)
        setShown(!live, R.id.button_restart, R.id.exo_progress, R.id.exo_time)
        updateSummary()
    }
}
