package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent
import android.view.KeyEvent.KEYCODE_BACK
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.kuaishou.akdanmaku.DanmakuConfig
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveQualityModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.ChapterModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions

/** The settings panel of the player view. */
class SettingsPanelTest : PlayerViewTest() {
    private fun open() {
        view.showHideSettingView(true)
        idle(400)
    }

    private fun titles(vararg ids: Int) = ids.map(::text)

    private fun config(): DanmakuConfig {
        view.initDmPlayer()
        return calls(engines().last(), "updateConfig").last().single() as DanmakuConfig
    }

    @Test
    fun opensOnTheFirstRowAndCloses() {
        play()
        open()
        assertTrue(settings.isShown && settings.hasFocus())
        assertEquals(text(R.string.setting), rows()[0])
        assertEquals(
            titles(
                R.string.video_quality,
                R.string.playSpeed,
                R.string.subtitle,
                R.string.video_codec,
                R.string.audioTrack,
                R.string.screen_ratio,
                R.string.dm_setting
            ),
            rows().drop(1).map { it.substringBefore(' ') }
        )
        settings.getChildAt(0).performClick()
        idle(400)
        assertFalse(settings.isShown)
        assertFalse(settings.hasFocus())
    }

    @Test
    fun closeAndBackIconButtonHasAnAccessibilityNameForItsState() {
        open()
        val button = settings.findViewById<View>(R.id.view_button)
        assertEquals(text(R.string.close), button.contentDescription?.toString())
        choose(7)
        assertEquals("返回", button.contentDescription?.toString())
        settings.onBack()
        idle(400)
        assertEquals(text(R.string.close), button.contentDescription?.toString())
    }

    @Test
    fun showingAnOpenPanelAgainKeepsItsSubpage() {
        play()
        open()
        choose(7)
        assertEquals(text(R.string.dm_setting), rows()[0])
        view.showHideSettingView(true)
        idle(400)
        assertTrue(settings.isShowing)
        assertEquals(text(R.string.dm_setting), rows()[0])
        settings.onBack()
        idle(400)
        assertEquals(text(R.string.setting), rows()[0])
    }

    @Test
    fun longChoicesOpenCenteredOnTheChosenRowWithAScrollbar() {
        play()
        open()
        choose(7)
        choose(3)
        idle(400)
        assertEquals(text(R.string.dm_text_size), rows()[0])
        assertEquals("40*", rows()[11])
        assertTrue("settings list shows a scrollbar", list.isVerticalScrollBarEnabled)
        val chosen = checkNotNull(list.findViewHolderForAdapterPosition(11)).itemView
        val cell = checkNotNull(chosen.findViewById<View>(R.id.click_view))
        assertTrue("the chosen value has the focus", cell.isFocused)
        val shown = list.children.map { list.getChildAdapterPosition(it) }
            .filter { it != RecyclerView.NO_POSITION }
        assertTrue("rows above 40 are shown: $shown", shown.any { it in 1 until 11 })
        assertTrue("rows below 40 are shown: $shown", shown.any { it > 11 })
        settings.onBack()
        idle(400)
        assertEquals(text(R.string.dm_setting), rows()[0])
        assertTrue(list.findViewHolderForAdapterPosition(0) != null)
    }

    @Test
    fun closingAfterTheControlsHidShowsThemAndFocusesTheOpener() {
        play()
        press(KeyEvent.KEYCODE_DPAD_UP)
        idle(500)
        assertTrue(controls.isShown)
        val opener = find<View>(R.id.exo_settings)
        assertTrue(opener.requestFocus())
        opener.performClick()
        idle(400)
        assertTrue(settings.isShown)
        idle(8000)
        assertFalse("controls auto-hide while the settings stay open", controls.isShown)
        assertTrue(settings.isShown)
        press(KEYCODE_BACK)
        idle(400)
        assertFalse(settings.isShown)
        assertTrue("controls come back when the settings close", controls.isShown)
        assertEquals(R.id.exo_settings, focusedId())
    }

    @Test
    fun closingWhatTheMenuKeyOpenedLeavesThePictureClear() {
        play()
        view.hideController()
        idle(1000)
        assertFalse(controls.isShown)
        press(KeyEvent.KEYCODE_MENU)
        idle(400)
        assertTrue(settings.isShown)
        press(KEYCODE_BACK)
        idle(400)
        assertFalse(settings.isShown)
        assertFalse("the controls were not there before", controls.isShown)
        assertTrue(view.isFocused)
    }

    @Test
    fun hidesWhatWouldCoverIt() {
        val covers = listOf(R.id.text_clock, R.id.text_subtitle).map { id ->
            View(view.context).also {
                it.id = id
                (view.parent as ViewGroup).addView(it)
            }
        }
        play()
        open()
        assertEquals(listOf(0f, 0f), covers.map { it.alpha })
        view.showHideSettingView(false)
        idle(400)
        assertEquals(listOf(1f, 1f), covers.map { it.alpha })
    }

    /** The buttons of the player lie behind a short page. */
    @Test
    fun keepsTheFocus() {
        play()
        view.setQualities(listOf(VideoQuality.Q1080P, VideoQuality.Q720P))
        view.showController()
        open()
        val directions =
            listOf(View.FOCUS_UP, View.FOCUS_DOWN, View.FOCUS_LEFT, View.FOCUS_RIGHT)

        fun check(page: String) {
            for (row in list.children.filter { it.hasFocusable() } + settings.getChildAt(0)) {
                assertTrue(row.requestFocus())
                for (direction in directions) {
                    val next = checkNotNull(view.findFocus()).focusSearch(direction)
                        ?: continue
                    assertTrue(
                        "$page: $direction goes to $next",
                        generateSequence(next.parent) { it.parent }.any { it == settings }
                    )
                }
            }
        }
        check("main")
        for (position in listOf(1, 2, 6, 7)) {
            choose(position)
            check("page $position")
            settings.onBack()
        }
    }

    @Test
    fun showsWhatIsPlaying() {
        view.selectQuality(VideoQuality.Q1080P)
        view.selectVideoCodec(VideoCodecEnum.HEVC)
        view.selectAudio(AudioQuality.Q64K)
        view.setPlaySpeed(1.5f)
        val values = rows()
        assertEquals("${text(R.string.video_quality)} ${VideoQuality.Q1080P.showName}", values[1])
        assertEquals("${text(R.string.playSpeed)} 1.5x", values[2])
        assertEquals("${text(R.string.subtitle)} 不可用", values[3])
        assertEquals("${text(R.string.video_codec)} ${VideoCodecEnum.HEVC.showName}", values[4])
        assertEquals("${text(R.string.audioTrack)} ${AudioQuality.Q64K.showName}", values[5])
        view.selectVideoCodec(null)
        assertEquals("${text(R.string.video_codec)} —", rows()[4])
    }

    /** The next video empties the list of the page, or brings other sounds. */
    @Test
    fun outlivesTheVideoItWasOpenedFor() {
        play()
        val qualities = arrayListOf(VideoQuality.Q1080P, VideoQuality.Q720P)
        view.setQualities(qualities)
        open()
        choose(1)
        qualities.clear()
        choose(2)
        verifyNoInteractions(panel)
        assertTrue(settings.isShown)
        settings.onBack()
        view.setAudiosSelect(listOf(AudioQuality.Q192K, AudioQuality.Q64K))
        choose(5)
        view.setAudiosSelect(listOf(AudioQuality.Q64K, AudioQuality.Q132K))
        choose(2)
        verify(panel).onAudioChange(1)
        assertTrue(rows()[5].endsWith(AudioQuality.Q132K.showName))
    }

    @Test
    fun choosesQualityCodecAndSound() {
        view.setQualities(listOf(VideoQuality.Q1080P, VideoQuality.Q720P))
        view.selectQuality(VideoQuality.Q1080P)
        view.setVideoCodec(listOf(VideoCodecEnum.AVC, VideoCodecEnum.HEVC))
        view.selectVideoCodec(VideoCodecEnum.AVC)
        view.setAudiosSelect(listOf(AudioQuality.Q192K, AudioQuality.Q64K))
        open()
        choose(1)
        assertEquals(
            listOf(
                text(R.string.video_quality),
                VideoQuality.Q1080P.showName + "*",
                VideoQuality.Q720P.showName
            ),
            rows()
        )
        choose(2)
        verify(panel).onVideoQualityChange(1)
        assertEquals("${text(R.string.video_quality)} ${VideoQuality.Q720P.showName}", rows()[1])
        choose(4)
        assertEquals(VideoCodecEnum.AVC.showName + "*", rows()[1])
        choose(2)
        verify(panel).onVideoCodecChange(1)
        // The page shows a codec when it plays.
        assertTrue(rows()[4].endsWith(VideoCodecEnum.AVC.showName))
        choose(5)
        assertEquals(AudioQuality.Q192K.showName + "*", rows()[1])
        choose(2)
        verify(panel).onAudioChange(1)
        assertTrue(rows()[5].endsWith(AudioQuality.Q64K.showName))
    }

    @Test
    fun saysSoWhenThereIsNothingToChoose() {
        open()
        choose(1)
        assertEquals("当前视频没有可选项目", lastToast())
        assertEquals(text(R.string.setting), rows()[0])
        view.setQualities(emptyList())
        choose(1)
        verifyNoInteractions(panel)
    }

    @Test
    fun tellsMembersAboutHigherQualities() {
        preferences.edit().putInt("defaultResolution", 80).commit()
        view.setQualities(listOf(VideoQuality.Q1080P))
        settings.showVideoQualityMenu()
        assertEquals(text(R.string.video_quality), rows()[0])
        view.dismissSettingsOnBack()
        view.setPremiumMember(true)
        settings.showVideoQualityMenu()
        assertEquals(
            "${text(R.string.video_quality)} ${text(R.string.more_quality_tip)}",
            rows()[0]
        )
    }

    @Test
    fun jumpsToAChapter() {
        play(300_000)
        assertFalse(find<View>(R.id.button_chapters).isVisible)
        val chapters = listOf(0 to "开场", 61 to "正片", 400 to "片尾").map { (from, name) ->
            json<ChapterModel>("""{"from":$from,"content":"$name"}""")
        }
        view.setChapters(chapters)
        view.showController()
        idle(600)
        find<View>(R.id.button_chapters).performClick()
        idle(400)
        assertEquals(
            listOf(text(R.string.chapters), "00:00  开场", "01:01  正片*", "06:40  片尾"),
            rows()
        )
        assertTrue("the one that plays", list.getChildAt(2).hasFocus())
        choose(3)
        idle(400)
        assertEquals(400_000, fake.position)
        assertFalse(settings.isShown)
        view.setChapters(emptyList())
        assertFalse(find<View>(R.id.button_chapters).isVisible)
    }

    @Test
    fun choosesSubtitles() {
        val subtitles = listOf("中文", "English").map {
            json<SubtitleInfoModel>("""{"lan_doc":"$it"}""")
        }
        view.setSubtitles(subtitles)
        assertTrue(rows()[3].endsWith("中文"))
        view.selectSubtitle(-1)
        assertTrue(rows()[3].endsWith("关闭"))
        find<View>(R.id.button_subtitle).performClick()
        idle(400)
        assertEquals(listOf(text(R.string.subtitle), "中文", "English"), rows())
        choose(2)
        verify(panel).onSubtitleChange(1)
        assertTrue(rows()[3].endsWith("English"))
        choose(3)
        assertEquals("English*", rows()[2])
    }

    @Test
    fun changesSpeedAndPictureShape() {
        play()
        open()
        choose(2)
        assertEquals("1.0x*", rows()[4])
        choose(6)
        assertEquals(1.5f, fake.player.playbackParameters.speed)
        assertTrue(rows()[2].endsWith("1.5x"))
        val shapes = app.resources.getStringArray(R.array.screen_ratios)
        choose(6)
        assertEquals(shapes[0] + "*", rows()[1])
        choose(shapes.size)
        assertTrue(rows()[6].endsWith(shapes.last()))
        view.setResizeMode(99)
        assertTrue(rows()[6].endsWith(shapes.last()))
    }

    @Test
    fun danmakuSettingsAreSavedAndUsed() {
        open()
        choose(7)
        assertEquals(text(R.string.dm_setting), rows()[0])
        assertEquals(
            listOf("开", "1.0", "40", "1/2", "4", "关", "关"),
            rows().drop(1).map { it.substringAfterLast(' ') }
        )
        choose(2)
        choose(5)
        assertEquals(.5f, preferences.getFloat("dmAlpha", 0f))
        choose(3)
        assertEquals("40*", rows()[11])
        choose(1)
        assertEquals(30, preferences.getInt("dmTextSize", 0))
        choose(4)
        choose(1)
        assertEquals(-1, preferences.getInt("dmScreenArea", 0))
        choose(5)
        choose(9)
        assertEquals(9, preferences.getInt("dmSpeed", 0))
        choose(6)
        choose(7)
        assertTrue(preferences.getBoolean("dmAllowTop", false))
        assertTrue(preferences.getBoolean("dmAllowBottom", false))
        val texts = rows().drop(1).map { it.substringAfterLast(' ') }
        assertEquals(listOf("开", "0.5", "30", "1/8", "9", "开", "开"), texts)
        val config = config()
        assertEquals(.5f, config.alpha)
        assertEquals(.55f, config.textSizeScale)
        assertEquals(.125f, config.screenPart)
        assertEquals(1200L, config.durationMs)
        assertEquals(1200L, config.rollingDurationMs)
        choose(1)
        assertEquals(0, preferences.getInt("dmSwitch", 1))
        assertTrue(rows()[1].endsWith("关"))
        choose(7)
        assertFalse(preferences.getBoolean("dmAllowBottom", true))
    }

    @Test
    fun backGoesUpOnePage() {
        open()
        choose(7)
        settings.requestFocus()
        choose(5)
        press(KEYCODE_BACK)
        idle()
        assertEquals(text(R.string.dm_setting), rows()[0])
        press(KEYCODE_BACK)
        idle()
        assertEquals(text(R.string.setting), rows()[0])
        press(KEYCODE_BACK)
        idle(400)
        assertFalse(settings.isShown)
    }

    @Test
    fun aLiveRoomHasItsOwnSettings() {
        view.showHideLiveSettingButton(true)
        settings.setLiveQualities(
            json<List<LiveQualityModel>>(
                """[{"qn":10000,"desc":"原画"},{"qn":250,"desc":"超清"}]"""
            ),
            10000
        )
        open()
        assertEquals(
            listOf(
                text(R.string.setting),
                "${text(R.string.video_quality)} 原画",
                "${text(R.string.screen_ratio)} " +
                    app.resources.getStringArray(R.array.screen_ratios)[0],
                text(R.string.dm_setting),
                text(R.string.sleep_timer)
            ),
            rows()
        )
        choose(1)
        assertEquals(listOf(text(R.string.video_quality), "原画*", "超清"), rows())
        choose(2)
        verify(buttons).onLiveQualityChange(250)
        choose(2)
        assertEquals(text(R.string.screen_ratio), rows()[0])
        press(KEYCODE_BACK)
        choose(3)
        assertEquals(text(R.string.dm_setting), rows()[0])
        view.showHideSettingView(false)
        idle(400)
        // Round 2 item 3: open the live settings main page instead of only qualities, because
        // without a MENU key screen ratio and danmaku settings were unreachable from here.
        find<View>(R.id.button_live_settings).performClick()
        idle(400)
        assertEquals(text(R.string.setting), rows()[0])
        assertEquals(5, rows().size)
        settings.setLiveQualities(null, 0)
        view.showHideLiveSettingButton(false)
        view.showHideSettingView(false)
        open()
        assertEquals(8, rows().size)
    }
}
