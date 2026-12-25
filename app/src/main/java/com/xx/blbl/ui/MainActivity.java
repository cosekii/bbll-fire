package com.xx.blbl.ui;

import com.xx.blbl.platform.RequestMessages;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.xx.blbl.platform.Toasts;
import com.xx.blbl.AppController;
import com.xx.blbl.R;
import com.xx.blbl.cast.CastReceiver;
import com.xx.blbl.model.favorite.FavoriteFolderModel;
import com.xx.blbl.model.user.LevelInfoModel;
import com.xx.blbl.model.user.UserDetailInfoModel;
import com.xx.blbl.model.user.VipInfoModel;
import com.xx.blbl.network.NetResultCallback;
import com.xx.blbl.network.NetworkManager;
import com.xx.blbl.network.response.BaseResponse;
import com.xx.blbl.network.response.FavoriteFoldersWrapper;
import com.xx.blbl.platform.CacheMaintenance;
import com.xx.blbl.state.AppState;
import com.xx.blbl.ui.dialog.AccountDialog;
import com.xx.blbl.ui.home.HomeFragment;
import com.xx.blbl.ui.playback.CastPlayback;
import com.xx.blbl.ui.playback.PlaybackFragment;
import com.xx.blbl.ui.screen.ScreenEvents;
import com.xx.blbl.ui.view.TabBarView;

import kotlin.Lazy;
import kotlin.LazyKt;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Recovered application navigation; FragmentActivity supplies the SDK lifecycle. */
public final class MainActivity extends FragmentActivity implements ScreenEvents.Listener {
    public interface BackHandler {
        boolean handleBack();
    }

    public static final int f9460b0 = 0;
    public boolean f9463P, f9464Q, f9465R = true;
    public TabBarView tabBar;
    public final ArrayList<Fragment> tabScreens = new ArrayList<>();
    public int selectedTab;
    public long lastBackPressAt;
    private CastReceiver castReceiver;
    private boolean accountRefreshing, accountOpenPending;
    public final Lazy<NetworkManager> f9471X = LazyKt.lazy(AppController::network);
    public final Lazy<AppState> f9472Y = LazyKt.lazy(AppController::state);
    public final WeakReference<MainActivity> f9474a0 = new WeakReference<>(this);
    private static final String[] TABS = {
        "com.xx.blbl.ui.home.HomeFragment", "com.xx.blbl.ui.catalog.CategoryFragment",
        "com.xx.blbl.ui.home.DynamicFragment", "com.xx.blbl.ui.live.LiveFragment",
        "com.xx.blbl.ui.user.MyLibraryFragment", "com.xx.blbl.ui.search.SearchFragment"
    };

    public FragmentManager fragments() {
        return getSupportFragmentManager();
    }

    public AppState applicationState() {
        return AppController.state();
    }

    private Fragment fragment(String className) {
        return fragments().getFragmentFactory().instantiate(getClassLoader(), className);
    }

    private SharedPreferences preferences() {
        return getSharedPreferences("BLBL", 0);
    }

    private int theme() {
        switch (preferences().getInt("theme", 1)) {
            case 0:
                int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                return hour >= 6 && hour < 18 ? R.style.LightTheme : R.style.DarkTheme;
            case 2:
                return R.style.LightTheme;
            case 3:
                return R.style.ClassicsTheme;
            case 4:
                return R.style.PinkTheme;
            case 5:
                return R.style.BlueTheme;
            case 6:
                return R.style.PurpleTheme;
            case 7:
                return R.style.RedTheme;
            case 8:
                return R.style.BlackTheme;
            default:
                return R.style.DarkTheme;
        }
    }

    /**
     * Boxes report any density for the same picture: 160, 213, 240 or 320 at 1080p. Comments and dp
     * sizes follow it, so it is always the one of a 960 dp wide TV.
     */
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        android.graphics.Point size = new android.graphics.Point();
        ((android.view.WindowManager) base.getSystemService(Context.WINDOW_SERVICE))
                .getDefaultDisplay().getRealSize(size);
        android.content.res.Configuration change = new android.content.res.Configuration();
        change.fontScale = 0;
        change.densityDpi = Math.max(size.x, size.y) / 6;
        applyOverrideConfiguration(change);
    }

    @Override
    public void onCreate(Bundle state) {
        setTheme(theme());
        com.xx.blbl.platform.Look.apply(this);
        com.xx.blbl.platform.CellStash.start(this);
        // The recovered UI uses canonical upstream Fragment state. On its first
        // upgrade, retain account preferences but discard the old R8 class state.
        if (preferences().getInt("source_ui_schema", 0) != 3) {
            state = null;
            preferences().edit().putInt("source_ui_schema", 3).apply();
        }
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        this.tabBar = findViewById(R.id.myTabView);
        // The tab pages leave room for the bar themselves. If the container did, the page behind
        // would jump up while a screen opens over it.
        fragments().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentViewCreated(
                            FragmentManager manager, Fragment screen, View view, Bundle saved) {
                        String tag = screen.getTag();
                        if (tag == null || !tag.startsWith("tab")) return;
                        ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).topMargin =
                                getResources().getDimensionPixelSize(R.dimen.tv_bar_height);
                    }
                },
                false);
        setUpBackground(findViewById(R.id.mainBackgroundImage));
        this.tabBar.setOnTabClick(
                new TabBarView.OnTabClick() {
                    public void onTabSelected(int position) {
                        selectTab(position);
                    }

                    public void onHomePage(int page) {
                        selectHomePage(page);
                    }
                });
        this.tabBar.setActionListener(
                new TabBarView.ActionListener() {
                    public void onSettings() {
                        showScreen(fragment("com.xx.blbl.ui.settings.SettingsFragment"), "setting");
                    }

                    public void onAccount(boolean signedIn) {
                        if (accountRefreshing) accountOpenPending = true;
                        else openAccount();
                    }
                });
        for (int index = 0; index < TABS.length; index++) {
            Fragment restored = fragments().findFragmentByTag("tab" + index);
            this.tabScreens.add(restored);
        }
        int selected;
        if (state != null) selected = state.getInt("recovery_selected_tab", 0);
        else {
            int page = preferences().getInt("defaultStartPage", 1);
            selected = page == 2 ? 1 : page == 3 ? 2 : page >= 4 && page < 9 ? 4 : 0;
        }
        this.selectedTab = selected;
        selectTab(selected);
        if (state == null) {
            playShared(getIntent());
            this.tabBar.post(this.tabBar::focusSelected);
            startFocusPending = true;
        }
        fragments()
                .addOnBackStackChangedListener(
                        () -> {
                            if (fragments().getBackStackEntryCount() == 0) {
                                FragmentTransaction transaction = fragments().beginTransaction();
                                transaction.show(this.tabScreens.get(this.selectedTab)).commit();
                                showTabBar(true);
                            }
                        });
        showTabBar(fragments().getBackStackEntryCount() == 0);
        applicationState().displayWidth = getResources().getDisplayMetrics().widthPixels;
        applicationState().displayHeight = getResources().getDisplayMetrics().heightPixels;
        if (!preferences().getBoolean("userAgree", false)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.user_agree_title)
                    .setMessage(R.string.user_agree)
                    .setCancelable(false)
                    .setNegativeButton(R.string.reject, (dialog, which) -> finish())
                    .setPositiveButton(
                            R.string.accept,
                            (dialog, which) ->
                                    preferences().edit().putBoolean("userAgree", true).apply())
                    .show();
        }
        refreshUser();
        CacheMaintenance.enforceLimit(this);
        android.content.IntentFilter changes =
                new android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON);
        changes.addAction(android.content.Intent.ACTION_DREAMING_STARTED);
        changes.addAction(android.content.Intent.ACTION_DREAMING_STOPPED);
        registerReceiver(screen, changes);
    }

    private final com.xx.blbl.ui.view.Backdrop backdrop = new com.xx.blbl.ui.view.Backdrop(this);

    private boolean startFocusPending;

    /** A dialog takes the window focus. A playing video stays visible behind it. */
    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        // On boxes with a status bar, a dialog brings it back.
        if (focused) hideSystemBars();
        // After a touch or an air mouse, leaving touch mode moves the focus to the first button.
        if (focused && startFocusPending) {
            startFocusPending = false;
            tabBar.focusSelected();
        }
        boolean video = false;
        for (Fragment screen : fragments().getFragments())
            video |= screen instanceof PlaybackFragment && screen.isVisible();
        backdrop.show(!focused && !video && !stopped);
    }

    /** Classics has its own picture, the default dark theme follows the focused cover. */
    private void setUpBackground(AppCompatImageView image) {
        boolean ambient = theme() == R.style.DarkTheme;
        image.setVisibility(ambient || theme() == R.style.ClassicsTheme ? View.VISIBLE : View.GONE);
        if (!ambient) {
            // Decoding it takes 35 ms, so only the theme that shows it does.
            if (image.getVisibility() == View.VISIBLE) image.setBackgroundResource(R.mipmap.background_image);
            return;
        }
        image.getViewTreeObserver()
                .addOnGlobalFocusChangeListener(
                        new com.xx.blbl.ui.view.AmbientBackground(image));
        // Nothing of it can be seen behind a video.
        fragments().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentStarted(FragmentManager manager, Fragment screen) {
                        if (screen instanceof PlaybackFragment) image.setVisibility(View.GONE);
                    }

                    @Override
                    public void onFragmentStopped(FragmentManager manager, Fragment screen) {
                        if (screen instanceof PlaybackFragment) image.setVisibility(View.VISIBLE);
                    }
                },
                false);
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        playShared(intent);
    }

    /** Plays the link that a phone sent through Fire TV's DIAL server, see whisperplay.xml. */
    private void playShared(android.content.Intent intent) {
        String text = intent.getStringExtra("com.amazon.extra.DIAL_PARAM");
        if (android.text.TextUtils.isEmpty(text)) return;
        CastPlayback player = new CastPlayback(this);
        new Thread(() -> {
            com.xx.blbl.cast.CastRequest request = CastReceiver.shared(text);
            runOnUiThread(() -> {
                if (request == null) player.castUnsupported();
                else player.castPlay(request);
            });
        }, "dial-share").start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        stopped = false;
        ScreenEvents.register(this);
        startCastReceiver();
        Runnable waiting = onWake;
        onWake = null;
        if (waiting != null) getWindow().getDecorView().post(waiting);
    }

    private Runnable onWake;

    /**
     * Lights the screen up and runs the action once this screen is back.
     * shortcut: Fire TV's screensaver stays until back is pressed, as it ignores wake locks and
     * notifications; leaving it needs the permission to draw over other apps, if the user grants it.
     */
    public void wake(Runnable action) {
        onWake = action;
        power().newWakeLock(
                        android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                                | android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP,
                        "bbll:cast")
                .acquire(5_000);
        // Another app may be in front; the video must not start when this one is opened much later.
        getWindow().getDecorView().postDelayed(
                () -> {
                    if (onWake == action) onWake = null;
                    closeHiddenCastReceiver();
                },
                120_000);
    }

    private void closeCastReceiver() {
        if (castReceiver != null) castReceiver.close();
        castReceiver = null;
    }

    private android.os.PowerManager power() {
        return (android.os.PowerManager) getSystemService(POWER_SERVICE);
    }

    private boolean stopped;
    private volatile boolean dreaming;

    public boolean inScreensaver() {
        return dreaming;
    }

    /** Phones can still send a video while the screen is off or shows the screensaver. */
    private void closeHiddenCastReceiver() {
        // The screen counts as interactive during the screensaver.
        if (stopped && !dreaming && power().isInteractive()) closeCastReceiver();
    }

    /** After the screensaver another app may come to the front instead of this one. */
    private final android.content.BroadcastReceiver screen = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(android.content.Context context, android.content.Intent intent) {
            dreaming = android.content.Intent.ACTION_DREAMING_STARTED.equals(intent.getAction());
            getWindow().getDecorView()
                    .postDelayed(MainActivity.this::closeHiddenCastReceiver, 5_000);
        }
    };

    @Override
    protected void onDestroy() {
        unregisterReceiver(screen);
        closeCastReceiver();
        com.xx.blbl.platform.CellStash.stop(this);
        super.onDestroy();
    }

    public CastReceiver castReceiver() {
        return castReceiver;
    }

    private void startCastReceiver() {
        if (castReceiver == null) castReceiver = CastReceiver.start(this, new CastPlayback(this));
    }

    /** Applies a changed switch or device name. */
    public void restartCastReceiver() {
        if (castReceiver != null) castReceiver.close();
        castReceiver = null;
        // The goodbye of the old one must reach phones before the new one announces itself.
        getWindow().getDecorView().postDelayed(
                () -> {
                    if (getLifecycle().getCurrentState()
                            .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
                        startCastReceiver();
                },
                700);
    }

    @Override
    protected void onStop() {
        ScreenEvents.unregister(this);
        stopped = true;
        // The screensaver's broadcast may come a moment later.
        getWindow().getDecorView().postDelayed(this::closeHiddenCastReceiver, 1_000);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt("recovery_selected_tab", this.selectedTab);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
    }

    private void hideSystemBars() {
        if (preferences().getBoolean("fullscreenEnable", true)) {
            WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
            // Before Android 11 the bar comes back with every dialog unless the window has the flag.
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
            WindowInsetsControllerCompat insets =
                    WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
            insets.hide(WindowInsetsCompat.Type.systemBars());
            insets.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN)
            com.xx.blbl.platform.RecyclerFocus.catchUp(getCurrentFocus());
        return super.dispatchKeyEvent(event);
    }

    /** The nearest view may be in the top bar; only UP may go there, and to the current tab. */
    private boolean leavesContent(int direction) {
        View focused = findViewById(R.id.container).findFocus();
        if (focused == null) return false;
        View next = focused.focusSearch(direction);
        return next != null && tabBar.findViewById(next.getId()) == next;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU && event.getAction() == KeyEvent.ACTION_DOWN)
            ScreenEvents.post("keyMenuPress");
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) return leavesContent(View.FOCUS_DOWN);
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) return leavesContent(View.FOCUS_LEFT);
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return leavesContent(View.FOCUS_RIGHT);
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP)
            return leavesContent(View.FOCUS_UP) && tabBar.focusSelected();
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onMessageEvent(String event) {
        if ("signIn".equals(event)) refreshUser();
        if ("updateUserInfo".equals(event) || "signOut".equals(event)) updateAccount();
    }

    private boolean canUpdateAccount() {
        return !isFinishing() && !isDestroyed();
    }

    private void openAccount() {
        if (!canUpdateAccount()) return;
        if (applicationState().signedIn) new AccountDialog(this).show();
        else showLogin();
    }

    private void finishAccountRefresh(boolean valid) {
        accountRefreshing = false;
        boolean open = accountOpenPending;
        accountOpenPending = false;
        if (valid && open) openAccount();
    }

    private void updateAccount() {
        if (!canUpdateAccount()) return;
        this.tabBar.setAccount(
                applicationState().signedIn,
                applicationState().avatar,
                AppController.network().getCurrentUA());
    }

    private void refreshUser() {
        if (accountRefreshing) return;
        accountRefreshing = true;
        AppController.network()
                .getUserDetailInfo(
                        new NetResultCallback<BaseResponse<UserDetailInfoModel>>() {
                            public void onFailure(Throwable error) {
                                finishAccountRefresh(false);
                                if (canUpdateAccount())
                                    Toasts.makeText(
                                                    MainActivity.this, RequestMessages.error(MainActivity.this, error),
                                                    Toast.LENGTH_SHORT)
                                            .show();
                            }

                            public void onResponse(BaseResponse<UserDetailInfoModel> response) {
                                if (!canUpdateAccount()
                                        || response == null
                                        || response.getData() == null) {
                                    finishAccountRefresh(false);
                                    return;
                                }
                                UserDetailInfoModel user = response.getData();
                                if (user.getWbi_img() != null)
                                    AppController.network().setWbiInfo(user.getWbi_img());
                                if (!user.isLogin()) {
                                    applicationState().clearAccount();
                                    updateAccount();
                                    ScreenEvents.post("signOut");
                                    finishAccountRefresh(true);
                                    return;
                                }
                                AppState account = applicationState();
                                account.signedIn = true;
                                account.premiumMember = user.getVipStatus() == 1;
                                account.userId = user.getMid();
                                account.nickname = user.getUname();
                                account.avatar = user.getFace();
                                account.coinBalance = user.getMoney();
                                LevelInfoModel level = user.getLevel_info();
                                if (level != null) account.userLevel = level.getCurrent_level();
                                VipInfoModel vip = user.getVip_label();
                                if (vip != null) account.vipLabel = vip.getText();
                                preferences()
                                        .edit()
                                        .putLong("user_mid", account.userId)
                                        .putString("nickname", account.nickname)
                                        .putString("avatar", account.avatar)
                                        .putInt("user_level", account.userLevel)
                                        .putString("user_vip", account.vipLabel)
                                        .putFloat("coinMoney", account.coinBalance)
                                        .apply();
                                updateAccount();
                                ScreenEvents.post("updateUserInfo");
                                finishAccountRefresh(true);
                                AppController.network().getMainPage();
                                AppController.network()
                                        .getFavoriteFolders(
                                                account.userId,
                                                new NetResultCallback<
                                                        BaseResponse<FavoriteFoldersWrapper>>() {
                                                    public void onFailure(Throwable error) {
                                                        android.util.Log.w(
                                                                "BBLL",
                                                                "Could not refresh default favorite"
                                                                        + " folder",
                                                                error);
                                                    }

                                                    public void onResponse(
                                                            BaseResponse<FavoriteFoldersWrapper>
                                                                    value) {
                                                        if (!canUpdateAccount()
                                                                || value == null
                                                                || value.getData() == null) return;
                                                        List<FavoriteFolderModel> folders =
                                                                value.getData().getList();
                                                        if (folders != null && !folders.isEmpty()) {
                                                            account.defaultFavoriteId =
                                                                    folders.get(0).getId();
                                                            preferences()
                                                                    .edit()
                                                                    .putLong(
                                                                            "defaultFavoriteId",
                                                                            account.defaultFavoriteId)
                                                                    .apply();
                                                        }
                                                    }
                                                });
                            }
                        });
    }

    public void selectTab(int index) {
        if (index < 0 || index >= this.tabScreens.size() || fragments().isStateSaved()) return;
        lastBackPressAt = 0;
        FragmentTransaction transaction =
                fragments()
                        .beginTransaction()
                        .setCustomAnimations(
                                R.anim.nav_default_enter_anim, R.anim.nav_default_exit_anim,
                                R.anim.nav_default_pop_enter_anim,
                                        R.anim.nav_default_pop_exit_anim);
        for (Fragment tab : this.tabScreens) if (tab != null && tab.isAdded()) transaction.hide(tab);
        Fragment selected = this.tabScreens.get(index);
        if (selected == null) {
            selected = fragment(TABS[index]);
            this.tabScreens.set(index, selected);
        }
        if (!selected.isAdded()) transaction.add(R.id.container, selected, "tab" + index);
        if (fragments().getBackStackEntryCount() == 0) transaction.show(selected);
        transaction.commit();
        this.selectedTab = index;
        this.tabBar.a(index);
        ScreenEvents.post("clickTab" + index);
    }

    /** Choosing the page on screen again reloads it, as choosing any other tab again does. */
    private void selectHomePage(int page) {
        HomeFragment home = (HomeFragment) this.tabScreens.get(0);
        if (this.selectedTab == 0 && home != null && home.currentPage() == page) {
            ScreenEvents.post("clickTopTab" + page);
            return;
        }
        if (home == null) {
            home = (HomeFragment) fragment(TABS[0]);
            this.tabScreens.set(0, home);
        }
        home.showPage(page);
        this.tabBar.setHomePage(page);
        if (this.selectedTab != 0) selectTab(0);
    }

    public void showTabBar(boolean show) {
        int visibility = show ? View.VISIBLE : View.GONE;
        if (this.tabBar.getVisibility() == visibility) return;
        this.tabBar.setVisibility(visibility);
        this.tabBar.startAnimation(
                AnimationUtils.loadAnimation(
                        this, show ? R.anim.slide_in_to_left : R.anim.slide_out_to_left));
    }

    public void showLogin() {
        showScreen(fragment("com.xx.blbl.ui.auth.QrLoginFragment"), "signIn");
    }

    public void showScreen(Fragment target, String tag) {
        if (fragments().isStateSaved()) return;
        lastBackPressAt = 0;
        fragments().executePendingTransactions();
        FragmentTransaction transaction =
                fragments()
                        .beginTransaction()
                        .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE);
        for (Fragment current : fragments().getFragments())
            if (current.isVisible()) {
                View root = current.getView();
                if (root != null) {
                    root.setTag(R.id.container, root.findFocus());
                    root.clearFocus();
                }
                transaction.hide(current);
            }
        transaction.add(R.id.container, target, tag).addToBackStack(tag).commit();
        showTabBar(false);
    }

    @Override
    public void onBackPressed() {
        accountOpenPending = false;
        if (fragments().isStateSaved()) return;
        fragments().executePendingTransactions();
        List<Fragment> fragments = fragments().getFragments();
        for (int index = fragments.size() - 1; index >= 0; index--) {
            Fragment current = fragments.get(index);
            if (current.isVisible()
                    && current instanceof BackHandler
                    && ((BackHandler) current).handleBack()) {
                lastBackPressAt = 0;
                return;
            }
        }
        if (fragments().getBackStackEntryCount() > 0) {
            lastBackPressAt = 0;
            fragments().popBackStackImmediate();
            fragments().executePendingTransactions();
            if (fragments().getBackStackEntryCount() == 0) showTabBar(true);
            List<Fragment> remaining = fragments().getFragments();
            for (int index = remaining.size() - 1; index >= 0; index--) {
                View view = remaining.get(index).getView();
                if (remaining.get(index).isVisible() && view != null) {
                    View previous = (View) view.getTag(R.id.container);
                    if (previous == null
                            || !previous.isAttachedToWindow()
                            || !previous.requestFocus()) view.requestFocus();
                    break;
                }
            }
            return;
        }
        if (this.selectedTab == 5) {
            selectTab(0);
            return;
        }
        if (!this.tabBar.hasFocus() && this.tabBar.focusSelected()) return;
        long now = System.currentTimeMillis();
        if (now - this.lastBackPressAt <= 2000) {
            Toasts.cancel();
            finish();
        } else {
            this.lastBackPressAt = now;
            Toasts.makeText(this, R.string.app_exit, Toast.LENGTH_SHORT).show();
        }
    }
}
