package com.xx.blbl.ui.view.exoplayer

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.view.FocusFinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kuaishou.akdanmaku.DanmakuConfig
import com.xx.blbl.R
import com.xx.blbl.model.common.PlayerSettingModel
import com.xx.blbl.model.dm.DmScreenArea
import com.xx.blbl.model.live.LiveQualityModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.ChapterModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.TvMotion
import com.xx.blbl.platform.focusSettingRow

private const val SLIDE_MS = 180
private val SPEEDS = listOf(.25f, .5f, .75f, 1f, 1.25f, 1.5f, 2f)
private val ALPHAS = listOf(.1f, .2f, .3f, .4f, .5f, .6f, .7f, .8f, .9f, 1f)

private fun onOff(on: Boolean) = if (on) ON else "关"

/** The panel with the player's settings, one page at a time. */
class MyPlayerSettingView(context: Context, attributes: AttributeSet) :
    LinearLayoutCompat(context, attributes) {
    private class Page(val rows: List<PlayerSettingModel>, val choose: (Int) -> Unit) {
        var focus = 1
        var closeOnBack = false
    }

    private val ratios = resources.getStringArray(R.array.screen_ratios).toList()
    private val mainRows = listOf(
        row(R.string.setting, type = RowType.HEADER),
        row(R.string.video_quality, "1080P", R.drawable.icon_video_play_count),
        row(R.string.playSpeed, "1.0x", R.drawable.icon_fast_forward),
        row(R.string.subtitle, "不可用", R.drawable.icon_subtitles),
        row(R.string.video_codec, "—", R.drawable.icon_setting),
        row(R.string.audioTrack, "192kbps", R.drawable.player_icon_setting),
        row(R.string.screen_ratio, ratios[0], R.drawable.icon_screen_ratio),
        row(R.string.dm_setting, icon = R.drawable.icon_dm_enable)
    )
    private val danmakuRows = listOf(
        row(R.string.dm_setting, type = RowType.HEADER),
        row(R.string.dm_switch, type = RowType.SWITCH),
        row(R.string.dm_alpha),
        row(R.string.dm_text_size),
        row(R.string.dm_screen_area),
        row(R.string.dm_speed),
        row(R.string.dm_allow_top, type = RowType.SWITCH),
        row(R.string.dm_allow_bottom, type = RowType.SWITCH)
    )
    private val liveQualityRow =
        row(R.string.video_quality, icon = R.drawable.icon_video_play_count)
    private val sleepRow = row(R.string.sleep_timer, icon = R.drawable.ic_history)
    private val liveRows = listOf(mainRows[0], liveQualityRow, mainRows[6], mainRows[7], sleepRow)

    private val adapter = SettingAdapter({ position -> page.focus = position }) { position ->
        page.focus = position
        page.choose(position)
    }
    private val inflater = LayoutInflater.from(context)
    private val back = inflater.inflate(R.layout.view_back, this, false)
    private val backIcon: ImageView = back.findViewById(R.id.icon_back)
    private val list = inflater.inflate(R.layout.view_recycler_view, this, false) as RecyclerView
    private val parents = ArrayDeque<Page>()

    /** Set while a live room plays: it has its own qualities and no speed, codec or tracks. */
    internal var live: OnVideoSettingChangeListener? = null
    private var page = mainPage()
    private var liveQualities: List<LiveQualityModel>? = null
    private var liveQuality: LiveQualityModel? = null

    lateinit var onPlayerSettingChange: OnPlayerSettingChange
    lateinit var onPlayerSettingInnerChange: OnPlayerSettingInnerChange
    internal var onClose: () -> Unit = {}
    internal var onSleepTimer: (() -> Unit)? = null
    internal var isShowing = false
        private set

    internal var premiumMember = false
    internal var videoQualities: List<VideoQuality>? = null
    internal var videoCodecs: List<VideoCodecEnum>? = null
    internal var audioQualities: List<AudioQuality>? = null
    internal var subtitles: List<SubtitleInfoModel>? = null
        set(value) {
            field = value
            currentSubtitle = currentSubtitle
        }

    var currentVideoQuality: VideoQuality? = null
        internal set(value) {
            field = value
            if (value != null) mainRows.show(1, value.showName)
        }

    var currentSpeed = 1f
        internal set(value) {
            field = value
            mainRows.show(2, "${value}x")
        }

    internal var currentSubtitle = 0
        set(value) {
            field = value
            val subs = subtitles.orEmpty()
            val label = subs.getOrNull(value)?.let { it.lan_doc.orEmpty() } ?: "关闭"
            mainRows.show(3, if (subs.isEmpty()) "不可用" else label)
        }

    internal var currentVideoCodec: VideoCodecEnum? = null
        set(value) {
            field = value
            mainRows.show(4, value?.showName ?: "—")
        }

    internal var currentAudioQuality = AudioQuality.Q192K
        set(value) {
            field = value
            mainRows.show(5, value.showName)
        }

    internal var currentScreenRatio = 0
        set(value) {
            if (value !in ratios.indices) return
            field = value
            mainRows.show(6, ratios[value])
        }

    private val preferences = Look.prefs(context)
    var dmEnable = preferences.getInt("dmSwitch", 1) == 1
        private set
    internal var dmAlpha = preferences.getFloat("dmAlpha", 1f)
        private set
    internal var dmTextSize = preferences.getInt("dmTextSize", 40)
        private set
    internal var dmScreenArea = preferences.getInt("dmScreenArea", 3)
        private set
    internal var dmSpeed = preferences.getInt("dmSpeed", 4)
        private set
    internal var dmAllowTop = preferences.getBoolean("dmAllowTop", false)
        private set
    internal var dmAllowBottom = preferences.getBoolean("dmAllowBottom", false)
        private set

    init {
        orientation = HORIZONTAL
        gravity = Gravity.END
        back.setOnClickListener { onBack() }
        back.background = roundButton(context)
        backIcon.imageTintList = AppCompatResources.getColorStateList(context, R.color.tv_on_dark)
        addView(back)
        list.setBackgroundResource(R.drawable.tv_panel_bg)
        list.itemAnimator = null
        list.clipToPadding = false
        list.setPadding(0, 0, 0, Look.px(18))
        list.nextFocusLeftId = R.id.view_button
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        list.clipToOutline = true
        list.isVerticalScrollBarEnabled = true
        val width = resources.getDimension(R.dimen.tv_panel_width).toInt()
        val margin = Look.px(40)
        val params = LayoutParams(width, LayoutParams.MATCH_PARENT)
        params.setMargins(0, margin, margin, margin)
        addView(list, params)
        describeDanmaku()
        render(page)
    }

    private fun row(title: Int, value: String = "", icon: Int = 0, type: Int = RowType.PAGE) =
        PlayerSettingModel().also {
            it.title = context.getString(title)
            it.showValue = value
            it.icon = icon
            it.type = type
        }

    private fun List<PlayerSettingModel>.show(index: Int, value: String) {
        this[index].showValue = value
        if (page.rows === this) adapter.notifyItemChanged(index)
    }

    private fun describeDanmaku() {
        val area = DmScreenArea.entries.find { it.area == dmScreenArea }?.showName.orEmpty()
        val values = listOf(onOff(dmEnable), "$dmAlpha", "$dmTextSize", area, "$dmSpeed") +
            listOf(onOff(dmAllowTop), onOff(dmAllowBottom))
        values.forEachIndexed { index, value ->
            if (danmakuRows[index + 1].showValue != value) danmakuRows.show(index + 1, value)
        }
    }

    /** The buttons behind the panel would otherwise be next below a short page. */
    override fun focusSearch(focused: View?, direction: Int): View? {
        val downOrRight = direction == View.FOCUS_DOWN || direction == View.FOCUS_RIGHT
        if (focused?.id == R.id.view_button && downOrRight) {
            return list.findViewHolderForAdapterPosition(page.focus)?.itemView ?: back
        }
        return FocusFinder.getInstance().findNextFocus(this, focused, direction)
    }

    /** The clock and long subtitles sit where the panel opens. */
    override fun onVisibilityChanged(changed: View, visibility: Int) {
        super.onVisibilityChanged(changed, visibility)
        if (changed !== this) return
        // A page below this one can have a subtitle of its own.
        val page = rootView.findViewById<View>(R.id.text_clock)?.parent as? View ?: return
        for (id in intArrayOf(R.id.text_clock, R.id.text_subtitle)) {
            page.findViewById<View>(id)?.alpha = if (visibility == VISIBLE) 0f else 1f
        }
    }

    fun setLiveQualities(qualities: List<LiveQualityModel>?, playing: Int) {
        liveQualities = qualities
        liveQuality = qualities?.lastOrNull { it.qn == playing }
        liveQualityRow.showValue = liveQuality?.desc.orEmpty()
    }

    private fun mainPage() = if (live == null) {
        Page(mainRows) {
            when (it) {
                1 -> showVideoQualityMenu()
                2 -> showPlaybackSpeed()
                3 -> showSubtitles()
                4 -> showVideoCodec()
                5 -> showAudioQuality()
                6 -> showScreenRatio()
                7 -> showDanmaku()
            }
        }
    } else {
        Page(liveRows) {
            when (it) {
                1 -> showLiveQuality()
                2 -> showScreenRatio()
                3 -> showDanmaku()
                4 -> onSleepTimer?.invoke()
            }
        }
    }

    private fun render(next: Page) {
        page = next
        val closing = parents.isEmpty() || next.closeOnBack
        backIcon.setImageResource(if (closing) R.drawable.icon_close else R.drawable.icon_back)
        adapter.rows = next.rows
        if (isShowing) focusSettingRow(list, next.focus)
    }

    private fun open(next: Page) {
        parents.addLast(page)
        render(next)
    }

    /** Opens a page with [values]; [choose] gets the place of the chosen one and itself. */
    private fun <T> choices(
        title: Int,
        values: List<T>?,
        selected: T?,
        label: (T) -> String,
        closeOnBack: Boolean = false,
        choose: (Int, T) -> Unit
    ) {
        if (values.isNullOrEmpty()) {
            Toasts.makeText(context, "当前视频没有可选项目", Toast.LENGTH_SHORT).show()
            return
        }
        val limited = title == R.string.video_quality && premiumMember &&
            preferences.getInt("defaultResolution", 120) == 80
        val tip = if (limited) context.getString(R.string.more_quality_tip) else ""
        val rows = values.map { value ->
            PlayerSettingModel().also {
                it.title = label(value)
                it.type = RowType.CHOICE
                it.check = value == selected
            }
        }
        val next = Page(listOf(row(title, tip, type = RowType.HEADER)) + rows) {
            // The next video may have emptied the list since the page opened.
            values.getOrNull(it - 1)?.let { value ->
                choose(it - 1, value)
                goBack(false)
            }
        }
        next.focus = maxOf(1, values.indexOf(selected) + 1)
        next.closeOnBack = closeOnBack
        open(next)
    }

    private fun goBack(closePanel: Boolean) =
        if (closePanel || parents.isEmpty()) showHide(false) else render(parents.removeLast())

    internal fun showLiveQuality(closeOnBack: Boolean = false) = choices(
        R.string.video_quality,
        liveQualities,
        liveQuality,
        { it.desc.orEmpty() },
        closeOnBack
    ) { _, it ->
        live?.onLiveQualityChange(it.qn)
    }

    internal fun sleepStatus(value: String) = liveRows.show(4, value)

    internal fun focusSleep() {
        page.focus = 4
        focusSettingRow(list, 4)
    }

    fun showVideoQualityMenu() =
        choices(R.string.video_quality, videoQualities, currentVideoQuality, VideoQuality::showName)
        { index, quality ->
            currentVideoQuality = quality
            onPlayerSettingChange.onVideoQualityChange(index)
        }

    internal fun showPlaybackSpeed() =
        choices(R.string.playSpeed, SPEEDS, currentSpeed, { "${it}x" }) { _, speed ->
            onPlayerSettingInnerChange.onPlaybackSpeedChange(speed)
        }

    internal fun showSubtitles(closeOnBack: Boolean = false) = choices(
        R.string.subtitle,
        subtitles,
        subtitles?.getOrNull(currentSubtitle),
        { it.lan_doc.orEmpty() },
        closeOnBack
    ) { index, _ ->
        currentSubtitle = index
        onPlayerSettingChange.onSubtitleChange(index)
    }

    internal fun showChapters(
        chapters: List<ChapterModel>,
        current: ChapterModel?,
        closeOnBack: Boolean = false
    ) = choices(
        R.string.chapters,
        chapters,
        current,
        { "${DisplayFormat.time(it.from)}  ${it.content.orEmpty()}" },
        closeOnBack
    ) { _, chapter ->
        // The panel closes instead of going back to its first page.
        parents.clear()
        onPlayerSettingInnerChange.onChapterChange(chapter)
    }

    /** The page shows another codec once it plays. */
    private fun showVideoCodec() =
        choices(R.string.video_codec, videoCodecs, currentVideoCodec, VideoCodecEnum::showName)
        { index, _ -> onPlayerSettingChange.onVideoCodecChange(index) }

    private fun showAudioQuality() = choices(
        R.string.audioTrack,
        audioQualities,
        currentAudioQuality,
        AudioQuality::showName
    ) { index, _ ->
        audioQualities?.getOrNull(index)?.let { currentAudioQuality = it }
        onPlayerSettingChange.onAudioChange(index)
    }

    private fun showScreenRatio() =
        choices(R.string.screen_ratio, ratios, ratios[currentScreenRatio], { it }) { index, _ ->
            onPlayerSettingInnerChange.onAspectRatioChange(index)
        }

    private fun showDanmaku() = open(
        Page(danmakuRows) {
            when (it) {
                1 -> dmEnableClick()
                2 -> chooseAlpha()
                3 -> chooseTextSize()
                4 -> chooseArea()
                5 -> chooseDanmakuSpeed()
                6 -> allowTop()
                7 -> allowBottom()
            }
        }
    )

    fun dmEnableClick() {
        dmEnable = !dmEnable
        danmakuChanged({}) { putInt("dmSwitch", if (dmEnable) 1 else 0) }
    }

    private fun chooseAlpha() =
        choices(R.string.dm_alpha, ALPHAS, dmAlpha, Float::toString) { _, alpha ->
            dmAlpha = alpha
            danmakuChanged(DanmakuConfig::updateRender) { putFloat("dmAlpha", alpha) }
        }

    private fun chooseTextSize() =
        choices(R.string.dm_text_size, (30..55).toList(), dmTextSize, Int::toString) { _, size ->
            dmTextSize = size
            danmakuChanged(DanmakuConfig::updateMeasure) { putInt("dmTextSize", size) }
        }

    private fun chooseArea() = choices(
        R.string.dm_screen_area,
        DmScreenArea.entries,
        DmScreenArea.entries.find { it.area == dmScreenArea },
        DmScreenArea::showName
    ) { _, chosen ->
        dmScreenArea = chosen.area
        danmakuChanged(DanmakuConfig::updateLayout) { putInt("dmScreenArea", chosen.area) }
    }

    private fun chooseDanmakuSpeed() =
        choices(R.string.dm_speed, (1..9).toList(), dmSpeed, Int::toString) { _, speed ->
            dmSpeed = speed
            danmakuChanged(DanmakuConfig::updateLayout) { putInt("dmSpeed", speed) }
        }

    private fun allowTop() {
        dmAllowTop = !dmAllowTop
        danmakuChanged(DanmakuConfig::updateFilter) { putBoolean("dmAllowTop", dmAllowTop) }
    }

    private fun allowBottom() {
        dmAllowBottom = !dmAllowBottom
        danmakuChanged(DanmakuConfig::updateFilter) { putBoolean("dmAllowBottom", dmAllowBottom) }
    }

    private fun danmakuChanged(
        update: DanmakuConfig.() -> Unit,
        save: SharedPreferences.Editor.() -> Unit
    ) {
        describeDanmaku()
        onPlayerSettingInnerChange.onDanmakuChange(update)
        preferences.edit { save() }
    }

    internal fun onBack() = goBack(page.closeOnBack)

    internal fun showHide(show: Boolean) {
        // Also drops the end action of a slide that is still running.
        animate().cancel()
        val travel =
            resources.getDimension(R.dimen.tv_panel_width) + resources.getDimension(R.dimen.px150)
        val reopen = show && isShowing
        isShowing = show
        if (show) {
            if (!isVisible) {
                translationX = travel
                alpha = 0f
            }
            descendantFocusability = FOCUS_AFTER_DESCENDANTS
            isVisible = true
            render(if (reopen) page else mainPage().also { parents.clear() })
        } else {
            clearFocus()
            descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        }
        animate().setDuration(TvMotion.duration(SLIDE_MS))
            .translationX(if (show) 0f else travel)
            .alpha(if (show) 1f else 0f)
            .withEndAction(::settle)
    }

    private fun settle() {
        if (isShowing) {
            if (!hasFocus()) RecyclerFocus.request(list, page.focus)
        } else {
            isVisible = false
            parents.clear()
            onClose()
        }
    }

    companion object {
        /** A close button on the picture: panel material, since clear glass vanishes on white. */
        fun roundButton(context: Context): Drawable = StateListDrawable().apply {
            val d = { id: Int -> ContextCompat.getDrawable(context, id) }
            addState(intArrayOf(android.R.attr.state_focused), d(R.drawable.tv_player_button))
            addState(intArrayOf(), d(R.drawable.tv_panel_bg))
        }
    }
}
