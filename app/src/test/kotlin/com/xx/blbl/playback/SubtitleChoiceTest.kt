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
    fun keepsOneOfTheChosenPair() {
        assertEquals(1, chosen("en-US+ja", false))
        assertEquals(1, chosen("ja+en-US", false))
        assertEquals(2, chosen("ko+ja", false))
    }

    @Test
    fun pairsChineseWithTheOthers() {
        fun pairs(vararg languages: String) = PlaybackCoordinator
            .withPairs(
                languages.map {
                    SubtitleInfoModel().apply {
                        lan = it
                        lan_doc = it.uppercase()
                    }
                }
            )
            .drop(languages.size).map { it.lan to it.lan_doc }
        assertEquals(
            listOf("ai-zh+en" to "AI-ZH + EN", "ai-zh+ja" to "AI-ZH + JA"),
            pairs("en", "ai-zh", "zh-Hant", "ja")
        )
        assertEquals("without Chinese", listOf("en+ja" to "EN + JA"), pairs("en", "ja"))
        assertEquals(emptyList<Any>(), pairs("zh-Hans", "zh-Hant"))
        assertEquals(emptyList<Any>(), pairs("en"))
    }

    @Test
    fun followsTheSettingWithoutTheChosenLanguage() {
        assertEquals(0, chosen(null, true))
        assertEquals(2, chosen(null, false))
        assertEquals(0, chosen("ja", true))
        assertEquals(2, chosen("ja", false))
    }
}
