package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Both files are made with `ffmpeg -movflags empty_moov+delay_moov`: late-start.mp4 with
 * `-output_ts_offset 0.2` and a keyframe every 0.1 s, flac-96k.mp4 with a sample rate that the MP4
 * header cannot hold.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DashVideoExtractorTest {
    private val times = mutableListOf<Long>()
    private val formats = mutableListOf<Format>()
    private var seekMaps = 0
    private var ends = 0

    private val output = object : ExtractorOutput {
        override fun track(id: Int, type: Int) = object : TrackOutput {
            override fun format(format: Format) {
                formats += format
            }

            override fun sampleData(input: DataReader, length: Int, end: Boolean, part: Int) =
                input.read(ByteArray(length), 0, length)

            override fun sampleData(data: ParsableByteArray, length: Int, part: Int) =
                data.skipBytes(length)

            override fun sampleMetadata(
                timeUs: Long,
                flags: Int,
                size: Int,
                offset: Int,
                cryptoData: TrackOutput.CryptoData?
            ) {
                times += timeUs
            }
        }

        override fun endTracks() {
            ends++
        }

        override fun seekMap(seekMap: SeekMap) {
            seekMaps++
        }
    }

    private fun read(extractor: Extractor, file: String) {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/$file")).readBytes()
        val source = ByteArrayInputStream(bytes)
        val input = DefaultExtractorInput({ target, offset, length ->
            source.read(target, offset, length)
        }, 0, bytes.size.toLong())
        while (extractor.read(input, PositionHolder()) != Extractor.RESULT_END_OF_INPUT) Unit
    }

    private fun open(file: String): Extractor {
        val extractor = DashVideoExtractor.FACTORY.createExtractors()
            .single { it is DashVideoExtractor }
        extractor.init(output)
        read(extractor, file)
        return extractor
    }

    @Test
    fun startsTheVideoAsLateAsItsFileSays() {
        open("late-start.mp4")
        assertEquals(listOf(200_000L, 300_000, 400_000, 500_000, 600_000), times)
        assertTrue(seekMaps > 0)
        assertEquals(1, ends)
    }

    @Test
    fun seeksInTheTimeOfTheFile() {
        val extractor = open("late-start.mp4")
        times.clear()
        extractor.seek(0, 400_000)
        read(extractor, "late-start.mp4")
        assertEquals("the first sample at the asked time", 400_000L, times.first())
        times.clear()
        extractor.seek(0, C.TIME_UNSET)
        read(extractor, "late-start.mp4")
        assertEquals(200_000L, times.first())
    }

    @Test
    fun readsHiResSoundFormats() {
        open("flac-96k.mp4")
        val format = formats.last()
        assertEquals(96_000, format.sampleRate)
        assertEquals(2, format.channelCount)
        assertTrue("room for a frame", format.maxInputSize > 16_000)
        assertEquals("only video starts late", 0L, times.first())
    }

    @Test
    fun keepsTheOtherExtractors() {
        for (all in listOf(
            DashVideoExtractor.FACTORY.createExtractors(),
            DashVideoExtractor.FACTORY.createExtractors(Uri.parse("https://v/1.m4s"), emptyMap())
        )) {
            assertEquals(1, all.count { it is DashVideoExtractor })
            assertTrue(all.size > 10)
        }
    }
}
