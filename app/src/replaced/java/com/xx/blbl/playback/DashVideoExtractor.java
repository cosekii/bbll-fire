package com.xx.blbl.playback;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.DataReader;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.ParsableByteArray;
import androidx.media3.common.util.Util;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorOutput;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.FlacStreamMetadata;
import androidx.media3.extractor.SeekMap;
import androidx.media3.extractor.TrackOutput;
import androidx.media3.extractor.mp4.FragmentedMp4Extractor;
import androidx.media3.extractor.mp4.Track;
import androidx.media3.extractor.text.DefaultSubtitleParserFactory;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Applies a leading empty edit followed by an open-ended video edit (BBLLTV issue #2); repairs FLAC formats. */
public final class DashVideoExtractor extends FragmentedMp4Extractor {
    public static final ExtractorsFactory FACTORY =
            new ExtractorsFactory() {
                private final DefaultExtractorsFactory defaults = new DefaultExtractorsFactory();

                @Override
                public Extractor[] createExtractors() {
                    return withVideoEditSupport(defaults.createExtractors());
                }

                @Override
                public Extractor[] createExtractors(Uri uri, Map<String, List<String>> headers) {
                    return withVideoEditSupport(defaults.createExtractors(uri, headers));
                }
            };

    private long videoOffsetUs;

    DashVideoExtractor() {
        super(new DefaultSubtitleParserFactory());
    }

    private static Extractor[] withVideoEditSupport(Extractor[] extractors) {
        for (int i = 0; i < extractors.length; i++) {
            if (extractors[i] instanceof FragmentedMp4Extractor) {
                extractors[i] = new DashVideoExtractor();
                break;
            }
        }
        return extractors;
    }

    @Override
    @Nullable
    protected Track modifyTrack(@Nullable Track track) {
        if (track != null && track.type == C.TRACK_TYPE_VIDEO) {
            videoOffsetUs = videoEditOffsetUs(track);
        }
        return track;
    }

    private static long videoEditOffsetUs(Track track) {
        long[] durations = track.editListDurations;
        long[] mediaTimes = track.editListMediaTimes;
        if (durations == null || mediaTimes == null || durations.length != 2
                || durations[0] <= 0 || durations[1] != 0
                || mediaTimes[0] != -1 || mediaTimes[1] < 0
                || track.movieTimescale <= 0 || track.timescale <= 0) {
            return 0;
        }
        long emptyEditUs = Util.scaleLargeTimestamp(durations[0], C.MICROS_PER_SECOND, track.movieTimescale);
        long mediaStartUs = Util.scaleLargeTimestamp(mediaTimes[1], C.MICROS_PER_SECOND, track.timescale);
        return emptyEditUs - mediaStartUs;
    }

    @Override
    public void seek(long position, long timeUs) {
        // The segment index already uses movie time. Media3 searches its raw sample times.
        super.seek(position, timeUs == C.TIME_UNSET ? timeUs : timeUs - videoOffsetUs);
    }

    @Override
    public void init(ExtractorOutput output) {
        super.init(new ExtractorOutput() {
            @Override
            public TrackOutput track(int id, int type) {
                TrackOutput original = output.track(id, type);
                return new CorrectedOutput(original);
            }

            @Override
            public void endTracks() {
                output.endTracks();
            }

            @Override
            public void seekMap(SeekMap seekMap) {
                output.seekMap(seekMap);
            }
        });
    }

    /**
     * The MP4 sample entry has 16 bits for the sample rate, so Hi-Res audio arrives as 0 Hz and
     * with input buffers too small for its frames. The FLAC header has the real values.
     */
    static Format withFlacInfo(Format format) {
        if (!MimeTypes.AUDIO_FLAC.equals(format.sampleMimeType)
                || format.initializationData.isEmpty()) return format;
        byte[] header = format.initializationData.get(0);
        int start = 8; // "fLaC" and the header of the STREAMINFO block
        if (header.length < start + 34) return format;
        FlacStreamMetadata info = new FlacStreamMetadata(header, start);
        int raw = info.maxBlockSizeSamples * info.channels * (info.bitsPerSample + 7) / 8 + 1024;
        return format.buildUpon()
                .setSampleRate(info.sampleRate)
                .setChannelCount(info.channels)
                .setMaxInputSize(Math.max(raw, info.maxFrameSize))
                .build();
    }

    private final class CorrectedOutput implements TrackOutput {
        private final TrackOutput output;

        private CorrectedOutput(TrackOutput output) {
            this.output = output;
        }

        @Override
        public void format(Format format) {
            output.format(withFlacInfo(format));
        }

        @Override
        public int sampleData(DataReader input, int length, boolean allowEndOfInput, int part)
                throws IOException {
            return output.sampleData(input, length, allowEndOfInput, part);
        }

        @Override
        public void sampleData(ParsableByteArray data, int length, int part) {
            output.sampleData(data, length, part);
        }

        @Override
        public void sampleMetadata(long timeUs, int flags, int size, int offset,
                                   @Nullable CryptoData cryptoData) {
            output.sampleMetadata(timeUs + videoOffsetUs, flags, size, offset, cryptoData);
        }
    }
}
