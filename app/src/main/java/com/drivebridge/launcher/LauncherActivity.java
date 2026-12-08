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
import com.drivebridge.launcher.core.AdaptiveWorkspace;
import com.drivebridge.launcher.core.WorkspaceConfirmation;
import com.drivebridge.launcher.core.CatalogConfirmation;
import com.drivebridge.launcher.core.CatalogDrag;
import android.view.MotionEvent;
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

    private static final int DOCK_DP = AdaptiveWorkspace.DEFAULT_DOCK_DP;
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
    private com.drivebridge.launcher.widgets.GeminiWidgetHost geminiWidget;
    private SharedPreferences geminiBinding;
    private final SharedPreferences.OnSharedPreferenceChangeListener geminiBindingChanged =
            (shared, key) -> main.post(this::refreshGeminiWidget);
    private AppDrawer drawer;
    private SettingsPanel settings;
    private DockBar dock;
    private TextView status;
    private TextView divider;
    private boolean dividerHorizontal, draggingDivider;
    private int dragAxis, dragCatalogSize;
    private float dragStart;

    private List<AppEntry> apps = new ArrayList<>();
    private Page page = Page.HOME;
    private boolean started, resumed, ready, target;
    private ComponentName current;
    private ComponentName second;
    private boolean splitRequested, splitPending, splitConfirmed;
    private boolean appsLoaded, restoreEligible, resetInterruptedSplit;
    private int catalogGeneration;
    private boolean packageReceiverRegistered;
    private final Runnable packageRefresh = this::refreshAppCatalog;
    private long verificationDeadline, lastResumeWrite, lastObservation;
    private final Runnable splitPoll = this::readSplitStatus;
    private int splitOperation;
    private boolean restoringSplit;
    private static final String SPLIT_LOG = "DriveBridgeSplit";
    private void splitTrace(String event) { android.util.Log.i(SPLIT_LOG, event); }
    /** connection changes only when HeadSwap hands over a new session; session also changes on every stop. */
    private int connection, session, attempts, layoutRevision, dockPx;
    private boolean viewportMusic;
    private int viewportWidth, viewportHeight;
    private int desiredEdge = -1, appliedEdge = -1, appliedEdgePx;
    private long workspaceTicket, lastWireRevision;
    private boolean placementUserRequested;
    private boolean catalogRequested;
    private int catalogRatio = 650;
    private CatalogConfirmation.Applied catalogApplied;

    private final BroadcastReceiver clockTick = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateClock(); }
    };

    private final BroadcastReceiver geminiPackages = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!started || intent == null || intent.getData() == null) return;
            String pkg = intent.getData().getSchemeSpecificPart();
            if (!"com.google.android.apps.bard".equals(pkg) &&
                    !"com.google.android.googlequicksearchbox".equals(pkg)) return;
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction()) &&
                    intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            main.removeCallbacks(packageRefresh);
            main.postDelayed(packageRefresh, 300L);
        }
    };

    private void registerGeminiPackageChanges() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        filter.addDataSchemeSpecificPart("com.google.android.apps.bard", android.os.PatternMatcher.PATTERN_LITERAL);
        filter.addDataSchemeSpecificPart("com.google.android.googlequicksearchbox", android.os.PatternMatcher.PATTERN_LITERAL);
        registerReceiver(geminiPackages, filter, Context.RECEIVER_NOT_EXPORTED);
        packageReceiverRegistered = true;
    }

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
        host.setEndpointLostListener(() -> {
            if (!started || host.connected()) return;
            refreshGeminiWidget();
        });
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
        state.putBoolean("target", target);
        if (current != null) state.putString("current", current.flattenToString());
        if (second != null) state.putString("second", second.flattenToString());
        state.putBoolean("split_requested", splitRequested && !splitPending);
        state.putBoolean("split_interrupted", resetInterruptedSplit || splitPending);
    }

    @Override protected void onNewIntent(Intent intent) {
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
        restoringSplit = false;
        lastObservation = 0L;
        resetInterruptedSplit = false;
        restoreEligible = true;
        splitOperation++;
        ready = false;
        refreshSplitControl();
        autoLaunch.arm(connection, prefs.autoMap(), prefs.navigationApp() != null);
        if (started) { startSession(); refreshGeminiWidget(); }
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        registerGeminiPackageChanges();
        if (geminiBinding != null) geminiBinding.registerOnSharedPreferenceChangeListener(geminiBindingChanged);
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) {
            bars.hide(WindowInsets.Type.systemBars());
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
        registerReceiver(clockTick, new IntentFilter(Intent.ACTION_TIME_TICK));
        updateClock();
        startSession();
        refreshGeminiWidget();
        refreshWeather();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refreshGeminiWidget();
        maybeAutoLaunch();
    }

    @Override protected void onPause() {
        resumed = false;
        drawer.dismissSearchInput();
        super.onPause();
    }

    @Override protected void onStop() {
        started = false;
        catalogGeneration++;
        main.removeCallbacks(packageRefresh);
        if (packageReceiverRegistered) {
            unregisterReceiver(geminiPackages);
            packageReceiverRegistered = false;
        }
        workspaceTicket++;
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
        if (geminiBinding != null) geminiBinding.unregisterOnSharedPreferenceChangeListener(geminiBindingChanged);
        if (geminiWidget != null) geminiWidget.stop();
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

    private void refreshGeminiWidget() {
        if (geminiWidget == null) return;
        Display display = getDisplay();
        if (started && host.connected() && display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY)
            geminiWidget.show();
        else geminiWidget.stop();
    }

    private void startSession() {
        session = host.invalidate();
        appsLoaded = false;
        home.setGeminiApp(null);
        if (splitRequested) {
            lastObservation = 0L;
            verificationDeadline = android.os.SystemClock.elapsedRealtime() + 20000L;
        }
        arrange();
        refreshAppCatalog();
        refreshSplitControl();
        showStatus(host.connected() ? R.string.status_connecting : R.string.status_standalone);
        layoutChanged();
    }

    /** Refresh the approved catalog without invalidating the active host session. */
    private void refreshAppCatalog() {
        if (!started) return;
        final int run = session;
        final int generation = ++catalogGeneration;
        background.execute(() -> {
            final List<AppEntry> loaded;
            try { loaded = AppCatalog.load(this); }
            catch (RuntimeException unavailable) {
                android.util.Log.w("DriveBridgeCatalog", "Catalog refresh unavailable");
                return;
            }
            main.post(() -> {
                if (started && run == session && generation == catalogGeneration) {
                    setApps(loaded);
                    refreshGeminiWidget();
                }
            });
        });
    }

    // ---------------------------------------------------------------- views

    private void buildViews() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        workspace = new LinearLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        workspace.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.addView(workspace, new LinearLayout.LayoutParams(-1, 0, 1));

        side = new SidePanel(this, command -> host.media(command, ok -> main.postDelayed(mediaPoll, 300)));
        mainArea = new FrameLayout(this);
        home = new HomePage(this, icons, this::map, this::open);
        geminiWidget = new com.drivebridge.launcher.widgets.GeminiWidgetHost(this, home.geminiSlot());
        geminiBinding = com.drivebridge.launcher.widgets.GeminiWidgetHost.bindingPreferences(this);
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
        divider = Ui.text(this,"",18,true,R.color.text);
        divider.setGravity(Gravity.CENTER);
        divider.setContentDescription(getString(R.string.catalog_divider));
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
        Ui.visible(status, false);

        dock = new DockBar(this, icons, this);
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

    private void updateWorkspacePolicy() {
        if (viewportWidth <= 0 || viewportHeight <= 0) {
            viewportMusic = false;
            return;
        }
        AdaptiveWorkspace.Plan plan = AdaptiveWorkspace.measure(viewportWidth, viewportHeight,
                getResources().getDisplayMetrics().density, prefs.musicVisible());
        viewportMusic = appliedEdge < 0 && plan.music();
        dockPx = appliedEdge >= 0 ? appliedEdgePx : plan.dockPx();
        positionDock();
    }

    /** Optional legacy side column is used only when the measured viewport can afford it. */
    private void arrange() {
        updateWorkspacePolicy();
        dock.setEdgeAvailable(host.canEdgeWorkspace(), appliedEdge >= 0);
        workspace.removeAllViews();
        workspace.setOrientation(LinearLayout.HORIZONTAL);
        dock.setCatalogAvailable(host.canCatalogWorkspace(), catalogApplied != null);
        if (catalogApplied != null) {
            var bounds=catalogApplied;
            var params=new LinearLayout.LayoutParams(bounds.width(),bounds.height());
            params.leftMargin=bounds.left(); params.topMargin=bounds.top();
            workspace.addView(mainArea,params);
            dock.setMusicActive(false); dock.showClock(true);
            updateCatalogControl();
            positionCatalogDivider();
            return;
        }
        positionCatalogDivider();
        updateCatalogControl();
        boolean music = viewportMusic && !splitRequested;
        if (music && !prefs.musicOnRight()) workspace.addView(side, column(DashboardGeometry.MUSIC_NUMERATOR));
        workspace.addView(mainArea, column(music ? DashboardGeometry.MUSIC_DENOMINATOR - DashboardGeometry.MUSIC_NUMERATOR
                : DashboardGeometry.MUSIC_DENOMINATOR));
        if (music && prefs.musicOnRight()) workspace.addView(side, column(DashboardGeometry.MUSIC_NUMERATOR));
        dock.setMusicActive(music);
        dock.showClock(!music);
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
        int size=Ui.dp(this,24);
        var p= new FrameLayout.LayoutParams(-1,-1);
        if(dividerHorizontal)p.leftMargin=size;else p.topMargin=size;
        drawer.setLayoutParams(p);
        divider.setText(dividerHorizontal ? "⋮" : "⋯");
        divider.setLayoutParams(dividerHorizontal
                ? new FrameLayout.LayoutParams(size,-1,Gravity.LEFT)
                : new FrameLayout.LayoutParams(-1,size,Gravity.TOP));
        Ui.visible(divider,page==Page.APPS);
        divider.bringToFront();
    }

    private boolean dragCatalog(View v, MotionEvent event) {
        float point=dividerHorizontal?event.getRawX():event.getRawY();
        switch(event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if(!ready||!catalogRequested||catalogApplied==null)return false;
                dragAxis=dividerHorizontal?workspace.getWidth():workspace.getHeight();
                dragCatalogSize=dividerHorizontal?catalogApplied.width():catalogApplied.height();
                dragStart=point;draggingDivider=true;
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if(!draggingDivider)return false;
                int preview=CatalogDrag.ratio(dragAxis,dragCatalogSize,point-dragStart,true);
                if(preview>=0) divider.setText(dividerHorizontal ? String.valueOf(preview/10) : preview/10+"%");
                return true;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                if(!draggingDivider)return false;
                draggingDivider=false;
                v.getParent().requestDisallowInterceptTouchEvent(false);
                divider.setText(dividerHorizontal ? "⋮" : "⋯");
                if(event.getActionMasked()==MotionEvent.ACTION_UP && ready && catalogRequested) {
                    int next=CatalogDrag.ratio(dragAxis,dragCatalogSize,point-dragStart,true);
                    if(next>=0 && Math.abs(point-dragStart)>=Ui.dp(this,4)){
                        catalogRatio=next; layoutChanged();
                    }
                }
                return true;
            default:return draggingDivider;
        }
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
        drawer.setCatalogResize(catalogApplied!=null,ready&&catalogRequested,catalogRatio,ratio -> {
            if (!started||!ready||!catalogRequested) return;
            catalogRatio=ratio;
            layoutChanged();
        });
    }

    @Override public void chooseDockEdge() {
        if (!started || !ready || !host.canEdgeWorkspace() || splitPending || resetInterruptedSplit) return;
        String[] options = {getString(R.string.dock_placement_bottom),getString(R.string.dock_placement_top),
                getString(R.string.dock_placement_left),getString(R.string.dock_placement_right),
                getString(R.string.dock_placement_legacy)};
        final int run = session;
        new AlertDialog.Builder(this).setTitle(R.string.dock_placement)
                .setSingleChoiceItems(options,appliedEdge < 0 ? 4 : appliedEdge,(dialog,choice) -> {
                    dialog.dismiss();
                    if (!started || run != session || !ready || splitPending || resetInterruptedSplit) return;
                    autoLaunch.cancel();
                    restoreEligible = false;
                    catalogRequested=false;
                    desiredEdge = choice == 4 ? -1 : choice;
                    placementUserRequested = true;
                    target = false;
                    showPage(Page.HOME);
                    showStatus(R.string.dock_placement_pending);
                    layoutChanged();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private static LinearLayout.LayoutParams column(int weight) {
        return new LinearLayout.LayoutParams(0, -1, weight);
    }

    private void showPage(Page next) {
        if (next != Page.APPS || target) drawer.dismissSearchInput();
        page = next;
        Ui.visible(home, next == Page.HOME);
        Ui.visible(drawer, next == Page.APPS);
        Ui.visible(settings, next == Page.SETTINGS);
        Ui.visible(divider, next == Page.APPS && catalogApplied != null);
        status.bringToFront();
        Ui.setActive(dock.home, next == Page.HOME && !target);
        Ui.setActive(dock.apps, next == Page.APPS && !target);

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
        // Use the same approved catalog and host launch path as every other app.
        // Do not substitute a Google Search activity or an undocumented Live intent.
        Intent gemini = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
        ComponentName geminiComponent = gemini == null ? null : gemini.getComponent();
        String geminiKey = AppCatalog.selectPackageKey(AppCatalog.keys(loaded),
                "com.google.android.apps.bard", geminiComponent == null ? null : geminiComponent.flattenToString());
        home.setGeminiApp(AppCatalog.find(loaded, geminiKey));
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
        CharSequence day = new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(now);
        side.setTime(time, day);
        dock.setClock(time);
    }

    // ---------------------------------------------------------------- dock actions

    @Override public void home() {
        catalogRequested=false;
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
        catalogRequested=false;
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
        catalogRequested=false;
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
        requestSplitGeometry(true, true, accepted -> {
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

    private void launch(ComponentName component) {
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
        updateCatalogControl();
        workspaceTicket++;
        attempts = 0;
        main.removeCallbacks(layoutRetry);
        main.removeCallbacks(mediaPoll);
        main.removeCallbacks(notificationPoll);
        if (started) main.post(layoutRetry);
    }

    private void publishLayout() {
        if (!started) return;
        Display display = getDisplay();
        if (!host.connected() || display == null || display.getDisplayId() == Display.DEFAULT_DISPLAY || !host.canChrome()) {
            side.showAccess(false);
            dock.setNotifications(false, 0);
            showStatus(R.string.status_standalone);
            return;
        }
        final int run = session, revision = layoutRevision;
        requestDashboardGeometry(accepted -> {
            if (!started || run != session || revision != layoutRevision) return;
            ready = accepted;
            updateCatalogControl();
            if(accepted) traceCatalogControls();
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
                AdaptiveWorkspace.measure(viewportWidth,viewportHeight,getResources().getDisplayMetrics().density,prefs.musicVisible()).music();
        int bottom = legacyDockThickness();
        final int run=session, rev=layoutRevision;
        host.setLayout(music,prefs.musicOnRight(),target,bottom,accepted -> {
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
        else host.setSplitLayout(enabled,prefs.splitRatio(),legacyDockThickness(),done);
    }

    private void requestConfirmedWorkspace(boolean enabled, boolean shown, java.util.function.Consumer<Boolean> done) {
        final int run=session, edge=desiredEdge, width=viewportWidth, height=viewportHeight, ratio=prefs.splitRatio();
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
        if (!appsLoaded || !ready || !resumed || splitRequested || splitPending || resetInterruptedSplit) return;
        if (tryRestoreSplit()) return;
        if (!autoLaunch.shouldFire(connection, ready, resumed)) return;
        ComponentName nav = prefs.navigationApp();
        if (nav != null) launch(nav);
    }

    // ---------------------------------------------------------------- polling

    private void readMedia() {
        main.removeCallbacks(mediaPoll);
        if (!started || !ready || splitRequested || !viewportMusic || !host.canMedia()) return;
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
