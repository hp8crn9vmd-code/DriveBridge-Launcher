package com.drivebridge.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import com.headswap.desk.component.api.ProfileContract;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.drivebridge.launcher.apps.AppCatalog;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.core.AutoLaunchGate;
import com.drivebridge.launcher.core.DashboardGeometry;
import com.drivebridge.launcher.core.Favorites;
import com.drivebridge.launcher.core.SplitResumePolicy;
import com.drivebridge.launcher.host.HostLink;
import com.drivebridge.launcher.settings.Prefs;
import com.drivebridge.launcher.settings.Weather;
import com.drivebridge.launcher.ui.AppDrawer;
import com.drivebridge.launcher.ui.DockBar;
import com.drivebridge.launcher.ui.HomePage;
import com.drivebridge.launcher.ui.SettingsPanel;
import com.drivebridge.launcher.ui.SidePanel;
import com.drivebridge.launcher.ui.Ui;
import com.headswap.desk.component.api.ProfileSession;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The car-screen desktop. HeadSwap Desktop opens this Activity on the head-unit display and
 * draws the live app window over the area this class leaves free (see DashboardGeometry).
 * Everything else on screen belongs to this Activity.
 */
public final class LauncherActivity extends Activity implements DockBar.Actions,
        SharedPreferences.OnSharedPreferenceChangeListener {
    private enum Page { HOME, APPS, SETTINGS }

    private static final int DOCK_DP = 64;
    private static final long LAYOUT_RETRY_MS = 650, MEDIA_POLL_MS = 1500, NOTIFICATION_POLL_MS = 1000,
            WEATHER_REFRESH_MS = 30 * 60 * 1000L;
    private static final int LAYOUT_ATTEMPTS = 8;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private final HostLink host = new HostLink();
    private final AutoLaunchGate autoLaunch = new AutoLaunchGate();
    private final Runnable layoutRetry = this::publishLayout, mediaPoll = this::readMedia,
            notificationPoll = this::readNotifications, weatherRefresh = this::refreshWeather;

    private Prefs prefs;
    private IconCache icons;
    private LinearLayout root, workspace;
    private FrameLayout mainArea;
    private SidePanel side;
    private HomePage home;
    private AppDrawer drawer;
    private SettingsPanel settings;
    private DockBar dock;
    private TextView status;

    private List<AppEntry> apps = new ArrayList<>();
    private Page page = Page.HOME;
    private boolean started, resumed, ready, target;
    private ComponentName current;
    private ComponentName second;
    private boolean splitRequested, splitPending, splitConfirmed;
    private boolean appsLoaded, restoreEligible, resetInterruptedSplit;
    private long verificationDeadline, lastResumeWrite, lastObservation;
    private final Runnable splitPoll = this::readSplitStatus;
    private int splitOperation;
    private boolean restoringSplit;
    private static final String SPLIT_LOG = "DriveBridgeSplit";
    private void splitTrace(String event) { android.util.Log.i(SPLIT_LOG, event); }
    /** connection changes only when HeadSwap hands over a new session; session also changes on every stop. */
    private int connection, session, attempts, layoutRevision, dockPx;

    private final BroadcastReceiver clockTick = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateClock(); }
    };

    // ---------------------------------------------------------------- lifecycle

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        prefs = new Prefs(this);
        icons = new IconCache(this);
        if (state != null) {
            page = Page.values()[Math.max(0, Math.min(Page.values().length - 1, state.getInt("page")))];
            target = state.getBoolean("target");
            current = ComponentName.unflattenFromString(String.valueOf(state.getString("current")));
            second = ComponentName.unflattenFromString(String.valueOf(state.getString("second")));
            splitRequested = state.getBoolean("split_requested") && current != null && second != null;
            resetInterruptedSplit = state.getBoolean("split_interrupted");
        }
        buildViews();
        connection = session = host.attach(BuildConfig.GUEST_HOME_LAB ? null : ProfileSession.from(getIntent()));
        if (!host.canSplit()) { splitRequested = false; second = null; resetInterruptedSplit = false; }
        if (resetInterruptedSplit) { splitRequested = false; second = null; target = false; }
        arrange();
        // A recreated Activity (rotation, density change) keeps the user's choice; only a fresh
        // session may open the navigation app on its own.
        restoreEligible = state == null;
        autoLaunch.arm(connection, state == null && prefs.autoMap(), prefs.navigationApp() != null);
        prefs.raw().registerOnSharedPreferenceChangeListener(this);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page.ordinal());
        state.putBoolean("target", target);
        if (current != null) state.putString("current", current.flattenToString());
        if (second != null) state.putString("second", second.flattenToString());
        state.putBoolean("split_requested", splitRequested && !splitPending);
        state.putBoolean("split_interrupted", resetInterruptedSplit || splitPending);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        connection = session = host.attach(BuildConfig.GUEST_HOME_LAB ? null : ProfileSession.from(intent));
        target = false;
        current = null;
        second = null;
        splitRequested = false;
        splitPending = false;
        splitConfirmed = false;
        restoringSplit = false;
        lastObservation = 0L;
        resetInterruptedSplit = false;
        restoreEligible = true;
        splitOperation++;
        ready = false;
        refreshSplitControl();
        autoLaunch.arm(connection, prefs.autoMap(), prefs.navigationApp() != null);
        if (started) startSession();
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) {
            bars.hide(WindowInsets.Type.systemBars());
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
        registerReceiver(clockTick, new IntentFilter(Intent.ACTION_TIME_TICK));
        updateClock();
        startSession();
        refreshWeather();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        maybeAutoLaunch();
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override protected void onStop() {
        started = false;
        ready = false;
        splitOperation++;
        // The same Binder session can outlive a temporary Activity stop. Keep a completed
        // pair as a candidate, but require fresh observations after returning.
        if (splitPending) {
            resetInterruptedSplit = true;
            splitRequested = false;
            second = null;
            target = false;
            if (!restoringSplit) prefs.clearSplitResume();
            restoringSplit = false;
        }
        splitPending = false;
        splitConfirmed = false;
        host.hideNotificationEntry();
        session = host.invalidate();
        main.removeCallbacksAndMessages(null);
        try { unregisterReceiver(clockTick); } catch (IllegalArgumentException notRegistered) { }
        super.onStop();
    }

    @Override protected void onDestroy() {
        prefs.raw().unregisterOnSharedPreferenceChangeListener(this);
        main.removeCallbacksAndMessages(null);
        host.close();
        icons.shutdown();
        background.shutdownNow();
        super.onDestroy();
    }

    private void startSession() {
        session = host.invalidate();
        final int run = session;
        appsLoaded = false;
        if (splitRequested) {
            lastObservation = 0L;
            verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
        }
        arrange();
        background.execute(() -> {
            List<AppEntry> loaded = AppCatalog.load(this);
            main.post(() -> { if (started && run == session) setApps(loaded); });
        });
        refreshSplitControl();
        if (guestHome()) hideStatus();
        else showStatus(host.connected() ? R.string.status_connecting : R.string.status_standalone);
        layoutChanged();
    }

    // ---------------------------------------------------------------- views

    private void buildViews() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        workspace = new LinearLayout(this);
        root.addView(workspace, new LinearLayout.LayoutParams(-1, 0, 1));

        side = new SidePanel(this, command -> host.media(command, ok -> main.postDelayed(mediaPoll, 300)));
        mainArea = new FrameLayout(this);
        home = new HomePage(this, icons, this::map, this::open);
        drawer = new AppDrawer(this, icons, this::open, this::toggleFavorite);
        settings = new SettingsPanel(this, prefs, icons, () -> apps, new SettingsPanel.Hooks() {
            @Override public Runnable phoneScreen() {
                return () -> host.phoneScreen(ok -> { if (!ok) showStatus(R.string.status_rejected); });
            }
            @Override public void weatherEnabled(java.util.function.Consumer<Boolean> granted) {
                // Runtime permissions are requested on the phone, not on the car screen.
                boolean allowed = Weather.hasPermission(LauncherActivity.this);
                if (!allowed) showStatus(R.string.status_weather_permission);
                granted.accept(allowed);
            }
        });
        mainArea.addView(home, new FrameLayout.LayoutParams(-1, -1));
        mainArea.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        mainArea.addView(settings, new FrameLayout.LayoutParams(-1, -1));

        status = Ui.text(this, "", 14, false, R.color.text);
        status.setMaxLines(3);
        status.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 14);
        status.setPadding(pad, pad, pad, pad);
        status.setBackground(Ui.rounded(Ui.color(this, R.color.surface_high), Ui.dp(this, 14)));
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        statusParams.setMargins(pad, pad, pad, pad);
        mainArea.addView(status, statusParams);
        status.setOnClickListener(v -> Ui.visible(status, false));
        Ui.visible(status, false);

        dock = new DockBar(this, icons, this);
        if (BuildConfig.GUEST_HOME_LAB) {
            Ui.visible(dock.music, false);
            Ui.visible(dock.split, false);
        }
        dockPx = Ui.dp(this, DOCK_DP);
        root.addView(dock, new LinearLayout.LayoutParams(-1, dockPx));
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t == ob - ot || b - t <= 0) return;
            int height = DashboardGeometry.clampDock(Ui.dp(this, DOCK_DP), b - t, getResources().getDisplayMetrics().density);
            if (height != dockPx) {
                dockPx = height;
                main.post(() -> {
                    dock.setLayoutParams(new LinearLayout.LayoutParams(-1, dockPx));
                    layoutChanged();
                });
            }
        });

        setContentView(root);
        arrange();
        showPage(page);
        refreshFavorites();
    }

    /** Music column first or last, sized 3:7 like the host's reserved rectangle. */
    private void arrange() {
        workspace.removeAllViews();
        boolean music = !BuildConfig.GUEST_HOME_LAB && prefs.musicVisible() && !splitRequested;
        if (music && !prefs.musicOnRight()) workspace.addView(side, column(DashboardGeometry.MUSIC_NUMERATOR));
        workspace.addView(mainArea, column(music ? DashboardGeometry.MUSIC_DENOMINATOR - DashboardGeometry.MUSIC_NUMERATOR
                : DashboardGeometry.MUSIC_DENOMINATOR));
        if (music && prefs.musicOnRight()) workspace.addView(side, column(DashboardGeometry.MUSIC_NUMERATOR));
        Ui.setActive(dock.music, music);
        dock.showClock(!music);
    }

    private static LinearLayout.LayoutParams column(int weight) {
        return new LinearLayout.LayoutParams(0, -1, weight);
    }

    private void showPage(Page next) {
        page = next;
        Ui.visible(home, next == Page.HOME);
        Ui.visible(drawer, next == Page.APPS);
        Ui.visible(settings, next == Page.SETTINGS);
        status.bringToFront();
        Ui.setActive(dock.home, next == Page.HOME && !target);
        Ui.setActive(dock.apps, next == Page.APPS && !target);
        Ui.setActive(dock.settings, next == Page.SETTINGS && !target);
        ComponentName nav = prefs.navigationApp();
        Ui.setActive(dock.map, target && nav != null && nav.equals(current));
        refreshSplitControl();
    }

    private void showStatus(int message) {
        status.setText(message);
        Ui.visible(status, true);
    }

    private void hideStatus() { Ui.visible(status, false); }

    private void setApps(List<AppEntry> loaded) {
        apps = loaded;
        appsLoaded = true;
        Favorites favorites = prefs.favorites();
        if (favorites.retainInstalled(AppCatalog.keys(loaded))) prefs.setFavorites(favorites);
        drawer.setApps(loaded, app -> prefs.favorites().contains(app.key));
        refreshFavorites();
        settings.rebuild();
        maybeAutoLaunch();
    }

    private void refreshFavorites() {
        List<AppEntry> list = new ArrayList<>();
        for (String key : prefs.favorites().items()) {
            AppEntry app = AppCatalog.find(apps, key);
            if (app != null) list.add(app);
        }
        dock.setFavorites(list);
        home.setFavorites(list);
        ComponentName nav = prefs.navigationApp();
        home.setNavigation(nav == null ? null : AppCatalog.find(apps, nav.flattenToString()));
    }

    private void updateClock() {
        boolean h24 = prefs.clock24h();
        Date now = new Date();
        CharSequence time = DateFormat.format(h24 ? "HH:mm" : "h:mm", now);
        CharSequence day = DateFormat.format(DateFormat.getBestDateTimePattern(getResources().getConfiguration().getLocales().get(0), "EEEEdMMMM"), now);
        side.setTime(time, day);
        dock.setClock(time);
    }

    // ---------------------------------------------------------------- dock actions

    @Override public void home() {
        autoLaunch.cancel();
        cancelPendingSplit();
        target = false;
        showPage(Page.HOME);
        layoutChanged();
    }

    @Override public void back() {
        if (target) {
            host.back(ok -> { if (!ok) home(); });
        } else if (page != Page.HOME) {
            showPage(Page.HOME);
        }
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() { back(); }

    @Override public void apps() {
        autoLaunch.cancel();
        cancelPendingSplit();
        target = false;
        drawer.reset();
        showPage(Page.APPS);
        layoutChanged();
    }

    @Override public void settings() {
        autoLaunch.cancel();
        cancelPendingSplit();
        target = false;
        settings.rebuild();
        showPage(Page.SETTINGS);
        layoutChanged();
    }

    @Override public void map() {
        restoreEligible = false;
        ComponentName nav = prefs.navigationApp();
        if (nav == null) { settings(); return; }
        AppEntry entry = AppCatalog.find(apps, nav.flattenToString());
        if (splitRequested) launchSplitApp(ProfileContract.PANE_FIRST, nav);
        else open(entry != null ? entry : new AppEntry(nav, nav.getPackageName()));
    }

    @Override public void toggleMusic() {
        prefs.setMusicVisible(!prefs.musicVisible());
        if (page == Page.SETTINGS) settings.rebuild();
    }

    @Override public void notifications() {
        host.openNotifications(ok -> { if (!ok) showStatus(R.string.status_rejected); });
    }

    @Override public void open(AppEntry app) {
        restoreEligible = false;
        autoLaunch.cancel();
        if (splitRequested) launchSplitApp(ProfileContract.PANE_SECOND, app.component);
        else launch(app.component);
    }

    private void refreshSplitControl() {
        if (dock != null) dock.setSplitState(host.canSplit(), splitConfirmed,
                resetInterruptedSplit || splitPending || (splitRequested && !splitConfirmed));
    }

    @Override public void toggleSplit() {
        if (!host.canSplit() || splitPending || resetInterruptedSplit) return;
        if (splitRequested) {
            stopSplit();
        } else configureSplit();
    }

    @Override public void configureSplit() {
        if (!host.canSplit() || splitPending || resetInterruptedSplit || !ready) {
            showStatus(R.string.status_connecting);
            return;
        }
        ComponentName first = prefs.navigationApp() != null ? prefs.navigationApp() : current;
        if (first == null) {
            settings();
            showStatus(R.string.split_choose_navigation);
            return;
        }
        List<AppEntry> choices = new ArrayList<>();
        for (AppEntry app : apps) {
            if (!app.component.getPackageName().equals(first.getPackageName())) choices.add(app);
        }
        if (choices.isEmpty()) { showStatus(R.string.split_no_apps); return; }
        final int run = session;
        String[] names = choices.stream().map(app -> app.label).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle(R.string.split_choose_second)
                .setItems(names, (dialog, index) -> {
                    if (started && run == session) chooseSplitRatio(first, choices.get(index).component, run);
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void chooseSplitRatio(ComponentName first, ComponentName next, int run) {
        int[] ratios = {250, 333, 500, 667, 750};
        String[] labels = {"25 / 75", "33 / 67", "50 / 50", "67 / 33", "75 / 25"};
        int selected = 2;
        for (int i = 0; i < ratios.length; i++) if (ratios[i] == prefs.splitRatio()) selected = i;
        int[] choice = {selected};
        new AlertDialog.Builder(this).setTitle(R.string.split_ratio)
                .setSingleChoiceItems(labels, selected, (dialog, index) -> choice[0] = index)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    if (started && run == session) {
                        prefs.setSplitRatio(ratios[choice[0]]);
                        requestSplit(first, next);
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private boolean liveSplit(int run, int operation) {
        return started && run == session && operation == splitOperation && splitPending;
    }

    private void requestSplit(ComponentName first, ComponentName next) {
        if (!ready || splitPending || resetInterruptedSplit || !host.canSplit() || dockPx <= 0 || first == null || next == null ||
                first.getPackageName().equals(next.getPackageName())) return;
        autoLaunch.cancel();
        restoreEligible = false;
        splitConfirmed = false;
        lastResumeWrite = 0L;
        lastObservation = 0L;
        if (!restoringSplit) prefs.clearSplitResume();
        splitPending = true;
        splitTrace(restoringSplit ? "restore-request" : "split-request");
        refreshSplitControl();
        final int run = session, operation = ++splitOperation;
        submitSplitLayout(run, operation, first, next, 0);
    }

    /** The host's layout reservation may still be busy after an accepted dashboard update.
     * Retry only this idempotent layout operation, never an application launch. */
    private void submitSplitLayout(int run, int operation, ComponentName first, ComponentName next, int attempt) {
        if (!liveSplit(run, operation)) return;
        host.setSplitLayout(true, prefs.splitRatio(), dockPx, accepted -> {
            if (!liveSplit(run, operation)) return;
            splitTrace("layout-request-accepted=" + accepted + "; attempt=" + attempt);
            if (!accepted) {
                if (attempt < 3) {
                    main.postDelayed(() -> submitSplitLayout(run, operation, first, next, attempt + 1), 650);
                } else splitFailed();
                return;
            }
            awaitSplitStage(run, operation, first, next, 0, android.os.SystemClock.elapsedRealtime() + 20000L);
        });
    }

    /** Advance only after observing the preceding stage in the owned display session. */
    private void awaitSplitStage(int run, int operation, ComponentName first, ComponentName next, int stage, long deadline) {
        main.postDelayed(() -> {
            if (!liveSplit(run, operation)) return;
            if (android.os.SystemClock.elapsedRealtime() >= deadline) { splitTrace("stage-timeout=" + stage); splitFailed(); return; }
            host.splitStatus(state -> {
                if (!liveSplit(run, operation)) return;
                boolean layout = state != null && state.getBoolean(ProfileContract.SPLIT_ENABLED) &&
                        state.getBoolean(ProfileContract.SPLIT_VISIBLE) &&
                        state.getInt(ProfileContract.SPLIT_RATIO) == prefs.splitRatio();
                boolean firstPlaced = layout && first.flattenToString().equals(state.getString(ProfileContract.SPLIT_FIRST));
                if ((stage == 0 && !layout) || (stage == 1 && !firstPlaced)) {
                    awaitSplitStage(run, operation, first, next, stage, deadline);
                    return;
                }
                splitTrace("stage-observed=" + stage);
                if (stage == 0) {
                    host.launchInPane(ProfileContract.PANE_FIRST, first, accepted -> {
                        if (!liveSplit(run, operation)) return;
                        splitTrace("first-launch-accepted=" + accepted);
                        if (!accepted) { splitFailed(); return; }
                        awaitSplitStage(run, operation, first, next, 1, android.os.SystemClock.elapsedRealtime() + 20000L);
                    });
                } else {
                    host.launchInPane(ProfileContract.PANE_SECOND, next, accepted -> {
                        if (!liveSplit(run, operation)) return;
                        splitTrace("second-launch-accepted=" + accepted);
                        if (!accepted) { splitFailed(); return; }
                        splitPending = false;
                        splitRequested = true;
                        splitConfirmed = false;
                        verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
                        current = first;
                        second = next;
                        target = true;
                        arrange();
                        refreshSplitControl();
                        showPage(Page.HOME);
                        layoutChanged();
                        scheduleSplitPoll(600);
                    });
                }
            });
        }, 650);
    }

    private void splitFailed() {
        splitTrace("split-failed; restore=" + restoringSplit);
        current = null;
        target = false;
        resetSplit(restoringSplit);
        restoringSplit = false;
        showPage(Page.HOME);
        showStatus(R.string.split_rejected);
    }

    private void cancelPendingSplit() {
        restoreEligible = false;
        if (splitPending || (splitRequested && !splitConfirmed)) resetSplit();
    }

    private void stopSplit() {
        resetSplit();
    }

    /** Retain the first app on a deliberate exit; never assume an accepted reset is applied. */
    private void resetSplit() { resetSplit(false); restoringSplit = false; }

    private void resetSplit(boolean retainPreviouslyObserved) {
        splitOperation++;
        if (!retainPreviouslyObserved) prefs.clearSplitResume();
        main.removeCallbacks(splitPoll);
        splitPending = false;
        splitRequested = false;
        splitConfirmed = false;
        second = null;
        lastObservation = 0L;
        resetInterruptedSplit = host.canSplit();
        arrange();
        refreshSplitControl();
        layoutChanged();
    }

    private void launchSplitApp(int pane, ComponentName app) {
        if (!ready || splitPending || resetInterruptedSplit || !host.canSplit()) return;
        ComponentName other = pane == ProfileContract.PANE_FIRST ? second : current;
        if (other != null && other.getPackageName().equals(app.getPackageName())) {
            showStatus(R.string.split_distinct_apps);
            return;
        }
        final int run = session, operation = ++splitOperation;
        splitPending = true;
        refreshSplitControl();
        host.launchInPane(pane, app, accepted -> {
            if (!liveSplit(run, operation)) return;
            splitPending = false;
            if (accepted) {
                if (pane == ProfileContract.PANE_FIRST) current = app; else second = app;
                splitConfirmed = false;
                lastResumeWrite = 0L;
                prefs.clearSplitResume();
                verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
                scheduleSplitPoll(600);
                target = true;
                hideStatus();
                showPage(Page.HOME);
                layoutChanged();
            } else {
                showStatus(R.string.split_rejected);
                scheduleSplitPoll(650);
            }
            refreshSplitControl();
        });
    }

    private void scheduleSplitPoll(long delay) {
        main.removeCallbacks(splitPoll);
        if (started && host.canSplit()) main.postDelayed(splitPoll, delay);
    }

    private void readSplitStatus() {
        if (!started || !host.canSplit() || !splitRequested) return;
        final int run = session, operation = splitOperation;
        host.splitStatus(state -> {
            if (!started || run != session || operation != splitOperation) return;
            if (splitPending) { scheduleSplitPoll(1000); return; }
            if (state != null && state.containsKey(ProfileContract.SPLIT_ENABLED)) {
                boolean enabled = state.getBoolean(ProfileContract.SPLIT_ENABLED);
                String first = state.getString(ProfileContract.SPLIT_FIRST);
                String next = state.getString(ProfileContract.SPLIT_SECOND);
                boolean observed = enabled && current != null && second != null &&
                        current.flattenToString().equals(first) && second.flattenToString().equals(next) &&
                        state.getInt(ProfileContract.SPLIT_RATIO) == prefs.splitRatio();
                if (splitRequested && observed) {
                    lastObservation = android.os.SystemClock.elapsedRealtime();
                    splitConfirmed = true;
                    long now = System.currentTimeMillis();
                    if (lastResumeWrite == 0L || now < lastResumeWrite || now - lastResumeWrite >= 15000L) {
                        prefs.saveObservedSplit(current, second, prefs.splitRatio(), now);
                        lastResumeWrite = now;
                        restoringSplit = false;
                        splitTrace("observed-record-saved");
                    }
                } else if (splitRequested && splitConfirmed && !enabled) {
                    splitFailed();
                    return;
                } else if (splitRequested && !observed) {
                    if (splitConfirmed) {
                        splitConfirmed = false;
                        lastResumeWrite = 0L;
                        prefs.clearSplitResume();
                        verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
                    }
                }
                refreshSplitControl();
            } else if (splitConfirmed && android.os.SystemClock.elapsedRealtime() - lastObservation >= 10000L) {
                // A stale observation cannot keep advertising a confirmed split.
                splitConfirmed = false;
                prefs.clearSplitResume();
                lastResumeWrite = 0L;
                verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
                refreshSplitControl();
            }
            if (splitRequested && !splitConfirmed && android.os.SystemClock.elapsedRealtime() >= verificationDeadline) {
                splitFailed();
                return;
            }
            if (splitRequested) scheduleSplitPoll(1500);
        });
    }

    private boolean tryRestoreSplit() {
        if (!restoreEligible || !appsLoaded || !ready || !resumed || dockPx <= 0) return false;
        restoreEligible = false;
        if (!host.canSplit()) { splitTrace("restore-unsupported"); return false; }
        ComponentName a = prefs.resumeFirst(), b = prefs.resumeSecond();
        boolean validRecord = a != null && b != null && SplitResumePolicy.eligible(prefs.resumeObservedAt(), System.currentTimeMillis(),
                prefs.resumeRatio(), a.getPackageName(), b.getPackageName());
        boolean firstAvailable = validRecord && AppCatalog.find(apps, a.flattenToString()) != null;
        boolean secondAvailable = validRecord && AppCatalog.find(apps, b.flattenToString()) != null;
        splitTrace("restore-record=" + validRecord + "; first-available=" + firstAvailable + "; second-available=" + secondAvailable);
        if (!validRecord) { prefs.clearSplitResume(); return false; }
        if (!firstAvailable || !secondAvailable) return false;
        restoringSplit = true;
        autoLaunch.cancel();
        prefs.setSplitRatio(prefs.resumeRatio());
        requestSplit(a, b);
        return true;
    }

    private boolean guestHome() {
        Display display = getDisplay();
        return BuildConfig.GUEST_HOME_LAB && !host.connected() && display != null &&
                display.getDisplayId() == Display.DEFAULT_DISPLAY;
    }

    private void launch(ComponentName component) {
        if (BuildConfig.GUEST_HOME_LAB) {
            android.util.Log.i("GuestHomeLab", "launch-request " + component);
            if (!guestHome() || !started || !resumed || component == null ||
                    AppCatalog.find(apps, component.flattenToString()) == null) {
                android.util.Log.w("GuestHomeLab", "launch-denied home=" + guestHome() + " started=" + started + " resumed=" + resumed);
                showStatus(R.string.status_rejected);
                return;
            }
            try {
                Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                android.util.Log.i("GuestHomeLab", "launch-submitted " + component.flattenToShortString());
                hideStatus();
            } catch (android.content.ActivityNotFoundException | SecurityException failure) {
                android.util.Log.w("GuestHomeLab", "launch-failed", failure);
                showStatus(R.string.status_rejected);
            }
            return;
        }
        if (resetInterruptedSplit) { showStatus(R.string.status_connecting); layoutChanged(); return; }
        if (!host.connected()) { showStatus(R.string.status_standalone); return; }
        if (!host.canLaunch()) { showStatus(R.string.status_no_launch); return; }
        if (!ready) { showStatus(R.string.status_connecting); layoutChanged(); return; }
        if (component.equals(current)) {
            // The host keeps the task while the launcher is shown: reveal it instead of relaunching.
            target = true;
            showPage(page);
            layoutChanged();
            return;
        }
        final int run = session;
        host.launch(component, accepted -> {
            if (run != session) return;
            if (!accepted) { showStatus(R.string.status_rejected); return; }
            // Accepted means queued; HeadSwap still validates and places the window.
            current = component;
            target = true;
            hideStatus();
            showPage(page);
            layoutChanged();
        });
    }

    private void toggleFavorite(AppEntry app) {
        Favorites favorites = prefs.favorites();
        if (favorites.contains(app.key)) {
            favorites.remove(app.key);
            toast(getString(R.string.apps_unpinned, app.label));
        } else if (favorites.add(app.key)) {
            toast(getString(R.string.apps_pinned, app.label));
        } else {
            toast(getString(R.string.apps_full));
            return;
        }
        prefs.setFavorites(favorites);
    }

    private void toast(String text) {
        status.setText(text);
        Ui.visible(status, true);
        main.removeCallbacks(hideStatusLater);
        main.postDelayed(hideStatusLater, 2500);
    }

    private final Runnable hideStatusLater = this::hideStatus;

    // ---------------------------------------------------------------- host layout

    /** Any change to the music column, dock or target visibility must be reported again. */
    private void layoutChanged() {
        ready = false;
        layoutRevision++;
        attempts = 0;
        main.removeCallbacks(layoutRetry);
        main.removeCallbacks(mediaPoll);
        main.removeCallbacks(notificationPoll);
        if (started) main.post(layoutRetry);
    }

    private void publishLayout() {
        if (!started) return;
        if (guestHome()) {
            side.showAccess(false);
            dock.setNotifications(false, 0);
            hideStatus();
            return;
        }
        Display display = getDisplay();
        if (!host.connected() || display == null || display.getDisplayId() == Display.DEFAULT_DISPLAY || !host.canChrome()) {
            side.showAccess(false);
            dock.setNotifications(false, 0);
            showStatus(R.string.status_standalone);
            return;
        }
        final int run = session, revision = layoutRevision;
        host.setLayout(prefs.musicVisible(), prefs.musicOnRight(), target, dockPx, accepted -> {
            if (!started || run != session || revision != layoutRevision) return;
            ready = accepted;
            if (accepted && resetInterruptedSplit && host.canSplit()) {
                ready = false;
                // A dashboard update and split reset share the host's layout reservation.
                // Do not immediately submit a second request into the same busy slot.
                main.postDelayed(() -> submitSplitReset(run, revision, 0), LAYOUT_RETRY_MS);
                return;
            }
            if (accepted) {
                if (status.getText().toString().equals(getString(R.string.status_connecting))
                        || status.getText().toString().equals(getString(R.string.status_unavailable))) hideStatus();
                side.showAccess(host.canMedia());
                readMedia();
                readNotifications();
                if (splitRequested) scheduleSplitPoll(650);
                maybeAutoLaunch();
            } else if (++attempts < LAYOUT_ATTEMPTS) {
                main.postDelayed(layoutRetry, LAYOUT_RETRY_MS);
            } else {
                showStatus(R.string.status_unavailable);
            }
        });
    }

    private boolean liveReset(int run, int revision) {
        return started && run == session && revision == layoutRevision && resetInterruptedSplit;
    }

    private void submitSplitReset(int run, int revision, int attempt) {
        if (!liveReset(run, revision)) return;
        host.setSplitLayout(false, prefs.splitRatio(), dockPx, accepted -> {
            if (!liveReset(run, revision)) return;
            splitTrace("reset-layout-accepted=" + accepted + "; attempt=" + attempt);
            if (!accepted) {
                retrySplitReset(run, revision, attempt);
                return;
            }
            main.postDelayed(() -> {
                if (!liveReset(run, revision)) return;
                host.splitStatus(observed -> {
                    if (!liveReset(run, revision)) return;
                    if (observed != null && observed.containsKey(ProfileContract.SPLIT_ENABLED)
                            && !observed.getBoolean(ProfileContract.SPLIT_ENABLED)) {
                        splitTrace("reset-layout-observed");
                        resetInterruptedSplit = false;
                        layoutChanged();
                    } else retrySplitReset(run, revision, attempt);
                });
            }, LAYOUT_RETRY_MS);
        });
    }

    private void retrySplitReset(int run, int revision, int attempt) {
        if (!liveReset(run, revision)) return;
        if (attempt + 1 < LAYOUT_ATTEMPTS) {
            main.postDelayed(() -> submitSplitReset(run, revision, attempt + 1), LAYOUT_RETRY_MS);
        } else {
            splitTrace("reset-layout-unconfirmed");
            showStatus(R.string.status_unavailable);
        }
    }

    private void maybeAutoLaunch() {
        if (!appsLoaded || !ready || !resumed || splitRequested || splitPending || resetInterruptedSplit) return;
        if (tryRestoreSplit()) return;
        if (!autoLaunch.shouldFire(connection, ready, resumed)) return;
        ComponentName nav = prefs.navigationApp();
        if (nav != null) launch(nav);
    }

    // ---------------------------------------------------------------- polling

    private void readMedia() {
        main.removeCallbacks(mediaPoll);
        if (!started || !ready || splitRequested || !prefs.musicVisible() || !host.canMedia()) return;
        final int run = session;
        host.nowPlaying(track -> {
            if (!started || run != session) return;
            side.showTrack(track);
            main.postDelayed(mediaPoll, MEDIA_POLL_MS);
        });
    }

    private void readNotifications() {
        main.removeCallbacks(notificationPoll);
        if (!started || !ready || !host.canNotifications()) { dock.setNotifications(false, 0); return; }
        final int run = session;
        host.notificationStatus(true, bundle -> {
            if (!started || run != session) return;
            boolean enabled = bundle != null && bundle.getBoolean("enabled");
            dock.setNotifications(enabled, bundle == null ? 0 : bundle.getInt("count"));
            main.postDelayed(notificationPoll, NOTIFICATION_POLL_MS);
        });
    }

    private void refreshWeather() {
        main.removeCallbacks(weatherRefresh);
        if (!started || !prefs.weather()) { side.setWeather(null); return; }
        final int run = session;
        background.execute(() -> {
            String line = Weather.fetch(this);
            main.post(() -> { if (started && run == session) side.setWeather(line); });
        });
        main.postDelayed(weatherRefresh, WEATHER_REFRESH_MS);
    }

    // ---------------------------------------------------------------- settings changes

    @Override public void onSharedPreferenceChanged(SharedPreferences shared, String key) {
        if (key == null) return;
        switch (key) {
            case "music_visible":
            case "music_right":
                arrange();
                layoutChanged();
                break;
            case "clock_24h":
                updateClock();
                break;
            case "favorites":
                refreshFavorites();
                drawer.setApps(apps, app -> prefs.favorites().contains(app.key));
                break;
            case "navigation_app":
                refreshFavorites();
                break;
            case "weather":
                refreshWeather();
                break;
            default:
                break;
        }
    }
}
