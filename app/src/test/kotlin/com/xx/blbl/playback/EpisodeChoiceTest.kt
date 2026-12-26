package com.xx.blbl.playback

import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class EpisodeChoiceTest : PlaybackTest() {
    private val parts: List<VideoPvModel> = json("""[{"cid":11},{"cid":12},{"cid":13}]""")

    private fun collection(vararg sections: String): UgcSeriesModel =
        json("""{"title":"collection","sections":${sections.toList()}}""")

    private fun section(title: String, vararg ids: Long) =
        """{"title":"$title","episodes":${ids.map { entry(it) }}}"""

    private fun entry(id: Long) = """{"aid":$id,"bvid":"BV$id","cid":${id}1,"title":"entry $id"}"""

    private fun continuation(mode: ContinuationPlayEnum) {
        state.settings.continuationMode = mode.order
    }

    @Test
    fun offersPartsBeforeTheCollection() {
        state.video = video()
        assertTrue(state.episodeChoices().isEmpty())
        state.collection = collection(section("a", 1, 2), """{"title":"empty"}""", section("b", 3))
        assertEquals(3, state.episodeChoices().size)
        state.parts = parts
        assertSame(parts, state.episodeChoices())
        assertEquals(listOf("parts", "a", "b"), state.episodeGroups("parts").keys.toList())
    }

    @Test
    fun namesTheGroups() {
        state.collection = collection(section("a", 1), section("a", 2), section("", 3))
        assertEquals(listOf("a", "a ", "collection"), state.episodeGroups("parts").keys.toList())
        state.collection = collection(section("only", 1))
        assertEquals(listOf("collection"), state.episodeGroups("parts").keys.toList())
        state.collection = json("{}")
        assertTrue(state.episodeGroups("parts").isEmpty())
        state.parts = parts
        assertEquals(listOf("parts"), state.episodeGroups("parts").keys.toList())
    }

    @Test
    fun offersTheEpisodesOfASeries() {
        state.kind = MediaKind.SERIES
        assertTrue(state.episodeChoices().isEmpty())
        state.seriesEpisodes = json<List<EpisodeModel>>("""[{"cid":1},{"cid":2}]""")
        state.collection = collection(section("a", 1))
        assertEquals(listOf("parts"), state.episodeGroups("parts").keys.toList())
        state.kind = MediaKind.LIVE
        assertTrue(state.episodeChoices().isEmpty())
        assertNull(state.adjacentEpisode(1))
    }

    @Test
    fun findsTheCurrentEntry() {
        assertEquals(-1, state.currentEpisodeIndex(parts))
        state.video = video(2, 12)
        assertEquals(1, state.currentEpisodeIndex(parts))
        val episodes = json<List<EpisodeModel>>("""[{"cid":1},{"cid":12}]""")
        assertEquals(1, state.currentEpisodeIndex(episodes))
        state.collection = collection(section("a", 1, 2))
        val entries = state.collectionEpisodes()
        assertEquals("the whole video, not one part", 1, state.currentEpisodeIndex(entries))
        state.video = json("""{"bvid":"BV2"}""")
        assertEquals(1, state.currentEpisodeIndex(entries))
        state.video = video(9, 99)
        assertEquals(-1, state.currentEpisodeIndex(entries))
        state.video = json("{}")
        assertEquals(-1, state.currentEpisodeIndex(entries))
    }

    @Test
    fun stepsThroughPartsThenTheCollection() {
        state.parts = parts
        state.collection = collection(section("a", 1, 2))
        state.video = video(1, 12)
        assertSame(parts[2], state.adjacentEpisode(1))
        assertSame(parts[0], state.adjacentEpisode(-1))
        state.video = video(1, 13)
        assertSame(state.collectionEpisodes()[1], state.adjacentEpisode(1))
        state.video = video(2, 13)
        assertNull(state.adjacentEpisode(1))
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json<List<EpisodeModel>>("""[{"cid":13},{"cid":14}]""")
        assertSame(state.seriesEpisodes?.get(1), state.adjacentEpisode(1))
    }

    @Test
    fun playsAPart() {
        state.playEpisode(parts[1])
        state.video = video()
        state.playEpisode(null)
        verify(page, never()).stopVideo()
        state.playEpisode(parts[1])
        verify(page).stopVideo()
        verify(page).updateEpisodeHeader()
        assertEquals(12L, playing.cid)
        assertEquals(1, asked("getVideoPlayInfoWbi").size)
    }

    @Test
    fun playsAnEpisode() {
        state.video = json("""{"epid":1}""")
        state.playEpisode(json<EpisodeModel>("""{"id":2,"aid":20,"bvid":"BV2","cid":200}"""))
        val request = asked("getVideoPlayPgcInfo").single()
        assertEquals(listOf<Any?>(20L, "BV2", 2L, 200L), request.take(4))
    }

    @Test
    fun playsAVideoOfTheCollection() {
        state.collection = collection(section("a", 1, 2))
        val all = state.collection
        state.video = video()
        state.playEpisode(state.collectionEpisodes()[1])
        assertEquals("entry 2", playing.title)
        assertEquals(listOf(2L, 21L), listOf(playing.aid, playing.cid))
        assertSame(all, state.collection)
        assertEquals(1, asked("getVideoPv").size)
        val known = json<UgcSeriesModel>(
            """{"sections":[{"episodes":[{"aid":3,"cid":31,"arc":{"pic":"cover"}}]}]}"""
        )
        state.playEpisode(known.sections?.first()?.episodes?.first())
        assertEquals("cover", playing.pic)
    }

    @Test
    fun savesTheProgressOfWhatWasPlaying() {
        val saved = mutableListOf<List<Long>>()
        `when`(page.stopVideo()).then {
            saved += listOf(playing.aid, playing.cid, playing.epid)
            null
        }
        state.video = video(1, 11)
        state.playEpisode(json<VideoPvModel>("""{"cid":12}"""))
        state.playEpisode(json<EpisodeModel>("""{"aid":2,"cid":21,"id":5}"""))
        state.playEpisode(json<UgcEpisodeModel>("""{"aid":3,"cid":31}"""))
        val watched = listOf(listOf(1L, 11L, 0L), listOf(1L, 12L, 0L), listOf(2L, 21L, 5L))
        assertEquals(watched, saved)
    }

    @Test
    fun goesOnByTheSetting() {
        state.video = video()
        state.parts = parts
        continuation(ContinuationPlayEnum.Disable)
        state.playNext(false)
        assertEquals(11L, playing.cid)
        state.playNext(true)
        assertEquals(12L, playing.cid)
        continuation(ContinuationPlayEnum.PlayEpisode)
        state.playNext(false)
        assertEquals(13L, playing.cid)
        state.playNext(false)
        assertEquals("the end", 13L, playing.cid)
    }

    @Test
    fun leavesInteractiveVideosToTheViewer() {
        state.video = video()
        state.parts = parts
        state.interactive = true
        state.playNext(true)
        assertEquals(11L, playing.cid)
    }

    @Test
    fun playsTheListItCameFrom() {
        continuation(ContinuationPlayEnum.CurrentList)
        state.playlist = listOf(video(2, 22), video(3, 33))
        state.related = listOf(video(9, 99))
        state.video = video()
        state.playNext(false)
        state.playNext(false)
        assertEquals(3L, playing.aid)
        assertNull(state.playlist)
        state.playNext(false)
        assertEquals("not the recommended one", 3L, playing.aid)
        assertEquals(List(2) { listOf<Any?>(false) }, shown("showRelated"))
    }

    @Test
    fun playsARecommendedVideo() {
        continuation(ContinuationPlayEnum.Recommend)
        state.playlist = listOf(video(2, 22))
        state.related = listOf(video(9, 99))
        state.video = video()
        state.playNext(false)
        assertEquals(9L, playing.aid)
        state.autoplay = false
        state.playNext(true)
        assertEquals("not while automatic play is off", 9L, playing.aid)
        state.autoplay = true
        state.playNext(true)
        assertEquals("the list comes first", 2L, playing.aid)
        state.related = emptyList<VideoModel>()
        state.playNext(true)
        assertEquals(2L, playing.aid)
    }

    @Test
    fun doesNotLeaveASeries() {
        state.kind = MediaKind.SERIES
        state.related = listOf(video(9, 99))
        state.video = video()
        state.playNext(true)
        assertEquals(1L, playing.aid)
    }

    @Test
    fun closesThePlayerAtTheEndWhenAsked() {
        val activity = mock(MainActivity::class.java)
        state.video = video()
        state.playNext(true)
        assertEquals(false, page.exiting)
        preferences.edit().putBoolean("exitPlayerAfterPlay", true).apply()
        state.loadPreferences()
        state.playNext(true)
        assertEquals(true, page.exiting)
        `when`(page.mainActivity).thenReturn(activity)
        state.playNext(true)
        val called = mockingDetails(activity).invocations.map { it.method.name }
        // The Java version calls the second.
        assertTrue(called.any { it == "goBack" || it == "onBackPressed" })
    }

    @Test
    fun worksAfterThePageIsGone() {
        state.parts = parts
        state.related = listOf(video(9, 99))
        state.playlist = listOf(video(8, 88))
        state.fragmentReference.clear()
        state.video = video()
        state.playEpisode(parts[2])
        state.playNext(true)
        assertEquals(8L, playing.aid)
        state.playNext(true)
        assertEquals(9L, playing.aid)
        state.related = null
        state.exitAfterPlay = true
        state.playNext(true)
        assertEquals(9L, playing.aid)
    }
}
