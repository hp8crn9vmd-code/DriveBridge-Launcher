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
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.drivebridge.launcher.apps.MapActions;
import com.drivebridge.launcher.core.NavigationPlan;
import com.drivebridge.launcher.core.VoiceCommand;
import com.drivebridge.launcher.ui.PlacesDialog;
import com.drivebridge.launcher.apps.CatalogMonitor;
import com.drivebridge.launcher.core.RecentApps;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.core.AutoLaunchGate;
import com.drivebridge.launcher.core.CatalogIndex;
import com.drivebridge.launcher.core.SavedPairs;
import com.drivebridge.launcher.core.SavedWorkspaces;
import com.drivebridge.launcher.core.WorkspaceRestore;
import com.drivebridge.launcher.core.SessionRead;
import com.drivebridge.launcher.core.MediaPlayback;
import com.drivebridge.launcher.core.NotificationAccess;
import com.drivebridge.launcher.host.PlaybackLink;
import com.drivebridge.launcher.core.RestoreTimer;
import com.drivebridge.launcher.core.LaunchRequestGate;
import com.drivebridge.launcher.core.ClockText;
import com.drivebridge.launcher.core.AdaptiveWorkspace;
import com.drivebridge.launcher.core.WorkspaceConfirmation;
import com.drivebridge.launcher.core.WorkspaceChoice;
import com.drivebridge.launcher.core.WorkspaceMode;
import com.drivebridge.launcher.core.WorkspaceRenderPlan;
import com.drivebridge.launcher.core.CatalogConfirmation;
import com.drivebridge.launcher.core.CatalogDrag;
import android.view.MotionEvent;
import com.drivebridge.launcher.core.DashboardGeometry;
import com.drivebridge.launcher.core.DockMode;
import com.drivebridge.launcher.core.Favorites;
import com.drivebridge.launcher.core.SplitResumePolicy;
import com.drivebridge.launcher.core.SplitSelection;
import com.drivebridge.launcher.core.PaneTransition;
import com.drivebridge.launcher.host.PaneRunner;
import com.drivebridge.launcher.ui.PaneControls;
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
import java.time.Instant;
import java.time.ZoneId;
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

    private static final int DOCK_DP = AdaptiveWorkspace.DEFAULT_DOCK_DP;
    private static final long LAYOUT_RETRY_MS = 650,
            WEATHER_REFRESH_MS = 30 * 60 * 1000L;
    private static final int LAYOUT_ATTEMPTS = 8;

    private final Handler main = new Handler(Looper.getMainLooper());
    private CatalogMonitor catalogMonitor;
    private final RecentApps recentApps = new RecentApps();
    private boolean reuseBlocked;
    private final ExecutorService networkWorker = Executors.newSingleThreadExecutor();
    private final Handler weatherMain = new Handler(Looper.getMainLooper());
    private final com.drivebridge.launcher.core.WeatherWork weatherWork = new com.drivebridge.launcher.core.WeatherWork();
    private boolean weatherDemand;
    private final HostLink host = new HostLink();
    private final AutoLaunchGate autoLaunch = new AutoLaunchGate();
    private final LaunchRequestGate<ComponentName> launchRequests = new LaunchRequestGate<>();
    private final com.drivebridge.launcher.core.BackFallbackGate backFallback = new com.drivebridge.launcher.core.BackFallbackGate();
    private final Runnable layoutRetry = this::publishLayout,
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
    private TextView divider;
    private boolean dividerHorizontal;
    private CatalogDrag.Gesture catalogGesture;

    private CatalogIndex<AppEntry> catalog = CatalogIndex.of(List.of(), app -> app.key);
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
    private SplitSelection pendingSelection;
    private final PaneControls paneControls = new PaneControls();
    private Runnable afterPaneReveal;
    private PaneRunner paneRunner;
    private boolean paneInterrupted, expandWithoutMusic;
    /** Explicit one-tap recovery for this connection. Do not persist an unobserved destination. */
    private SplitSelection returnPair;
    private final SessionRead splitReads = new SessionRead();
    private static final String SPLIT_LOG = "DriveBridgeSplit";
    private void splitTrace(String event) { android.util.Log.i(SPLIT_LOG, event); }
    /** connection changes only when HeadSwap hands over a new session; session also changes on every stop. */
    private int connection, session, attempts, layoutRevision, dockPx;
    private boolean viewportMusic;
    private final MediaPlayback<Bitmap> playback = PlaybackLink.create(host, this::renderPlayback, this::mediaNotice);
    private final SessionRead updateReads = new SessionRead();
    private final NotificationAccess notificationGate = new NotificationAccess();
    private boolean notificationEntryReported;
    private AlertDialog notificationReview;
    private com.drivebridge.launcher.core.HostObservation hostObservation = com.drivebridge.launcher.core.HostObservation.INACTIVE;
    private int viewportWidth, viewportHeight;
    private int desiredEdge = -1, appliedEdge = -1, appliedEdgePx;
    private long workspaceTicket, lastWireRevision, choiceEpoch;
    private final PlacesDialog places=new PlacesDialog();
    private boolean placementUserRequested;
    private boolean catalogRequested;
    private int catalogRatio = 650;
    private CatalogConfirmation.Applied catalogApplied;
    private WorkspaceRenderPlan renderedWorkspace;
    private WorkspaceMode observedMode;
    /** DB-P10 connectivity widget: the default network's class and validation, while started. */
    private android.net.ConnectivityManager.NetworkCallback networkCallback;
    /** DB-P10 native widgets: hosted on this display while started, bound only from the phone. */
    private android.appwidget.AppWidgetHost widgetHost;
    private final java.util.Map<Integer, android.appwidget.AppWidgetHostView> nativeViews = new java.util.HashMap<>();
    private boolean widgetHostListening;
    /** DB-P09 Custom Workspace restore in progress, owned by one session; null when idle. */
    private WorkspaceRestore workspaceRestore;
    private RestoreTimer restoreTick;
    private boolean restoreActing;

    private final BroadcastReceiver clockTick = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateClock(); }
    };

    // ---------------------------------------------------------------- lifecycle

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(com.drivebridge.launcher.ui.EnglishUi.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        prefs = new Prefs(this);
        Ui.setPalette(prefs.palette());
        Ui.applyWindow(getWindow());
        applyMotion(false);
        icons = new IconCache(this);
        catalogMonitor = new CatalogMonitor(this, icons, this::setApps, this::packageChanged,
                () -> toast(getString(R.string.apps_refresh_failed)));
        if (state != null) {
            reuseBlocked = state.getBoolean("reuse_blocked");
            page = Page.values()[Math.max(0, Math.min(Page.values().length - 1, state.getInt("page")))];
            target = state.getBoolean("target");
            current = ComponentName.unflattenFromString(String.valueOf(state.getString("current")));
            second = ComponentName.unflattenFromString(String.valueOf(state.getString("second")));
            splitRequested = state.getBoolean("split_requested") && current != null && second != null;
            resetInterruptedSplit = state.getBoolean("split_interrupted");
        }
        buildViews();
        connection = session = host.attach(ProfileSession.from(getIntent()));
        desiredEdge = host.canEdgeWorkspace() ? prefs.dockEdge() : -1;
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
        state.putBoolean("reuse_blocked", reuseBlocked);
        state.putBoolean("target", target);
        if (current != null) state.putString("current", current.flattenToString());
        if (second != null) state.putString("second", second.flattenToString());
        boolean interrupted = splitPending || pendingSelection != null;
        state.putBoolean("split_requested", splitRequested && !interrupted);
        state.putBoolean("split_interrupted", resetInterruptedSplit || interrupted);
    }

    @Override protected void onNewIntent(Intent intent) {
        places.close();
        microphoneResult=null;
        if(voicePanel!=null)voicePanel.close();
        endSessionRequests();
        choiceEpoch++;
        returnPair = null;
        expandWithoutMusic = false;
        recentApps.clear();
        drawer.setRecents(List.of());
        stopWeatherDemand();
        drawer.cancelCatalogResize();
        super.onNewIntent(intent);
        setIntent(intent);
        connection = session = host.attach(ProfileSession.from(intent));
        workspaceTicket++;
        desiredEdge = host.canEdgeWorkspace() ? prefs.dockEdge() : -1;
        appliedEdge = -1;
        appliedEdgePx = 0;
        placementUserRequested = false;
        catalogRequested = false;
        catalogApplied = null;
        target = false;
        current = null;
        second = null;
        splitRequested = false;
        splitPending = false;
        splitConfirmed = false;
        pendingSelection = null;
        restoringSplit = false;
        lastObservation = 0L;
        resetInterruptedSplit = false;
        restoreEligible = true;
        splitOperation++;
        ready = false;
        refreshSplitControl();
        autoLaunch.arm(connection, prefs.autoMap(), prefs.navigationApp() != null);
        if (started) {
            startSession();
            syncWeather();
        }
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        icons.foreground(true);
        watchPhoneNetwork();
        startNativeWidgets();
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) {
            bars.hide(WindowInsets.Type.systemBars());
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
        IntentFilter clockEvents = new IntentFilter(Intent.ACTION_TIME_TICK);
        clockEvents.addAction(Intent.ACTION_TIME_CHANGED);
        clockEvents.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clockTick, clockEvents);
        updateClock();
        startSession();
        maybeCheckForUpdate();
        syncWeather();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (paneInterrupted) {
            // A pause without a stop still invalidates queued launches. Recover only when foreground.
            paneInterrupted = false;
            if (splitPending) splitFailed();
            else if (splitRequested) layoutChanged();
        }
        resumeVoicePermission();
        applyMotion(true);
        readMedia();
        readNotifications();
        maybeAutoLaunch();
    }

    @Override protected void onPause() {
        if (paneRunner != null) {
            if (paneRunner.checkingSource()) {
                splitPending = false;
                pendingSelection = null;
                returnPair = null;
            }
            paneInterrupted = true;
            stopPaneRunner();
            workspaceTicket++;
            splitOperation++;
        }
        paneControls.close();
        afterPaneReveal = null;
        places.close();
        if(voicePanel!=null)voicePanel.close();
        backFallback.invalidate();
        choiceEpoch++;
        cancelCatalogGesture();
        drawer.cancelCatalogResize();
        resumed = false;
        invalidateMedia();
        invalidateNotifications();
        drawer.dismissSearchInput();
        super.onPause();
    }

    private void endSessionRequests() {
        paneInterrupted = false;
        paneControls.close();
        afterPaneReveal = null;
        stopPaneRunner();
        updateReads.invalidate();
        splitReads.invalidate();
        cancelWorkspaceRestore();
        invalidateNotifications();
        invalidateMedia();
        invalidateSingleLaunch();
        cancelCatalogGesture();
        catalogMonitor.stop();
    }

    @Override protected void onStop() {
        stopPhoneNetwork();
        stopNativeWidgets();
        endSessionRequests();
        started = false;
        stopWeatherDemand();
        icons.foreground(false);
        setHostObservation(com.drivebridge.launcher.core.HostObservation.INACTIVE);
        workspaceTicket++;
        ready = false;
        splitOperation++;
        // The same Binder session can outlive a temporary Activity stop. Keep a completed
        // pair as a candidate, but require fresh observations after returning.
        if (splitPending || pendingSelection != null) {
            reuseBlocked = true;
            pendingSelection = null;
            resetInterruptedSplit = true;
            splitRequested = false;
            second = null;
            target = false;
            if (!restoringSplit) prefs.clearSplitResume();
            restoringSplit = false;
        }
        splitPending = false;
        splitConfirmed = false;
        session = host.invalidate();
        main.removeCallbacksAndMessages(null);
        try { unregisterReceiver(clockTick); } catch (IllegalArgumentException notRegistered) { }
        super.onStop();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (icons != null) icons.trimMemory(level);
    }

    @Override protected void onDestroy() {
        if(voicePanel!=null)voicePanel.destroy();
        prefs.raw().unregisterOnSharedPreferenceChangeListener(this);
        catalogMonitor.close();
        main.removeCallbacksAndMessages(null);
        host.close();
        icons.shutdown();
        networkWorker.shutdownNow();
        weatherMain.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void setHostObservation(com.drivebridge.launcher.core.HostObservation state) {
        hostObservation = state;
        if (home != null) home.setConnectionStatus(state);
    }

    private void startSession() {
        session = host.invalidate();
        appsLoaded = false;
        if (splitRequested) {
            lastObservation = 0L;
            verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
        }
        arrange();
        catalogMonitor.start();
        refreshSplitControl();
        showStatus(host.connected() ? R.string.status_connecting : R.string.status_standalone);
        layoutChanged();
    }

    // ---------------------------------------------------------------- views

    private void buildViews() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.workspaceBackdrop(this));

        workspace = new LinearLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        workspace.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.addView(workspace, new LinearLayout.LayoutParams(-1, 0, 1));

        side = new SidePanel(this, this::sendMediaCommand);
        mainArea = new FrameLayout(this);
        home = new HomePage(this, icons, this::map, this::open, this::sendMediaCommand, this::openVoiceApp, () -> openConfiguredShortcut(prefs.voiceApp()), this::openPhoneApp,
                this::apps, () -> musicShortcut(false), () -> musicShortcut(true),
                this::settings, this::chooseWorkspace, this::configureSplit,
                new HomePage.Places(()->reviewPlace(NavigationPlan.Place.HOME),
                        ()->reviewPlace(NavigationPlan.Place.WORK),this::showPlaces));
        home.onChromeChanged(() -> {
            updateHomeChrome();
            if (started && page == Page.HOME && !target) layoutChanged();
        });
        home.onPlayerVisibilityChanged(this::readMedia);
        home.onChangePhone(() -> phoneShortcut(true));
        home.onEmptyFavorites(this::apps);
        home.setConnectionStatus(hostObservation);
        drawer = new AppDrawer(this, icons, this::open, this::toggleFavorite);
        mainArea.addView(home, new FrameLayout.LayoutParams(-1, -1));
        mainArea.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        divider = Ui.text(this,"",18,true,R.color.text);
        divider.setGravity(Gravity.CENTER);
        divider.setContentDescription(getString(R.string.catalog_divider));
        // Drag only; the catalog's size slider is the accessible equivalent shown with it.
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        divider.setBackground(Ui.glass(this,10));
        divider.setOnTouchListener(this::dragCatalog);
        mainArea.addView(divider,new FrameLayout.LayoutParams(1,1));
        Ui.visible(divider,false);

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
        status.setMinHeight(Ui.dp(this, Ui.MIN_TOUCH_DP));
        // Status changes are announced; a tap dismisses the message.
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.asButton(status, getString(R.string.action_dismiss));
        Ui.visible(status, false);

        dock = new DockBar(this, icons, this);
        dock.home.setId(R.id.db_dock_home);
        dock.apps.setId(R.id.db_dock_apps);
        dock.home.setOnLongClickListener(v->{
            if(started && resumed && !splitPending && !resetInterruptedSplit) {
                home();
                openVoiceApp();
            }
            return true;
        });
        dockPx = Ui.dp(this, DOCK_DP);
        root.addView(dock, new LinearLayout.LayoutParams(-1, dockPx));
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int width = r - l, height = b - t;
            if (width <= 0 || height <= 0 || (width == viewportWidth && height == viewportHeight)) return;
            viewportWidth = width;
            viewportHeight = height;
            main.post(() -> {
                if (isDestroyed()) return;
                boolean previousMusic = viewportMusic;
                int previousDock = dockPx;
                updateWorkspacePolicy();
                if (previousMusic != viewportMusic || previousDock != dockPx || desiredEdge >= 0) {
                    arrange();
                    layoutChanged();
                }
            });
        });

        setContentView(root);
        arrange();
        showPage(page);
        refreshFavorites();
    }

    private boolean allowMusicColumn() {
        // Expansion is temporary. Never change the saved dashboard preference.
        return prefs.musicVisible() && !(expandWithoutMusic && returnPair != null && !splitRequested && current != null);
    }

    private void updateWorkspacePolicy() {
        if (viewportWidth <= 0 || viewportHeight <= 0) {
            viewportMusic = false;
            return;
        }
        AdaptiveWorkspace.Plan plan = AdaptiveWorkspace.measure(viewportWidth, viewportHeight,
                getResources().getDisplayMetrics().density, allowMusicColumn());
        viewportMusic = appliedEdge < 0 && plan.music();
        dockPx = appliedEdge >= 0 ? appliedEdgePx : plan.dockPx();
        positionDock();
    }

    /** Optional legacy side column is used only when the measured viewport can afford it. */
    private void arrange() {
        updateWorkspacePolicy();
        dock.setEdgeAvailable(host.canEdgeWorkspace(), appliedEdge >= 0);
        dock.setCatalogAvailable(host.canCatalogWorkspace(), catalogApplied != null);
        WorkspaceRenderPlan next = WorkspaceRenderPlan.measure(viewportMusic, splitRequested,
                prefs.musicOnRight(), catalogApplied);
        // Reparent only if the composition or verified catalog rectangle actually changes.
        // A repeated host acknowledgment must not detach the active search/editor views.
        if (!next.equals(renderedWorkspace)) {
            workspace.removeAllViews();
            workspace.setOrientation(LinearLayout.HORIZONTAL);
            switch (next.kind()) {
                case CATALOG -> {
                    var bounds = next.catalog();
                    var params = new LinearLayout.LayoutParams(bounds.width(), bounds.height());
                    params.leftMargin = bounds.left();
                    params.topMargin = bounds.top();
                    workspace.addView(mainArea, params);
                }
                case MUSIC_LEFT, MUSIC_RIGHT -> {
                    int musicWeight = DashboardGeometry.MUSIC_NUMERATOR;
                    int mainWeight = DashboardGeometry.MUSIC_DENOMINATOR - musicWeight;
                    if (next.kind() == WorkspaceRenderPlan.Kind.MUSIC_LEFT) workspace.addView(side, column(musicWeight));
                    workspace.addView(mainArea, column(mainWeight));
                    if (next.kind() == WorkspaceRenderPlan.Kind.MUSIC_RIGHT) workspace.addView(side, column(musicWeight));
                }
                case MAIN_ONLY -> workspace.addView(mainArea, column(DashboardGeometry.MUSIC_DENOMINATOR));
            }
            renderedWorkspace = next;
        }
        positionCatalogDivider();
        updateCatalogControl();
        dock.setMusicActive(next.music());
        dock.showClock(!next.music());
        updateHomeChrome();
        syncWeather();
        traceWorkspaceMode();
    }

    private void watchPhoneNetwork() {
        stopPhoneNetwork();
        var connectivity = getSystemService(android.net.ConnectivityManager.class);
        if (connectivity == null) { home.setPhoneNetwork(null); return; }
        home.setPhoneNetwork(phoneNetwork(connectivity.getNetworkCapabilities(connectivity.getActiveNetwork())));
        var callback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(android.net.Network network, android.net.NetworkCapabilities caps) {
                if (networkCallback == this) home.setPhoneNetwork(phoneNetwork(caps));
            }
            @Override public void onLost(android.net.Network network) {
                if (networkCallback == this) home.setPhoneNetwork(com.drivebridge.launcher.core.PhoneNetwork.State.NONE);
            }
        };
        try {
            // Delivered on the main thread; a stale callback is ignored by identity.
            connectivity.registerDefaultNetworkCallback(callback, main);
            networkCallback = callback;
        } catch (RuntimeException unavailable) {
            home.setPhoneNetwork(null);
        }
    }

    private void startNativeWidgets() {
        if (widgetHost == null) widgetHost = new android.appwidget.AppWidgetHost(this, com.drivebridge.launcher.settings.NativeWidgetFlow.HOST_ID);
        try {
            widgetHost.startListening();
            widgetHostListening = true;
        } catch (RuntimeException unavailable) {
            widgetHostListening = false;
        }
        refreshNativeWidgets();
    }

    private void stopNativeWidgets() {
        if (widgetHost == null || !widgetHostListening) return;
        try { widgetHost.stopListening(); } catch (RuntimeException ignored) { }
        widgetHostListening = false;
    }

    private void refreshNativeWidgets() {
        if (widgetHost == null) return;
        var manager = android.appwidget.AppWidgetManager.getInstance(this);
        if(!widgetHostListening || manager==null) {
            nativeViews.clear();
            home.setNativeWidgets(List.of(),List.of());
            return;
        }
        List<android.appwidget.AppWidgetHostView> views = new ArrayList<>();
        List<Integer> heights = new ArrayList<>();
        java.util.Set<Integer> kept = new java.util.HashSet<>();
        float density = getResources().getDisplayMetrics().density;
        for (var entry : prefs.nativeWidgets().entries()) {
            try {
                var info=manager.getAppWidgetInfo(entry.id());
                if(info==null || info.provider==null
                        || !entry.matches(entry.id(),info.provider.flattenToString())
                        || !android.os.Process.myUserHandle().equals(info.getProfile()))continue;
                var view=nativeViews.get(entry.id());
                var shown=view==null?null:view.getAppWidgetInfo();
                if(shown==null || !info.provider.equals(shown.provider) || view.getAppWidgetId()!=entry.id()) {
                    view=widgetHost.createView(this,entry.id(),info);
                }
                var bound=view.getAppWidgetInfo();
                if(bound==null || bound.provider==null
                        || !entry.matches(view.getAppWidgetId(),bound.provider.flattenToString())
                        || !info.getProfile().equals(bound.getProfile()))continue;
                nativeViews.put(entry.id(),view);
                kept.add(entry.id());
                views.add(view);
                heights.add(com.drivebridge.launcher.core.NativeWidgets.heightDp(Math.round(info.minHeight/density)));
            } catch(IllegalArgumentException | SecurityException unavailable) {
                // A revoked or removed widget must not displace the map shortcut.
            }
        }
        nativeViews.keySet().retainAll(kept);
        home.setNativeWidgets(views, heights);
    }

    private void stopPhoneNetwork() {
        var callback = networkCallback;
        networkCallback = null;
        if (callback == null) return;
        var connectivity = getSystemService(android.net.ConnectivityManager.class);
        try { if (connectivity != null) connectivity.unregisterNetworkCallback(callback); } catch (RuntimeException ignored) { }
    }

    private static com.drivebridge.launcher.core.PhoneNetwork.State phoneNetwork(android.net.NetworkCapabilities caps) {
        if (caps == null) return com.drivebridge.launcher.core.PhoneNetwork.State.NONE;
        return com.drivebridge.launcher.core.PhoneNetwork.classify(true,
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI),
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR),
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET),
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED));
    }

    private WorkspaceMode currentWorkspaceMode() {
        return renderedWorkspace == null ? null : WorkspaceMode.observed(target && current != null, splitRequested,
                splitConfirmed, renderedWorkspace.kind());
    }

    @Override public void saveWorkspace() {
        WorkspaceMode mode = currentWorkspaceMode();
        if (mode == null || workspaceRestore != null || splitPending || resetInterruptedSplit || launchRequests.pending()
                || (catalogRequested && catalogApplied == null)) {
            showStatus(R.string.workspace_wait);
            return;
        }
        String first = mode == WorkspaceMode.MINIMAL || current == null ? null : current.flattenToString();
        String next = mode == WorkspaceMode.DUAL_APPS && second != null ? second.flattenToString() : null;
        int ratio = mode == WorkspaceMode.DUAL_APPS ? prefs.splitRatio() : mode == WorkspaceMode.APP_CATALOG ? catalogRatio : 0;
        if (!SavedWorkspaces.valid(appliedEdge, mode, first, next, ratio)) { showStatus(R.string.workspace_wait); return; }
        SavedWorkspaces saved = prefs.savedWorkspaces();
        saved.save(new SavedWorkspaces.Workspace(appliedEdge, mode, first, next, ratio));
        prefs.setSavedWorkspaces(saved);
        toast(getString(R.string.workspace_saved));
    }

    @Override public void chooseWorkspace() {
        cancelWorkspaceRestoreByUser();
        choiceEpoch++;
        final WorkspaceChoice choiceToken = workspaceChoice();
        if (choiceToken == null) { showStatus(R.string.status_connecting); return; }
        List<SavedWorkspaces.Workspace> available = new ArrayList<>();
        for (SavedWorkspaces.Workspace w : prefs.savedWorkspaces().items())
            if ((w.first() == null || catalog.find(w.first()) != null) && (w.second() == null || catalog.find(w.second()) != null))
                available.add(w);
        if (available.isEmpty()) { showStatus(R.string.workspace_none); return; }
        List<String> items = new ArrayList<>();
        for (SavedWorkspaces.Workspace w : available) items.add(workspaceLabel(w));
        items.add(getString(R.string.workspace_remove));
        new AlertDialog.Builder(this).setTitle(R.string.dock_workspaces)
                .setItems(items.toArray(new String[0]), (dialog, index) -> {
                    if (!choiceToken.matches(workspaceChoice())) return;
                    if (index < available.size()) startWorkspaceRestore(available.get(index));
                    else removeWorkspace(available, choiceToken);
                }).setNegativeButton(R.string.action_cancel, null).show();
    }

    private void removeWorkspace(List<SavedWorkspaces.Workspace> available, WorkspaceChoice choiceToken) {
        String[] labels = available.stream().map(this::workspaceLabel).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle(R.string.workspace_remove)
                .setItems(labels, (dialog, index) -> {
                    if (!choiceToken.matches(workspaceChoice())) return;
                    SavedWorkspaces saved = prefs.savedWorkspaces();
                    if (saved.remove(available.get(index))) {
                        prefs.setSavedWorkspaces(saved);
                        showStatus(R.string.workspace_removed);
                    }
                }).setNegativeButton(R.string.action_cancel, null).show();
    }

    private String workspaceLabel(SavedWorkspaces.Workspace w) {
        int mode = switch (w.mode()) {
            case MINIMAL -> R.string.mode_minimal;
            case FULL_APP -> R.string.mode_full_app;
            case DUAL_APPS -> R.string.mode_dual_apps;
            case APP_CATALOG -> R.string.mode_app_catalog;
            case APP_WIDGETS -> R.string.mode_app_widgets;
            case CUSTOM -> R.string.mode_minimal;
        };
        int edge = switch (w.edge()) {
            case 0 -> R.string.dock_placement_bottom;
            case 1 -> R.string.dock_placement_top;
            case 2 -> R.string.dock_placement_left;
            case 3 -> R.string.dock_placement_right;
            default -> R.string.dock_placement_legacy;
        };
        if (w.first() == null) return getString(R.string.workspace_label, getString(mode), getString(edge));
        String apps = appLabel(w.first());
        if (w.second() != null) apps += " + " + appLabel(w.second());
        if (w.ratio() > 0) {
            int share = Math.round(w.ratio() / 10f);
            apps += " (" + share + " / " + (100 - share) + ")";
        }
        return getString(R.string.workspace_label_apps, getString(mode), apps, getString(edge));
    }

    private String appLabel(String component) {
        AppEntry app = catalog.find(component);
        return app == null ? component : app.toString();
    }

    private void startWorkspaceRestore(SavedWorkspaces.Workspace w) {
        cancelWorkspaceRestore();
        if (!started || !ready) { showStatus(R.string.status_connecting); return; }
        workspaceRestore = new WorkspaceRestore(w);
        restoreTick = new RestoreTimer(session, android.os.SystemClock.elapsedRealtime(), this::advanceWorkspaceRestore);
        autoLaunch.cancel();
        restoreEligible = false;
        showStatus(R.string.workspace_restoring);
        splitTrace("workspace-restore-start=" + w.mode().name());
        main.post(restoreTick);
    }

    private void cancelWorkspaceRestore() {
        if (restoreTick != null) {
            restoreTick.cancel();
            main.removeCallbacks(restoreTick);
            restoreTick = null;
        }
        workspaceRestore = null;
    }

    /** A deliberate user action supersedes a restore in progress; the restore's own steps do not. */
    private void cancelWorkspaceRestoreByUser() {
        if (restoreActing || workspaceRestore == null) return;
        splitTrace("workspace-restore-superseded");
        cancelWorkspaceRestore();
    }

    private void advanceWorkspaceRestore(RestoreTimer tick) {
        WorkspaceRestore restore = workspaceRestore;
        if (restore == null || tick != restoreTick) return;
        switch (tick.state(started, session, android.os.SystemClock.elapsedRealtime())) {
            case STOPPED -> { cancelWorkspaceRestore(); return; }
            case EXPIRED -> { finishWorkspaceRestore(false); return; }
            case ACTIVE -> { }
        }
        SavedWorkspaces.Workspace w = restore.target();
        WorkspaceRestore.Action action = restore.next(new WorkspaceRestore.Observed(
                !ready || splitPending || resetInterruptedSplit, host.canEdgeWorkspace(), host.canSplit(),
                host.canCatalogWorkspace(), appliedEdge, placementUserRequested, target && current != null,
                current == null ? null : current.flattenToString(), launchRequests.pending(), splitRequested,
                splitConfirmed && target, second == null ? null : second.flattenToString(), prefs.splitRatio(),
                catalogRequested, catalogApplied != null));
        if (action != WorkspaceRestore.Action.WAIT) splitTrace("workspace-restore-step=" + action.name());
        restoreActing = true;
        try {
            switch (action) {
                case WAIT -> { }
                case SET_EDGE -> {
                    catalogRequested = false;
                    desiredEdge = w.edge();
                    placementUserRequested = true;
                    target = false;
                    showPage(Page.HOME);
                    layoutChanged();
                }
                case EXIT_SPLIT -> stopSplit();
                case CLOSE_CATALOG -> {
                    catalogRequested = false;
                    showPage(Page.HOME);
                    layoutChanged();
                }
                case SHOW_HOME -> home();
                case LAUNCH_FIRST -> {
                    if (w.mode() == WorkspaceMode.APP_WIDGETS) prefs.setMusicVisible(true);
                    else if (w.mode() == WorkspaceMode.FULL_APP) prefs.setMusicVisible(false);
                    showPage(Page.HOME);
                    launch(ComponentName.unflattenFromString(w.first()));
                }
                case OPEN_CATALOG -> {
                    catalogRatio = w.ratio();
                    toggleCatalog();
                }
                case REQUEST_SPLIT -> {
                    if (!requestSplit(ComponentName.unflattenFromString(w.first()),
                            ComponentName.unflattenFromString(w.second()), w.ratio(), false)) {
                        finishWorkspaceRestore(false);
                        return;
                    }
                }
                case DONE -> { finishWorkspaceRestore(true); return; }
                case FAIL -> { finishWorkspaceRestore(false); return; }
            }
        } finally {
            restoreActing = false;
        }
        if (tick == restoreTick) main.postDelayed(tick, RestoreTimer.POLL_MS);
    }

    private void finishWorkspaceRestore(boolean restored) {
        splitTrace("workspace-restore-" + (restored ? "done" : "failed"));
        cancelWorkspaceRestore();
        if (restored) { hideStatus(); toast(getString(R.string.workspace_restored)); }
        else showStatus(R.string.workspace_failed);
    }

    /** Diagnostic only: records the DB-P09 mode name on change, never an app identity. */
    private void traceWorkspaceMode() {
        if (renderedWorkspace == null) return;
        WorkspaceMode mode = WorkspaceMode.observed(target && current != null, splitRequested, splitConfirmed,
                renderedWorkspace.kind());
        if (mode == observedMode) return;
        observedMode = mode;
        splitTrace("workspace-mode=" + (mode == null ? "transition" : mode.name()));
    }

    private void positionDock() {
        boolean vertical = appliedEdge == ProfileContract.EDGE_LEFT || appliedEdge == ProfileContract.EDGE_RIGHT;
        boolean leading = appliedEdge == ProfileContract.EDGE_LEFT || appliedEdge == ProfileContract.EDGE_TOP;
        int orientation = vertical ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
        int index = leading ? 0 : 1;
        LinearLayout.LayoutParams old = (LinearLayout.LayoutParams)dock.getLayoutParams();
        if (root.getOrientation() == orientation && root.indexOfChild(dock) == index &&
                old.width == (vertical ? dockPx : -1) && old.height == (vertical ? -1 : dockPx)) return;
        root.removeView(dock);
        root.setOrientation(orientation);
        workspace.setLayoutParams(vertical ? new LinearLayout.LayoutParams(0,-1,1) : new LinearLayout.LayoutParams(-1,0,1));
        dock.setVertical(vertical);
        root.addView(dock,index,vertical ? new LinearLayout.LayoutParams(dockPx,-1) : new LinearLayout.LayoutParams(-1,dockPx));
    }

    @Override public void toggleCatalog() {
        cancelWorkspaceRestoreByUser();
        if (launchRequests.pending()) return;
        if (!started || !ready || !host.canCatalogWorkspace() || splitPending || resetInterruptedSplit) return;
        if (catalogRequested) { catalogRequested=false; showPage(Page.HOME); layoutChanged(); return; }
        if (!target || current==null || splitRequested) { showStatus(R.string.catalog_unavailable); return; }
        if (desiredEdge<0) desiredEdge=ProfileContract.EDGE_BOTTOM;
        catalogRequested=true;
        showPage(Page.APPS);
        layoutChanged();
    }

    private void positionCatalogDivider() {
        if (catalogApplied == null) {
            Ui.visible(divider,false);
            drawer.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
            return;
        }
        dividerHorizontal = catalogApplied.left() > 0;
        // A 48 dp touch band drawn as a 24 dp strip; the extra area lies over the drawer's padding.
        int size=Ui.dp(this,com.drivebridge.launcher.core.CatalogDividerBand.TOUCH_DP);
        int offset=Ui.dp(this,com.drivebridge.launcher.core.CatalogDividerBand.catalogOffsetDp(AppDrawer.PADDING_DP));
        int inset=size-Ui.dp(this,com.drivebridge.launcher.core.CatalogDividerBand.VISUAL_DP);
        var p= new FrameLayout.LayoutParams(-1,-1);
        if(dividerHorizontal)p.leftMargin=offset;else p.topMargin=offset;
        drawer.setLayoutParams(p);
        divider.setBackground(new android.graphics.drawable.InsetDrawable(Ui.glass(this,10),
                0,0,dividerHorizontal?inset:0,dividerHorizontal?0:inset));
                divider.setPadding(0,0,dividerHorizontal?inset:0,dividerHorizontal?0:inset);
        divider.setText(dividerHorizontal ? "⋮" : "⋯");
        divider.setLayoutParams(dividerHorizontal
                ? new FrameLayout.LayoutParams(size,-1,Gravity.LEFT)
                : new FrameLayout.LayoutParams(-1,size,Gravity.TOP));
        Ui.visible(divider,page==Page.APPS);
        divider.bringToFront();
    }

    private CatalogDrag.Geometry dragGeometry() {
        if (!started || !ready || !catalogRequested || catalogApplied == null || page != Page.APPS)
            return null;
        return new CatalogDrag.Geometry(session, workspaceTicket, dividerHorizontal,
                workspace.getWidth(), workspace.getHeight(), catalogApplied.left(), catalogApplied.top(),
                catalogApplied.width(), catalogApplied.height());
    }

    private void cancelCatalogGesture() {
        if (catalogGesture == null) return;
        catalogGesture = null;
        if (divider != null) {
            if (divider.getParent() != null) divider.getParent().requestDisallowInterceptTouchEvent(false);
            divider.setText(dividerHorizontal ? "⋮" : "⋯");
        }
    }

    private boolean dragCatalog(View v, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancelCatalogGesture();
            CatalogDrag.Geometry geometry = dragGeometry();
            float point = dividerHorizontal ? event.getRawX() : event.getRawY();
            catalogGesture = CatalogDrag.Gesture.begin(geometry, event.getPointerId(0), point);
            if (catalogGesture == null) return false;
            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if (catalogGesture == null) return false;
        if (action == MotionEvent.ACTION_CANCEL || event.getPointerCount() != 1 ||
                action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) {
            cancelCatalogGesture();
            return true;
        }
        CatalogDrag.Geometry geometry = dragGeometry();
        float point = dividerHorizontal ? event.getRawX() : event.getRawY();
        int pointer = event.getPointerId(0);
        if (!catalogGesture.matches(geometry, pointer)) {
            cancelCatalogGesture();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            int preview = catalogGesture.preview(geometry, pointer, point);
            if (preview >= 0) divider.setText(dividerHorizontal ? String.valueOf(preview / 10) : preview / 10 + "%");
        } else if (action == MotionEvent.ACTION_UP) {
            int next = catalogGesture.finish(geometry, pointer, point, Ui.dp(this, 4));
            cancelCatalogGesture();
            if (next >= 0 && next != catalogRatio) {
                catalogRatio = next;
                layoutChanged();
            }
        }
        return true;
    }

    private void traceCatalogControls() {
        if(!BuildConfig.DEBUG || !ready || !started || !host.canCatalogWorkspace())return;
        root.post(()->{
            if(!started||!ready||root.getWidth()<=0||root.getHeight()<=0)return;
            int[] xy=new int[2];dock.apps.getLocationOnScreen(xy);
            android.util.Log.i("DriveBridgeCatalogQA","apps; x="+(xy[0]+dock.apps.getWidth()/2)+"; y="+(xy[1]+dock.apps.getHeight()/2)
                    +"; w="+root.getWidth()+"; h="+root.getHeight());
            if(catalogApplied!=null&&divider.isShown()){
                divider.getLocationOnScreen(xy);
                android.util.Log.i("DriveBridgeCatalogQA","divider; x="+(xy[0]+divider.getWidth()/2)+"; y="+(xy[1]+divider.getHeight()/2)
                        +"; w="+root.getWidth()+"; h="+root.getHeight());
            }
        });
    }

    private void updateCatalogControl() {
        final int run = session;
        final long ticket = workspaceTicket;
        final CatalogConfirmation.Applied bounds = catalogApplied;
        drawer.setCatalogResize(bounds!=null,ready&&catalogRequested,catalogRatio,ratio -> {
            if (!liveWorkspace(run,ticket) || !ready || !catalogRequested || page!=Page.APPS ||
                    bounds==null || !bounds.equals(catalogApplied) || ratio==catalogRatio) return;
            catalogRatio=ratio;
            layoutChanged();
        });
    }

    private WorkspaceChoice workspaceChoice() {
        if (!started || !resumed || !ready || splitPending || resetInterruptedSplit || launchRequests.pending()) return null;
        return new WorkspaceChoice(session, workspaceTicket, splitOperation, choiceEpoch,
                viewportWidth, viewportHeight, page.ordinal());
    }

    @Override public void chooseDockEdge() {
        cancelWorkspaceRestoreByUser();
        if (!host.canEdgeWorkspace()) return;
        choiceEpoch++;
        final WorkspaceChoice choiceToken = workspaceChoice();
        if (choiceToken == null) return;
        String[] options = {getString(R.string.dock_placement_bottom),getString(R.string.dock_placement_top),
                getString(R.string.dock_placement_left),getString(R.string.dock_placement_right),
                getString(R.string.dock_placement_legacy)};
        new AlertDialog.Builder(this).setTitle(R.string.dock_placement)
                .setSingleChoiceItems(options,appliedEdge < 0 ? 4 : appliedEdge,(dialog,choice) -> {
                    dialog.dismiss();
                    if (!choiceToken.matches(workspaceChoice()) || !host.canEdgeWorkspace()) return;
                    autoLaunch.cancel();
                    restoreEligible = false;
                    catalogRequested=false;
                    desiredEdge = choice == 4 ? -1 : choice;
                    placementUserRequested = true;
                    target = false;
                    showPage(Page.HOME);
                    showStatus(R.string.dock_placement_pending);
                    layoutChanged();
                }).setNegativeButton(R.string.action_cancel,null).show();
    }

    private static LinearLayout.LayoutParams column(int weight) {
        return new LinearLayout.LayoutParams(0, -1, weight);
    }

    /** Settings are not part of the startup or hidden-page rendering workload. */
    private void ensureSettings() {
        if(settings!=null)return;
        settings = new SettingsPanel(this, prefs, icons, () -> catalog.entries(), new SettingsPanel.Hooks() {
            @Override public boolean appAvailable(AppEntry app) { return available(app.component); }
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
        // Keep the panel above the home and drawer, below transient overlays.
        mainArea.addView(settings,2,new FrameLayout.LayoutParams(-1,-1));
    }

    private void updateHomeChrome() {
        if(dock==null || home==null)return;
        DockMode mode=DockMode.choose(home.dashboardVisible(),page==Page.HOME,target,
                splitRequested,splitPending,catalogApplied!=null);
        home.showDashboardRail(mode==DockMode.RECEIVER);
        Ui.visible(dock,mode==DockMode.REGULAR);
        if(side!=null)Ui.visible(side,mode==DockMode.REGULAR);
        home.allowSplit(host.canSplit());
    }

    private void showPage(Page next) {
        if(next!=Page.HOME || target) {
            places.close();
            if(voicePanel!=null)voicePanel.close();
        }
        backFallback.invalidate();
        if (next != Page.APPS || target) drawer.dismissSearchInput();
        if(next==Page.SETTINGS)ensureSettings();
        page = next;
        updateHomeChrome();
        Ui.visible(home, next == Page.HOME);
        Ui.visible(drawer, next == Page.APPS);
        if(settings!=null)Ui.visible(settings, next == Page.SETTINGS);
        Ui.visible(divider, next == Page.APPS && catalogApplied != null);
        status.bringToFront();
        Ui.setActive(dock.home, next == Page.HOME && !target);
        Ui.setActive(dock.apps, next == Page.APPS && !target);
        syncWeather();
        refreshSplitControl();
    }

    /** DB-P11: daily metadata check of the official stable release; announced once per version. */
    private void maybeCheckForUpdate() {
        long now = System.currentTimeMillis();
        if (!com.drivebridge.launcher.core.UpdateSchedule.due(prefs.autoUpdateCheck(), prefs.lastUpdateCheck(), now)) return;
        var ticket = updateReads.begin(session);
        prefs.setLastUpdateCheck(now);
        networkWorker.execute(() -> {
            var result = com.drivebridge.launcher.settings.ReleaseCheck.fetch(BuildConfig.VERSION_NAME);
            main.post(() -> {
                if (!updateReads.complete(ticket, session, started && resumed && !isFinishing() && !isDestroyed())
                        || !prefs.autoUpdateCheck()
                        || !com.drivebridge.launcher.core.UpdateSchedule.announce(result, prefs.announcedUpdate())) return;
                prefs.setAnnouncedUpdate(result.version());
                status.setText(getString(R.string.update_notice, result.version()));
                Ui.visible(status, true);
                main.removeCallbacks(hideStatusLater);
                main.postDelayed(hideStatusLater, 8000);
            });
        });
    }

    private final Runnable dismissStandalone = () -> {
        if (!host.connected() && getString(R.string.status_standalone).contentEquals(status.getText()))
            hideStatus();
    };

    private void showStatus(int message) {
        status.removeCallbacks(dismissStandalone);
        if (message == R.string.status_standalone) status.postDelayed(dismissStandalone, 3500);
        status.setText(message);
        Ui.visible(status, true);
    }

    private void hideStatus() { Ui.visible(status, false); }

    private void packageChanged(String name, boolean uninstalled) {
        if (uninstalled) {
            recentApps.uninstall(name);
            if (returnPair != null && (returnPair.first().startsWith(name + "/")
                    || returnPair.second().startsWith(name + "/"))) returnPair = null;
        }
        if (current != null && name.equals(current.getPackageName())) reuseBlocked = true;
        if (pendingSelection != null && (pendingSelection.first().startsWith(name + "/")
                || pendingSelection.second().startsWith(name + "/"))) {
            stopPaneRunner();
            splitFailed();
        }
        ComponentName pending = launchRequests.pendingApp();
        if (pending != null && name.equals(pending.getPackageName())) {
            invalidateSingleLaunch();
            if (started) {
                showPage(page);
                layoutChanged();
            }
        }
    }

    private boolean available(ComponentName component) {
        return appsLoaded && component != null && catalogMonitor.available(component.getPackageName())
                && catalog.find(component.flattenToString()) != null;
    }

    private void remember(ComponentName component) {
        recentApps.record(component.flattenToString());
        drawer.setRecents(catalog.resolve(recentApps.keys()));
    }

    private void setApps(List<AppEntry> loaded) {
        catalog = CatalogIndex.of(loaded, app -> app.key);
        appsLoaded = true;
        Favorites favorites = prefs.favorites();
        // A missing activity may be disabled, hidden by package visibility or mid-update.
        // Resolve only available favorites. Keep saved keys until explicitly removed.
        refreshFavorites(favorites);
        refreshDrawerFavorites(favorites);
        AppEntry shortcut = musicApp();
        home.setMusicShortcut(shortcut == null ? null : shortcut.label);
        refreshSplitControl();
        if(page==Page.SETTINGS&&settings!=null)settings.rebuild();
        maybeAutoLaunch();
    }

    private void refreshDrawerFavorites(Favorites favorites) {
        var membership = favorites.membershipSnapshot();
        drawer.setApps(catalog.entries(), app -> membership.contains(app.key), catalog.resolve(recentApps.keys()));
    }

    private void refreshFavorites() { refreshFavorites(prefs.favorites()); }

    private void refreshFavorites(Favorites favorites) {
        List<AppEntry> list = catalog.resolve(favorites.items());
        dock.setFavorites(list);
        home.setFavorites(list);
        refreshRecentPair();
        ComponentName nav = prefs.navigationApp();
        home.setNavigation(nav == null ? null : catalog.find(nav.flattenToString()));
        ComponentName voice = prefs.voiceApp();
        home.setVoiceApp(voice == null ? null : catalog.find(voice.flattenToString()));
        ComponentName phone = prefs.phoneApp();
        home.setPhoneApp(phone == null ? null : catalog.find(phone.flattenToString()));
    }

    private void updateClock() {
        boolean h24 = prefs.clock24h();
        ClockText.Value value = ClockText.format(Instant.now(), ZoneId.systemDefault(), h24);
        String time = value.time();
        String day = value.date();
        side.setTime(time, day);
        home.setTime(time, day);
        dock.setClock(time);
    }

    // ---------------------------------------------------------------- dock actions

    @Override public void home() {
        home.resetBoard();
        cancelWorkspaceRestoreByUser();
        invalidateSingleLaunch();
        catalogRequested=false;
        autoLaunch.cancel();
        cancelPendingSplit();
        target = false;
        showPage(Page.HOME);
        layoutChanged();
    }

    @Override public void back() {
        restoreEligible = false;
        autoLaunch.cancel();
        if (target) {
            if (!started || !resumed || launchRequests.pending() || splitPending || resetInterruptedSplit) return;
            var ticket = backFallback.begin(session, workspaceTicket, splitOperation);
            if (ticket == null) return;
            host.back(ok -> {
                boolean live = backFallback.complete(ticket,session,workspaceTicket,splitOperation);
                if (live && !ok && started && resumed && target && !launchRequests.pending() && !splitPending) home();
            });
        } else if (page != Page.HOME) {
            showPage(Page.HOME);
            layoutChanged();
        }
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() { back(); }

    @Override public void apps() {
        invalidateSingleLaunch();
        if (host.canCatalogWorkspace() && target && current!=null && !splitRequested && !splitPending && ready) {
            if (!catalogRequested) toggleCatalog();
            else { drawer.reset(); showPage(Page.APPS); }
            return;
        }
        catalogRequested=false;
        autoLaunch.cancel();
        cancelPendingSplit();
        target = false;
        drawer.reset();
        showPage(Page.APPS);
        layoutChanged();
    }

    @Override public void settings() {
        invalidateSingleLaunch();
        catalogRequested=false;
        autoLaunch.cancel();
        cancelPendingSplit();
        target = false;
        if(settings!=null)settings.rebuild();
        showPage(Page.SETTINGS);
        layoutChanged();
    }

    private AppEntry musicApp() {
        String key = getSharedPreferences("dashboard", MODE_PRIVATE).getString("musicComponent", null);
        AppEntry selected = catalog.find(key);
        return selected != null && available(selected.component) ? selected : null;
    }

    private void musicShortcut(boolean change) {
        if (!started || !resumed || page != Page.HOME || target || splitPending || resetInterruptedSplit) return;
        var storage = getSharedPreferences("dashboard", MODE_PRIVATE);
        AppEntry selected = musicApp();
        if (!change && selected != null) {
            open(selected);
            return;
        }
        List<AppEntry> choices = catalog.entries();
        if (choices.isEmpty()) { showStatus(R.string.status_connecting); return; }
        final int run = session;
        long epoch = ++choiceEpoch;
        com.drivebridge.launcher.ui.PairPicker.show(this,getString(R.string.media_choose_shortcut),
                choices,null,app -> {
                    if (!started || !resumed || run != session || epoch != choiceEpoch || page != Page.HOME || target
                            || splitPending || resetInterruptedSplit || !available(app.component)) return;
                    storage.edit().putString("musicComponent",app.key).apply();
                    home.setMusicShortcut(app.label);
                    if (!change && host.connected()) open(app);
                    else toast(getString(R.string.drive_music_set,app.label));
                });
    }

    private com.drivebridge.launcher.voice.VoicePanel voicePanel;
    private Boolean microphoneResult;

    private boolean voiceVisible() {
        return started && resumed && page==Page.HOME && !target && !splitPending
                && !resetInterruptedSplit && !isFinishing() && !isDestroyed();
    }

    private void openVoiceApp() {
        if(!voiceVisible())return;
        if(launchRequests.pending()){toast("Wait for the app to open");return;}
        choiceEpoch++;
        cancelWorkspaceRestoreByUser();
        restoreEligible=false;
        autoLaunch.cancel();
        if(voicePanel==null)voicePanel=new com.drivebridge.launcher.voice.VoicePanel(this,this::voiceAction,
                this::resolveNavigation,this::openNavigation);
        voicePanel.show(true);
    }

    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        if(code==com.drivebridge.launcher.voice.VoicePanel.MIC) {
            microphoneResult=results.length>0 && results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED;
            main.post(this::resumeVoicePermission);
        }
    }

    private void resumeVoicePermission() {
        if(!resumed || microphoneResult==null)return;
        boolean allowed=microphoneResult;
        microphoneResult=null;
        if(voiceVisible() && voicePanel!=null)voicePanel.show(allowed);
    }

    private void voiceAction(com.drivebridge.launcher.core.VoiceCommand command) {
        if(!voiceVisible())return;
        switch(command.action()) {
            case APPS -> apps();
            case NAVIGATE -> toast("Review the destination before continuing");
            case IN_APP -> searchInApp(command);
            case HOME -> home.resetBoard();
            case FAVORITES -> home.voicePage(1);
            case OPTIONS -> home.voicePage(2);
            case SETTINGS -> settings();
            case MAP -> map();
            case PHONE, PHONE_REVIEW -> openPhoneApp();
            case MUSIC -> musicShortcut(false);
            case SPLIT -> configureSplit();
            case NOTIFICATIONS -> reviewNotifications();
            case PREVIOUS -> requestPlayback(MediaPlayback.Request.PREVIOUS);
            case NEXT -> requestPlayback(MediaPlayback.Request.NEXT);
            case PLAY -> requestPlayback(MediaPlayback.Request.PLAY);
            case PAUSE -> requestPlayback(MediaPlayback.Request.PAUSE);
            case TOGGLE_PLAYBACK -> requestPlayback(MediaPlayback.Request.TOGGLE);
            case OPEN, SEARCH -> {
                if (!appsLoaded) { showStatus(R.string.status_connecting); return; }
                List<AppEntry> matches;
                if (command.action() == VoiceCommand.Action.SEARCH) {
                    matches = drawer.searchAll(command.query());
                } else {
                    List<AppEntry> entries = catalog.entries();
                    List<String> names = new ArrayList<>();
                    for (AppEntry entry : entries) names.add(entry.label);
                    matches = new ArrayList<>();
                    for (int index : command.matches(names)) matches.add(entries.get(index));
                }
                if(matches.isEmpty()){toast("No matching apps");return;}
                if(matches.size()==1 && command.action()==com.drivebridge.launcher.core.VoiceCommand.Action.OPEN
                        && command.exact(matches.get(0).label)){
                    open(matches.get(0));
                    return;
                }
                int run=session;
                long ticket=++choiceEpoch;
                com.drivebridge.launcher.ui.PairPicker.show(this,"Matching apps",matches,null,app->{
                    if (voiceVisible() && run == session && ticket == choiceEpoch) open(app);
                });
            }
            case UNKNOWN -> toast("Command unclear");
        }
    }
    private void openPhoneApp() { phoneShortcut(false); }

    private void phoneShortcut(boolean change) {
        if (!voiceVisible() || launchRequests.pending()) return;
        if (!appsLoaded) { showStatus(R.string.status_connecting); return; }
        ComponentName selected = prefs.phoneApp();
        if (!change && available(selected)) {
            open(catalog.find(selected.flattenToString()));
            return;
        }
        if (catalog.entries().isEmpty()) { showStatus(R.string.apps_unavailable); return; }
        final int run = session;
        long owner = ++choiceEpoch;
        com.drivebridge.launcher.ui.PairPicker.show(this, getString(R.string.settings_pick_phone),
                catalog.entries(), null, app -> {
                    if (!voiceVisible() || run != session || owner != choiceEpoch || launchRequests.pending()
                            || !available(app.component) || !java.util.Objects.equals(selected, prefs.phoneApp())) return;
                    prefs.setPhoneApp(app.component);
                    if (!change && ready && host.canLaunch()) open(app);
                    else toast(getString(R.string.phone_saved, app.label));
                });
    }

    private void openConfiguredShortcut(ComponentName selected) {
        AppEntry entry = selected == null ? null : catalog.find(selected.flattenToString());
        if (entry == null) {
            settings();
            return;
        }
        // Ordinary launcher activity only; never initiate a call or use a private assistant API.
        open(entry);
    }

    @Override public void map() {
        cancelWorkspaceRestoreByUser();
        restoreEligible = false;
        ComponentName nav = prefs.navigationApp();
        if (nav == null) { settings(); return; }
        AppEntry entry = catalog.find(nav.flattenToString());
        if (!appsLoaded) { showStatus(R.string.status_connecting); return; }
        if (entry == null) { settings(); toast(getString(R.string.places_missing)); return; }
        if (splitRequested) launchSplitApp(ProfileContract.PANE_FIRST, nav);
        else open(entry);
    }

    @Override public void toggleMusic() {
        boolean show = !allowMusicColumn();
        if (expandWithoutMusic && returnPair != null && !splitRequested && current != null) {
            expandWithoutMusic = false;
            if (show == prefs.musicVisible()) { arrange(); layoutChanged(); return; }
        }
        prefs.setMusicVisible(show);
        if (page == Page.SETTINGS && settings!=null) settings.rebuild();
    }

    /** The dock submenu already requires an explicit "Show" selection. Voice gets a separate review. */
    @Override public void notifications() {
        openNotifications(notificationGate.review(session, android.os.SystemClock.elapsedRealtime()));
    }

    private void reviewNotifications() {
        var grant = notificationGate.review(session, android.os.SystemClock.elapsedRealtime());
        if (!notificationsWanted() || grant == null) {
            toast(getString(R.string.notifications_unavailable));
            return;
        }
        if (notificationReview != null) notificationReview.dismiss();
        notificationReview = new AlertDialog.Builder(this).setTitle(R.string.dock_notifications)
                .setMessage(R.string.notifications_review)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.notifications_confirm, (d, which) -> openNotifications(grant))
                .show();
    }

    private void openNotifications(NotificationAccess.Grant reviewed) {
        if (!notificationsWanted()) return;
        var open = notificationGate.confirm(reviewed, session, android.os.SystemClock.elapsedRealtime());
        if (open == null) { toast(getString(R.string.notifications_unavailable)); return; }
        host.openNotifications(() -> notificationGate.current(open, android.os.SystemClock.elapsedRealtime()), ok -> {
            if (!notificationGate.finish(open, android.os.SystemClock.elapsedRealtime())) return;
            updateNotificationDock();
            if (!ok && notificationsWanted()) toast(getString(R.string.notifications_unavailable));
        });
    }

    @Override public void open(AppEntry app) {
        if (!available(app.component)) { toast(getString(R.string.apps_unavailable)); return; }
        cancelWorkspaceRestoreByUser();
        restoreEligible = false;
        autoLaunch.cancel();
        if (splitRequested) launchSplitApp(ProfileContract.PANE_SECOND, app.component);
        else launch(app.component);
    }

    private void refreshSplitControl() {
        updateHomeChrome();
        if (dock != null) {
            dock.setSplitState(host.canSplit(), splitConfirmed,
                    resetInterruptedSplit || splitPending || (splitRequested && !splitConfirmed && target));
            dock.setReturnAvailable(returnAvailable());
        }
        refreshRecentPair();
        traceWorkspaceMode();
    }

    private boolean returnAvailable() {
        return returnPair != null && !splitRequested && !splitPending && !resetInterruptedSplit
                && host.canSplit() && available(ComponentName.unflattenFromString(returnPair.first()))
                && available(ComponentName.unflattenFromString(returnPair.second()));
    }

    private SplitSelection recentCandidate() {
        if (!ready || page != Page.HOME || target || !host.canSplit() || splitRequested ||
                splitPending || resetInterruptedSplit) return null;
        if (returnAvailable()) return returnPair;
        SavedPairs.Pair pair = prefs.savedPairs().latestAvailable(catalog.keys());
        return pair == null ? null : new SplitSelection(pair.first, pair.second, pair.ratio, true);
    }

    private void refreshRecentPair() {
        if (home == null) return;
        SplitSelection pair = recentCandidate();
        if (pair == null) {
            home.setRecentPair(null, null);
            return;
        }
        String label = getString(R.string.split_pair_label, appLabel(pair.first()),
                appLabel(pair.second()), SplitSelection.label(pair.ratio()));
        home.setRecentPair(getString(R.string.home_open_pair, label), () -> {
            if (workspaceChoice() == null || dockPx <= 0 || !pair.equals(recentCandidate())) {
                refreshRecentPair();
                showStatus(R.string.split_unavailable);
                return;
            }
            cancelWorkspaceRestoreByUser();
            choiceEpoch++;
            requestSplit(ComponentName.unflattenFromString(pair.first()),
                    ComponentName.unflattenFromString(pair.second()), pair.ratio(), true);
        });
    }

    @Override public void toggleSplit() {
        cancelWorkspaceRestoreByUser();
        if (!host.canSplit() || splitPending || resetInterruptedSplit) return;
        if (splitRequested && !target && pendingSelection == null) {
            revealSplit();
        } else if (splitRequested) {
            stopSplit();
        } else if (returnAvailable()) {
            if (workspaceChoice() == null) { showStatus(R.string.workspace_wait); return; }
            choiceEpoch++;
            requestSplit(ComponentName.unflattenFromString(returnPair.first()),
                    ComponentName.unflattenFromString(returnPair.second()), returnPair.ratio(), true);
        } else configureSplit();
    }

    private void revealSplit() {
        target = true;
        verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20_000L;
        showPage(Page.HOME);
        layoutChanged();
    }

    @Override public void configureSplit() {
        cancelWorkspaceRestoreByUser();
        choiceEpoch++;
        final WorkspaceChoice choiceToken = workspaceChoice();
        if (!host.canSplit() || choiceToken == null || dockPx <= 0) {
            showStatus(R.string.status_connecting);
            return;
        }
        if (splitRequested && (!splitConfirmed || pendingSelection != null)) {
            if (!target && pendingSelection == null) revealSplit();
            else showStatus(R.string.workspace_wait);
            return;
        }
        if (target) {
            // The app windows cover launcher dialogs. Expose the launcher before showing a picker.
            final boolean wasSplit = splitRequested, wasCatalog = catalogRequested;
            final Page previous = page;
            catalogRequested = false;
            target = false;
            showPage(Page.HOME);
            layoutChanged();
            afterPaneReveal = () -> {
                if (wasSplit) openPaneControls(true);
                else openPairPicker(previous, wasCatalog);
            };
        } else if (splitRequested) openPaneControls(false);
        else openPairPicker(null, false);
    }

    private void openPairPicker(Page previous, boolean wasCatalog) {
        WorkspaceChoice owner = workspaceChoice();
        if (owner == null || !host.canSplit() || splitRequested || target) return;
        Runnable cancel = () -> {
            if (previous == null || !owner.matches(workspaceChoice()) || !available(current)
                    || splitRequested || reuseBlocked) return;
            target = true;
            catalogRequested = wasCatalog && host.canCatalogWorkspace();
            showPage(previous);
            layoutChanged();
        };
        List<SavedPairs.Pair> saved = prefs.savedPairs().available(catalog.keys());
        if (!saved.isEmpty()) chooseSavedPair(saved, owner, cancel);
        else chooseNewPair(owner, cancel);
    }

    private void openPaneControls(boolean revealOnCancel) {
        WorkspaceChoice owner = workspaceChoice();
        if (owner == null || !host.canSplit() || !splitRequested || !splitConfirmed
                || !available(current) || !available(second)) {
            showStatus(R.string.split_unavailable);
            return;
        }
        SplitSelection source = new SplitSelection(current.flattenToString(),
                second.flattenToString(), prefs.splitRatio(), false);
        Runnable cancel = () -> {
            if (revealOnCancel && owner.matches(workspaceChoice()) && splitRequested) {
                revealSplit();
            }
        };
        paneControls.open(this, appLabel(source.first()), appLabel(source.second()), source.ratio(), ratio -> {
            if (!samePair(owner, source)) return;
            if (ratio == source.ratio()) cancel.run();
            else resizeSplit(ratio);
        }, action -> {
            if (!samePair(owner, source)) return;
            returnPair = source;
            beginPaneTransition(new PaneTransition(action, source, android.os.SystemClock.elapsedRealtime()));
        }, cancel);
    }

    private boolean samePair(WorkspaceChoice owner, SplitSelection source) {
        return owner.matches(workspaceChoice()) && host.canSplit() && splitRequested && splitConfirmed
                && pendingSelection == null && available(current) && available(second)
                && source.owns(current.flattenToString(), second.flattenToString())
                && source.ratio() == prefs.splitRatio();
    }

    /** DB-P09 saved pairs: launched through the same observed split path as a new pair. */
    private void chooseSavedPair(List<SavedPairs.Pair> saved, WorkspaceChoice choiceToken, Runnable cancel) {
        List<String> items = new ArrayList<>();
        for (SavedPairs.Pair pair : saved) items.add(pairLabel(pair));
        items.add(getString(R.string.split_new_pair));
        items.add(getString(R.string.split_remove_pair));
        new AlertDialog.Builder(this).setTitle(R.string.split_saved_pairs)
                .setItems(items.toArray(new String[0]), (dialog, index) -> {
                    if (!choiceToken.matches(workspaceChoice()) || !host.canSplit()) return;
                    if (index < saved.size()) {
                        SavedPairs.Pair pair = saved.get(index);
                        ComponentName first = ComponentName.unflattenFromString(pair.first);
                        ComponentName next = ComponentName.unflattenFromString(pair.second);
                        if (first == null || next == null || dockPx <= 0) return;
                        if (catalog.find(pair.first) == null || catalog.find(pair.second) == null) {
                            showStatus(R.string.split_unavailable);
                            return;
                        }
                        requestSplit(first, next, pair.ratio, true);
                    } else if (index == saved.size()) {
                        chooseNewPair(choiceToken, cancel);
                    } else removeSavedPair(saved, choiceToken, cancel);
                }).setNegativeButton(R.string.action_cancel, (d, which) -> d.cancel())
                .setOnCancelListener(d -> cancel.run()).show();
    }

    private void removeSavedPair(List<SavedPairs.Pair> saved, WorkspaceChoice choiceToken, Runnable cancel) {
        String[] labels = saved.stream().map(this::pairLabel).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle(R.string.split_remove_pair)
                .setItems(labels, (dialog, index) -> {
                    if (!choiceToken.matches(workspaceChoice())) return;
                    SavedPairs pairs = prefs.savedPairs();
                    if (pairs.remove(saved.get(index).first, saved.get(index).second)) {
                        prefs.setSavedPairs(pairs);
                        refreshRecentPair();
                        showStatus(R.string.split_pair_removed);
                    }
                }).setNegativeButton(R.string.action_cancel, (d, which) -> d.cancel())
                .setOnCancelListener(d -> cancel.run()).show();
    }

    private String pairLabel(SavedPairs.Pair pair) {
        AppEntry a = catalog.find(pair.first), b = catalog.find(pair.second);
        String ratio = SplitSelection.label(pair.ratio);
        return getString(R.string.split_pair_label, a == null ? pair.first : a.toString(), b == null ? pair.second : b.toString(), ratio);
    }

    private void chooseNewPair(WorkspaceChoice token, Runnable cancel) {
        ComponentName preferred = prefs.navigationApp();
        AppEntry first = preferred == null ? null : catalog.find(preferred.flattenToString());
        if (first == null && current != null) first = catalog.find(current.flattenToString());
        pickPairApp(first, token, cancel);
    }

    private void pickPairApp(AppEntry first, WorkspaceChoice token, Runnable cancel) {
        if (!token.matches(workspaceChoice()) || !host.canSplit() || dockPx <= 0) return;
        List<AppEntry> choices = new ArrayList<>();
        for (AppEntry app : catalog.entries()) {
            if (first == null || !app.component.getPackageName().equals(first.component.getPackageName()))
                choices.add(app);
        }
        if (choices.isEmpty()) { showStatus(R.string.split_no_apps); return; }
        String title = first == null ? getString(R.string.split_choose_first)
                : getString(R.string.split_choose_second, first.toString());
        com.drivebridge.launcher.ui.PairPicker.show(this, title, choices,
                first == null ? null : () -> pickPairApp(null, token, cancel), picked -> {
                    if (!token.matches(workspaceChoice()) || !host.canSplit()) return;
                    if (first == null) pickPairApp(picked, token, cancel);
                    else chooseSplitRatio(first, picked, token, cancel);
                }, cancel);
    }

    private void chooseSplitRatio(AppEntry first, AppEntry next, WorkspaceChoice token, Runnable cancel) {
        String title = getString(R.string.split_pair_sizes, first.toString(), next.toString());
        paneControls.sizes(this, title, prefs.splitRatio(), ratio -> {
            if (token.matches(workspaceChoice()) && host.canSplit() && dockPx > 0) {
                if (!available(first.component) || !available(next.component)) {
                    showStatus(R.string.split_unavailable);
                    return;
                }
                requestSplit(first.component, next.component, ratio, true);
            }
        }, cancel);
    }

    /**
     * DB-P09: change the ratio of an observed pair without relaunching either app. Only the
     * layout is requested again; the pair counts as confirmed only after the host reports the
     * new ratio, and a declined request keeps the previous ratio.
     */
    private void resizeSplit(int ratio) {
        if (!started || !ready || !splitRequested || !splitConfirmed || splitPending || resetInterruptedSplit ||
                !host.canSplit() || dockPx <= 0 || ratio == prefs.splitRatio()) return;
        if (!available(current) || !available(second)) { showStatus(R.string.split_unavailable); return; }
        final int run = session, operation = ++splitOperation;
        final var selection = new SplitSelection(current.flattenToString(), second.flattenToString(), ratio, true);
        pendingSelection = selection;
        main.removeCallbacks(splitPoll);
        splitConfirmed = false;
        lastResumeWrite = 0L;
        verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
        main.removeCallbacks(layoutRetry);
        layoutRevision++;
        splitTrace("split-resize-request");
        refreshSplitControl();
        requestSplitGeometry(true, true, accepted -> {
            if (!started || run != session || operation != splitOperation || !splitRequested
                    || pendingSelection != selection) return;
            splitTrace("split-resize-accepted=" + accepted);
            if (!accepted) {
                pendingSelection = null;
                showStatus(R.string.split_rejected);
            }
            // Re-expose the prior ratio on rejection. A covered pair cannot be reconfirmed.
            if (!target) revealSplit();
            scheduleSplitPoll(600);
        });
    }

    private boolean liveSplit(int run, int operation) {
        return started && run == session && operation == splitOperation && splitPending;
    }

    private int activeSplitRatio() {
        return pendingSelection == null ? prefs.splitRatio() : pendingSelection.ratio();
    }

    private boolean requestSplit(ComponentName first, ComponentName next, int ratio, boolean remember) {
        if (launchRequests.pending() || !ready || splitPending || resetInterruptedSplit
                || !host.canSplit() || dockPx <= 0) return false;
        if (!available(first) || !available(next)
                || !SavedPairs.valid(first.flattenToString(), next.flattenToString(), ratio)) {
            showStatus(R.string.split_unavailable);
            return false;
        }
        SplitSelection pair = new SplitSelection(first.flattenToString(), next.flattenToString(), ratio, remember);
        beginPaneTransition(new PaneTransition(PaneTransition.Action.OPEN, pair, android.os.SystemClock.elapsedRealtime()));
        return true;
    }

    private void beginPaneTransition(PaneTransition change) {
        autoLaunch.cancel();
        restoreEligible = false;
        catalogRequested = false;
        pendingSelection = change.goal();
        splitConfirmed = false;
        splitPending = true;
        lastResumeWrite = 0L;
        lastObservation = 0L;
        splitReads.invalidate();
        main.removeCallbacks(splitPoll);
        if (change.action() == PaneTransition.Action.OPEN && !restoringSplit) prefs.clearSplitResume();
        invalidateNotifications();
        setHostObservation(com.drivebridge.launcher.core.HostObservation.WAITING);
        invalidateMedia();
        // This transaction owns layout until its observed stages complete.
        main.removeCallbacks(layoutRetry);
        layoutRevision++;
        workspaceTicket++;
        refreshSplitControl();
        final int run = session, operation = ++splitOperation;
        ComponentName first = ComponentName.unflattenFromString(change.goal().first());
        ComponentName next = ComponentName.unflattenFromString(change.goal().second());
        splitTrace(restoringSplit ? "restore-request" : "split-request");
        paneRunner = new PaneRunner(change, host,
                (enabled, done) -> requestSplitGeometry(enabled, true, done),
                () -> liveSplit(run, operation) && resumed && host.canSplit()
                        && available(first) && available(next),
                result -> {
                    if (!liveSplit(run, operation)) return;
                    paneRunner = null;
                    finishPaneTransition(change, result, first, next);
                });
        paneRunner.start();
    }

    private void stopPaneRunner() {
        if (paneRunner == null) return;
        paneRunner.cancel();
        paneRunner = null;
        // A launch may already have been submitted. Never reveal an assumed retained task.
        reuseBlocked = true;
    }

    private void finishPaneTransition(PaneTransition change, PaneTransition.Stage result,
                                      ComponentName first, ComponentName next) {
        splitTrace("pane-result=" + result.name());
        splitPending = false;
        splitConfirmed = false;
        switch (result) {
            case UNVERIFIED -> {
                // The source changed while the controls were open. Never reveal an unknown task.
                pendingSelection = null;
                target = false;
                returnPair = null;
                splitRequested = true;
                reuseBlocked = true;
                setHostObservation(com.drivebridge.launcher.core.HostObservation.UNCONFIRMED);
                showPage(Page.HOME);
                showStatus(R.string.split_unavailable);
                readMedia();
                readNotifications();
                scheduleSplitPoll(650);
                return;
            }
            case KEEP_SOURCE -> {
                // A declined release leaves the old selection intact. Recheck before saving anything.
                pendingSelection = null;
                splitRequested = true;
                returnPair = null;
                toast(getString(R.string.pane_unchanged));
            }
            case SINGLE -> {
                pendingSelection = null;
                prefs.clearSplitResume();
                splitRequested = false;
                current = first;
                second = null;
                expandWithoutMusic = true;
                reuseBlocked = false;
            }
            case PAIR_REQUESTED -> {
                // Dispatch is not placement. readSplitStatus owns confirmation and persistence.
                if (change.action() == PaneTransition.Action.SWAP) prefs.clearSplitResume();
                splitRequested = true;
                current = first;
                second = next;
            }
            case FAILED -> { splitFailed(); return; }
            default -> throw new IllegalStateException("Incomplete pane change");
        }
        verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
        target = true;
        arrange();
        showPage(Page.HOME);
        layoutChanged();
        if (splitRequested) scheduleSplitPoll(650);
    }

    private void splitFailed() {
        splitTrace("split-failed; restore=" + restoringSplit);
        current = null;
        target = false;
        resetSplit(restoringSplit);
        restoringSplit = false;
        showPage(Page.HOME);
        showStatus(returnPair == null ? R.string.split_rejected : R.string.pane_retry);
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
        stopPaneRunner();
        paneControls.close();
        splitOperation++;
        pendingSelection = null;
        splitReads.invalidate();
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
        if (!available(app)) { toast(getString(R.string.apps_unavailable)); return; }
        backFallback.invalidate();
        if (!ready || splitPending || pendingSelection != null || resetInterruptedSplit || !host.canSplit()) return;
        ComponentName other = pane == ProfileContract.PANE_FIRST ? second : current;
        if (!available(other)) { showStatus(R.string.split_unavailable); return; }
        if (other.getPackageName().equals(app.getPackageName())) {
            showStatus(R.string.split_distinct_apps);
            return;
        }
        final int run = session, operation = ++splitOperation;
        splitPending = true;
        main.removeCallbacks(layoutRetry);
        layoutRevision++;
        workspaceTicket++;
        refreshSplitControl();
        host.launchInPane(pane, app, accepted -> {
            if (!liveSplit(run, operation)) return;
            splitPending = false;
            if (accepted) {
                if (!available(app) || !available(other)) { splitFailed(); return; }
                if (pane == ProfileContract.PANE_FIRST) current = app; else second = app;
                pendingSelection = new SplitSelection(current.flattenToString(), second.flattenToString(),
                        prefs.splitRatio(), true);
                remember(app);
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
                layoutChanged();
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
        final int operation = splitOperation;
        final long workspace = workspaceTicket;
        final var read = splitReads.begin(session);
        host.splitStatus(state -> {
            if (!splitReads.complete(read, session, started) || operation != splitOperation || !splitRequested) return;
            if (splitPending || workspace != workspaceTicket) { scheduleSplitPoll(1000); return; }
            if (state != null && state.containsKey(ProfileContract.SPLIT_ENABLED)) {
                boolean enabled = state.getBoolean(ProfileContract.SPLIT_ENABLED);
                String first = state.getString(ProfileContract.SPLIT_FIRST);
                String next = state.getString(ProfileContract.SPLIT_SECOND);
                String localFirst = current == null ? null : current.flattenToString();
                String localSecond = second == null ? null : second.flattenToString();
                SplitSelection expected = pendingSelection != null ? pendingSelection
                        : new SplitSelection(localFirst, localSecond, prefs.splitRatio(), false);
                var observation = expected.observe(enabled, state.getBoolean(ProfileContract.SPLIT_VISIBLE),
                        target, first, next, state.getInt(ProfileContract.SPLIT_RATIO));
                boolean livePair = ready && available(current) && available(second) && expected.owns(localFirst, localSecond);
                if (livePair && observation == SplitSelection.Observation.VISIBLE) {
                    returnPair = null;
                    expandWithoutMusic = false;
                    reuseBlocked = false;
                    lastObservation = android.os.SystemClock.elapsedRealtime();
                    splitConfirmed = true;
                    if (pendingSelection != null) {
                        if (prefs.splitRatio() != expected.ratio()) prefs.setSplitRatio(expected.ratio());
                        pendingSelection = null;
                    }
                    if (expected.rememberPair()) {
                        SavedPairs pairs = prefs.savedPairs();
                        if (pairs.save(expected.first(), expected.second(), expected.ratio())) {
                            prefs.setSavedPairs(pairs);
                            splitTrace("saved-pair-recorded");
                        }
                    }
                    long now = System.currentTimeMillis();
                    if (SplitResumePolicy.shouldRefreshObservedRecord(state.getBoolean(ProfileContract.SPLIT_VISIBLE),
                            target,lastResumeWrite,now)) {
                        prefs.saveObservedSplit(current, second, expected.ratio(), now);
                        lastResumeWrite = now;
                        // DB-P12: say what was restored. Windows only; each app restores its own content.
                        if (restoringSplit) toast(getString(R.string.split_restored));
                        restoringSplit = false;
                        splitTrace("observed-record-saved");
                    }
                } else if (splitRequested && splitConfirmed && !enabled) {
                    splitFailed();
                    return;
                } else if (observation == SplitSelection.Observation.MISMATCH || target) {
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
            if (splitRequested && !splitConfirmed && (target || pendingSelection != null)
                    && android.os.SystemClock.elapsedRealtime() >= verificationDeadline) {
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
        boolean firstAvailable = validRecord && catalog.find(a.flattenToString()) != null;
        boolean secondAvailable = validRecord && catalog.find(b.flattenToString()) != null;
        splitTrace("restore-record=" + validRecord + "; first-available=" + firstAvailable + "; second-available=" + secondAvailable);
        if (!validRecord) { prefs.clearSplitResume(); return false; }
        if (!firstAvailable || !secondAvailable) return false;
        restoringSplit = true;
        autoLaunch.cancel();
        if (requestSplit(a, b, prefs.resumeRatio(), false)) return true;
        restoringSplit = false;
        return false;
    }

    private void invalidateSingleLaunch() {
        backFallback.invalidate();
        if (launchRequests.invalidate()) {
            // An issued request may already have reached the host. Do not assume the old task is still current.
            current = null;
            target = false;
        }
    }

    private boolean navigationReady() {
        if(!voiceVisible())return false;
        if(splitRequested || launchRequests.pending()) {
            toast("Return to single-app mode and try again");
            return false;
        }
        if(!appsLoaded) { showStatus(R.string.status_connecting);return false; }
        return true;
    }

    private NavigationPlan.Result resolveNavigation(VoiceCommand command) {
        if(!appsLoaded)return new NavigationPlan.Result(null,"Wait for the app list and retry.");
        if(splitRequested || splitPending)return new NavigationPlan.Result(null,"Return to single-app mode.");
        return MapActions.resolve(command,prefs,catalog);
    }

    private void showPlaces() {
        if(!navigationReady())return;
        cancelWorkspaceRestoreByUser();
        restoreEligible=false;
        autoLaunch.cancel();
        places.menu(this,()->reviewPlace(NavigationPlan.Place.HOME),
                ()->reviewPlace(NavigationPlan.Place.WORK),()->searchInApp(NavigationPlan.charging()));
    }

    private void reviewPlace(NavigationPlan.Place place) {
        if(!navigationReady())return;
        cancelWorkspaceRestoreByUser();
        restoreEligible=false;
        autoLaunch.cancel();
        var result=resolveNavigation(place.command());
        if(result.plan()==null){toast(result.error());return;}
        int run=session;
        long ticket=++choiceEpoch;
        places.review(this,result.plan(),()->{
            if(run!=session || ticket!=choiceEpoch)return;
            choiceEpoch++;
            openNavigation(result.plan());
        });
    }

    private boolean currentPlan(NavigationPlan plan) {
        if(plan==null || plan.equals(resolveNavigation(plan.command()).plan()))return true;
        toast("Map app or destination changed. Review it again.");
        return false;
    }

    private void openNavigation(NavigationPlan plan) {
        if(!navigationReady() || !currentPlan(plan))return;
        AppEntry app=catalog.find(plan.provider().key());
        if(app==null){toast(getString(R.string.places_missing));return;}
        handoff(app,MapActions.intent(plan),plan);
    }

    private void searchInApp(VoiceCommand command) {
        if(!navigationReady() || command.action()!=VoiceCommand.Action.IN_APP)return;
        if(NavigationPlan.handles(command)) {
            var result=resolveNavigation(command);
            if(result.plan()==null){toast(result.error());return;}
            openNavigation(result.plan());
            return;
        }
        AppEntry app=null;
        var search=new VoiceCommand(VoiceCommand.Action.OPEN,command.appName());
        for(AppEntry entry:catalog.entries()) {
            if(!search.exact(entry.label))continue;
            if(app!=null){toast("Multiple matching apps. Choose one from Apps.");return;}
            app=entry;
        }
        if(app==null){toast("App not found");return;}
        handoff(app,new Intent(Intent.ACTION_SEARCH)
                .putExtra(android.app.SearchManager.QUERY,command.payload()),null);
    }

    private void handoff(AppEntry app,Intent request,NavigationPlan plan) {
        if (!available(app.component)) { toast(getString(R.string.apps_unavailable)); return; }
        String pkg=app.component.getPackageName();
        request.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ComponentName destination=MapActions.handler(getPackageManager(),request,pkg);
        if(destination==null){
            toast(plan==null?"This app does not support search":"Map action unavailable. Choose a compatible app in Settings.");
            return;
        }
        request.setComponent(destination);
        cancelWorkspaceRestoreByUser();
        restoreEligible=false;
        autoLaunch.cancel();
        if(!host.connected()){
            if(getDisplay()!=null && getDisplay().getDisplayId()==Display.DEFAULT_DISPLAY)
                sendVoiceIntent(request);
            else showStatus(R.string.status_standalone);
            return;
        }
        // Host authorization is for the catalog component. It never receives address text here.
        launch(app.component,request,plan);
    }

    private boolean sendVoiceIntent(Intent request) {
        Display display=getDisplay();
        if(display==null || !display.isValid()){toast("Display unavailable");return false;}
        if(!request.getComponent().equals(MapActions.handler(getPackageManager(),request,request.getPackage()))) {
            toast("App action changed. Try again.");
            return false;
        }
        try {
            var options=android.app.ActivityOptions.makeBasic().setLaunchDisplayId(display.getDisplayId());
            startActivity(request,options.toBundle());
            return true;
        } catch(android.content.ActivityNotFoundException | SecurityException | IllegalArgumentException rejected){
            toast("This app cannot handle the request on this display");
            return false;
        }
    }

    private void launch(ComponentName component) { launch(component,null,null); }

    private void launch(ComponentName component,Intent request,NavigationPlan plan) {
        backFallback.invalidate();
        if (component == null || splitPending) return;
        if (!available(component)) { toast(getString(R.string.apps_unavailable)); return; }
        if (resetInterruptedSplit) { showStatus(R.string.status_connecting); layoutChanged(); return; }
        if (!host.connected()) { showStatus(R.string.status_standalone); return; }
        if (!host.canLaunch()) { showStatus(R.string.status_no_launch); return; }
        if (!ready) { showStatus(R.string.status_connecting); layoutChanged(); return; }
        if (request==null && !reuseBlocked && !launchRequests.pending() && component.equals(current)) {
            // Request a reveal of the retained task. Visibility still needs Host evidence.
            remember(component);
            target = true;
            showPage(page);
            layoutChanged();
            return;
        }
        final int run = session;
        boolean superseding = launchRequests.pending();
        final long choice=choiceEpoch;
        final var ticket = launchRequests.begin(run, component);
        if (ticket == null) return;
        if (superseding) current = null;
        host.launch(component, accepted -> {
            if (!launchRequests.complete(ticket, session) || !started) return;
            if (!accepted) { showStatus(R.string.status_rejected); return; }
            if (!available(component)) {
                current = null;
                target = false;
                showPage(page);
                layoutChanged();
                toast(getString(R.string.apps_unavailable));
                return;
            }
            if(request!=null) {
                if(!voiceVisible() || splitRequested || choice!=choiceEpoch || !host.connected()
                        || !host.canLaunch() || !ready || catalog.find(component.flattenToString())==null
                        || !currentPlan(plan) || !sendVoiceIntent(request)) {
                    current=null;
                    layoutChanged();
                    return;
                }
            }
            // A queued launch is not evidence of active guidance.
            if (returnPair != null && !component.equals(current)) {
                returnPair = null;
                arrange();
            }
            current = component;
            reuseBlocked = false;
            remember(component);
            target = true;
            hideStatus();
            showPage(page);
            layoutChanged();
        });
    }

    private void toggleFavorite(AppEntry app) {
        if (!available(app.component)) { toast(getString(R.string.apps_unavailable)); return; }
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
        afterPaneReveal = null;
        backFallback.invalidate();
        invalidateNotifications();
        cancelCatalogGesture();
        invalidateMedia();
        syncWeather();
        if (splitPending) {
            // Insets, viewport or widget changes must not cancel the active split ticket.
            // Completion/reset republishes geometry using the latest measured viewport.
            main.removeCallbacks(layoutRetry);
            splitTrace("dashboard-layout-deferred-during-split");
            return;
        }
        ready = false;
        setHostObservation(com.drivebridge.launcher.core.HostObservation.classify(started, host.connected(),
                getDisplay()!=null && getDisplay().getDisplayId()!=Display.DEFAULT_DISPLAY, host.canChrome()));
        layoutRevision++;
        updateCatalogControl();
        workspaceTicket++;
        attempts = 0;
        main.removeCallbacks(layoutRetry);
        main.removeCallbacks(notificationPoll);
        if (started) main.post(layoutRetry);
    }

    private void publishLayout() {
        if (!started || splitPending) return;
        Display display = getDisplay();
        if (!host.connected() || display == null || display.getDisplayId() == Display.DEFAULT_DISPLAY || !host.canChrome()) {
            setHostObservation(com.drivebridge.launcher.core.HostObservation.classify(started, host.connected(),
                    display!=null && display.getDisplayId()!=Display.DEFAULT_DISPLAY, host.canChrome()));
            invalidateMedia();
            dock.setNotifications(false, 0);
            showStatus(R.string.status_standalone);
            return;
        }
        final int run = session, revision = layoutRevision;
        requestDashboardGeometry(accepted -> {
            if (!started || splitPending || run != session || revision != layoutRevision) return;
            ready = accepted;
            setHostObservation(accepted ? com.drivebridge.launcher.core.HostObservation.ACCEPTED
                    : com.drivebridge.launcher.core.HostObservation.WAITING);
            updateCatalogControl();
            if(accepted) traceCatalogControls();
            if (accepted && resetInterruptedSplit && host.canSplit()) {
                ready = false;
                setHostObservation(com.drivebridge.launcher.core.HostObservation.WAITING);
                // A dashboard update and split reset share the host's layout reservation.
                // Do not immediately submit a second request into the same busy slot.
                main.postDelayed(() -> submitSplitReset(run, revision, 0), LAYOUT_RETRY_MS);
                return;
            }
            if (accepted) {
                if (status.getText().toString().equals(getString(R.string.status_connecting))
                        || status.getText().toString().equals(getString(R.string.status_unavailable))) hideStatus();
                readMedia();
                readNotifications();
                if (splitRequested) scheduleSplitPoll(650);
                refreshSplitControl();
                Runnable reveal = afterPaneReveal;
                afterPaneReveal = null;
                if (reveal != null) reveal.run();
                maybeAutoLaunch();
            } else if (++attempts < LAYOUT_ATTEMPTS) {
                main.postDelayed(layoutRetry, LAYOUT_RETRY_MS);
            } else if (catalogRequested) {
                catalogRequested=false;
                showPage(Page.HOME);
                showStatus(R.string.catalog_fallback);
                layoutChanged();
            } else if (desiredEdge >= 0) {
                android.util.Log.w("DriveBridgeWorkspace", "fallback; reason=request-rejected");
                desiredEdge = -1;
                placementUserRequested = false;
                showStatus(R.string.dock_placement_fallback);
                layoutChanged();
            } else {
                setHostObservation(com.drivebridge.launcher.core.HostObservation.UNCONFIRMED);
                showStatus(R.string.status_unavailable);
            }
        });
    }

    private void requestDashboardGeometry(java.util.function.Consumer<Boolean> done) {
        if (catalogRequested && host.canCatalogWorkspace() && target && current!=null && !splitRequested) {
            requestCatalogGeometry(done);
            return;
        }
        if (desiredEdge >= 0 && host.canEdgeWorkspace() && viewportWidth > 0 && viewportHeight > 0) {
            requestConfirmedWorkspace(splitRequested && !resetInterruptedSplit,target,done);
            return;
        }
        // Return to legacy only after its request has been accepted. Keep prior local controls until then.
        boolean music = viewportWidth > 0 && viewportHeight > 0 &&
                AdaptiveWorkspace.measure(viewportWidth,viewportHeight,getResources().getDisplayMetrics().density,allowMusicColumn()).music();
        int bottom = legacyDockThickness();
        final int run=session, rev=layoutRevision;
        // The foreground Home card also needs media visibility on the legacy Host. A covered
        // app must still receive the measured side-column geometry when it becomes the target.
        boolean showMusic = MediaPlayback.reportMusic(music,
                page == Page.HOME && home.musicEnabled() && host.canMedia(), target, splitRequested);
        host.setLayout(showMusic,prefs.musicOnRight(),target,bottom,accepted -> {
            if (!started || run!=session || rev!=layoutRevision) return;
            if (accepted && (appliedEdge>=0 || catalogApplied!=null)) { appliedEdge=-1; appliedEdgePx=0; catalogApplied=null; arrange(); }
            if (accepted && placementUserRequested && desiredEdge<0) {
                prefs.setDockEdge(-1);
                placementUserRequested=false;
                toast(getString(R.string.dock_placement_confirmed));
            }
            done.accept(accepted);
        });
    }

    private int legacyDockThickness() {
        if (viewportWidth<=0 || viewportHeight<=0) return Ui.dp(this,DOCK_DP);
        return AdaptiveWorkspace.measure(viewportWidth,viewportHeight,getResources().getDisplayMetrics().density,false).dockPx();
    }

    private void requestSplitGeometry(boolean enabled, boolean shown, java.util.function.Consumer<Boolean> done) {
        if (desiredEdge>=0 && host.canEdgeWorkspace()) requestConfirmedWorkspace(enabled,shown,done);
        else host.setSplitLayout(enabled,activeSplitRatio(),legacyDockThickness(),done);
    }

    private void requestConfirmedWorkspace(boolean enabled, boolean shown, java.util.function.Consumer<Boolean> done) {
        final int run=session, edge=desiredEdge, width=viewportWidth, height=viewportHeight, ratio=activeSplitRatio();
        final long ticket=++workspaceTicket;
        final long revision=lastWireRevision=Math.max(lastWireRevision+1,android.os.SystemClock.elapsedRealtimeNanos());
        int axis=edge==ProfileContract.EDGE_LEFT || edge==ProfileContract.EDGE_RIGHT ? width : height;
        final int thickness=DashboardGeometry.clampDock(Ui.dp(this,DOCK_DP),axis,getResources().getDisplayMetrics().density);
        final long deadline=android.os.SystemClock.elapsedRealtime()+8000L;
        if (thickness<=0 || width<=0 || height<=0) { failWorkspace(done); return; }
        host.requestWorkspace(edge,thickness,shown,enabled,ratio,revision,accepted -> {
            if (!liveWorkspace(run,ticket)) return;
            if (!accepted) { done.accept(false); return; }
            awaitWorkspace(run,ticket,revision,edge,thickness,width,height,enabled,shown,ratio,deadline,done);
        });
    }

    private void requestCatalogGeometry(java.util.function.Consumer<Boolean> done) {
        final int run=session,edge=desiredEdge,width=viewportWidth,height=viewportHeight,ratio=catalogRatio;
        final long ticket=++workspaceTicket;
        final long revision=lastWireRevision=Math.max(lastWireRevision+1,android.os.SystemClock.elapsedRealtimeNanos());
        final int axis=edge==2||edge==3?width:height;
        final int thickness=DashboardGeometry.clampDock(Ui.dp(this,DOCK_DP),axis,getResources().getDisplayMetrics().density);
        if(thickness<=0||width<=0||height<=0){catalogRequested=false;done.accept(false);return;}
        final long deadline=android.os.SystemClock.elapsedRealtime()+8000L;
        host.requestCatalogWorkspace(edge,thickness,ratio,false,revision,accepted->{
            if(!liveWorkspace(run,ticket))return;
            if(!accepted){done.accept(false);return;}
            awaitCatalog(run,ticket,revision,edge,thickness,width,height,ratio,deadline,done);
        });
    }

    private void awaitCatalog(int run,long ticket,long revision,int edge,int thickness,int width,int height,
            int ratio,long deadline,java.util.function.Consumer<Boolean> done) {
        main.postDelayed(()->{
            if(!liveWorkspace(run,ticket))return;
            if(android.os.SystemClock.elapsedRealtime()>=deadline){
                catalogRequested=false;
                showPage(Page.HOME);
                showStatus(R.string.catalog_fallback);
                done.accept(false);
                return;
            }
            host.workspaceStatus(state->{
                if(!liveWorkspace(run,ticket))return;
                CatalogConfirmation.Applied bounds=null;
                if(state!=null&&state.getLong(ProfileContract.WORKSPACE_REVISION,-1)==revision
                        &&state.getInt(ProfileContract.WORKSPACE_EDGE,-1)==edge
                        &&state.getBoolean(ProfileContract.WORKSPACE_CATALOG)
                        &&state.containsKey(ProfileContract.WORKSPACE_CATALOG_FIRST)
                        &&!state.getBoolean(ProfileContract.WORKSPACE_CATALOG_FIRST)
                        &&state.getBoolean(ProfileContract.WORKSPACE_VISIBLE)
                        &&!state.getBoolean(ProfileContract.WORKSPACE_SPLIT)){
                    bounds=CatalogConfirmation.measure(edge,thickness,width,height,ratio,false,
                        state.getIntArray(ProfileContract.WORKSPACE_DOCK),state.getIntArray(ProfileContract.WORKSPACE_CONTENT),
                        state.getIntArray(ProfileContract.WORKSPACE_FIRST),state.getIntArray(ProfileContract.WORKSPACE_CATALOG_BOUNDS));
                }
                if(bounds!=null&&width==viewportWidth&&height==viewportHeight){
                    appliedEdge=edge;appliedEdgePx=thickness;catalogApplied=bounds;
                    showPage(Page.APPS);arrange();
                    android.util.Log.i("DriveBridgeWorkspace","catalog-confirmed; edge="+edge+"; ratio="+ratio+"; revision="+revision);
                    done.accept(true);
                }else awaitCatalog(run,ticket,revision,edge,thickness,width,height,ratio,deadline,done);
            });
        },650);
    }

    private boolean liveWorkspace(int run,long ticket) {
        return started && run==session && ticket==workspaceTicket;
    }

    private void awaitWorkspace(int run,long ticket,long revision,int edge,int thickness,int width,int height,
            boolean enabled,boolean shown,int ratio,long deadline,java.util.function.Consumer<Boolean> done) {
        main.postDelayed(() -> {
            if (!liveWorkspace(run,ticket)) return;
            if (android.os.SystemClock.elapsedRealtime()>=deadline) { failWorkspace(done); return; }
            host.workspaceStatus(state -> {
                if (!liveWorkspace(run,ticket)) return;
                int confirmed=0;
                if (state!=null && state.getLong(ProfileContract.WORKSPACE_REVISION,-1)==revision
                        && state.getInt(ProfileContract.WORKSPACE_EDGE,-1)==edge
                        && state.containsKey(ProfileContract.WORKSPACE_SPLIT) && state.getBoolean(ProfileContract.WORKSPACE_SPLIT)==enabled
                        && state.containsKey(ProfileContract.WORKSPACE_VISIBLE) && state.getBoolean(ProfileContract.WORKSPACE_VISIBLE)==shown) {
                    confirmed=WorkspaceConfirmation.confirmedThickness(edge,thickness,width,height,enabled,ratio,
                            state.getIntArray(ProfileContract.WORKSPACE_DOCK),state.getIntArray(ProfileContract.WORKSPACE_CONTENT),
                            state.getIntArray(ProfileContract.WORKSPACE_FIRST),state.getIntArray(ProfileContract.WORKSPACE_SECOND));
                }
                if (confirmed>0 && width==viewportWidth && height==viewportHeight) {
                    if (appliedEdge!=edge || appliedEdgePx!=confirmed || catalogApplied!=null) {
                        appliedEdge=edge; appliedEdgePx=confirmed; catalogApplied=null; arrange();
                    }
                    if (placementUserRequested) {
                        prefs.setDockEdge(edge); placementUserRequested=false;
                        toast(getString(R.string.dock_placement_confirmed));
                    }
                    android.util.Log.i("DriveBridgeWorkspace", "confirmed; edge=" + edge + "; split=" + enabled + "; visible=" + shown + "; revision=" + revision);
                    done.accept(true);
                } else awaitWorkspace(run,ticket,revision,edge,thickness,width,height,enabled,shown,ratio,deadline,done);
            });
        },650);
    }

    private void failWorkspace(java.util.function.Consumer<Boolean> done) {
        android.util.Log.w("DriveBridgeWorkspace", "fallback; reason=observation-timeout-or-invalid-geometry");
        desiredEdge=-1;
        placementUserRequested=false;
        showStatus(R.string.dock_placement_fallback);
        done.accept(false);
    }

    private boolean liveReset(int run, int revision) {
        return started && run == session && revision == layoutRevision && resetInterruptedSplit;
    }

    private void submitSplitReset(int run, int revision, int attempt) {
        if (!liveReset(run, revision)) return;
        requestSplitGeometry(false, target, accepted -> {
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
        if (!appsLoaded || !ready || !resumed || splitRequested || splitPending || resetInterruptedSplit || launchRequests.pending()) return;
        if (tryRestoreSplit()) return;
        if (!autoLaunch.shouldFire(connection, ready, resumed)) return;
        ComponentName nav = prefs.navigationApp();
        if (nav != null && catalog.find(nav.flattenToString())!=null) launch(nav);
    }

    // ---------------------------------------------------------------- polling

    private MediaPlayback.Surface mediaSurface() {
        boolean foreground = started && resumed && ready && host.connected() && !isFinishing() && !isDestroyed();
        boolean column = renderedWorkspace != null && renderedWorkspace.music() && side.getVisibility() == View.VISIBLE;
        boolean card = !target && page == Page.HOME && home.playerVisible();
        return MediaPlayback.surface(foreground, host.canMedia(), appliedEdge >= 0 || catalogApplied != null,
                splitPending || splitRequested || resetInterruptedSplit, column, card);
    }

    private void invalidateMedia() { playback.show(MediaPlayback.Surface.HIDDEN); }

    private void readMedia() { playback.show(mediaSurface()); }

    private void renderPlayback(MediaPlayback.Frame<Bitmap> frame) {
        home.setMusic(frame);
        side.show(frame);
    }

    private void mediaNotice(MediaPlayback.Notice notice) {
        if (!started || !resumed) return;
        int text = switch (notice) {
            case UNAVAILABLE -> R.string.media_unavailable;
            case NO_TRACK -> R.string.music_nothing;
            case CHANGED -> R.string.media_changed;
            case DECLINED -> R.string.media_declined;
            case TIMEOUT -> R.string.media_timeout;
        };
        toast(getString(text));
    }

    private void sendMediaCommand(int command) {
        readMedia();
        playback.tap(command);
    }

    private void requestPlayback(MediaPlayback.Request request) {
        readMedia();
        if (playback.busy()) return;
        long owner = ++choiceEpoch;
        playback.voice(request, () -> voiceVisible() && owner == choiceEpoch);
    }

    private boolean notificationsWanted() {
        return NotificationAccess.eligible(started && resumed && ready && !isFinishing() && !isDestroyed(),
                host.canNotifications(), dock != null && dock.getVisibility() == View.VISIBLE,
                splitPending || resetInterruptedSplit);
    }

    private void updateNotificationDock() {
        long now = android.os.SystemClock.elapsedRealtime();
        boolean available = notificationGate.available(session, now);
        if (dock != null) dock.setNotifications(available, notificationGate.count(session, now));
        if (!available && notificationReview != null) {
            notificationReview.dismiss();
            notificationReview = null;
        }
    }

    private void invalidateNotifications() {
        notificationGate.hide();
        main.removeCallbacks(notificationPoll);
        if (notificationEntryReported) {
            notificationEntryReported = false;
            host.hideNotificationEntry();
        }
        updateNotificationDock();
    }

    private void readNotifications() {
        main.removeCallbacks(notificationPoll);
        if (!notificationsWanted()) { invalidateNotifications(); return; }
        var read = notificationGate.begin(session, android.os.SystemClock.elapsedRealtime());
        updateNotificationDock();
        // Continue ticking even if the worker never replies. Expired observations must disappear.
        main.postDelayed(notificationPoll, NotificationAccess.INTERVAL);
        if (read == null) return;
        notificationEntryReported = true;
        host.notificationStatus(() -> notificationGate.current(read, android.os.SystemClock.elapsedRealtime()), bundle -> {
            if (!notificationsWanted()) { invalidateNotifications(); return; }
            boolean enabled = bundle != null && bundle.getBoolean("enabled", false);
            boolean connected = bundle != null && bundle.getBoolean("connected", false);
            int count = bundle == null ? 0 : bundle.getInt("count", 0);
            if (notificationGate.observe(read, session, android.os.SystemClock.elapsedRealtime(),
                    enabled, connected, count)) updateNotificationDock();
        });
    }

    private boolean weatherWanted() {
        return started && prefs.weather() && Weather.hasPermission(this)
                && ((page == Page.HOME && !target && home.weatherEnabled())
                    || (renderedWorkspace != null && renderedWorkspace.music()));
    }

    private void stopWeatherDemand() {
        weatherMain.removeCallbacks(weatherRefresh);
        if (!weatherDemand) return;
        weatherDemand = false;
        weatherWork.invalidate();
        side.setWeather(null);
        home.setWeather(null);
    }

    private void syncWeather() {
        if (!weatherWanted()) { stopWeatherDemand(); return; }
        if (weatherDemand) return;
        weatherDemand = true;
        refreshWeather();
    }

    private void refreshWeather() {
        weatherMain.removeCallbacks(weatherRefresh);
        if (!weatherWanted()) { syncWeather(); return; }
        var ticket = weatherWork.begin();
        if (ticket == null) return;
        networkWorker.execute(() -> {
            String fetched;
            try { fetched = ticket.canceled() ? null : Weather.fetch(getApplicationContext()); }
            catch (RuntimeException unavailable) { fetched = null; }
            final String line = fetched;
            weatherMain.post(() -> {
                if (isDestroyed()) return;
                boolean current = weatherWork.complete(ticket);
                if (!weatherWanted()) { syncWeather(); return; }
                if (!current) { refreshWeather(); return; }
                side.setWeather(line);
                home.setWeather(line);
                weatherMain.postDelayed(weatherRefresh, WEATHER_REFRESH_MS);
            });
        });
    }

    // ---------------------------------------------------------------- motion

    /** DB-P11: the user setting, Android's "Remove animations" and the (unknown) driving state. */
    private void applyMotion(boolean existingViews) {
        boolean reduced = com.drivebridge.launcher.core.MotionPolicy.reduced(prefs.reduceMotion(),
                android.animation.ValueAnimator.areAnimatorsEnabled(),
                com.drivebridge.launcher.core.EditingContext.current());
        Ui.setMotionReduced(existingViews ? getWindow().getDecorView() : null, reduced);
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
            case "native_widgets":
                refreshNativeWidgets();
                break;
            case "home_widget_layout":
                home.reloadLayout();
                syncWeather();
                if (page == Page.HOME && !target) layoutChanged();
                break;
            case "clock_24h":
                updateClock();
                break;
            case "reduce_motion":
                applyMotion(true);
                break;
            case "theme":
                // Views take their colors when built; recreation is the same path as a rotation.
                if (prefs.palette() != Ui.palette()) recreate();
                break;
            case "favorites": {
                Favorites favorites = prefs.favorites();
                refreshFavorites(favorites);
                refreshDrawerFavorites(favorites);
                break;
            }
            case "place_home":
            case "place_work":
            case "navigation_app":
                choiceEpoch++;
                places.close();
                if(voicePanel!=null)voicePanel.close();
                if("navigation_app".equals(key))refreshFavorites();
                break;
            case "voice_app":
            case "phone_app":
                refreshFavorites();
                break;
            case "weather":
                syncWeather();
                break;
            default:
                break;
        }
    }
}
