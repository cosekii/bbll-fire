package com.xx.blbl.playback;

import com.xx.blbl.model.live.LiveRoomModel;
import com.xx.blbl.model.series.EpisodeProgressModel;
import com.xx.blbl.model.series.EpisodesDetailModel;
import android.content.Context;
import android.text.TextUtils;

import com.xx.blbl.AppController;
import com.xx.blbl.R;
import com.xx.blbl.model.ContinuationPlayEnum;
import com.xx.blbl.model.episode.EpisodeModel;
import com.xx.blbl.model.live.LiveQualityModel;
import com.xx.blbl.model.player.DashInfoModel;
import com.xx.blbl.model.player.DashMediaModel;
import com.xx.blbl.model.player.DolbyModel;
import com.xx.blbl.model.player.FlacInfoModel;
import com.xx.blbl.model.player.PlayInfoModel;
import com.xx.blbl.model.player.VideoCodecEnum;
import com.xx.blbl.model.player.VideoSegmentModel;
import com.xx.blbl.model.series.UgcEpisodeModel;
import com.xx.blbl.model.series.UgcSectionModel;
import com.xx.blbl.model.series.UgcSeriesModel;
import com.xx.blbl.model.subtitle.SubtitleInfoModel;
import com.xx.blbl.model.video.VideoModel;
import com.xx.blbl.model.video.VideoPvModel;
import com.xx.blbl.model.video.quality.AudioQuality;
import com.xx.blbl.model.video.quality.FnvalGenerator;
import com.xx.blbl.model.video.quality.VideoQuality;
import com.xx.blbl.network.NetResultCallback;
import com.xx.blbl.network.NetworkManager;
import com.xx.blbl.network.VideoPlayResponse;
import com.xx.blbl.network.chat.WebSocketEcho;
import com.xx.blbl.network.response.BaseResponse;
import com.xx.blbl.platform.VideoIdConverter;
import com.xx.blbl.state.AppState;
import com.xx.blbl.ui.MainActivity;
import com.xx.blbl.ui.playback.PlaybackFragment;

import kotlin.jvm.internal.Intrinsics;

import java.lang.ref.WeakReference;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

public final class PlaybackCoordinator {
    public int f12264G;
    public final ArrayList f12265H = new ArrayList();
    public ArrayList f12266I = new ArrayList();
    public List<VideoCodecEnum> availableVideoCodecs = Collections.emptyList();
    public VideoQuality f12268K;
    public AudioQuality f12269L;
    private VideoCodecEnum preferredVideoCodec = VideoCodecEnum.HEVC;
    public VideoCodecEnum requestedVideoCodec = VideoCodecEnum.HEVC;
    private final java.util.Set<VideoCodecEnum> failedVideoCodecs = new java.util.HashSet<>();
    public VideoCodecEnum playingVideoCodec;
    /** Asked for; the room may answer with another one. 10000 is the original. */
    public int liveQuality = 10000;
    public boolean liveQualityPicked;
    public List<LiveQualityModel> liveQualities;
    public float f12271O;
    public List f12272P;
    public List f12273Q;
    public final kotlin.Lazy<NetworkManager> f12274R;
    public final AppState settings;
    public final WeakReference fragmentReference;
    public int f12277U;
    public int f12278V;
    public int f12279W;
    public int f12280X;
    public boolean f12281Y;
    public boolean f12282Z;
    public Context context;
    public boolean f12284a0;
    public VideoModel video;
    public List<VideoPvModel> f12287c;
    public AudioQuality f12288c0;
    public UgcSeriesModel d;
    public long f12289d0;
    public List e;
    public int f12290e0;
    /** Start where the account stopped; resumeAnyPart: in the part it stopped in. */
    public boolean resume, resumeAnyPart;
    public List f12291f;
    public boolean f12292f0;
    public boolean f12293g0;
    public int f12294h0;
    public boolean f12295i0;
    public int f12296j0;
    public VideoQuality f12297k0;
    public boolean f12299m0;
    public boolean f12300n0;
    public boolean o0;
    public ArrayList videoSegments;
    public boolean f12302p0;
    public String f12303q0;
    public final long f12304r0;
    public float f12305s0;
    public boolean f12306t0;
    public String f12307u0;
    private List<DashMediaModel> videoTracks;
    public long f12309v0;
    private VideoModel interactiveVideo;
    public ArrayList<DashMediaModel> audioTracks;
    public WebSocketEcho liveChat;
    public List subtitleLines;
    public PlayInfoModel playInfo;
    public List liveStreams;
    public boolean f12315y0;
    public int f12316z;
    public final PlayerMetadataCallback liveDanmakuListener;

    public PlaybackCoordinator(PlaybackFragment uVar) {
        VideoQuality videoQuality = VideoQuality.Q1080P;
        this.f12268K = videoQuality;
        this.f12269L = AudioQuality.Q192K;
        this.f12271O = 1.0f;
        this.f12274R = kotlin.LazyKt.lazy(AppController::network);
        this.settings = AppController.state();
        this.fragmentReference = new WeakReference(uVar);
        this.f12277U = 1;
        this.f12282Z = true;
        this.f12288c0 = this.f12269L;
        this.f12294h0 = 12;
        this.f12296j0 = 10;
        this.f12297k0 = videoQuality;
        this.f12300n0 = true;
        this.f12303q0 = "";
        this.f12304r0 = System.currentTimeMillis();
        this.f12305s0 = 45.0f;
        this.f12307u0 = "";
        this.liveDanmakuListener = new PlayerMetadataCallback(this, 5);
    }

    public static final void a(PlaybackCoordinator eVar) {
        VideoModel videoModel = eVar.video;
        if (videoModel != null) {
            // A choice belongs to the video it was made in.
            if (eVar.interactiveVideo != videoModel) eVar.f12309v0 = 0;
            eVar.interactiveVideo = videoModel;
            eVar.network()
                    .getInteractionVideoInfo(
                            Long.valueOf(videoModel.getAid()),
                            videoModel.getBvid(),
                            eVar.f12307u0,
                            eVar.f12309v0,
                            new InteractionCallback(eVar, videoModel));
        }
    }

    /** The stream answer knows the position in this part only. */
    private void resumeLastPosition(PlayInfoModel info) {
        if (!resume || this.video == null) return;
        resume = false;
        if (info.lastPlayCid == this.video.getCid() && info.lastPlayTime > 0
                && info.lastPlayTime < info.durationMs - 10_000) this.f12289d0 = info.lastPlayTime;
    }

    /** A link to a whole series goes on with the last watched episode, or starts at the first. */
    EpisodeModel resumeEpisode(EpisodesDetailModel series, EpisodeModel chosen) {
        if (!resume || this.video == null) return chosen;
        resume = false;
        List<EpisodeModel> episodes = series.getEpisodes();
        boolean anyEpisode = this.video.getEpid() == 0;
        if (anyEpisode) chosen = episodes.get(0);
        EpisodeProgressModel last =
                series.getUser_status() == null ? null : series.getUser_status().getProgress();
        for (int i = 0; last != null && i < episodes.size(); i++) {
            EpisodeModel episode = episodes.get(i);
            if (episode.getId() != last.getLast_ep_id()) continue;
            long position = last.getLast_time() * 1000;
            // Bilibili reports a finished episode as -1.
            boolean finished = position < 0
                    || episode.durationMs > 0 && position > episode.durationMs - 10_000;
            if (anyEpisode)
                chosen = finished && i + 1 < episodes.size() ? episodes.get(i + 1) : episode;
            if (chosen == episode && !finished) this.f12289d0 = position;
        }
        // Without it the account would not learn which episode is playing.
        this.video.setEpid(chosen.getId());
        return chosen;
    }

    /** Bilibili gives out addresses for rooms that are off air too, and those never load. */
    private void loadLive(VideoModel room) {
        network().getLiveRoom(room.getAid(), new NetResultCallback<BaseResponse<LiveRoomModel>>() {
            @Override
            public void onFailure(Throwable error) {
                play();
            }

            @Override
            public void onResponse(BaseResponse<LiveRoomModel> response) {
                LiveRoomModel info = response == null ? null : response.getData();
                PlaybackFragment player =
                        (PlaybackFragment) PlaybackCoordinator.this.fragmentReference.get();
                if (info != null && TextUtils.isEmpty(room.getTitle())) room.setTitle(info.title);
                if (info == null || info.status == 1) play();
                else if (video == room && player != null && player.q())
                    player.showLiveOffAir();
            }

            private void play() {
                if (video == room)
                    network().getLiveUrl(room.getAid(), liveQuality,
                            new PlayerMetadataCallback(PlaybackCoordinator.this, 0));
            }
        });
    }

    void resumeLastPart(long cid) {
        // Episodes of a series can share one video id, so the last part may be another episode.
        if (this.f12278V != 0) return;
        if (!resumeAnyPart || this.video == null) return;
        resumeAnyPart = false;
        if (cid == this.video.getCid()) return;
        for (VideoPvModel part : videoParts())
            if (part.getCid() == cid) {
                playEpisode(part);
                resume = true;
                PlaybackFragment player = (PlaybackFragment) this.fragmentReference.get();
                if (player != null) player.toast("接着放上次看的分 P");
                return;
            }
    }

    public final void onPlayInfo(PlayInfoModel playInfoModel) {
        resumeLastPosition(playInfoModel);
        FlacInfoModel flac;
        DashMediaModel audio;
        DolbyModel dolby;
        List<DashMediaModel> audio2;
        List<DashMediaModel> audio3;
        DashInfoModel dash = playInfoModel.getDash();
        this.videoTracks = dash != null ? dash.getVideo() : null;
        if (this.videoTracks != null) {
            StringBuilder offered = new StringBuilder();
            for (DashMediaModel track : this.videoTracks)
                if (track != null)
                    offered.append(' ').append(track.getId()).append(':').append(track.getCodecs());
            com.xx.blbl.network.PlaybackLog.print(
                    "returned quality=" + playInfoModel.getQuality() + " tracks=" + offered);
            ArrayList<DashMediaModel> selected = new ArrayList<>();
            for (DashMediaModel track : this.videoTracks) {
                if (track != null && track.getId() == playInfoModel.getQuality())
                    selected.add(track);
            }
            if (!selected.isEmpty()) this.videoTracks = selected;
        }
        failedVideoCodecs.clear();
        availableVideoCodecs = new ArrayList<>();
        if (videoTracks != null) {
            for (DashMediaModel track : videoTracks) {
                if (track == null || playableVideoUrl(track).isEmpty()) continue;
                VideoCodecEnum codec = videoCodec(track);
                if (codec != null && !availableVideoCodecs.contains(codec)) {
                    availableVideoCodecs.add(codec);
                }
            }
        }
        ArrayList arrayList = new ArrayList();
        DashInfoModel dash2 = playInfoModel.getDash();
        if (dash2 != null && (audio3 = dash2.getAudio()) != null) {
            arrayList.addAll(audio3);
        }
        DashInfoModel dash3 = playInfoModel.getDash();
        if (dash3 != null
                && (dolby = dash3.getDolby()) != null
                && (audio2 = dolby.getAudio()) != null) {
            arrayList.addAll(audio2);
        }
        DashInfoModel dash4 = playInfoModel.getDash();
        if (dash4 != null
                && (flac = dash4.getFlac()) != null
                && (audio = flac.getAudio()) != null) {
            arrayList.add(audio);
        }
        this.audioTracks = arrayList;
        ArrayList<VideoSegmentModel> durl = playInfoModel.getDurl();
        this.videoSegments = durl;
        WeakReference weakReference = this.fragmentReference;
        PlaybackFragment uVar = (PlaybackFragment) weakReference.get();
        if (uVar != null) {
            uVar.Y(playInfoModel);
        }
        if (this.f12278V == 0) {
            PlaybackFragment uVar2 = (PlaybackFragment) weakReference.get();
            if (uVar2 != null) {
                uVar2.m0(true);
            }
        } else {
            PlaybackFragment uVar3 = (PlaybackFragment) weakReference.get();
            if (uVar3 != null) {
                uVar3.m0(false);
            }
        }
        VideoModel videoModel = this.video;
        if (videoModel != null) {
            network()
                    .getVideoDetail(
                            Long.valueOf(videoModel.getAid()),
                            videoModel.getBvid(),
                            new PlaybackDetailsCallback(this, 4));
        }
        this.f12281Y = false;
        VideoModel videoModel2 = this.video;
        if (videoModel2 != null) {
            network()
                    .getPlayerInfoWbi(
                            Long.valueOf(videoModel2.getAid()),
                            videoModel2.getBvid(),
                            videoModel2.getCid(),
                            new PlaybackDetailsCallback(this, 3));
        }
        VideoModel videoModel3 = this.video;
        if (videoModel3 != null) {
            network()
                    .getWatchingNumber(
                            Long.valueOf(videoModel3.getAid()),
                            videoModel3.getBvid(),
                            videoModel3.getCid(),
                            new PlaybackDetailsCallback(this, 5));
        }
    }

    public static boolean decodes8K() {
        try {
            for (String mime : new String[] {"video/hevc", "video/av01"})
                for (androidx.media3.exoplayer.mediacodec.MediaCodecInfo decoder :
                        androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(
                                mime, false, false))
                    if (decoder.isVideoSizeAndRateSupportedV21(7680, 4320, 30)) return true;
        } catch (androidx.media3.exoplayer.mediacodec.MediaCodecUtil.DecoderQueryException broken) {
            android.util.Log.w("BBLLPlayback", "Decoders unknown", broken);
        }
        return false;
    }

    /** Without a chip for it, HEVC plays on the processor, which old sticks are too slow for. */
    private static boolean hasHevcChip() {
        try {
            for (androidx.media3.exoplayer.mediacodec.MediaCodecInfo decoder :
                    androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(
                            "video/hevc", false, false))
                if (decoder.hardwareAccelerated) return true;
        } catch (androidx.media3.exoplayer.mediacodec.MediaCodecUtil.DecoderQueryException broken) {
            android.util.Log.w("BBLLPlayback", "Decoders unknown", broken);
        }
        return false;
    }

    /** The saved codec or, until one is chosen, HEVC only where a chip decodes it. */
    public static int defaultVideoCodec() {
        int saved = AppController.instance().getSharedPreferences("BLBL", 0).getInt("videoCodec", -1);
        if (saved >= 0) return saved;
        return (hasHevcChip() ? VideoCodecEnum.HEVC : VideoCodecEnum.AVC).getCode();
    }

    /** The saved quality or, until one is chosen, the best this TV can show. */
    public static int defaultResolution(android.content.Context context) {
        int saved = AppController.instance().getSharedPreferences("BLBL", 0)
                .getInt("defaultResolution", 0);
        if (saved != 0 && (saved != 127 || decodes8K())) return saved;
        // Above this, Bilibili has mostly HEVC and AV1.
        if (!hasHevcChip()) return VideoQuality.Q1080P60.getCode();
        if (android.os.Build.VERSION.SDK_INT < 24) return VideoQuality.Q4K.getCode();
        android.view.Display.HdrCapabilities hdr =
                ((android.view.WindowManager)
                                context.getSystemService(android.content.Context.WINDOW_SERVICE))
                        .getDefaultDisplay()
                        .getHdrCapabilities();
        List<Integer> types = new ArrayList<>();
        if (hdr != null) for (int type : hdr.getSupportedHdrTypes()) types.add(type);
        try {
            if (types.contains(android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION)
                    && !androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(
                                    androidx.media3.common.MimeTypes.VIDEO_DOLBY_VISION, false, false)
                            .isEmpty()) return VideoQuality.Dolby.getCode();
        } catch (androidx.media3.exoplayer.mediacodec.MediaCodecUtil.DecoderQueryException broken) {
            android.util.Log.w("BBLLPlayback", "No Dolby Vision", broken);
        }
        return types.contains(android.view.Display.HdrCapabilities.HDR_TYPE_HDR10)
                ? VideoQuality.HDR.getCode() : VideoQuality.Q4K.getCode();
    }

    public final void loadPreferences() {
        android.content.SharedPreferences preferences =
                AppController.instance().getSharedPreferences("BLBL", 0);
        AppState dVar = this.settings;
        this.f12282Z =
                dVar.continuationMode == ContinuationPlayEnum.Recommend.getOrder()
                        || dVar.continuationMode == ContinuationPlayEnum.CurrentList.getOrder()
                        || dVar.continuationMode == ContinuationPlayEnum.PlayEpisode.getOrder();
        this.f12284a0 = preferences.getBoolean("exitPlayerAfterPlay", false);
        this.f12300n0 = preferences.getBoolean("showDebug", false);
        this.f12299m0 = preferences.getInt("showSubtitle", 0) == 1;
        this.o0 = preferences.getBoolean("showFfRe", false);
        this.f12302p0 = preferences.getBoolean("showNextPrevious", false);
        this.f12271O = preferences.getFloat("defaultPlaySpeed", 1.0f);
        this.f12292f0 = preferences.getBoolean("showBottomProgressBar", false);
        this.f12293g0 = preferences.getBoolean("showDmSwitch", false);
        this.f12294h0 = preferences.getInt("dmFilterWeight", 12);
        this.f12295i0 = preferences.getBoolean("allowVipColorfulDm", false);
        this.f12296j0 = preferences.getInt("ffSeekSecond", 10);
        int iC = defaultVideoCodec();
        for (VideoCodecEnum videoCodecEnum : VideoCodecEnum.values()) {
            if (videoCodecEnum.getCode() == iC) {
                this.preferredVideoCodec = videoCodecEnum;
                this.requestedVideoCodec = videoCodecEnum;
            }
        }
        int i4 = defaultResolution(this.context);
        for (VideoQuality videoQuality : VideoQuality.values()) {
            if (videoQuality.getCode() == i4) {
                this.f12268K = videoQuality;
            }
        }
        int i7 = preferences.getInt("defaultAudioTrack", 30250);
        for (AudioQuality audioQuality : AudioQuality.values()) {
            if (audioQuality.getCode() == i7) {
                this.f12269L = audioQuality;
            }
        }
        this.f12297k0 = this.f12268K;
        this.f12305s0 = (dVar.displayWidth / 1920.0f) * preferences.getInt("subtitleTextSize", 45);
    }

    private static final AudioQuality[] BEST_AUDIO = {
        AudioQuality.DolbyAtoms, AudioQuality.Lossless, AudioQuality.Q192K, AudioQuality.Q132K,
        AudioQuality.Q64K
    };

    /** The chosen track or, when this video lacks it, the best it has. Track ids are not ranked. */
    public final String selectedAudioUrl() {
        if (audioTracks == null) return null;
        List<AudioQuality> order = new ArrayList<>(java.util.Arrays.asList(BEST_AUDIO));
        order.add(0, f12288c0);
        if (f12271O != 1f) {
            // Dolby goes to the TV undecoded, so the player cannot change its speed.
            order.removeAll(java.util.Collections.singleton(AudioQuality.DolbyAtoms));
            order.add(AudioQuality.DolbyAtoms);
        }
        for (AudioQuality quality : order)
            for (DashMediaModel track : audioTracks) {
                if (track == null || track.getId() != quality.getCode()
                        || track.playableURLs().isEmpty()) continue;
                f12288c0 = quality;
                PlaybackFragment fragment = (PlaybackFragment) fragmentReference.get();
                if (fragment != null) fragment.d0(quality);
                return track.playableURLs().get(0);
            }
        return null;
    }

    /** Applies a speed; true when the audio track has to change with it. */
    public final boolean speedChangesAudio(float speed) {
        f12271O = speed;
        if (audioTracks == null) return false;
        AudioQuality playing = f12288c0;
        f12288c0 = f12269L;
        selectedAudioUrl();
        return f12288c0 != playing;
    }

    public final NetworkManager network() {
        return this.f12274R.getValue();
    }

    private void showWaiting() {
        PlaybackFragment screen = (PlaybackFragment) this.fragmentReference.get();
        if (screen != null) screen.showWaiting();
    }

    public final void loadCurrentMedia() {
        showWaiting();
        VideoModel videoModel = this.video;
        if (videoModel != null) {
            if (videoModel.getEpid() == 0 && videoModel.getSid() == 0) {
                requestVodPlayback();
                return;
            }
            VideoModel videoModel2 = this.video;
            if (videoModel2 != null) {
                NetworkManager networkManagerF = network();
                Long lValueOf = Long.valueOf(videoModel2.getAid());
                String bvid = videoModel2.getBvid();
                Long lValueOf2 = Long.valueOf(videoModel2.getEpid());
                Long lValueOf3 = Long.valueOf(videoModel2.getCid());
                int code = this.f12297k0.getCode();
                FnvalGenerator fnvalGenerator = FnvalGenerator.INSTANCE;
                networkManagerF.getVideoPlayPgcInfo(
                        lValueOf,
                        bvid,
                        lValueOf2,
                        lValueOf3,
                        code,
                        fnvalGenerator.getFnval(this.f12297k0),
                        fnvalGenerator.getFourk(this.f12297k0),
                        new PlaybackDetailsCallback(this, 1));
            }
        }
    }

    private long videoRequestGeneration;

    public final void requestVodPlayback() {
        showWaiting();
        PlaybackFragment player = (PlaybackFragment) this.fragmentReference.get();
        if (this.video == null || player == null || !player.q()) return;
        player.clearPlaybackVerification();
        requestVideoPlayInfo(++videoRequestGeneration, false);
    }

    private void requestVideoPlayInfo(long generation, boolean legacy) {
        VideoModel video = this.video;
        long aid = video.getAid();
        long cid = video.getCid();
        NetResultCallback<BaseResponse<PlayInfoModel>> callback =
                new NetResultCallback<BaseResponse<PlayInfoModel>>() {
                    private PlaybackFragment currentPlayer() {
                        PlaybackFragment player =
                                (PlaybackFragment) PlaybackCoordinator.this.fragmentReference.get();
                        if (generation != videoRequestGeneration
                                || PlaybackCoordinator.this.video == null
                                || PlaybackCoordinator.this.video.getAid() != aid
                                || PlaybackCoordinator.this.video.getCid() != cid
                                || player == null
                                || !player.q()) return null;
                        return player;
                    }

                    @Override
                    public void onFailure(Throwable error) {
                        PlaybackFragment player = currentPlayer();
                        if (player != null && !player.retryStart(error))
                            player.showPlaybackRequestError(
                                    player.n(R.string.playback_request_failed));
                    }

                    @Override
                    public void onResponse(BaseResponse<PlayInfoModel> response) {
                        PlaybackFragment player = currentPlayer();
                        if (player == null) return;
                        VideoPlayResponse outcome = VideoPlayResponse.classify(response);
                        android.util.Log.d(
                                "BBLLPlayback", (legacy ? "legacy " : "primary ") + outcome);
                        switch (outcome) {
                            case VERIFICATION_REQUIRED:
                                player.showPlaybackVerification();
                                break;
                            case PLAYABLE:
                                onPlayInfo(response.getData());
                                break;
                            case MISSING_STREAMS:
                                if (!legacy) requestVideoPlayInfo(generation, true);
                                else
                                    player.showPlaybackRequestError(
                                            player.n(R.string.playback_no_stream));
                                break;
                            case FAILED:
                                String message = response == null ? null : response.getMessage();
                                player.showPlaybackRequestError(
                                        TextUtils.isEmpty(message)
                                                ? player.n(R.string.playback_request_failed)
                                                : message);
                                break;
                        }
                    }
                };
        int quality = f12297k0.getCode();
        FnvalGenerator generator = FnvalGenerator.INSTANCE;
        int fnval = generator.getFnval(f12297k0);
        int fourk = generator.getFourk(f12297k0);
        if (legacy)
            network().getVideoPlayInfo(aid, video.getBvid(), cid, quality, fnval, fourk, callback);
        else
            network()
                    .getVideoPlayInfoWbi(
                            aid, video.getBvid(), cid, quality, fnval, fourk, callback);
    }

    public String selectedVideoUrl() {
        playingVideoCodec = null;
        if (videoTracks == null || videoTracks.isEmpty()) return "";
        String url;
        // The chosen quality stays "Dolby" on videos without it; the tracks tell what is there.
        if (videoTracks.get(0) != null && videoTracks.get(0).getId() == VideoQuality.Dolby.getCode()) {
            url = selectVideoUrl(VideoCodecEnum.HEVCDolbyVision);
            if (!url.isEmpty()) return url;
            url = selectVideoUrl(VideoCodecEnum.HVC1);
            if (!url.isEmpty()) return url;
        }
        url = selectVideoUrl(requestedVideoCodec);
        if (!url.isEmpty()) return url;
        if (preferredVideoCodec != requestedVideoCodec) {
            url = selectVideoUrl(preferredVideoCodec);
            if (!url.isEmpty()) return url;
        }
        return selectVideoUrl(null);
    }

    /** Moves on to a codec that this video has not been tried with, or returns false. */
    public boolean tryNextVideoCodec() {
        VideoCodecEnum before = requestedVideoCodec;
        if (videoTracks == null) return false;
        failedVideoCodecs.add(playingVideoCodec);
        for (DashMediaModel track : videoTracks) {
            VideoCodecEnum codec = track == null ? null : videoCodec(track);
            if (codec == null || failedVideoCodecs.contains(codec) || !hasDecoder(track)) continue;
            requestedVideoCodec = codec;
            selectedVideoUrl();
            if (playingVideoCodec == codec) return true;
        }
        requestedVideoCodec = before;
        return false;
    }

    /** Without one the player would go on with the sound alone. */
    private static boolean hasDecoder(DashMediaModel track) {
        String type = androidx.media3.common.MimeTypes.getMediaMimeType(track.getCodecs());
        try {
            return type != null && !androidx.media3.exoplayer.mediacodec.MediaCodecUtil
                    .getDecoderInfos(type, false, false).isEmpty();
        } catch (androidx.media3.exoplayer.mediacodec.MediaCodecUtil.DecoderQueryException broken) {
            return false;
        }
    }

    private String selectVideoUrl(VideoCodecEnum requested) {
        for (DashMediaModel track : videoTracks) {
            if (track == null) continue;
            VideoCodecEnum codec = videoCodec(track);
            // Bilibili now labels ordinary HEVC tracks hvc1 instead of hev1.
            boolean sameHevc = requested == VideoCodecEnum.HEVC && codec == VideoCodecEnum.HVC1;
            if (requested != null && codec != requested && !sameHevc) continue;
            String url = playableVideoUrl(track);
            if (!url.isEmpty()) {
                playingVideoCodec = codec;
                return url;
            }
        }
        return "";
    }

    /** All CDN addresses the server returned for the same file, without the P2P nodes. */
    public List<String> mirrors(String url) {
        List<String> urls = new ArrayList<>();
        for (List<DashMediaModel> tracks : java.util.Arrays.asList(videoTracks, audioTracks)) {
            if (tracks == null) continue;
            for (DashMediaModel track : tracks)
                if (track != null && track.playableURLs().contains(url))
                    urls.addAll(track.playableURLs());
        }
        if (videoSegments != null)
            for (Object item : videoSegments) {
                VideoSegmentModel segment = (VideoSegmentModel) item;
                if (!url.equals(segment.getUrl())) continue;
                urls.add(url);
                if (segment.getBackup_url() != null) urls.addAll(segment.getBackup_url());
            }
        for (java.util.Iterator<String> all = urls.iterator(); all.hasNext(); ) {
            String mirror = all.next();
            if (TextUtils.isEmpty(mirror)
                    || com.xx.blbl.recovery.DomainSupport.deprioritized(mirror)) all.remove();
        }
        return urls.isEmpty() ? java.util.Collections.singletonList(url) : urls;
    }

    private static String playableVideoUrl(DashMediaModel track) {
        for (String url : track.playableURLs()) {
            if (!TextUtils.isEmpty(url)) return url;
        }
        return "";
    }

    private static VideoCodecEnum videoCodec(DashMediaModel track) {
        for (VideoCodecEnum codec : VideoCodecEnum.values()) {
            if (track.getCodecs().startsWith(codec.getValue())) return codec;
        }
        return null;
    }

    /** The viewer's pick, kept across quality changes and episodes: null none yet, "" off. */
    private String chosenSubtitle;

    public void chooseSubtitle(int index) {
        List list = this.f12291f;
        this.f12264G = index;
        chosenSubtitle = list == null || index < 0 || index >= list.size()
                ? "" : ((SubtitleInfoModel) list.get(index)).getLan();
        loadSubtitle();
    }

    public void showSubtitles(List<SubtitleInfoModel> subtitles) {
        PlaybackFragment player = (PlaybackFragment) this.fragmentReference.get();
        if (subtitles == null || subtitles.isEmpty()) {
            this.f12291f = null;
            this.subtitleLines = null;
            if (player != null) player.n0(false);
            return;
        }
        this.f12291f = subtitles;
        this.f12264G = subtitleIndex(subtitles, chosenSubtitle, this.f12299m0);
        if (player != null) {
            player.i0(new ArrayList<>(subtitles));
            if (player.q() && player.playerView != null)
                player.playerView.selectSubtitle(this.f12264G);
        }
        loadSubtitle();
    }

    /** The list size means off. Without the chosen language, the setting decides. */
    static int subtitleIndex(List<SubtitleInfoModel> list, String chosen, boolean onByDefault) {
        if ("".equals(chosen)) return list.size();
        if (chosen != null)
            for (int i = 0; i < list.size(); i++)
                if (chosen.equals(list.get(i).getLan())) return i;
        return onByDefault ? 0 : list.size();
    }

    public final void loadSubtitle() {
        List list = this.f12291f;
        if (list != null) {
            int i4 = this.f12264G;
            if (i4 < 0
                    || i4 >= list.size()
                    || TextUtils.isEmpty(
                            ((SubtitleInfoModel) list.get(this.f12264G)).getSubtitle_url())) {
                this.subtitleLines = null;
            } else {
                network()
                        .getSubtitle(
                                ((SubtitleInfoModel) list.get(this.f12264G)).getSubtitle_url(),
                                new PlayerMetadataCallback(this, 3));
            }
        }
    }

    /** The next video's answer can take long or fail, and the old one must not stand in for it. */
    public void leaveVideo() {
        PlaybackFragment screen = (PlaybackFragment) this.fragmentReference.get();
        if (screen != null) screen.stopVideo();
        this.playInfo = null;
        this.f12265H.clear();
        this.f12289d0 = 0;
        this.resumeAnyPart = false;
    }

    /** Asks for the same video again, within the same collection. */
    public void reload() {
        loadVideoDetails(this.d);
    }

    public final void loadVideoDetails() {
        loadVideoDetails(this.video == null ? null : this.video.getUgc_season());
    }

    private void loadVideoDetails(UgcSeriesModel collection) {
        showWaiting();
        this.d = collection;
        this.f12287c = this.video == null ? null : this.video.getPages();
        this.f12306t0 = false;
        PlaybackFragment screen = (PlaybackFragment) this.fragmentReference.get();
        if (screen != null && screen.f9693F0 != null)
            screen.f9693F0.setVisibility(android.view.View.GONE);
        VideoModel videoModel;
        String bvid;
        VideoModel videoModel2;
        VideoModel videoModel3;
        int i4 = 0;
        this.f12278V = 0;
        VideoModel videoModel4 = this.video;
        if (videoModel4 != null) {
            String redirect_url = videoModel4.getRedirect_url();
            if (!TextUtils.isEmpty(redirect_url)) {
                try {
                    URL url = new URL(redirect_url);
                    String path = url.getPath();
                    Intrinsics.checkNotNullExpressionValue(path, "getPath(...)");
                    String str = path.substring(path.lastIndexOf('/') + 1);
                    if (kotlin.text.StringsKt.startsWith(str, "ss", false)
                            || kotlin.text.StringsKt.startsWith(str, "ep", false)) {
                        i4 = 1;
                    } else {
                        String host = url.getHost();
                        Intrinsics.checkNotNullExpressionValue(host, "getHost(...)");
                        if (kotlin.text.StringsKt.startsWith(host, "live", false)) {
                            i4 = 2;
                        }
                    }
                    this.f12278V = i4;
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            if (videoModel4.getEpid() != 0 || videoModel4.getSid() != 0) {
                this.f12278V = 1;
            }
        }
        int i7 = this.f12278V;
        if (i7 == 1) {
            VideoModel videoModel5 = this.video;
            if (videoModel5 != null) {
                try {
                    if (videoModel5.getEpid() == 0 && videoModel5.getSid() == 0) {
                        n(videoModel5);
                    }
                    network()
                            .getVideoEpisodes(
                                    videoModel5.getSid() == 0
                                            ? null
                                            : Long.valueOf(videoModel5.getSid()),
                                    videoModel5.getEpid() == 0
                                            ? null
                                            : Long.valueOf(videoModel5.getEpid()),
                                    new PlaybackMetadataCallback(this, videoModel5, 1));
                } catch (Exception e2) {
                    e2.printStackTrace();
                    VideoModel videoModel6 = this.video;
                    if (videoModel6 != null) {
                        network()
                                .getVideoPv(
                                        Long.valueOf(videoModel6.getAid()),
                                        videoModel6.getBvid(),
                                        new PlayerMetadataCallback(this, 4));
                    }
                }
            }
            VideoModel videoModel7 = this.video;
            android.util.Log.d(
                    "playPgc", String.valueOf(videoModel7 != null ? videoModel7.getTitle() : null));
        } else if (i7 != 2) {
            VideoModel videoModel8 = this.video;
            if (videoModel8 != null) {
                network()
                        .getVideoPv(
                                Long.valueOf(videoModel8.getAid()),
                                videoModel8.getBvid(),
                                new PlayerMetadataCallback(this, 4));
            }
            VideoModel videoModel9 = this.video;
            android.util.Log.d(
                    "playUgc", String.valueOf(videoModel9 != null ? videoModel9.getTitle() : null));
        } else {
            VideoModel videoModel10 = this.video;
            if (videoModel10 != null) loadLive(videoModel10);
            VideoModel videoModel11 = this.video;
            android.util.Log.d(
                    "playLive",
                    String.valueOf(videoModel11 != null ? videoModel11.getTitle() : null));
        }
        this.subtitleLines = null;
        VideoModel videoModel12 = this.video;
        if (videoModel12 != null
                && (bvid = videoModel12.getBvid()) != null
                && (videoModel2 = this.video) != null
                && videoModel2.getAid() == 0
                && !TextUtils.isEmpty(bvid)
                && (videoModel3 = this.video) != null) {
            videoModel3.setAid(VideoIdConverter.toAid(bvid).longValue());
        }
        VideoModel videoModel13 = this.video;
        if (videoModel13 != null) {
            long aid = videoModel13.getAid();
            if (aid != 0) {
                VideoModel videoModel14 = this.video;
                if (!TextUtils.isEmpty(videoModel14 != null ? videoModel14.getBvid() : null)
                        || (videoModel = this.video) == null) {
                    return;
                }
                String strA = VideoIdConverter.toBvid(Long.valueOf(aid));
                Intrinsics.checkNotNullExpressionValue(strA, "av2bv(...)");
                videoModel.setBvid(strA);
            }
        }
    }

    public final void l() {
        PlaybackFragment uVar;
        if (!this.f12284a0 || (uVar = (PlaybackFragment) this.fragmentReference.get()) == null) {
            return;
        }
        uVar.f9697K0 = true;
        MainActivity mainActivityH = uVar.h();
        if (mainActivityH != null) {
            mainActivityH.onBackPressed();
        }
    }

    public List<VideoPvModel> videoParts() {
        return this.f12287c == null ? Collections.emptyList() : this.f12287c;
    }

    public List<UgcEpisodeModel> collectionEpisodes() {
        if (this.d == null) return Collections.emptyList();
        List<UgcSectionModel> sections = this.d.getSections();
        if (sections == null || sections.isEmpty()) return Collections.emptyList();
        List<UgcEpisodeModel> episodes = new ArrayList<>();
        for (UgcSectionModel section : sections)
            if (section.getEpisodes() != null) episodes.addAll(section.getEpisodes());
        return episodes;
    }

    /** Everything the picker offers, by title: the parts of this video, then each section. */
    public java.util.LinkedHashMap<String, List<?>> episodeGroups(String partsTitle) {
        java.util.LinkedHashMap<String, List<?>> groups = new java.util.LinkedHashMap<>();
        List<?> first = episodeChoices();
        if (first.isEmpty()) return groups;
        if (!(first.get(0) instanceof UgcEpisodeModel)) groups.put(partsTitle, first);
        if (this.f12278V != 0 || this.d == null || this.d.getSections() == null) return groups;
        for (UgcSectionModel section : this.d.getSections()) {
            if (section.getEpisodes() == null || section.getEpisodes().isEmpty()) continue;
            String title = section.getTitle();
            if (TextUtils.isEmpty(title) || this.d.getSections().size() == 1)
                title = this.d.getTitle();
            while (groups.containsKey(title)) title += " ";
            groups.put(title, section.getEpisodes());
        }
        return groups;
    }

    public List<?> episodeChoices() {
        if (this.f12278V == 1) return this.e == null ? Collections.emptyList() : this.e;
        if (this.f12278V != 0) return Collections.emptyList();
        List<VideoPvModel> parts = videoParts();
        List<UgcEpisodeModel> collection = collectionEpisodes();
        return parts.size() > 1 || collection.isEmpty() ? parts : collection;
    }

    public int currentEpisodeIndex(List<?> entries) {
        if (this.video == null) return -1;
        long cid = this.video.getCid();
        long aid = this.video.getAid();
        String bvid = this.video.getBvid();
        for (int index = 0; index < entries.size(); index++) {
            Object entry = entries.get(index);
            if (entry instanceof VideoPvModel && ((VideoPvModel) entry).getCid() == cid)
                return index;
            if (entry instanceof EpisodeModel && ((EpisodeModel) entry).getCid() == cid)
                return index;
            if (entry instanceof UgcEpisodeModel) {
                UgcEpisodeModel episode = (UgcEpisodeModel) entry;
                // A collection entry represents a whole video, including all of its CIDs.
                if ((aid > 0 && episode.getAid() == aid)
                        || (!TextUtils.isEmpty(bvid) && bvid.equals(episode.getBvid())))
                    return index;
            }
        }
        return -1;
    }

    private Object adjacentEpisode(List<?> entries, int offset) {
        int current = currentEpisodeIndex(entries);
        int target = current + offset;
        return current >= 0 && target >= 0 && target < entries.size() ? entries.get(target) : null;
    }

    public Object adjacentEpisode(int offset) {
        if (this.f12278V == 1) return adjacentEpisode(episodeChoices(), offset);
        if (this.f12278V != 0) return null;
        Object part = adjacentEpisode(videoParts(), offset);
        return part != null ? part : adjacentEpisode(collectionEpisodes(), offset);
    }

    public void playEpisode(Object entry) {
        if (this.video == null || entry == null) return;
        leaveVideo();
        if (entry instanceof UgcEpisodeModel) {
            UgcEpisodeModel episode = (UgcEpisodeModel) entry;
            this.video = episode.getArc() == null ? new VideoModel() : episode.getArc();
            this.video.setCid(episode.getCid());
            this.video.setBvid(episode.getBvid());
            this.video.setAid(episode.getAid());
            this.video.setTitle(episode.getTitle());
            loadVideoDetails(this.d);
            return;
        }
        if (entry instanceof EpisodeModel) {
            EpisodeModel episode = (EpisodeModel) entry;
            this.video.setCid(episode.getCid());
            this.video.setBvid(episode.getBvid());
            this.video.setAid(episode.getAid());
            this.video.setEpid(episode.getId());
        } else {
            this.video.setCid(((VideoPvModel) entry).getCid());
        }
        PlaybackFragment player = (PlaybackFragment) this.fragmentReference.get();
        if (player != null) player.updateEpisodeHeader();
        this.subtitleLines = null;
        this.f12291f = null;
        loadCurrentMedia();
    }

    public final void playNext(boolean manual) {
        PlaybackFragment screen = (PlaybackFragment) this.fragmentReference.get();
        if (screen != null && com.xx.blbl.ui.playback.CastPlayback.playQueued(screen.h())) return;
        int continuation = this.settings.continuationMode;
        if (!manual && continuation == ContinuationPlayEnum.Disable.getOrder()) {
            l();
            return;
        }
        if (this.f12306t0) return;
        Object nextEpisode = adjacentEpisode(1);
        if (nextEpisode != null) {
            playEpisode(nextEpisode);
            return;
        }
        if (this.f12278V == 0) {
            boolean queueAllowed = manual || continuation == ContinuationPlayEnum.CurrentList.getOrder();
            boolean recommendAllowed = manual || continuation == ContinuationPlayEnum.Recommend.getOrder();
            if (queueAllowed && this.f12273Q != null && !this.f12273Q.isEmpty() && this.f12282Z) {
                leaveVideo();
                this.video = (VideoModel) this.f12273Q.get(0);
                loadVideoDetails();
                PlaybackFragment player = (PlaybackFragment) this.fragmentReference.get();
                if (player != null) player.l0(false);
                this.f12273Q = this.f12273Q.size() > 1
                        ? this.f12273Q.subList(1, this.f12273Q.size())
                        : null;
                return;
            }
            if (recommendAllowed && this.f12272P != null && !this.f12272P.isEmpty() && this.f12282Z) {
                leaveVideo();
                this.video = (VideoModel) this.f12272P.get(0);
                loadVideoDetails();
                PlaybackFragment player = (PlaybackFragment) this.fragmentReference.get();
                if (player != null) player.l0(false);
                return;
            }
        }
        l();
    }

    public final void n(VideoModel videoModel) {
        VideoModel videoModel2;
        VideoModel videoModel3;
        try {
            String path = new URL(videoModel.getRedirect_url()).getPath();
            Intrinsics.checkNotNullExpressionValue(path, "getPath(...)");
            List<String> listL = java.util.Arrays.asList(path.split("/", -1));
            String str = (String) listL.get(listL.size() - 1);
            if (kotlin.text.StringsKt.startsWith(str, "ss", false)
                    && (videoModel3 = this.video) != null) {
                videoModel3.setSid(Long.parseLong(str.replace("ss", "")));
            }
            if (kotlin.text.StringsKt.startsWith(str, "ep", false)
                    && (videoModel2 = this.video) != null) {
                videoModel2.setEpid(Long.parseLong(str.replace("ep", "")));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
