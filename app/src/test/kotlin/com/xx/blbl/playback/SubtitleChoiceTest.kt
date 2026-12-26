package com.xx.blbl.playback

import com.xx.blbl.model.subtitle.SubtitleInfoModel
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleChoiceTest {
    private val languages = listOf("zh-CN", "en-US").map { SubtitleInfoModel().apply { lan = it } }

    private fun chosen(language: String?, onByDefault: Boolean) =
        PlaybackCoordinator.subtitleIndex(languages, language, onByDefault)

    @Test
    fun keepsTheChosenLanguage() {
        assertEquals(1, chosen("en-US", false))
        assertEquals("the viewer turned them off", 2, chosen("", true))
    }

    @Test
    fun followsTheSettingWithoutTheChosenLanguage() {
        assertEquals(0, chosen(null, true))
        assertEquals(2, chosen(null, false))
        assertEquals(0, chosen("ja", true))
        assertEquals(2, chosen("ja", false))
    }
}
