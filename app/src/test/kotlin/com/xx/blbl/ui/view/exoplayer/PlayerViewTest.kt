package com.xx.blbl.ui.view.exoplayer

import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.media3.common.FlagSet
import androidx.media3.common.Player
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.kuaishou.akdanmaku.ui.DanmakuPlayer
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import com.xx.blbl.playback.FakePlayer
import java.time.Duration
import java.util.concurrent.Semaphore
import org.junit.After
import org.junit.Before
import org.mockito.MockedConstruction
import org.mockito.Mockito.RETURNS_DEEP_STUBS
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.withSettings
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real player view on a 1080p screen, with a fake player and fake comment engines. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
abstract class PlayerViewTest : AppTest() {
    private val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
    private lateinit var engines: MockedConstruction<DanmakuPlayer>
    protected lateinit var view: MyPlayerView
    protected val fake = FakePlayer()
    protected val buttons: OnVideoSettingChangeListener =
        mock(OnVideoSettingChangeListener::class.java)
    protected val panel: OnPlayerSettingChange = mock(OnPlayerSettingChange::class.java)

    @Before
    fun openView() {
        engines = mockConstruction(
            DanmakuPlayer::class.java,
            withSettings().defaultAnswer(RETURNS_DEEP_STUBS)
        ) { engine, _ ->
            DanmakuPlayer::class.java.getDeclaredField("drawSemaphore")
                .apply { isAccessible = true }.set(engine, Semaphore(0))
        }
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        controller.get().setTheme(R.style.Theme_Blbl_NoActionBar)
        controller.setup()
        view = createView()
    }

    @After
    fun closeView() {
        try {
            view.destroy()
        } finally {
            engines.use { controller.destroy() }
        }
    }

    protected fun createView(): MyPlayerView {
        val created = controller.get().layoutInflater.inflate(R.layout.fragment_video_player, null)
            .findViewById<MyPlayerView>(R.id.playerView)
        (created.parent as ViewGroup).removeView(created)
        controller.get().setContentView(FrameLayout(controller.get()).apply { addView(created) })
        created.setOnVideoSettingChangeListener(buttons)
        created.setOnPlayerSettingChange(panel)
        idle()
        return created
    }

    /** Shows a video that plays from [position]. */
    protected fun play(position: Long = 60_000) {
        fake.items = 1
        fake.position = position
        fake.playWhenReady = true
        view.player = fake.player
        fake.ready()
        changed()
        view.requestFocus()
        idle()
    }

    /** Tells the controls that something about the player changed. */
    protected fun changed() =
        fake.each { onEvents(fake.player, Player.Events(FlagSet.Builder().build())) }

    protected fun engines(): List<DanmakuPlayer> = engines.constructed()

    protected fun idle(milliseconds: Long = 0) =
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))

    protected fun down(key: Int, repeat: Int = 0) =
        view.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, repeat))

    protected fun up(key: Int) = view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))

    protected fun press(vararg keys: Int) = keys.forEach {
        down(it)
        up(it)
        idle()
    }

    /** Media3 has controls of its own, never shown, with the same ids. */
    protected fun <T : View> find(id: Int): T = controls.findViewById(id) ?: view.findViewById(id)

    protected fun shows(id: Int) = find<View>(id).isShown

    protected fun textOf(id: Int) = find<TextView>(id).text.toString()

    protected fun focusedId() = view.findFocus()?.id

    /** Picture resource of an image button. */
    protected fun picture(id: Int) =
        shadowOf(find<android.widget.ImageView>(id).drawable).createdFromResId

    protected val controls: View
        get() = view.children.first { it is MyPlayerControlView }
    protected val settings: MyPlayerSettingView get() = view.settings()

    protected val list: RecyclerView
        get() = settings.children.filterIsInstance<RecyclerView>().single()

    /** Rows of the open settings page as "title value", the chosen one with a star. */
    protected fun rows(): List<String> {
        val adapter = checkNotNull(list.adapter)
        return (0 until adapter.itemCount).map { position ->
            val holder = adapter.createViewHolder(list, adapter.getItemViewType(position))
            adapter.bindViewHolder(holder, position)
            val head = adapter.getItemViewType(position) == 1
            val row = holder.itemView
            val title = row.findViewById<TextView>(
                if (head) R.id.textView else R.id.text_view_primary
            )
            val value = row.findViewById<TextView>(
                if (head) R.id.subTextView else R.id.text_view_sub
            )
            val chosen = !head && row.findViewById<View>(R.id.icon_check).visibility == View.VISIBLE
            "${title.text} ${value.text}".trim() + if (chosen) "*" else ""
        }
    }

    protected fun choose(position: Int) {
        idle(400)
        list.scrollToPosition(position)
        idle()
        checkNotNull(list.findViewHolderForAdapterPosition(position)).itemView
            .findViewById<View>(R.id.click_view).performClick()
        idle(400)
    }
}
