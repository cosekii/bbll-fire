package com.xx.blbl.ui.settings

import androidx.core.content.edit
import com.xx.blbl.R
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.StartPageEnum
import com.xx.blbl.model.dm.DmScreenArea
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.playback.PlaybackCoordinator
import com.xx.blbl.ui.playback.SubtitleStyle

/** What a choice is called and what is saved for it. */
private typealias Options<T> = List<Pair<String, T>>

private val ON_OFF = listOf("开" to true, "关" to false)
private val ONE_ZERO = listOf("开" to 1, "关" to 0)

private fun numbered(vararg names: String) = names.mapIndexed { value, name -> name to value }

private fun numbers(values: Iterable<Int>) = values.map { "$it" to it }

/** A setting saved under [key]. [saved] also hears whether the value is a new one. */
private fun <T : Any> SettingsFragment.choice(
    title: String,
    key: String,
    default: T,
    options: Options<T>,
    question: String = title,
    tip: Int = 0,
    unit: String = "",
    current: () -> Any = { Look.prefs(requireContext()).all[key] ?: default },
    saved: (T, Boolean) -> Unit = { _, _ -> }
): Setting {
    val prefs = Look.prefs(requireContext())
    val switch = options.map { it.first }.toSet() == setOf("开", "关")

    fun save(value: T, before: Any) {
        prefs.edit {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Float -> putFloat(key, value)
                is Int -> putInt(key, value)
            }
        }
        refresh()
        saved(value, value != before)
    }
    return Setting(title, {
        (options.find { it.second == current() }?.first ?: "${current()}") + unit
    }, switch) {
        val before = current()
        if (switch) {
            save(options.first { it.second != before }.second, before)
            if (tip != 0) UiSupport.toast(requireContext(), getString(tip))
            return@Setting
        }
        TvSettingsDialog(requireContext(), question).choose(
            options.map { it.first },
            options.indexOfFirst { it.second == before }.coerceAtLeast(0),
            if (tip == 0) "方向键选择 · 确认保存 · 返回取消" else getString(tip)
        ) { save(options[it].second, before) }
    }
}

private fun <T : Any> SettingsFragment.choice(
    title: Int,
    key: String,
    default: T,
    options: Options<T>,
    tip: Int = 0,
    saved: (T, Boolean) -> Unit = { _, _ -> }
) = choice(getString(title), key, default, options, tip = tip, saved = saved)

/** What people change most comes first. */
internal fun SettingsFragment.commonSettings() = listOf(
    choice(
        R.string.default_start_page,
        "defaultStartPage",
        1,
        StartPageEnum.entries.sortedBy { it.order }.map { it.showName to it.order }
    ),
    choice(
        R.string.image_quality,
        "imageQualityLevel",
        1,
        numbered(*resources.getStringArray(R.array.image_qualities))
    ) { quality, _ -> applicationState().imageQuality = quality },
    theme(getString(R.string.theme)),
    choice("接收手机投屏", CastReceiver.ENABLED, true, ON_OFF) { _, _ ->
        requireHostActivity().restartCastReceiver()
    },
    castName(),
    phonePage(),
    version(),
    blockedWords(),
    blockedOwners(),
    categoryOrder(),
    choice(
        R.string.fullscreen_app,
        "fullscreenEnable",
        true,
        ON_OFF,
        R.string.fullscreen_app_tip
    ),
    choice(
        R.string.cache_limit,
        "cacheLimit",
        0,
        resources.getStringArray(R.array.cache_limits).zip(listOf(0, 10, 30, 50, 100))
    ),
    cache()
)

private fun SettingsFragment.theme(title: String) =
    choice(title, "theme", 1, numbered(*resources.getStringArray(R.array.themes))) { _, new ->
        requireHostActivity().run {
            goBack()
            selectTab(0)
            if (new) recreate()
        }
    }

internal fun SettingsFragment.playerSettings(): List<Setting> {
    fun switch(
        title: Int,
        key: String,
        tip: Int = 0,
        default: Boolean = false,
        saved: (Boolean) -> Unit = {}
    ) = choice(title, key, default, ON_OFF, tip) { on, _ -> saved(on) }

    fun extra(title: String, key: String) =
        choice(title, key, ExtraSettings.onByDefault(key), ON_OFF)

    return listOf(
        choice(
            getString(R.string.default_video_quality),
            "defaultResolution",
            VideoQuality.Q4K.code,
            listOf(
                VideoQuality.Q720P,
                VideoQuality.Q1080P,
                VideoQuality.Q1080PLUS,
                VideoQuality.Q1080P60,
                VideoQuality.Q4K,
                VideoQuality.HDR,
                VideoQuality.Dolby,
                VideoQuality.Q8K
            ).map { it.showName to it.code },
            // Not always the saved one: without a decoder for 8K it is lower.
            current = { PlaybackCoordinator.defaultResolution(requireContext()) }
        ) { quality, _ ->
            applicationState().qualityNeeds(quality)?.let {
                UiSupport.toast(requireContext(), getString(it))
            }
        },
        choice(
            R.string.default_audio_track,
            "defaultAudioTrack",
            AudioQuality.DolbyAtoms.code,
            listOf(
                AudioQuality.Q192K,
                AudioQuality.Q132K,
                AudioQuality.Q64K,
                AudioQuality.DolbyAtoms,
                AudioQuality.Lossless
            ).map { it.showName to it.code }
        ),
        choice(
            R.string.default_play_speed,
            "defaultPlaySpeed",
            1f,
            listOf(.25f, .5f, .75f, 1f, 1.25f, 1.5f, 2f).map { "$it" to it }
        ),
        choice(
            R.string.after_play,
            "continuationPlayType",
            0,
            ContinuationPlayEnum.entries.map { it.showName to it.order }
        ) { mode, _ -> applicationState().continuationMode = mode },
        switch(R.string.play_finish_exit_player, "exitPlayerAfterPlay"),
        switch(R.string.show_re_ff, "showFfRe"),
        choice(
            R.string.video_codec,
            "videoCodec",
            PlaybackCoordinator.defaultVideoCodec(),
            listOf(VideoCodecEnum.AVC, VideoCodecEnum.HEVC, VideoCodecEnum.AV1)
                .map { it.showName to it.code }
        ),
        choice(R.string.show_subtitle_default, "showSubtitle", 0, ONE_ZERO),
        choice(R.string.subtitle_text_size, "subtitleTextSize", 45, numbers(35..60)),
        choice(
            R.string.subtitle_edge,
            SubtitleStyle.EDGE,
            0,
            listOf("关" to 0, "描边" to 1, "加粗" to 2)
        ),
        switch(R.string.show_debug, "showDebug"),
        switch(R.string.show_video_detail, "showVideoDetail") {
            applicationState().showVideoDetails = it
        },
        switch(R.string.show_bottom_progress_bar, "showBottomProgressBar"),
        switch(R.string.simple_key_press, "simpleKeyPress", R.string.simple_key_press_tip) {
            applicationState().simpleRemoteKeys = it
        },
        choice(
            R.string.give_coin_number,
            "giveCoinNumber",
            2,
            numbers(1..2),
            R.string.give_coin_number_tip
        ),
        switch(R.string.show_next_previous, "showNextPrevious"),
        switch(R.string.show_dm_switch, "showDmSwitch", default = true),
        choice(
            getString(R.string.ff_duration),
            "ffSeekSecond",
            10,
            numbers(10..60 step 5),
            unit = "s"
        ),
        extra("播放时显示时钟", ExtraSettings.CLOCK),
        extra("高能进度条", ExtraSettings.HEAT),
        extra("番剧自动跳过片头片尾", ExtraSettings.SKIP),
        extra("音量均衡", ExtraSettings.LOUDNESS)
    )
}

internal fun SettingsFragment.danmakuSettings() = listOf(
    choice(R.string.dm_switch, "dmSwitch", 1, ONE_ZERO),
    choice(R.string.dm_alpha, "dmAlpha", 1f, (1..10).map { it / 10f }.map { "$it" to it }),
    choice(R.string.dm_text_size, "dmTextSize", 40, numbers(30..55)),
    choice(
        R.string.dm_screen_area,
        "dmScreenArea",
        DmScreenArea.Half.area,
        DmScreenArea.entries.map { it.showName to it.area }
    ),
    choice(R.string.dm_speed, "dmSpeed", 4, numbers(1..9)),
    choice(R.string.dm_allow_top, "dmAllowTop", false, ON_OFF),
    choice(R.string.dm_allow_bottom, "dmAllowBottom", false, ON_OFF),
    choice(
        R.string.dm_filter_weight,
        "dmFilterWeight",
        12,
        numbers(1..10) + ("关" to 12),
        R.string.dm_filter_weight_tip
    ),
    blockedDanmaku(),
    choice(R.string.allow_vip_colorful_dm, "allowVipColorfulDm", false, ON_OFF)
)

/** The theme, which the common group also offers, and what [Look] applies. */
internal fun SettingsFragment.appearanceSettings(): List<Setting> {
    fun look(line: Int, title: String, key: String, vararg names: String, about: String = "") =
        choice(title, key, 0, numbered(*names), question = title + about) { _, new ->
            if (new) recreateAt(line)
        }
    return listOf(
        theme("界面风格"),
        look(
            1,
            "背景通透度",
            Look.BACKGROUND,
            "标准",
            "高",
            "低",
            "关闭",
            about = "（背景取自选中视频的封面）"
        ),
        look(2, "文字粗细", Look.FONT, "中等", "系统默认"),
        look(3, "选中效果", Look.FOCUS, "放大和阴影", "仅放大", "描边"),
        look(4, "强调色", Look.ACCENT, "白色", "粉色", "蓝色", "紫色"),
        look(5, "封面圆角", Look.RADIUS, "标准", "小", "大"),
        look(6, "减少动画", Look.REDUCE_MOTION, "关", "开")
    )
}
