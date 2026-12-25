package com.xx.blbl.ui.playback;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.AnimationUtils;
import android.widget.*;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDialog;
import androidx.appcompat.widget.*;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.fragment.app.Fragment;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.exoplayer.source.*;
import androidx.recyclerview.widget.*;

import com.kuaishou.akdanmaku.data.DanmakuItemData;
import com.xx.blbl.platform.Toasts;
import com.xx.blbl.AppController;
import com.xx.blbl.R;
import com.xx.blbl.model.live.LiveQualityModel;
import com.xx.blbl.model.ContinuationPlayEnum;
import com.xx.blbl.model.episode.EpisodeModel;
import com.xx.blbl.model.interaction.InteractionEdgeQuestionChoiceModel;
import com.xx.blbl.model.live.*;
import com.xx.blbl.model.player.*;
import com.xx.blbl.model.series.*;
import com.xx.blbl.model.subtitle.*;
import com.xx.blbl.model.subtitle.SubtitleModel;
import com.xx.blbl.model.video.*;
import com.xx.blbl.model.video.quality.*;
import com.xx.blbl.network.*;
import com.xx.blbl.network.response.BaseResponse;
import com.xx.blbl.platform.DisplayFormat;
import com.xx.blbl.platform.ImageLoader;
import com.xx.blbl.platform.RecyclerFocus;
import com.xx.blbl.playback.DanmakuSegmentCallback;
import com.xx.blbl.playback.DashVideoExtractor;
import com.xx.blbl.playback.ParallelRangeDataSource;
import com.xx.blbl.playback.PlaybackCoordinator;
import com.xx.blbl.playback.PlaybackMetadataCallback;
import com.xx.blbl.playback.PlayerMetadataCallback;
import com.xx.blbl.state.AppState;
import com.xx.blbl.ui.MainActivity;
import com.xx.blbl.ui.adapter.EpisodeListAdapter;
import com.xx.blbl.ui.adapter.ItemClickCallback;
import com.xx.blbl.ui.adapter.RelatedVideosAdapter;
import com.xx.blbl.ui.dialog.FavoriteActionCallback;
import com.xx.blbl.ui.dialog.OwnerDialog;
import com.xx.blbl.ui.dialog.VideoActionCallback;
import com.xx.blbl.ui.dialog.VideoActionsDialog;
import com.xx.blbl.ui.dialog.VideoInfoDialog;
import com.xx.blbl.ui.screen.ScreenEvents;
import com.xx.blbl.ui.view.exoplayer.PlayerUiLogic;
import com.xx.blbl.ui.view.exoplayer.*;
import com.xx.blbl.ui.view.exoplayer.DebugTextViewHelper;
import com.xx.blbl.ui.settings.ExtraSettings;
import com.xx.blbl.platform.Look;
import com.xx.blbl.ui.view.exoplayer.HeatBarView;
import com.xx.blbl.ui.view.exoplayer.MyPlayerView;
import com.xx.blbl.ui.view.exoplayer.OnPlayerSettingChange;
import com.xx.blbl.ui.view.exoplayer.OnVideoSettingChangeListener;
import com.xx.blbl.ui.view.interaction.InteractionVideoHandleView;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.*;

/** Application playback orchestration around published Media3 and Danmaku APIs. */
public final class PlaybackFragment extends Fragment
        implements MainActivity.BackHandler, ScreenEvents.Listener {
    public AppCompatTextView f9689A0, f9692D0, E0;
    public AppCompatImageView f9690B0;
    public LinearLayoutCompat f9691C0, f9707z0;
    public InteractionVideoHandleView f9693F0;
    public DebugTextViewHelper f9696I0;
    public boolean f9697K0;
    public MyPlayerView playerView;
    public ExoPlayer player;
    public TextClock f9701t0;
    public ProgressBar f9702u0;
    public RecyclerView f9704w0;
    public ConstraintLayout f9705x0;
    public RelatedVideosAdapter f9706y0;
    public final PlaybackCoordinator coordinator = new PlaybackCoordinator(this);
    public final AppState appState = AppController.state();
    public final Handler playbackHandler = new Handler(Looper.getMainLooper());
    public final Runnable progressTicker = this::tick;
    private boolean alignStart, destroyed, terminalHandled, resumeWhenShown, started, pendingPlayback, pausedByHome;
    private long heatCid;
    private int playingTicks;
    private float[] heatTimes;
    private boolean playbackEverStarted;
    private long liveChatGeneration;
    private com.xx.blbl.playback.RemoteSession remoteSession;
    private List<DanmakuItemData> pendingDmData;
    private boolean pendingDmReset;
    private boolean verificationRequired;
    private AlertDialog verificationDialog;
    public final Player.Listener playerListener =
            new Player.Listener() {
                @Override
                public void onIsPlayingChanged(boolean playing) {
                    if (PlaybackFragment.this.playerView == null) return;
                    PlaybackFragment.this.playerView.setKeepScreenOn(playing);
                    if (playing && canPlay()) {
                        flushPendingDm();
                        PlaybackFragment.this.playerView.startDm();
                        PlaybackFragment.this.playerView.seekDmTo(
                                PlaybackFragment.this.player.getCurrentPosition());
                    } else PlaybackFragment.this.playerView.pauseDm();
                    showClock(!playing);
                    c0(playing ? 3 : 2);
                }

                @Override
                public void onPlaybackStateChanged(int state) {
                    if (state == Player.STATE_READY) {
                        terminalHandled = false;
                        liveTries = 0;
                        playbackHandler.removeCallbacks(liveStuck);
                        j0(null);
                        reconnecting = false;
                    }
                    if (state == Player.STATE_ENDED && !terminalHandled) {
                        terminalHandled = true;
                        if (rejoinLive()) return;
                        if (f9705x0 == null || f9705x0.getVisibility() != View.VISIBLE)
                            PlaybackFragment.this.coordinator.playNext(false);
                        if (PlaybackFragment.this.coordinator.f12306t0 && f9693F0 != null)
                            f9693F0.d();
                    }
                }

                @Override
                public void onTracksChanged(Tracks tracks) {
                    if (coordinator.f12278V == 2 && !tracks.isEmpty()) {
                        playbackHandler.removeCallbacks(liveStuck);
                        playbackHandler.postDelayed(liveStuck, 8000);
                    }
                    if (!alignStart || tracks.isEmpty()) return;
                    alignStart = false;
                    // The first seek came before the keyframe index, so it could not use it.
                    player.seekTo(player.getCurrentPosition());
                }

                @Override
                public void onPlayerError(PlaybackException error) {
                    recover(error);
                }

                @Override
                public void onPlaybackParametersChanged(PlaybackParameters parameters) {
                    if (!coordinator.speedChangesAudio(parameters.speed)) return;
                    // A reused audio output keeps timing Dolby by the previous speed.
                    suspendPlayer();
                    restoreVisibleSource();
                }

                @Override
                public void onVideoSizeChanged(VideoSize size) {
                    if (f9693F0 != null) f9693F0.setVideoViewport(size.width, size.height);
                }
            };

    private boolean reconnecting;
    private long addressRenewedAt = -60_000;
    private final Runnable reconnect = () -> {
        if (this.player != null && this.player.getPlayerError() != null) this.player.prepare();
    };

    /** Goes on from the same position once the network is back or the address is renewed. */
    private void recover(PlaybackException error) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) {
            reconnecting = true;
            j0(n(R.string.playback_reconnecting));
            this.playbackHandler.removeCallbacks(reconnect);
            this.playbackHandler.postDelayed(reconnect, 3000);
        } else if (this.coordinator.f12278V == 2) {
            boolean tooMuch = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                    || error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                    || error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED;
            if (tooMuch) lowerLiveQuality();
            else rejoinLive();
        } else if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                && now - addressRenewedAt > 60_000) {
            // Bilibili's media addresses expire, for example during a long pause.
            addressRenewedAt = now;
            this.coordinator.f12289d0 = this.player.getCurrentPosition();
            this.coordinator.loadCurrentMedia();
        } else if (!pictureFailed(error) || !changeCodec()) j0(failureMessage(error));
    }

    /** What to do about it, and the code for a report. Pressing play tries again. */
    private String failureMessage(PlaybackException error) {
        int advice = pictureFailed(error) ? R.string.decoder_stuck
                : error.errorCode >= PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                                && error.errorCode < PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                        ? R.string.playback_not_loading
                : error.errorCode >= PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                                && error.errorCode < PlaybackException.ERROR_CODE_DRM_UNSPECIFIED
                        ? R.string.sound_failed
                : R.string.playback_interrupted;
        return getString(R.string.playback_failed, n(advice), error.errorCode);
    }

    private static boolean pictureFailed(PlaybackException error) {
        androidx.media3.common.Format format =
                error instanceof androidx.media3.exoplayer.ExoPlaybackException
                        ? ((androidx.media3.exoplayer.ExoPlaybackException) error).rendererFormat : null;
        return format != null
                && androidx.media3.common.MimeTypes.isVideo(format.sampleMimeType)
                && error.errorCode >= PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                && error.errorCode <= PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED;
    }

    /** Not every device decodes every codec it lists; Bilibili offers most videos in three. */
    private boolean changeCodec() {
        if (!this.coordinator.tryNextVideoCodec()) return false;
        toast("画面放不出来，已换一种编码");
        changeTracks();
        return true;
    }

    private final Runnable restart = () -> {
        if (q()) this.coordinator.reload();
    };
    private boolean requestFailed;

    /** Asks again for a video that never started. */
    public void retry() {
        if (!requestFailed || loaded()) return;
        requestFailed = false;
        this.playbackHandler.removeCallbacks(restart);
        j0(null);
        this.coordinator.reload();
    }

    /** False while a video is only asked for, also when the player of the one before is kept. */
    public boolean loaded() {
        return this.player != null && this.player.getMediaItemCount() > 0;
    }

    public void stopVideo() {
        a0();
        this.playbackHandler.removeCallbacks(restart);
        if (this.player != null) {
            this.player.pause();
            // In this order: a player that loses its video before it stops reports the end of it.
            this.player.stop();
            this.player.clearMediaItems();
        }
        requestFailed = false;
        pendingDmData = null;
        if (E0 != null) E0.setVisibility(View.GONE);
        if (f9702u0 != null) f9702u0.setProgress(0);
        if (this.playerView != null) this.playerView.initDmPlayer();
    }

    /** Some decoders take a stream that is too large for them and never return a picture. */
    private final Runnable liveStuck = () -> {
        if (canPlay() && this.coordinator.f12278V == 2 && this.player != null
                && this.player.getPlaybackState() == Player.STATE_BUFFERING) lowerLiveQuality();
    };

    /** Rooms stream up to 4K as their original quality, which small devices cannot decode. */
    private void lowerLiveQuality() {
        LiveQualityModel lower = PlayerUiLogic.lowerLiveQuality(
                this.coordinator.liveQualities, this.coordinator.liveQuality);
        if (lower == null) {
            showPlaybackRequestError(n(R.string.live_too_large));
            return;
        }
        toast("这个画质放不出来，换成" + lower.getDesc());
        askLive(lower.getQn());
    }

    private void askLive(int quality) {
        this.coordinator.liveQuality = quality;
        this.coordinator.network().getLiveUrl(this.coordinator.video.getAid(), quality,
                new PlayerMetadataCallback(this.coordinator, 0));
    }

    private int liveTries;

    /** A live stream stops when its server or the streamer reconnects. Tries for two minutes. */
    private boolean rejoinLive() {
        if (this.coordinator.f12278V != 2) return false;
        boolean again = liveTries < 12;
        reconnecting = true;
        j0(n(again ? R.string.live_reconnecting : R.string.live_stopped));
        this.playbackHandler.removeCallbacks(restart);
        if (again) this.playbackHandler.postDelayed(restart, liveTries++ == 0 ? 0 : 10_000);
        return again;
    }

    /** A room also reads as off air while its streamer reconnects, so one that was playing is asked again. */
    public void showLiveOffAir() {
        showPlaybackRequestError(n(R.string.live_off_air));
        if (liveTries == 0 || liveTries >= 12) return;
        liveTries++;
        this.playbackHandler.removeCallbacks(restart);
        this.playbackHandler.postDelayed(restart, 10_000);
    }

    /** Asks again until the network is back. Other failures would only repeat. */
    public boolean retryStart(Throwable failure) {
        if (!(failure instanceof java.net.SocketException
                || failure instanceof java.net.UnknownHostException
                || failure instanceof java.io.InterruptedIOException)) return false;
        if (f9702u0 != null) f9702u0.setVisibility(View.GONE);
        j0(n(R.string.playback_reconnecting));
        this.playbackHandler.removeCallbacks(restart);
        this.playbackHandler.postDelayed(restart, 3000);
        return true;
    }

    public MainActivity h() {
        return getActivity() instanceof MainActivity ? (MainActivity) getActivity() : null;
    }

    public Context j() {
        return getContext();
    }

    public android.content.res.Resources m() {
        return getResources();
    }

    public String n(int resource) {
        return getString(resource);
    }

    public boolean q() {
        return isAdded() && !destroyed;
    }

    public boolean t() {
        return isVisible();
    }

    public void Q(Bundle arguments) {
        setArguments(arguments);
    }

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        x(saved);
    }

    public void x(Bundle saved) {
        Bundle arguments = getArguments();
        PlaybackCoordinator state = this.coordinator;
        if (arguments != null) {
            Serializable value = arguments.getSerializable("model");
            if (value instanceof VideoModel) state.video = (VideoModel) value;
            state.f12289d0 = arguments.getLong("progress", 0);
            state.f12290e0 = arguments.getInt("startEpisode", 0);
            Serializable list = arguments.getSerializable("list");
            if (list instanceof List) state.f12273Q = (List) list;
            if (state.video != null && state.video.getProgress() != 0)
                state.f12289d0 = state.video.getProgress();
            state.resume = arguments.getBoolean("resume", state.f12289d0 == 0);
            // Negative in the history of a video watched to the end: play it from the start.
            state.f12289d0 = Math.max(0, state.f12289d0);
            state.resumeAnyPart = arguments.getBoolean("anyPart",
                    state.resume && state.video != null && state.video.getCid() == 0);
        }
        VideoModel playing = saved == null ? null
                : com.xx.blbl.platform.ContinueWatching.decode(saved.getString("playing"));
        if (playing != null) {
            state.video = playing;
            state.f12289d0 = playing.getProgress();
            state.f12290e0 = 0;
            state.resume = state.resumeAnyPart = false;
            state.f12273Q = after(state.f12273Q, state.video);
        }
        state.context = getContext();
        state.f12268K = this.appState.signedIn ? VideoQuality.Q1080P : VideoQuality.Q720P;
    }

    /** The arguments name the video that was opened, which may not be the one playing now. */
    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        PlaybackCoordinator now = this.coordinator;
        if (now.f12278V != 2)
            state.putString("playing", com.xx.blbl.platform.ContinueWatching.encode(now.video,
                    this.player == null ? now.f12289d0 : this.player.getCurrentPosition()));
    }

    /** What is left of the list once this video plays. */
    static List after(List list, VideoModel video) {
        if (list == null) return null;
        for (int i = 0; i < list.size(); i++)
            if (((VideoModel) list.get(i)).getAid() == video.getAid())
                return new ArrayList(list.subList(i + 1, list.size()));
        return list;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup parent, Bundle saved) {
        return y(inflater, parent, saved);
    }

    public View y(LayoutInflater inflater, ViewGroup parent, Bundle saved) {
        return inflater.inflate(R.layout.fragment_video_player, parent, false);
    }

    @Override
    public void onViewCreated(View view, Bundle saved) {
        super.onViewCreated(view, saved);
        I(view);
    }

    public void I(View view) {
        destroyed = false;
        this.playerView = view.findViewById(R.id.playerView);
        f9705x0 = view.findViewById(R.id.view_related);
        f9704w0 = view.findViewById(R.id.recyclerViewRelated);
        f9706y0 = new RelatedVideosAdapter();
        if (f9704w0 != null) {
            f9704w0.setLayoutManager(
                    new GridLayoutManager(requireContext(), 1, RecyclerView.HORIZONTAL, false));
            f9704w0.setAdapter(f9706y0);
        }
        f9707z0 = view.findViewById(R.id.view_next);
        f9689A0 = view.findViewById(R.id.text_next);
        f9690B0 = view.findViewById(R.id.imageView_next);
        f9691C0 = view.findViewById(R.id.view_debug);
        f9692D0 = view.findViewById(R.id.text_debug);
        E0 = view.findViewById(R.id.text_subtitle);
        f9701t0 = view.findViewById(R.id.text_clock);
        f9702u0 = view.findViewById(R.id.bottom_progress_bar);
        View closeRelated = view.findViewById(R.id.button_close_related);
        if (closeRelated != null) {
            closeRelated.setBackground(
                    com.xx.blbl.ui.view.exoplayer.MyPlayerSettingView.roundButton(requireContext()));
            closeRelated.setOnClickListener(v -> l0(false));
        }
        this.coordinator.loadPreferences();
        this.playerView.setPremiumMember(this.appState.premiumMember);
        this.playerView.getAppController().setDisableRelatedKey(this.appState.simpleRemoteKeys);
        this.playerView.setOnPlayerSettingChange(
                new OnPlayerSettingChange() {
                    public void onAudioChange(int index) {
                        S(PlaybackFragment.this, index);
                        closeSettings();
                    }

                    public void onSubtitleChange(int index) {
                        PlaybackFragment.this.coordinator.chooseSubtitle(index);
                        closeSettings();
                    }

                    public void onVideoCodecChange(int index) {
                        U(PlaybackFragment.this, index);
                        closeSettings();
                    }

                    public void onVideoQualityChange(int index) {
                        T(PlaybackFragment.this, index);
                        closeSettings();
                    }
                });
        this.playerView.setOnVideoSettingChangeListener(new VideoActions());
        this.playerView.setControllerVisibilityListener(
                (MyPlayerView.ControllerVisibilityListener)
                        visibility -> {
                            if (E0 != null
                                    && E0.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                                FrameLayout.LayoutParams params =
                                        (FrameLayout.LayoutParams) E0.getLayoutParams();
                                params.bottomMargin =
                                        Math.round(
                                                m().getDimension(
                                                                visibility == View.VISIBLE
                                                                        ? R.dimen.px300
                                                                        : R.dimen.px60));
                                E0.setLayoutParams(params);
                            }
                            if (f9702u0 != null)
                                f9702u0.setVisibility(
                                        this.coordinator.f12292f0 && visibility != View.VISIBLE
                                                ? View.VISIBLE
                                                : View.GONE);
                            showClock(visibility == View.VISIBLE);
                        });
        f9706y0.f10351b =
                (clicked, position) -> {
                    List<VideoModel> related = this.coordinator.f12272P;
                    if (related != null && position >= 0 && position < related.size()) {
                        this.coordinator.leaveVideo();
                        this.coordinator.video = related.get(position);
                        this.coordinator.loadVideoDetails();
                        l0(false);
                    }
                };
        f9693F0 = view.findViewById(R.id.interaction_view);
        f9693F0.setCallback(
                new InteractionVideoHandleView.Callback() {
                    public void onPauseVideo() {
                        if (PlaybackFragment.this.player != null)
                            PlaybackFragment.this.player.pause();
                    }

                    public void onChoice(InteractionEdgeQuestionChoiceModel choice) {
                        if (PlaybackFragment.this.coordinator.video != null
                                && choice.getCid() != 0) {
                            PlaybackFragment.this.coordinator.video.setCid(choice.getCid());
                            PlaybackFragment.this.coordinator.f12309v0 = choice.getId();
                            PlaybackFragment.this.coordinator.f12289d0 = 0;
                            PlaybackFragment.this.coordinator.requestVodPlayback();
                        }
                    }
                });
        this.playerView.showHideFfRe(this.coordinator.o0);
        this.playerView.showHideNextPrevious(this.coordinator.f12302p0);
        this.playerView.showHideDmSwitchButton(this.coordinator.f12293g0);
        this.playerView.setSeekSecond(this.coordinator.f12296j0);
        f9691C0.setVisibility(this.coordinator.f12300n0 ? View.VISIBLE : View.GONE);
        E0.setTextSize(0, this.coordinator.f12305s0);
        f9702u0.setVisibility(this.coordinator.f12292f0 ? View.VISIBLE : View.GONE);
        this.coordinator.loadVideoDetails();
    }

    private void closeSettings() {
        if (this.playerView != null) this.playerView.showHideSettingView(false);
    }

    public void toast(String message) {
        if (getContext() != null) Toasts.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }

    public DefaultDataSource.Factory X() {
        return new DefaultDataSource.Factory(requireContext(), http());
    }

    private DefaultHttpDataSource.Factory http() {
        boolean live = this.coordinator.f12278V == 2;
        Map<String, String> headers = new HashMap<>();
        headers.put("Origin", live ? "https://live.bilibili.com/" : "https://www.bilibili.com/");
        VideoModel video = this.coordinator.video;
        String referer = live ? "https://live.bilibili.com/" : "https://www.bilibili.com/";
        if (video != null) {
            if (live && !TextUtils.isEmpty(video.getRedirect_url()))
                referer = video.getRedirect_url();
            else if (!live && !TextUtils.isEmpty(video.getBvid()))
                referer += "video/" + video.getBvid();
        }
        headers.put("Referer", referer);
        com.xx.blbl.network.PlaybackLog.print("cdn request headers=" + headers
                + " cookie=" + (java.net.CookieHandler.getDefault() == null ? "none" : "handler")
                + " ua=" + AppController.network().getCurrentUA());
        return new DefaultHttpDataSource.Factory()
                .setUserAgent(AppController.network().getCurrentUA())
                .setAllowCrossProtocolRedirects(true)
                .setDefaultRequestProperties(headers);
    }

    private static final androidx.media3.common.AudioAttributes MOVIE_SOUND =
            new androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build();

    private void ensurePlayer() {
        if (this.player != null) return;
        this.player =
                new ExoPlayer.Builder(requireContext())
                        .setMediaSourceFactory(new DefaultMediaSourceFactory(X()))
                        .setLoadControl(loadControl())
                        .setSeekParameters(NEAR_KEYFRAME)
                        .setSeekBackIncrementMs(this.coordinator.f12296j0 * 1000L)
                        .setSeekForwardIncrementMs(this.coordinator.f12296j0 * 1000L)
                        .setAudioAttributes(MOVIE_SOUND, true)
                        .setHandleAudioBecomingNoisy(true)
                        .build();
        // Keeps the decoder for the next video. Android 7 leaks memory with every new one.
        this.player.setForegroundMode(true);
        this.player.addListener(this.playerListener);
        this.player.addAnalyticsListener(new com.xx.blbl.playback.PlaybackDiagnostics());
        this.playerView.setPlayer(this.player);
        remoteSession = new com.xx.blbl.playback.RemoteSession(requireContext(), this.player,
                () -> this.coordinator.playNext(true), this::previous, this::retry);
        describeSession();
    }

    /**
     * A seek may land on a keyframe up to 2.5 s away: the TV takes 0.35 s to decode each second of
     * 4K60 in between. The range is under the 5 s step, so a step always moves.
     */
    private static final SeekParameters NEAR_KEYFRAME = new SeekParameters(2_500_000, 2_500_000);

    /**
     * Up to five minutes ahead within 1/32 of the TV's memory. With 128 MB of buffer, Android
     * killed the app during 4K on a TV with 1.7 GB.
     */
    private DefaultLoadControl loadControl() {
        android.app.ActivityManager.MemoryInfo memory = new android.app.ActivityManager.MemoryInfo();
        ((android.app.ActivityManager)
                        requireContext().getSystemService(android.content.Context.ACTIVITY_SERVICE))
                .getMemoryInfo(memory);
        int bytes = (int) Math.min(128L << 20,
                Math.min(memory.totalMem / 32, Runtime.getRuntime().maxMemory() / 3));
        return new DefaultLoadControl.Builder()
                .setBufferDurationsMs(300_000, 300_000, 1_000, 2_000)
                .setTargetBufferBytes(bytes)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build();
    }

    private MediaSource source(String url) {
        return new DefaultMediaSourceFactory(X()).createMediaSource(MediaItem.fromUri(url));
    }

    /** Video on demand only: a live stream has no end, so it cannot be split into ranges. */
    private DataSource.Factory ranged(String url, int connections) {
        return ParallelRangeDataSource.factory(
                this.coordinator.mirrors(url), connections, http());
    }

    private void startDash(String videoUrl, String audioUrl, long position) {
        MediaSource video =
                new DefaultMediaSourceFactory(ranged(videoUrl, 8), DashVideoExtractor.FACTORY)
                        .createMediaSource(MediaItem.fromUri(videoUrl));
        start(TextUtils.isEmpty(audioUrl) ? video : new MergingMediaSource(video,
                        new DefaultMediaSourceFactory(ranged(audioUrl, 2), DashVideoExtractor.FACTORY)
                                .createMediaSource(MediaItem.fromUri(audioUrl))),
                position);
        playerView.selectVideoCodec(coordinator.playingVideoCodec);
    }

    private void start(MediaSource source, long position) {
        if (!canPlay()) {
            pendingPlayback = true;
            return;
        }
        ensurePlayer();
        this.playbackHandler.removeCallbacks(restart);
        requestFailed = false;
        terminalHandled = false;
        stallShown = false;
        stall.reset();
        this.playerView.setCustomErrorMessage(null);
        // A failure before had hidden it.
        if (this.coordinator.f12292f0 && !this.playerView.isControllerFullyVisible())
            f9702u0.setVisibility(View.VISIBLE);
        this.player.setMediaSource(source);
        alignStart = position > 0;
        this.player.prepare();
        if (position > 0) this.player.seekTo(position);
        // Faster than live runs out of video and stops every few seconds.
        this.player.setPlaybackSpeed(this.coordinator.f12278V == 2 ? 1 : this.coordinator.f12271O);
        this.player.play();
        this.playerView.setKeepScreenOn(true);
        this.playerView.requestFocus();
        if (!playbackEverStarted && position > 1) {
            toast(n(R.string.tv_resumed_position));
        }
        playbackEverStarted = true;
    }

    private void changeTracks() {
        String video = this.coordinator.selectedVideoUrl();
        if (TextUtils.isEmpty(video) || !loaded()) return;
        long position = this.player.getCurrentPosition();
        startDash(video, this.coordinator.selectedAudioUrl(), position);
    }

    public static void S(PlaybackFragment fragment, int index) {
        if (index < 0 || index >= fragment.coordinator.f12266I.size()) return;
        fragment.coordinator.f12288c0 = (AudioQuality) fragment.coordinator.f12266I.get(index);
        fragment.coordinator.f12269L = fragment.coordinator.f12288c0;
        fragment.changeTracks();
    }

    public static void T(PlaybackFragment fragment, int index) {
        PlaybackCoordinator state = fragment.coordinator;
        if (index < 0 || index >= state.f12265H.size()) return;
        state.f12316z = index;
        state.f12268K = (VideoQuality) state.f12265H.get(index);
        state.f12297k0 = state.f12268K;
        if (fragment.player != null) state.f12289d0 = fragment.player.getCurrentPosition();
        if (state.f12268K.getCode() > 64 && !fragment.appState.premiumMember)
            fragment.toast(fragment.n(R.string.change_resolution_need_vip));
        state.loadCurrentMedia();
    }

    public static void U(PlaybackFragment fragment, int index) {
        if (index < 0 || index >= fragment.coordinator.availableVideoCodecs.size()) return;
        fragment.coordinator.requestedVideoCodec = fragment.coordinator.availableVideoCodecs.get(index);
        fragment.changeTracks();
    }

    public void Y(PlayInfoModel info) {
        if (info == null) return;
        PlaybackCoordinator state = this.coordinator;
        state.playInfo = info;
        if (!canPlay()) {
            pendingPlayback = true;
            return;
        }
        pendingPlayback = false;
        this.playerView.showHideLiveSettingButton(false);
        this.playerView.showSettingButton(true);
        ArrayList<VideoQuality> qualities = new ArrayList<>();
        if (info.getAccept_quality() != null)
            for (Integer value : info.getAccept_quality())
                for (VideoQuality quality : VideoQuality.values())
                    if (value != null && value == quality.getCode() && quality.getCode() > 32
                            && (value != 127 || PlaybackCoordinator.decodes8K()))
                        qualities.add(quality);
        if (qualities.size() > state.f12265H.size()) {
            state.f12265H.clear();
            state.f12265H.addAll(qualities);
        }
        if (!state.f12265H.isEmpty()) this.playerView.setQualities(state.f12265H);
        ArrayList<AudioQuality> audios = new ArrayList<>();
        DashInfoModel dash = info.getDash();
        if (dash != null && dash.getAudio() != null)
            for (DashMediaModel audio : dash.getAudio())
                for (AudioQuality quality : AudioQuality.values())
                    if (audio.getId() == quality.getCode() && !audios.contains(quality))
                        audios.add(quality);
        // The best first, as in the list of picture qualities.
        java.util.Collections.sort(audios, (a, b) -> b.getCode() - a.getCode());
        if (dash != null && dash.getDolby() != null && dash.getDolby().getAudio() != null
                && !dash.getDolby().getAudio().isEmpty())
            audios.add(0, AudioQuality.DolbyAtoms);
        if (dash != null && dash.getFlac() != null && dash.getFlac().getAudio() != null)
            audios.add(0, AudioQuality.Lossless);
        state.f12266I = audios;
        this.playerView.setAudiosSelect(audios);
        state.f12288c0 = state.f12269L;
        this.playerView.setVideoCodec(state.availableVideoCodecs);
        String videoUrl = state.selectedVideoUrl(), audioUrl = null;
        if (!TextUtils.isEmpty(videoUrl)) {
            audioUrl = state.selectedAudioUrl();
            startDash(videoUrl, audioUrl, state.f12306t0 ? 0 : state.f12289d0);
        } else if (state.videoSegments != null && !state.videoSegments.isEmpty()) {
            ArrayList<MediaSource> segments = new ArrayList<>();
            for (Object item : state.videoSegments) {
                String url = ((VideoSegmentModel) item).getUrl();
                segments.add(new DefaultMediaSourceFactory(ranged(url, 8))
                        .createMediaSource(MediaItem.fromUri(url)));
            }
            start(
                    new ConcatenatingMediaSource(segments.toArray(new MediaSource[0])),
                    state.f12289d0);
            this.playerView.selectVideoCodec(null);
            this.playerView.setShowMultiWindowTimeBar(true);
        } else {
            j0(n(R.string.playback_no_stream));
            return;
        }
        if (state.f12289d0 > 0) state.f12289d0 = 1;
        this.playerView.setPlaySpeed(state.f12271O);
        VideoQuality playing = state.f12268K;
        for (VideoQuality quality : VideoQuality.values())
            if (quality.getCode() == info.getQuality()) playing = quality;
        this.playerView.selectQuality(playing);
        d0(state.f12288c0);
        VideoModel video = state.video;
        this.playerView.setShowHideOwnerInfo(
                video != null
                        && video.getOwner() != null
                        && !TextUtils.isEmpty(video.getOwner().getMid()));
        state.f12277U = 1;
        state.f12315y0 = false;
        if (video != null) {
            loadHeat(video.getCid());
            this.playerView.loadSeekPreview(video.getAid(), video.getCid());
        }
        if (video != null)
            state.network()
                    .getVideoCommentWbi(
                            video.getCid(),
                            video.getAid(),
                            1,
                            new DanmakuSegmentCallback(state, video));
        this.playbackHandler.removeCallbacks(this.progressTicker);
        this.playbackHandler.postDelayed(this.progressTicker, 100);
        if (state.f12300n0) {
            if (f9696I0 != null) f9696I0.stop();
            f9696I0 = new DebugTextViewHelper(this.player, f9692D0);
            if (!TextUtils.isEmpty(videoUrl)) f9696I0.setVideoUrl(Uri.parse(videoUrl).getHost());
            if (!TextUtils.isEmpty(audioUrl)) f9696I0.setAudioUrl(Uri.parse(audioUrl).getHost());
            f9696I0.start();
        }
    }

    public void Z() {
        if (!canPlay()) {
            pendingPlayback = true;
            return;
        }
        pendingPlayback = false;
        MyPlayerView view = this.playerView;
        view.setShowHideOwnerInfo(false);
        view.showSettingButton(false);
        view.showHideEpisodeButton(false);
        view.showHideActionButton(false);
        view.showHideSubtitleButton(false);
        view.showHideFfRe(false);
        view.showHideNextPrevious(false);
        view.showHideRelatedButton(false);
        view.showHideRepeatButton(false);
        view.showHideLiveSettingButton(true);
        VideoModel video = this.coordinator.video;
        if (video != null) {
            h0(video.getTitle());
            g0(
                    video.getOwner() == null ? null : video.getOwner().getName(),
                    n(R.string.living),
                    null,
                    null);
        }
        this.coordinator.f12292f0 = false;
        f9702u0.setVisibility(View.GONE);
        List<LiveDUrlModel> streams = this.coordinator.liveStreams;
        if (streams != null && !streams.isEmpty()) start(source(streams.get(0).getUrl()), 0);
        view.initDmPlayer();
        if (this.player != null && this.player.isPlaying()) view.startDm();
        showClock(false);
        requestLiveChat();
    }

    public void a0() {
        PlaybackCoordinator state = this.coordinator;
        VideoModel video = state.video;
        if (video != null && loaded()) {
            long progress = this.player.getCurrentPosition() + 1;
            keepProgress();
            if (state.f12278V == 1
                    && state.e != null
                    && state.f12280X >= 0
                    && state.f12280X < state.e.size())
                ScreenEvents.post(
                        "playEpisode|"
                                + video.getEpid()
                                + "|"
                                + progress
                                + "|"
                                + ((EpisodeModel) state.e.get(state.f12280X)).getTitle());
            else if (state.f12278V == 0)
                ScreenEvents.post(
                        "playUgc|" + video.getAid() + "|" + video.getCid() + "|" + progress);
        }
        c0(2);
    }

    private void keepProgress() {
        if (this.coordinator.f12278V != 2)
            com.xx.blbl.platform.ContinueWatching.save(this.coordinator.video,
                    this.player.getCurrentPosition() + 1, this.player.getDuration());
    }

    @Override
    public boolean handleBack() {
        return b0();
    }

    public boolean b0() {
        if (f9697K0) {
            a0();
            return false;
        }
        if (this.playerView != null && this.playerView.dismissSettingsOnBack()) return true;
        if (f9705x0 != null && f9705x0.getVisibility() == View.VISIBLE) {
            l0(false);
            return true;
        }
        if (this.playerView != null && this.playerView.isControllerFullyVisible()) {
            this.playerView.hideController();
            return true;
        }
        a0();
        return false;
    }

    public void c0(int action) {
        if (!loaded() || this.coordinator.f12278V == 2 || this.coordinator.video == null)
            return;
        PlaybackCoordinator state = this.coordinator;
        state.network()
                .playHeartbeat(
                        state.video,
                        state.settings.userId,
                        this.player.getCurrentPosition() / 1000L,
                        action,
                        state.f12304r0,
                        state.f12279W,
                        new NetResultCallback<BaseResponse<String>>() {
                            public void onFailure(Throwable error) {
                                android.util.Log.d("BBLL", "Heartbeat failed", error);
                            }

                            public void onResponse(BaseResponse<String> value) {}
                        });
    }

    public void d0(AudioQuality quality) {
        if (q() && this.playerView != null) this.playerView.selectAudio(quality);
    }

    public void e0(List data) {
        e0(data, false);
    }

    public void e0(List data, boolean reset) {
        if (!q() || this.playerView == null) return;
        pendingDmData = new ArrayList<DanmakuItemData>(data);
        pendingDmReset |= reset;
        flushPendingDm();
    }

    private void flushPendingDm() {
        if (!canPlay() || pendingDmData == null) return;
        if (pendingDmReset) this.playerView.initDmPlayer();
        this.playerView.updateDmData(pendingDmData);
        pendingDmData = null;
        pendingDmReset = false;
        if (this.player != null) this.playerView.seekDmTo(this.player.getCurrentPosition());
        if (this.player != null && this.player.isPlaying()) this.playerView.startDm();
        else this.playerView.pauseDm();
    }

    public void f0(String title, String cover) {
        if (!q()) return;
        f9689A0.setText(title);
        f9690B0.setVisibility(TextUtils.isEmpty(cover) ? View.GONE : View.VISIBLE);
        if (!TextUtils.isEmpty(cover)) ImageLoader.loadThumbnail(cover, f9690B0);
    }

    public void g0(String owner, String suffix, Long views, Long published) {
        if (!q() || this.playerView == null) return;
        List<String> parts = new ArrayList<>();
        if (!TextUtils.isEmpty(owner)) parts.add(owner);
        if (views != null && views > 0) parts.add(getString(R.string.view_, DisplayFormat.f(views)));
        if (published != null && published > 0) {
            Date date = new Date(published * 1000);
            String format =
                    date.getYear() == new Date().getYear() ? "MM月dd日 HH:mm" : "yyyy年MM月dd日 HH:mm";
            parts.add(
                    getString(
                            R.string.publish_at,
                            new SimpleDateFormat(format, Locale.CHINA).format(date)));
        }
        if (suffix != null) parts.add(suffix);
        this.playerView.setSubTitle(TextUtils.join(" · ", parts));
    }

    public void h0(String title) {
        if (q() && this.playerView != null) this.playerView.setTitle(title);
        shownTitle = title;
        describeSession();
    }

    private String shownTitle;

    private void describeSession() {
        VideoModel video = this.coordinator.video;
        if (remoteSession == null || video == null) return;
        remoteSession.describe(
                shownTitle,
                video.getOwner() == null ? null : video.getOwner().getName(),
                TextUtils.isEmpty(video.getPic())
                        ? null
                        : ImageLoader.thumbnailRequest(video.getPic(), true).toStringUrl());
    }

    public void i0(ArrayList subtitles) {
        if (!q() || this.playerView == null) return;
        ArrayList<SubtitleInfoModel> rows = new ArrayList<>(subtitles);
        SubtitleInfoModel off = new SubtitleInfoModel();
        off.setId("-1");
        off.setLan_doc(n(R.string.off));
        off.setLan(n(R.string.off));
        rows.add(off);
        this.playerView.setSubtitles(rows);
        n0(!subtitles.isEmpty());
    }

    public void j0(String error) {
        if (q() && this.playerView != null) this.playerView.setCustomErrorMessage(error);
    }

    /** Not over a video that plays on while another quality loads. */
    public void showWaiting() {
        if (this.playerView != null && (this.player == null || !this.player.isPlaying()))
            this.playerView.showWaiting();
    }

    public void showPlaybackRequestError(String message) {
        if (f9702u0 != null) f9702u0.setVisibility(View.GONE);
        requestFailed = true;
        j0(loaded() ? message
                : getString(R.string.press_play_to_retry, message.replace("，请稍后重试", "")));
    }

    public void showPlaybackVerification() {
        verificationRequired = true;
        if (this.player != null) this.player.pause();
        if (f9702u0 != null) f9702u0.setVisibility(View.GONE);
        j0(n(R.string.playback_verification_message));
        presentPlaybackVerification();
    }

    public void clearPlaybackVerification() {
        if (!verificationRequired) return;
        verificationRequired = false;
        dismissPlaybackVerification();
        j0(null);
    }

    private void dismissPlaybackVerification() {
        AlertDialog dialog = verificationDialog;
        verificationDialog = null;
        if (dialog != null) dialog.dismiss();
    }

    private void presentPlaybackVerification() {
        if (!verificationRequired || verificationDialog != null || !canPlay() || !isResumed())
            return;
        Uri officialPage = officialVideoPage();
        AlertDialog.Builder builder =
                new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.playback_verification_title)
                        .setMessage(R.string.playback_verification_message)
                        .setNegativeButton(
                                R.string.playback_back_to_list,
                                (dialog, which) -> exitVerification())
                        .setNeutralButton(
                                R.string.playback_try_again,
                                (dialog, which) -> {
                                    clearPlaybackVerification();
                                    this.coordinator.loadCurrentMedia();
                                })
                        .setOnCancelListener(dialog -> exitVerification());
        if (officialPage != null) {
            builder.setPositiveButton(
                    R.string.playback_open_bilibili,
                    (dialog, which) -> {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, officialPage));
                        } catch (ActivityNotFoundException error) {
                            toast(n(R.string.playback_no_browser));
                            this.playbackHandler.post(this::presentPlaybackVerification);
                        }
                    });
        }
        AlertDialog dialog = builder.create();
        verificationDialog = dialog;
        dialog.setOnDismissListener(
                ignored -> {
                    if (verificationDialog == dialog) verificationDialog = null;
                });
        dialog.show();
    }

    private void exitVerification() {
        verificationRequired = false;
        f9697K0 = true;
        MainActivity activity = h();
        if (activity != null) activity.onBackPressed();
    }

    private Uri officialVideoPage() {
        VideoModel video = this.coordinator.video;
        if (video == null) return null;
        String id = video.getBvid();
        if (id == null || !id.matches("BV[A-Za-z0-9]{10}")) {
            if (video.getAid() <= 0) return null;
            id = "av" + video.getAid();
        }
        Uri.Builder url =
                new Uri.Builder()
                        .scheme("https")
                        .authority("www.bilibili.com")
                        .appendPath("video")
                        .appendPath(id);
        if (video.getPages() != null) {
            for (VideoPvModel page : video.getPages()) {
                if (page != null && page.getCid() == video.getCid() && page.getPage() > 1) {
                    url.appendQueryParameter("p", String.valueOf(page.getPage()));
                    break;
                }
            }
        }
        return url.build();
    }

    public void k0(boolean show) {
        if (!q() || f9707z0 == null) return;
        if (f9707z0.getVisibility() != (show ? View.VISIBLE : View.GONE)) {
            f9707z0.setVisibility(show ? View.VISIBLE : View.GONE);
            f9707z0.startAnimation(
                    AnimationUtils.loadAnimation(
                            requireContext(),
                            show ? R.anim.slide_in_to_right : R.anim.slide_out_to_right));
        }
        if (show)
            this.playbackHandler.postDelayed(
                    () -> {
                        if (q()) k0(false);
                    },
                    5000);
    }

    public void l0(boolean show) {
        if (!q()
                || f9705x0 == null
                || (show
                        && (this.coordinator.f12272P == null
                                || this.coordinator.f12272P.isEmpty()))) return;
        f9705x0.setVisibility(show ? View.VISIBLE : View.GONE);
        f9705x0.startAnimation(
                AnimationUtils.loadAnimation(
                        requireContext(), show ? R.anim.slide_up : R.anim.slide_down));
        if (show) {
            // The list covers the control bar, which would show through it.
            if (this.playerView != null) this.playerView.hideController();
            RecyclerFocus.request(f9704w0, 0);
        } else if (this.playerView != null) {
            this.playerView.showController();
            this.playerView.getAppController().requestPlayPauseFocus();
        }
    }

    public void m0(boolean show) {
        if (q() && this.playerView != null) this.playerView.showHideRelatedButton(show);
    }

    public void n0(boolean show) {
        if (q() && this.playerView != null) this.playerView.showHideSubtitleButton(show);
    }

    public void q0() {
        if (!q()) return;
        VideoModel video = this.coordinator.video;
        if (video == null) return;
        String suffix =
                TextUtils.isEmpty(this.coordinator.f12303q0)
                        ? null
                        : getString(R.string.watching_, this.coordinator.f12303q0);
        g0(
                video.getOwner() == null ? null : video.getOwner().getName(),
                suffix,
                video.getStat() == null ? null : video.getStat().getView(),
                video.getPubdate() != 0 ? video.getPubdate() : video.getPub_time());
    }

    public void updateEpisodeHeader() {
        if (!q()) return;
        PlaybackCoordinator state = this.coordinator;
        VideoModel video = state.video;
        if (video == null) return;
        h0(video.getTitle());
        q0();
        List<?> entries = state.episodeChoices();
        int current = state.currentEpisodeIndex(entries);
        state.f12280X = current;
        if (current < 0) return;
        Object entry = entries.get(current);
        String title;
        if (entry instanceof EpisodeModel) {
            EpisodeModel episode = (EpisodeModel) entry;
            title = TextUtils.isEmpty(episode.getLong_title())
                    ? episode.getTitle()
                    : episode.getLong_title();
        } else if (entry instanceof UgcEpisodeModel) {
            title = ((UgcEpisodeModel) entry).getTitle();
        } else {
            // The only part is often named after the uploaded file.
            title = entries.size() > 1 ? ((VideoPvModel) entry).getPart() : null;
        }
        if (!TextUtils.isEmpty(title) && !title.equals(video.getTitle()))
            h0(title + " ｜ " + video.getTitle());
    }

    private void showClock(boolean show) {
        if (f9701t0 != null)
            f9701t0.setVisibility(
                    show || ExtraSettings.enabled(ExtraSettings.CLOCK) ? View.VISIBLE : View.GONE);
        // Subtitles sit where the controls open.
        if (E0 != null) E0.setTranslationY(show ? -Look.px(300) : 0);
    }

    private void loadHeat(long cid) {
        if (cid == heatCid) return;
        heatCid = cid;
        heatTimes = null;
        this.playerView.setHeat(null, 0);
        if (!ExtraSettings.enabled(ExtraSettings.HEAT)) return;
        new Thread(() -> {
            float[] times = HeatBarView.load(cid);
            this.playbackHandler.post(() -> {
                if (cid == heatCid) heatTimes = times;
            });
        }, "heat-bar").start();
    }

    /** Each clip is skipped once, so going back into it plays it. */
    private void skipClip(long position) {
        PlayInfoModel info = this.coordinator.playInfo;
        if (this.coordinator.f12278V != 1 || info == null || info.getClips() == null
                || !ExtraSettings.enabled(ExtraSettings.SKIP)) return;
        for (PlayInfoModel.Clip clip : info.getClips()) {
            boolean opening = "CLIP_TYPE_OP".equals(clip.clipType);
            if ((!opening && !"CLIP_TYPE_ED".equals(clip.clipType))
                    || position < clip.start * 1000 || position >= clip.end * 1000 - 1000) continue;
            info.getClips().remove(clip);
            this.player.setSeekParameters(SeekParameters.EXACT);
            this.player.seekTo((long) (clip.end * 1000));
            this.player.setSeekParameters(NEAR_KEYFRAME);
            toast(opening ? "已跳过片头" : "已跳过片尾");
            return;
        }
    }

    private final StallWatch stall = new StallWatch();
    private boolean stallShown;

    /** A TV whose audio output hangs keeps saying "playing" while the picture stands still. */
    private void watchStall(long position) {
        boolean stuck = stall.stuck(position);
        if (stuck == stallShown) return;
        stallShown = stuck;
        j0(stuck ? n(R.string.playback_stuck) : null);
    }

    /** Some decoders take a stream and stop returning pictures, without an error. */
    private void watchDecoder() {
        if (this.player == null || !this.player.getPlayWhenReady()
                || this.player.getPlaybackState() != Player.STATE_BUFFERING
                || this.coordinator.f12278V == 2
                || this.player.getTotalBufferedDuration() < 10_000
                || !stall.stuck(this.player.getCurrentPosition())) return;
        stall.reset();
        if (!changeCodec()) j0(n(R.string.decoder_stuck));
    }

    private void tick() {
        if (!canPlay()) return;
        watchDecoder();
        if (this.player != null && this.player.isPlaying()) {
            long position = this.player.getCurrentPosition(), duration = this.player.getDuration();
            watchStall(position);
            if (this.coordinator.f12292f0 && duration > 0) {
                f9702u0.setMax((int) Math.min(Integer.MAX_VALUE, duration));
                f9702u0.setProgress((int) Math.min(Integer.MAX_VALUE, position));
            }
            if (heatTimes != null && duration > 0) {
                this.playerView.setHeat(heatTimes, duration);
                heatTimes = null;
            }
            skipClip(position);
            // Every 15 s, so a killed app or a power cut loses little.
            if (++playingTicks % 30 == 0) {
                keepProgress();
                c0(0);
            }
            VideoModel video = this.coordinator.video;
            if (this.coordinator.f12278V != 2
                    && !this.coordinator.f12315y0
                    && (position + 1000) / 360000 >= this.coordinator.f12277U
                    && video != null) {
                this.coordinator.f12277U++;
                this.coordinator
                        .network()
                        .getVideoCommentWbi(
                                video.getCid(),
                                video.getAid(),
                                this.coordinator.f12277U,
                                new DanmakuSegmentCallback(this.coordinator, video));
            }
            if (duration > 0
                    && duration - position < 12000
                    && !this.coordinator.f12281Y
                    && !this.coordinator.f12306t0
                    && this.appState.continuationMode != ContinuationPlayEnum.Disable.getOrder())
                previewNext();
            SubtitleModel active = null;
            if (this.coordinator.subtitleLines != null)
                for (Object row : this.coordinator.subtitleLines) {
                    SubtitleModel subtitle = (SubtitleModel) row;
                    if (subtitle.getFrom() * 1000 < position
                            && subtitle.getTo() * 1000 >= position) {
                        active = subtitle;
                        break;
                    }
                }
            E0.setVisibility(active == null ? View.GONE : View.VISIBLE);
            if (active != null) E0.setText(active.getContent());
            if (this.coordinator.f12306t0 && f9693F0 != null) f9693F0.f(position);
        }
        this.playbackHandler.postDelayed(this.progressTicker, 500);
    }

    private void previewNext() {
        PlaybackCoordinator state = this.coordinator;
        Object next = state.adjacentEpisode(1);
        if (next == null && state.f12278V == 0 && state.f12282Z) {
            List<VideoModel> list = null;
            if (this.appState.continuationMode == ContinuationPlayEnum.CurrentList.getOrder())
                list = state.f12273Q;
            else if (this.appState.continuationMode == ContinuationPlayEnum.Recommend.getOrder())
                list = state.f12272P;
            if (list != null && !list.isEmpty()) next = list.get(0);
        }
        if (next instanceof VideoModel)
            f0(((VideoModel) next).getTitle(), ((VideoModel) next).getPic());
        else if (next instanceof EpisodeModel) f0(((EpisodeModel) next).getLong_title(), null);
        else if (next instanceof VideoPvModel) f0(((VideoPvModel) next).getPart(), null);
        else if (next instanceof UgcEpisodeModel)
            f0(
                    ((UgcEpisodeModel) next).getTitle(),
                    ((UgcEpisodeModel) next).getArc() == null
                            ? null
                            : ((UgcEpisodeModel) next).getArc().getPic());
        else if (next instanceof VideoPvModel) f0(((VideoPvModel) next).getPart(), null);
        if (next != null) k0(true);
        state.f12281Y = true;
    }

    private void resumeAfterDialog(android.app.Dialog dialog, boolean resume) {
        dialog.setOnDismissListener(
                ignored -> {
                    if (this.player != null && resume) {
                        if (!isHidden()) this.player.play();
                        else resumeWhenShown = true;
                    }
                });
    }

    public static void V(PlaybackFragment fragment) {
        fragment.chooseEpisode();
    }

    public static void W(PlaybackFragment fragment) {
        VideoModel video = fragment.coordinator.video;
        if (!fragment.q() || video == null || video.getOwner() == null) return;
        boolean resume = fragment.player != null && fragment.player.getPlayWhenReady();
        if (fragment.player != null) fragment.player.pause();
        OwnerDialog dialog = new OwnerDialog(fragment.requireContext());
        dialog.bindOwner(video.getOwner(), video);
        dialog.f12067x.d =
                (ItemClickCallback)
                        (view, position) -> {
                            Object selected = dialog.f12067x.f10342b.get(position);
                            if (selected instanceof VideoModel) {
                                fragment.coordinator.leaveVideo();
                                dialog.setOnDismissListener(null);
                                fragment.coordinator.video = (VideoModel) selected;
                                fragment.coordinator.loadVideoDetails();
                                dialog.dismiss();
                            }
                        };
        fragment.resumeAfterDialog(dialog, resume);
        dialog.show();
    }

    private void chooseEpisode() {
        PlaybackCoordinator state = this.coordinator;
        if (!q() || state.video == null) return;
        java.util.LinkedHashMap<String, List<?>> groups =
                state.episodeGroups(n(R.string.choose_video_part));
        if (groups.isEmpty()) return;
        boolean resume = this.player != null && this.player.getPlayWhenReady();
        if (this.player != null) this.player.pause();
        AppCompatDialog dialog = new AppCompatDialog(requireContext(), R.style.DialogTheme);
        com.xx.blbl.platform.Look.apply(dialog.getContext());
        RecyclerFocus.catchUpIn(dialog);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        // By resource: inflating it without a parent drops the size set on its root.
        dialog.setContentView(R.layout.dialog_choose_episode);
        TextView title = dialog.findViewById(R.id.top_title);
        title.setText(state.d == null ? state.video.getTitle() : state.d.getTitle());
        RecyclerView recycler = dialog.findViewById(R.id.recyclerView);
        ((View) recycler.getParent()).setClipToOutline(true);
        // A few parts fit one below the other, with the whole width for their titles.
        boolean oneColumn = groups.size() > 1 || groups.values().iterator().next().size() <= 5;
        recycler.setLayoutManager(new GridLayoutManager(requireContext(), oneColumn ? 1 : 2));
        // The height must not change with the group under the focus.
        if (groups.size() > 1)
            ((View) recycler.getParent()).setMinimumHeight(com.xx.blbl.platform.Look.px(615));
        resumeAfterDialog(dialog, resume);
        dialog.show();

        LinearLayout column = dialog.findViewById(R.id.episode_groups);
        ((View) column.getParent()).setVisibility(groups.size() > 1 ? View.VISIBLE : View.GONE);
        TextView selected = null;
        List<?> shown = null;
        for (java.util.Map.Entry<String, List<?>> group : groups.entrySet()) {
            TextView row = (TextView) LayoutInflater.from(dialog.getContext())
                    .inflate(R.layout.cell_episode_group, column, false);
            row.setText(group.getKey().trim());
            row.setOnFocusChangeListener((view, focused) -> {
                if (focused && !view.isSelected()) {
                    selectGroup(column, view);
                    bindEpisodeChoices(dialog, recycler, group.getValue());
                }
            });
            row.setOnClickListener(view -> RecyclerFocus.request(
                    recycler, Math.max(0, state.currentEpisodeIndex(group.getValue()))));
            column.addView(row);
            if (shown == null
                    || (!(shown.get(0) instanceof VideoPvModel)
                            && state.currentEpisodeIndex(shown) < 0
                            && state.currentEpisodeIndex(group.getValue()) >= 0)) {
                selected = row;
                shown = group.getValue();
            }
        }
        selectGroup(column, selected);
        bindEpisodeChoices(dialog, recycler, shown);
        RecyclerFocus.request(recycler, Math.max(0, state.currentEpisodeIndex(shown)));
    }

    private static void selectGroup(LinearLayout column, View selected) {
        for (int i = 0; i < column.getChildCount(); i++)
            column.getChildAt(i).setSelected(column.getChildAt(i) == selected);
    }

    private void bindEpisodeChoices(
            AppCompatDialog dialog, RecyclerView recycler, List<?> entries) {
        PlaybackCoordinator state = this.coordinator;
        int current = state.currentEpisodeIndex(entries);
        EpisodeListAdapter adapter = new EpisodeListAdapter(entries, current, (clicked, position) -> {
            if (position < 0 || position >= entries.size()) return;
            // Closing the dialog would go on with the old episode until the new one arrives.
            dialog.setOnDismissListener(null);
            state.playEpisode(entries.get(position));
            dialog.dismiss();
        });
        recycler.setAdapter(adapter);
        recycler.scrollToPosition(Math.max(0, current));
    }

    private final class VideoActions implements OnVideoSettingChangeListener {
        public void onAspectRatioChange(int ratio) {
            PlaybackFragment.this.playerView.setResizeMode(ratio);
        }

        public void onAudioChange(int index) {
            S(PlaybackFragment.this, index);
        }

        public void onButtonClick(int action) {
            if (action == 0) V(PlaybackFragment.this);
            else if (action == 1) W(PlaybackFragment.this);
            else if (action == 3) l0(true);
            else if (action == 4) {
                f9697K0 = true;
                if (h() != null) h().onBackPressed();
            } else if (action == 5 && PlaybackFragment.this.player != null
                    && PlaybackFragment.this.coordinator.f12278V != 2) {
                PlaybackFragment.this.coordinator.f12289d0 = 0;
                PlaybackFragment.this.player.seekTo(0);
                PlaybackFragment.this.player.play();
                PlaybackFragment.this.playerView.showController();
            } else if (action == 6 && PlaybackFragment.this.coordinator.video != null) {
                new com.xx.blbl.ui.dialog.CommentsPanel(
                        requireContext(), PlaybackFragment.this.coordinator.video.getAid()).show();
            } else if (action == -1 && PlaybackFragment.this.coordinator.video != null) {
                VideoInfoDialog dialog = new VideoInfoDialog(requireContext());
                dialog.i(PlaybackFragment.this.coordinator.video);
                dialog.show();
            } else if (action == 2 && PlaybackFragment.this.coordinator.video != null) {
                boolean resume =
                        PlaybackFragment.this.player != null
                                && PlaybackFragment.this.player.getPlayWhenReady();
                if (PlaybackFragment.this.player != null) PlaybackFragment.this.player.pause();
                VideoActionsDialog dialog = new VideoActionsDialog(requireContext());
                VideoModel video = PlaybackFragment.this.coordinator.video;
                dialog.f12042L = video;
                dialog.j()
                        .hasLike(
                                video.getAid(),
                                video.getBvid(),
                                new VideoActionCallback(dialog, 1));
                dialog.j()
                        .hasCollection(
                                video.getAid(),
                                video.getBvid(),
                                new FavoriteActionCallback(dialog, 0));
                dialog.j()
                        .hasGiveCoin(
                                video.getAid(),
                                video.getBvid(),
                                new VideoActionCallback(dialog, 0));
                resumeAfterDialog(dialog, resume);
                dialog.show();
            }
        }

        public void onLiveQualityChange(int quality) {
            if (coordinator.video == null) return;
            coordinator.liveQualityPicked = true;
            askLive(quality);
        }

        public void onMenuDown() {
            if (PlaybackFragment.this.coordinator.f12278V == 1
                    || PlaybackFragment.this.coordinator.d != null) V(PlaybackFragment.this);
            else if (PlaybackFragment.this.coordinator.f12278V == 0) W(PlaybackFragment.this);
        }

        public void onNext() {
            PlaybackFragment.this.coordinator.playNext(true);
        }

        public void onPlay() {
            retry();
        }

        public void onPlaySpeedChange(float speed) {
            PlaybackFragment.this.coordinator.f12271O = speed;
        }

        public void onPrevious() {
            previous();
        }

        public void onResolutionChange(int index) {
            T(PlaybackFragment.this, index);
        }

        public void onSubtitleChange(int index) {
            PlaybackFragment.this.coordinator.chooseSubtitle(index);
        }

        public void onVideoCodecChange(int index) {
            U(PlaybackFragment.this, index);
        }
    }

    private void previous() {
        this.coordinator.playEpisode(this.coordinator.adjacentEpisode(-1));
    }

    public boolean isPlaybackActive() {
        return canPlay();
    }

    public long liveChatGeneration() {
        return liveChatGeneration;
    }

    public boolean acceptsLiveChat(long generation, long room) {
        return generation == liveChatGeneration
                && canPlay()
                && this.coordinator.f12278V == 2
                && this.coordinator.video != null
                && this.coordinator.video.getAid() == room;
    }

    private void closeLiveChat() {
        liveChatGeneration++;
        if (this.coordinator.liveChat != null) {
            this.coordinator.liveChat.release();
            this.coordinator.liveChat = null;
        }
    }

    private void requestLiveChat() {
        if (!canPlay() || this.coordinator.f12278V != 2 || this.coordinator.video == null) return;
        closeLiveChat();
        VideoModel video = this.coordinator.video;
        this.coordinator
                .network()
                .getLiveChatRoomUrl(
                        video.getAid(), new PlaybackMetadataCallback(this.coordinator, video, 0));
    }

    /** Called on any thread. A closed or replaced chat has another generation. */
    public void liveChatLost(long generation, long room) {
        this.playbackHandler.postDelayed(
                () -> {
                    if (acceptsLiveChat(generation, room)) requestLiveChat();
                },
                5000);
    }

    private boolean canPlay() {
        return q() && started && !isHidden() && this.playerView != null;
    }

    private void restoreVisibleSource() {
        if (!canPlay() || verificationRequired) return;
        boolean paused = !resumeWhenShown && !pendingPlayback;
        resumeWhenShown = false;
        if (this.coordinator.f12278V == 2 && this.coordinator.liveStreams != null) Z();
        else if (this.coordinator.playInfo != null && (this.player == null || pendingPlayback))
            Y(this.coordinator.playInfo);
        if (this.player != null && paused) this.player.pause();
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        G();
    }

    public void G() {
        ScreenEvents.register(this);
        if (canPlay()) {
            this.playerView.setPremiumMember(this.appState.premiumMember);
            this.playerView.getAppController().setDisableRelatedKey(this.appState.simpleRemoteKeys);
            restoreVisibleSource();
            flushPendingDm();
            this.playerView.onResume();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (pausedByHome && this.player != null) this.player.play();
        pausedByHome = false;
        presentPlaybackVerification();
    }

    @Override
    public void onPause() {
        pausedByHome = remoteSession != null && remoteSession.justPaused();
        super.onPause();
    }

    @Override
    public void onStop() {
        started = false;
        dismissPlaybackVerification();
        H();
        super.onStop();
    }

    public void H() {
        ScreenEvents.unregister(this);
        closeLiveChat();
        if (this.playerView != null) this.playerView.onPause();
        suspendPlayer();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            closeLiveChat();
            if (this.player == null) return;
            // Screens stack up, and each hidden player would keep its whole buffer.
            suspendPlayer();
        } else if (canPlay()) {
            restoreVisibleSource();
            if (this.coordinator.f12278V == 2 && this.coordinator.liveChat == null)
                requestLiveChat();
            this.playerView
                    .getAppController()
                    .setDisableRelatedKey(this.appState.simpleRemoteKeys);
            flushPendingDm();
        }
    }

    private void suspendPlayer() {
        this.playbackHandler.removeCallbacks(this.progressTicker);
        a0();
        if (this.player != null) {
            boolean ended = this.player.getPlaybackState() == Player.STATE_ENDED;
            this.coordinator.f12289d0 = ended ? 0 : this.player.getCurrentPosition();
            resumeWhenShown = (this.player.getPlayWhenReady() || pausedByHome) && !ended;
        }
        releasePlayer();
    }

    @Override
    public void onMessageEvent(String event) {
        if ("keyMenuPress".equals(event) && isVisible() && this.playerView != null)
            this.playerView.showHideSettingView(true);
        if (("updateUserInfo".equals(event) || "signOut".equals(event)) && this.playerView != null)
            this.playerView.setPremiumMember(this.appState.premiumMember);
    }

    private void releasePlayer() {
        if (f9696I0 != null) {
            f9696I0.stop();
            f9696I0 = null;
        }
        if (this.player != null) {
            remoteSession.release();
            remoteSession = null;
            this.player.removeListener(this.playerListener);
            // First, while it still has its surface: Android 7 does not get the pictures back otherwise.
            this.player.release();
            if (this.playerView != null) this.playerView.setPlayer(null);
            this.player = null;
        }
    }

    @Override
    public void onDestroyView() {
        z();
        super.onDestroyView();
    }

    public void z() {
        verificationRequired = false;
        dismissPlaybackVerification();
        pendingDmData = null;
        pendingDmReset = false;
        a0();
        destroyed = true;
        ScreenEvents.unregister(this);
        this.playbackHandler.removeCallbacksAndMessages(null);
        closeLiveChat();
        releasePlayer();
        if (this.playerView != null) this.playerView.destroy();
        this.playerView = null;
        f9704w0 = null;
        f9706y0 = null;
        f9705x0 = null;
        f9707z0 = null;
        E0 = null;
    }
}
