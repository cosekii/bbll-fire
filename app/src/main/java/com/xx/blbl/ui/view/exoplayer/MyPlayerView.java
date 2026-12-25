package com.xx.blbl.ui.view.exoplayer;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;

import com.kuaishou.akdanmaku.DanmakuConfig;
import com.kuaishou.akdanmaku.data.DanmakuItemData;
import com.kuaishou.akdanmaku.data.DataSource;
import com.kuaishou.akdanmaku.ecs.component.filter.TypeFilter;
import com.kuaishou.akdanmaku.render.SimpleRenderer;
import com.kuaishou.akdanmaku.render.TypedDanmakuRenderer;
import com.kuaishou.akdanmaku.ui.DanmakuPlayer;
import com.kuaishou.akdanmaku.ui.DanmakuView;
import com.xx.blbl.R;
import com.xx.blbl.model.player.VideoCodecEnum;
import com.xx.blbl.model.subtitle.SubtitleInfoModel;
import com.xx.blbl.model.video.quality.AudioQuality;
import com.xx.blbl.model.video.quality.VideoQuality;

import java.util.Collections;
import java.util.List;

/** App playback/settings/danmaku integration composed with published Media3 and AkDanmaku. */
public class MyPlayerView extends FrameLayout {
    public static final int SHOW_BUFFERING_ALWAYS = 2,
            SHOW_BUFFERING_NEVER = 0,
            SHOW_BUFFERING_WHEN_PLAYING = 1;

    public interface ControllerVisibilityListener {
        void onVisibilityChanged(int visibility);
    }

    private final PlayerView videoView;
    private final MyPlayerControlView controller;
    private final MyPlayerSettingView settingView;
    private final SeekOverlay seekOverlay;
    private final SeekPreviewView seekPreview;
    private final DanmakuView danmakuView;
    private final TypeFilter typeFilter = new TypeFilter();
    private final DanmakuConfig danmakuConfig = new DanmakuConfig();
    private DanmakuPlayer danmakuPlayer;
    private final List<DanmakuItemData> dmData = new java.util.ArrayList<>();
    private Player player;
    private boolean useController = true, controllerAutoShow;
    private boolean consumeBackKeyUp;
    private CharSequence customErrorMessage;
    private final View buffering;
    private boolean waiting;
    private int showBuffering = SHOW_BUFFERING_WHEN_PLAYING;
    private int controllerShowTimeoutMs = MyPlayerControlView.DEFAULT_SHOW_TIMEOUT_MS;
    private View customVideoSurface;
    private ControllerVisibilityListener visibilityListener;
    private MyPlayerControlView.VisibilityListener legacyVisibilityListener;
    private final GestureDetector gestureDetector;
    private final Player.Listener playerListener =
            new Player.Listener() {
                @Override
                public void onIsPlayingChanged(boolean playing) {
                    if (playing) startDm();
                    else pauseDm();
                    updateControllerVisibility();
                }

                @Override
                public void onPositionDiscontinuity(
                        Player.PositionInfo oldPosition,
                        Player.PositionInfo newPosition,
                        int reason) {
                    seekDmTo(newPosition.positionMs);
                }

                @Override
                public void onPlaybackParametersChanged(PlaybackParameters parameters) {
                    if (danmakuPlayer != null) danmakuPlayer.updatePlaySpeed(parameters.speed);
                    settingView.setCurrentSpeed(parameters.speed);
                }

                @Override
                public void onPlaybackStateChanged(int state) {
                    updateBuffering();
                    updateControllerVisibility();
                }
            };

    public MyPlayerView(Context context) {
        this(context, null);
    }

    public MyPlayerView(Context context, AttributeSet attributes) {
        this(context, attributes, 0);
    }

    public MyPlayerView(Context context, AttributeSet attributes, int defStyleAttr) {
        super(context, attributes, defStyleAttr);
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        setFocusable(true);
        // From Android 8 the system lays a translucent white over a focused view, here over the video.
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        setClickable(true);
        videoView = new PlayerView(context, attributes, defStyleAttr);
        videoView.setUseController(false);
        // This layer renders video. Remote focus belongs to this view and the app controls.
        videoView.setId(View.NO_ID);
        videoView.setFocusableInTouchMode(false);
        videoView.setFocusable(false);
        videoView.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        videoView.setShowBuffering(showBuffering);
        buffering = videoView.findViewById(androidx.media3.ui.R.id.exo_buffering);
        addView(videoView, matchParent());
        danmakuView = new DanmakuView(context);
        danmakuView.setId(R.id.dmk_view);
        addView(danmakuView, matchParent());
        controller = new MyPlayerControlView(context, attributes);
        controller.setId(R.id.exo_controller);
        addView(controller, matchParent());
        controller.hideImmediately();
        seekPreview = new SeekPreviewView(context);
        controller.setSeekPreview(seekPreview);
        seekOverlay = new SeekOverlay(context, this, seekPreview);
        addView(seekOverlay, new LayoutParams(-1, -2, Gravity.BOTTOM));
        addView(seekPreview, matchParent());
        settingView = new MyPlayerSettingView(context, attributes);
        settingView.setOnCloseListener(
                () -> {
                    requestFocus();
                    controller.restoreActionFocus();
                });
        settingView.setId(R.id.setting_view);
        settingView.setVisibility(GONE);
        addView(settingView, matchParent());
        gestureDetector = new GestureDetector(
                context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDoubleTap(MotionEvent event) {
                        seekOverlay.seek(event.getX(), 0);
                        return true;
                    }

                    // One more tap while seeking goes further.
                    @Override
                    public boolean onSingleTapUp(MotionEvent event) {
                        if (!seekOverlay.isSeeking()) return false;
                        seekOverlay.seek(event.getX(), 0);
                        return true;
                    }

                    @Override
                    public boolean onSingleTapConfirmed(MotionEvent event) {
                        return seekOverlay.isSeeking() || performClick();
                    }
                });
        controller.setOnMenuShowImpl(this::showHideSettingView);
        controller.setOnDmEnableChangeImpl(settingView::dmEnableClick);
        View subtitleButton = controller.findViewById(R.id.button_subtitle);
        if (subtitleButton != null)
            subtitleButton.setOnClickListener(
                    view -> {
                        settingView.showHide(true);
                        settingView.showSubtitles();
                    });
        controller.findViewById(R.id.button_live_settings).setOnClickListener(
                view -> {
                    settingView.showHide(true);
                    settingView.showLiveQuality();
                });
        controller.addVisibilityListener(
                (MyPlayerControlView.VisibilityListener)
                        visibility -> {
                            updateContentDescription();
                            if (visibilityListener != null)
                                visibilityListener.onVisibilityChanged(visibility);
                        });
        settingView.setOnPlayerSettingInnerChange(
                new OnPlayerSettingInnerChange() {
                    public void onAspectRatioChange(int ratio) {
                        setResizeMode(ratio);
                    }

                    public void onPlaybackSpeedChange(float speed) {
                        if (player != null) player.setPlaybackSpeed(speed);
                        if (danmakuPlayer != null) danmakuPlayer.updatePlaySpeed(speed);
                        settingView.setCurrentSpeed(speed);
                    }

                    public void onDmEnableChange(boolean enabled) {
                        if (danmakuConfig.getVisibility() != enabled) switchDm();
                        controller.dmEnableButtonChange(enabled);
                        persistInt("dmSwitch", enabled ? 1 : 0);
                        applyConfig();
                    }

                    public void onDmAllowBottom(boolean enabled) {
                        changeType(4, enabled);
                        getContext()
                                .getSharedPreferences("BLBL", 0)
                                .edit()
                                .putBoolean("dmAllowBottom", enabled)
                                .apply();
                    }

                    public void onDmAllowTop(boolean enabled) {
                        changeType(5, enabled);
                        getContext()
                                .getSharedPreferences("BLBL", 0)
                                .edit()
                                .putBoolean("dmAllowTop", enabled)
                                .apply();
                    }

                    public void onDmAlpha(float alpha) {
                        danmakuConfig.setAlpha(alpha);
                        danmakuConfig.updateRender();
                        getContext()
                                .getSharedPreferences("BLBL", 0)
                                .edit()
                                .putFloat("dmAlpha", alpha)
                                .apply();
                        applyConfig();
                    }

                    public void onDmScreenArea(int area) {
                        danmakuConfig.setScreenPart(PlayerUiLogic.danmakuArea(area));
                        danmakuConfig.updateLayout();
                        persistInt("dmScreenArea", area);
                        applyConfig();
                    }

                    public void onDmSpeed(int speed) {
                        long duration = PlayerUiLogic.danmakuDuration(speed);
                        danmakuConfig.setDurationMs(duration);
                        danmakuConfig.setRollingDurationMs(duration);
                        danmakuConfig.updateLayout();
                        persistInt("dmSpeed", speed);
                        applyConfig();
                    }

                    public void onDmTextSize(int size) {
                        danmakuConfig.setTextSizeScale(PlayerUiLogic.danmakuTextScale(size));
                        danmakuConfig.updateMeasure();
                        persistInt("dmTextSize", size);
                        applyConfig();
                    }
                });
        setupDmConfig();
        updateContentDescription();
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
    }

    private void persistInt(String key, int value) {
        getContext().getSharedPreferences("BLBL", 0).edit().putInt(key, value).apply();
    }

    private void changeType(int mode, boolean enabled) {
        if (enabled) typeFilter.removeFilterItem(mode);
        else typeFilter.addFilterItem(mode);
        danmakuConfig.updateFilter();
        applyConfig();
    }

    private void setupDmConfig() {
        danmakuConfig.setDataFilter(Collections.singletonList(typeFilter));
        if (settingView.getDmAllowTop()) typeFilter.removeFilterItem(5);
        else typeFilter.addFilterItem(5);
        if (settingView.getDmAllowBottom()) typeFilter.removeFilterItem(4);
        else typeFilter.addFilterItem(4);
        long duration = PlayerUiLogic.danmakuDuration(settingView.getDmSpeedParam());
        danmakuConfig.setDurationMs(duration);
        danmakuConfig.setRollingDurationMs(duration);
        danmakuConfig.setTextSizeScale(
                PlayerUiLogic.danmakuTextScale(settingView.getDmTextScaleParam()));
        danmakuConfig.setAlpha(settingView.getDmAlpha());
        danmakuConfig.setScreenPart(PlayerUiLogic.danmakuArea(settingView.getScreenPartParam()));
        danmakuConfig.setVisibility(settingView.getDmEnable());
        controller.dmEnableButtonChange(settingView.getDmEnable());
        applyConfig();
    }

    private void applyConfig() {
        if (danmakuPlayer != null) danmakuPlayer.updateConfig(danmakuConfig);
    }

    public void initDmPlayer() {
        dmData.clear();
        createDmPlayer();
    }

    private void switchDm() {
        createDmPlayer();
        if (danmakuPlayer == null || player == null) return;
        danmakuPlayer.updateData(dmData);
        seekDmTo(player.getCurrentPosition());
        if (player.isPlaying()) startDm();
    }

    /** No engine while danmaku is off: a hidden one still computes every frame. */
    private void createDmPlayer() {
        releaseDmPlayer();
        setupDmConfig();
        if (!danmakuConfig.getVisibility()) return;
        SimpleRenderer plain = new PremiumDanmakuRenderer();
        Drawable icon = ContextCompat.getDrawable(getContext(), R.drawable.icon_video_up);
        TypedDanmakuRenderer renderer = new TypedDanmakuRenderer(plain);
        if (icon != null)
            renderer.registerRenderer(
                    DanmakuItemData.DANMAKU_STYLE_ICON_UP, new UpIconRenderer(icon));
        danmakuPlayer = new DanmakuPlayer(renderer, new DataSource());
        danmakuPlayer.bindView(danmakuView);
        if (player != null) danmakuPlayer.updatePlaySpeed(player.getPlaybackParameters().speed);
        applyConfig();
    }

    /** AkDanmaku 1.0.3 leaves both of its threads, and their bitmaps, behind on release. */
    private void releaseDmPlayer() {
        if (danmakuPlayer == null) return;
        danmakuPlayer.release();
        try {
            // Its action thread waits here for a draw that never comes after release.
            java.lang.reflect.Field draw = DanmakuPlayer.class.getDeclaredField("drawSemaphore");
            draw.setAccessible(true);
            ((java.util.concurrent.Semaphore) draw.get(danmakuPlayer)).release();
        } catch (ReflectiveOperationException e) {
            com.xx.blbl.network.PlaybackLog.print("danmaku thread left running: " + e);
        }
        danmakuPlayer.getEngine$library_release().getContext$library_release()
                .getCacheManager().requestRelease();
        danmakuPlayer = null;
        danmakuView.setDanmakuPlayer(null);
        danmakuView.invalidate();
    }

    public void addOneDm(DanmakuItemData data) {
        if (danmakuPlayer != null) danmakuPlayer.send(data);
    }

    public void updateDmData(List<DanmakuItemData> data) {
        data = com.xx.blbl.playback.DanmakuBridge.thin(data);
        dmData.addAll(data);
        if (danmakuPlayer != null) danmakuPlayer.updateData(data);
    }

    public void startDm() {
        if (danmakuPlayer != null) danmakuPlayer.start(danmakuConfig);
    }

    public void pauseDm() {
        if (danmakuPlayer != null) danmakuPlayer.pause();
    }

    public void seekDmTo(long position) {
        if (danmakuPlayer != null) danmakuPlayer.seekTo(Math.max(0, position));
    }

    public long getCurrentDmTimeMs() {
        return danmakuPlayer == null ? 0 : danmakuPlayer.getCurrentTimeMs();
    }

    public void setPlayer(Player player) {
        if (this.player != null) this.player.removeListener(playerListener);
        this.player = player;
        videoView.setPlayer(player);
        controller.setPlayer(player);
        seekOverlay.setPlayer(player);
        if (player != null) {
            player.addListener(playerListener);
            bindCustomSurface();
            updatePlaybackSpeedList();
        }
        updateBuffering();
        updateErrorMessage();
        updateControllerVisibility();
    }

    public Player getPlayer() {
        return player;
    }

    public void loadSeekPreview(long aid, long cid) {
        seekPreview.load(aid, cid);
    }

    /** Null hides the curve. */
    public void setHeat(float[] seconds, long durationMs) {
        ((HeatBarView) controller.findViewById(R.id.heat_bar))
                .setLevels(HeatBarView.levels(seconds, durationMs));
    }

    public void play() {
        if (player != null) player.play();
    }

    public void pause() {
        if (player != null) player.pause();
    }

    public void onPause() {
        videoView.onPause();
        pauseDm();
    }

    public void onResume() {
        videoView.onResume();
        if (player != null && player.isPlaying()) startDm();
    }

    public void destroy() {
        controller.clearVideoSettingChangeListener();
        seekOverlay.setPlayer(null);
        if (player != null) player.removeListener(playerListener);
        controller.setPlayer(null);
        videoView.setPlayer(null);
        player = null;
        releaseDmPlayer();
        removeAllViews();
    }

    private boolean isDpadKey(int code) {
        return code == KeyEvent.KEYCODE_DPAD_LEFT
                || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_UP
                || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_CENTER
                || code == KeyEvent.KEYCODE_ENTER;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && event.getAction() == KeyEvent.ACTION_UP
                && consumeBackKeyUp) {
            consumeBackKeyUp = false;
            return true;
        }
        if (player != null && player.isPlayingAd()) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        if (settingView.isShowing()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && key == KeyEvent.KEYCODE_BACK) {
                consumeBackKeyUp = true;
                if (event.getRepeatCount() == 0) settingView.onBack();
                return true;
            }
            return settingView.dispatchKeyEvent(event);
        }
        if (key == KeyEvent.KEYCODE_MENU && event.getAction() == KeyEvent.ACTION_DOWN) {
            showHideSettingView(true);
            return true;
        }
        if (key == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || key == KeyEvent.KEYCODE_MEDIA_REWIND) {
            // Media3 would seek on every repeat of a held key, and by steps of its own.
            if (event.getAction() == KeyEvent.ACTION_DOWN)
                skip(key == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, event.getRepeatCount());
            return true;
        }
        boolean seekKey = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (seekOverlay.isSeeking()) {
            if (seekKey) {
                if (down) skip(key == KeyEvent.KEYCODE_DPAD_RIGHT, event.getRepeatCount());
                return true;
            }
            if (down) seekOverlay.finish();
        }
        if (useController && isDpadKey(key)) {
            if (!controller.isVisible()) {
                if (down && seekKey) skip(key == KeyEvent.KEYCODE_DPAD_RIGHT, event.getRepeatCount());
                else if (down) {
                    showController();
                    controller.focusButtonByKeyDown(event);
                }
                return true;
            }
            showController();
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER)
                    && (!controller.hasFocus() || controller.findFocus() == controller)) {
                controller.focusButtonByKeyDown(event);
                return true;
            }
            if (controller.handleKeyDown(event)) return true;
            if (super.dispatchKeyEvent(event)) return true;
            if (event.getAction() == KeyEvent.ACTION_DOWN) controller.focusButtonByKeyDown(event);
            return true;
        }
        if ((player == null || player.getMediaItemCount() == 0) && down
                && (key == KeyEvent.KEYCODE_MEDIA_PLAY || key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) {
            controller.dispatchPlayPause(player);
            return true;
        }
        if (dispatchMediaKeyEvent(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    public boolean dispatchMediaKeyEvent(KeyEvent event) {
        return useController && controller.dispatchMediaKeyEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        gestureDetector.onTouchEvent(event);
        return true;
    }

    @Override
    public boolean performClick() {
        if (useController) {
            if (controller.isVisible()) hideController();
            else showController();
        }
        super.performClick();
        return true;
    }

    @Override
    public boolean onTrackballEvent(MotionEvent event) {
        if (!useController || player == null) return false;
        showController();
        return true;
    }

    public void showController() {
        if (useController) {
            boolean indefinite =
                    player == null
                            || !player.getPlayWhenReady()
                            || player.getPlaybackState() == Player.STATE_IDLE
                            || player.getPlaybackState() == Player.STATE_ENDED;
            controller.setShowTimeoutMs(indefinite ? 0 : controllerShowTimeoutMs);
            controller.show();
        }
    }

    public void setControllerShowTimeoutMs(int milliseconds) {
        controllerShowTimeoutMs = milliseconds;
        if (controller.isFullyVisible()) showController();
    }

    public int getControllerShowTimeoutMs() {
        return controllerShowTimeoutMs;
    }

    public void hideController() {
        controller.hide();
    }

    public boolean isControllerFullyVisible() {
        return controller.isFullyVisible();
    }

    public void setUseController(boolean use) {
        useController = use;
        if (!use) hideController();
        updateContentDescription();
    }

    public boolean getUseController() {
        return useController;
    }

    public void setControllerAutoShow(boolean show) {
        controllerAutoShow = show;
        updateControllerVisibility();
    }

    public boolean getControllerAutoShow() {
        return controllerAutoShow;
    }

    public void setControllerVisibilityListener(MyPlayerControlView.VisibilityListener listener) {
        if (legacyVisibilityListener != null)
            controller.removeVisibilityListener(legacyVisibilityListener);
        legacyVisibilityListener = listener;
        visibilityListener = null;
        if (listener != null) controller.addVisibilityListener(listener);
    }

    public void setControllerVisibilityListener(ControllerVisibilityListener listener) {
        if (legacyVisibilityListener != null)
            controller.removeVisibilityListener(legacyVisibilityListener);
        legacyVisibilityListener = null;
        visibilityListener = listener;
    }

    public void updateControllerVisibility() {
        if (controller.isVisible()
                || (controllerAutoShow
                        && player != null
                        && (!player.getPlayWhenReady()
                                || player.getPlaybackState() == Player.STATE_ENDED)))
            showController();
    }

    public void updateContentDescription() {
        setContentDescription(
                useController
                        ? getResources()
                                .getString(controller.isFullyVisible() ? 0x7f1200a1 : 0x7f1200af)
                        : null);
    }

    public void updateBuffering() {
        videoView.setShowBuffering(showBuffering);
    }

    public void setShowBuffering(int mode) {
        showBuffering = mode;
        updateBuffering();
    }

    /** Until the video's address is known there is no player, or one that is done, to show this. */
    public void showWaiting() {
        waiting = true;
        // After the player's own update, which hides it when a video ends.
        post(() -> {
            if (waiting) buffering.setVisibility(VISIBLE);
        });
    }

    public void setCustomErrorMessage(CharSequence message) {
        waiting = false;
        if (message != null) buffering.setVisibility(GONE);
        customErrorMessage = message;
        updateErrorMessage();
    }

    public void updateErrorMessage() {
        videoView.setCustomErrorMessage(customErrorMessage);
    }

    public void updateAspectRatio() {
        videoView.requestLayout();
    }

    public void updateForCurrentTrackSelections(boolean reset) {
        videoView.setKeepContentOnPlayerReset(!reset);
        videoView.requestLayout();
    }

    public void updatePlaybackSpeedList() {
        if (player != null) settingView.setCurrentSpeed(player.getPlaybackParameters().speed);
    }

    public void setResizeMode(int ratio) {
        videoView.setResizeMode(ratio);
        settingView.setCurrentScreenRatio(ratio);
    }

    public int getResizeMode() {
        return videoView.getResizeMode();
    }

    public void changeAspectRatio(int ratio) {
        setResizeMode(ratio);
    }

    public View getVideoSurfaceView() {
        return customVideoSurface == null ? videoView.getVideoSurfaceView() : customVideoSurface;
    }

    public void setVideoSurfaceView(View surface) {
        customVideoSurface = surface;
        if (surface != null) {
            View old = videoView.getVideoSurfaceView();
            ViewGroup parent = old == null ? null : (ViewGroup) old.getParent();
            if (parent != null && surface.getParent() == null) {
                parent.removeView(old);
                parent.addView(surface, 0, new ViewGroup.LayoutParams(-1, -1));
            }
        }
        bindCustomSurface();
    }

    private void bindCustomSurface() {
        if (player != null && customVideoSurface != null) {
            if (customVideoSurface instanceof TextureView)
                player.setVideoTextureView((TextureView) customVideoSurface);
            else if (customVideoSurface instanceof SurfaceView)
                player.setVideoSurfaceView((SurfaceView) customVideoSurface);
        }
    }

    private void skip(boolean forward, int repeat) {
        seekOverlay.seek(forward ? getWidth() : 0, repeat);
    }

    public void setSeekSecond(int seconds) {
        seekOverlay.setSeekSeconds(seconds);
        controller.setSeekSeconds(seconds);
    }

    public void setOnPlayerSettingChange(OnPlayerSettingChange listener) {
        settingView.setOnPlayerSettingChange(listener);
    }

    private OnVideoSettingChangeListener videoSettings;

    public void setOnVideoSettingChangeListener(OnVideoSettingChangeListener listener) {
        controller.setOnVideoSettingChangeListener(listener);
        videoSettings = listener;
    }

    public void setPremiumMember(boolean premium) {
        settingView.setPremiumMember(premium);
    }

    public void selectAudio(AudioQuality quality) {
        settingView.setCurrentAudioQuality(quality);
    }

    public void selectQuality(VideoQuality quality) {
        settingView.setCurrentVideoQuality(quality);
        controller.setQualityLabel(quality == null ? "" : quality.getShowName());
    }

    public void selectSubtitle(int index) {
        settingView.setCurrentSubtitlePosition(index);
    }

    public void selectVideoCodec(VideoCodecEnum codec) {
        settingView.setCurrentVideoCodec(codec);
    }

    public void setAudiosSelect(List<? extends AudioQuality> qualities) {
        settingView.setAudioQualities(qualities);
    }

    public MyPlayerSettingView settings() {
        return settingView;
    }

    public void setQualities(List<? extends VideoQuality> qualities) {
        settingView.setVideoQualities(qualities);
    }

    public void setSubtitles(List<SubtitleInfoModel> subtitles) {
        settingView.setSubtitles(subtitles);
    }

    public void setVideoCodec(List<? extends VideoCodecEnum> codecs) {
        settingView.setVideoCodecs(codecs);
    }

    public void setPlaySpeed(float speed) {
        settingView.setCurrentSpeed(speed);
    }

    public void setTitle(String title) {
        controller.setTitle(title);
    }

    public void setSubTitle(String title) {
        controller.setSubTitle(title);
    }

    public void setShowMultiWindowTimeBar(boolean show) {
        controller.setShowMultiWindowTimeBar(show);
    }

    public void setShowHideOwnerInfo(boolean show) {
        controller.setShowHideOwnerButton(show);
    }

    public void showHideActionButton(boolean show) {
        controller.showHideActionButton(show);
    }

    public void showHideDmSwitchButton(boolean show) {
        controller.showHideDmSwitchButton(show);
    }

    public void showHideEpisodeButton(boolean show) {
        controller.showHideEpisodeButton(show);
    }

    public void showHideFfRe(boolean show) {
        controller.showHideFfRe(show);
    }

    public void showHideLiveSettingButton(boolean show) {
        controller.showHideLiveSettingButton(show);
        settingView.setLive(show ? videoSettings : null);
    }

    public void showHideNextPrevious(boolean show) {
        controller.showHideNextPrevious(show);
    }

    public void showHideRelatedButton(boolean show) {
        controller.showHideRelatedButton(show);
    }

    public void showHideRepeatButton(boolean show) {
        controller.showHideRepeatButton(show);
    }

    public void showHideSubtitleButton(boolean show) {
        controller.showHideSubtitleButton(show);
    }

    public void showSettingButton(boolean show) {
        controller.showSettingButton(show);
    }

    public boolean dismissSettingsOnBack() {
        if (!settingView.isShowing()) return false;
        settingView.onBack();
        return true;
    }

    public void showHideSettingView(boolean show) {
        settingView.showHide(show);
    }

    public MyPlayerControlView getAppController() {
        return controller;
    }
}
