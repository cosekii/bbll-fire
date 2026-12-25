package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.FlacStreamMetadata
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Track
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import kotlin.math.max

/**
 * Starts a video as late as its edit list says, which Media3 ignores in fragmented files, and
 * repairs the format of FLAC audio.
 */
@OptIn(UnstableApi::class)
class DashVideoExtractor private constructor() :
    FragmentedMp4Extractor(DefaultSubtitleParserFactory()) {
    private var videoOffsetUs = 0L

    override fun modifyTrack(track: Track?): Track? {
        if (track?.type == C.TRACK_TYPE_VIDEO) videoOffsetUs = startUs(track)
        return track
    }

    /** Only a wait followed by the whole video counts: two edits, the first without media. */
    private fun startUs(track: Track): Long {
        val (wait, length) = track.editListDurations?.takeIf { it.size == 2 } ?: return 0
        val (none, start) = track.editListMediaTimes ?: return 0
        if (wait <= 0 || length != 0L || none != -1L || start < 0) return 0
        if (track.movieTimescale <= 0 || track.timescale <= 0) return 0
        return Util.scaleLargeTimestamp(wait, C.MICROS_PER_SECOND, track.movieTimescale) -
            Util.scaleLargeTimestamp(start, C.MICROS_PER_SECOND, track.timescale)
    }

    /** The segment index already uses movie time. Media3 searches its raw sample times. */
    override fun seek(position: Long, timeUs: Long) =
        super.seek(position, if (timeUs == C.TIME_UNSET) timeUs else timeUs - videoOffsetUs)

    override fun init(output: ExtractorOutput) = super.init(
        object : ExtractorOutput by output {
            override fun track(id: Int, type: Int) = CorrectedOutput(output.track(id, type))
        }
    )

    private inner class CorrectedOutput(private val output: TrackOutput) : TrackOutput by output {
        override fun format(format: Format) = output.format(withFlacInfo(format))

        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?
        ) = output.sampleMetadata(timeUs + videoOffsetUs, flags, size, offset, cryptoData)
    }

    companion object {
        /** "fLaC" and the header of the STREAMINFO block, and the length of that block. */
        private const val FLAC_INFO_START = 8
        private const val FLAC_INFO_BYTES = 34

        @JvmField
        val FACTORY = object : ExtractorsFactory {
            private val defaults = DefaultExtractorsFactory()

            override fun createExtractors() = corrected(defaults.createExtractors())

            override fun createExtractors(uri: Uri, headers: Map<String, List<String>>) =
                corrected(defaults.createExtractors(uri, headers))
        }

        private fun corrected(extractors: Array<Extractor>) = extractors.apply {
            this[indexOfFirst { it is FragmentedMp4Extractor }] = DashVideoExtractor()
        }

        /**
         * The MP4 sample entry has 16 bits for the sample rate, so Hi-Res audio arrives as 0 Hz and
         * with input buffers too small for its frames. The FLAC header has the real values.
         */
        private fun withFlacInfo(format: Format): Format {
            val header = format.initializationData.firstOrNull()
            if (format.sampleMimeType != MimeTypes.AUDIO_FLAC || header == null) return format
            if (header.size < FLAC_INFO_START + FLAC_INFO_BYTES) return format
            val info = FlacStreamMetadata(header, FLAC_INFO_START)
            val frame = info.maxBlockSizeSamples * info.channels * (info.bitsPerSample + 7) / 8
            return format.buildUpon()
                .setSampleRate(info.sampleRate)
                .setChannelCount(info.channels)
                .setMaxInputSize(max(frame + 1024, info.maxFrameSize))
                .build()
        }
    }
}
