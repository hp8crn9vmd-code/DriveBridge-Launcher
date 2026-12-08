package com.drivebridge.launcher.widgets;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Phone-side consent and configuration. Never request widget binding from a locked car display. */
public final class GeminiWidgetSetupActivity extends Activity {
    private static final int BIND = 731, CONFIGURE = 732;
    private AppWidgetHost host;
    private AppWidgetManager manager;
    private SharedPreferences state;
    private TextView status, readiness;
    private Button openGemini, geminiSettings, googleSettings;
    private Button select, remove;
    private boolean waiting;
    private final java.util.concurrent.ExecutorService catalogWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int readinessGeneration;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        host = new AppWidgetHost(this, GeminiWidgetHost.HOST_ID);
        manager = AppWidgetManager.getInstance(this);
        state = GeminiWidgetHost.state(this);
        // Recover a pending permission/configuration result after Activity recreation.
        waiting = saved != null && saved.getBoolean("waiting");
        if (!waiting) cancelPending();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        status = new TextView(this);
        select = new Button(this); select.setText("Choose native Google widget");
        remove = new Button(this); remove.setText("Remove widget");
        readiness = new TextView(this);
        openGemini = new Button(this); openGemini.setText("Open installed Gemini for initial setup");
        geminiSettings = new Button(this); geminiSettings.setText("Gemini app permissions");
        openGemini.setOnClickListener(v -> {
            Intent intent = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
            if (intent != null) try { startActivity(intent); }
            catch (RuntimeException error) { readiness.setText("Gemini launch unavailable."); }
        });
        geminiSettings.setOnClickListener(v -> openAppSettings("com.google.android.apps.bard"));
        googleSettings = new Button(this); googleSettings.setText("Google app permissions and notifications");
        googleSettings.setOnClickListener(v -> openAppSettings("com.google.android.googlequicksearchbox"));
        root.addView(readiness); root.addView(openGemini); root.addView(geminiSettings); root.addView(googleSettings);
        TextView liveHelp = new TextView(this);
        liveHelp.setText("For Live: enable Google notifications and Gemini on lock screen in Gemini's own settings. Start Live while the phone is unlocked. An existing Live chat may continue after locking; a held or ended chat requires unlocking. Test phone panel OFF separately from secure lock. DriveBridge does not change these settings.");
        root.addView(liveHelp);
        root.addView(status); root.addView(select); root.addView(remove);
        select.setOnClickListener(v -> choose());
        remove.setOnClickListener(v -> {
            int old = state.getInt(GeminiWidgetHost.ACTIVE, GeminiWidgetHost.NONE);
            if (state.edit().remove(GeminiWidgetHost.ACTIVE).remove(GeminiWidgetHost.ACTIVE_PROVIDER).commit()) delete(old);
            refresh();
        });
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        refresh();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("waiting", waiting); super.onSaveInstanceState(out);
    }
    @Override protected void onResume() {
        super.onResume();
        refresh();
    }
    @Override protected void onDestroy() {
        readinessGeneration++;
        catalogWorker.shutdownNow();
        super.onDestroy();
    }
    private void openAppSettings(String pkg) {
        try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", pkg, null))); }
        catch (RuntimeException error) { readiness.setText("App system settings unavailable: " + pkg); }
    }
    private boolean installed(String pkg) {
        try { getPackageManager().getApplicationInfo(pkg, 0); return true; }
        catch (android.content.pm.PackageManager.NameNotFoundException missing) { return false; }
    }
    private String microphoneState(String pkg) {
        try {
            getPackageManager().getApplicationInfo(pkg, 0);
            return getPackageManager().checkPermission(android.Manifest.permission.RECORD_AUDIO, pkg)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED ? "granted" : "not granted";
        } catch (android.content.pm.PackageManager.NameNotFoundException missing) {
            return "not installed or not visible";
        }
    }
    private void refresh() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
        boolean launchable = launch != null;
        android.content.ComponentName preferred = launchable ? launch.getComponent() : null;
        final int generation = ++readinessGeneration;
        final String base = "Gemini package: " + (installed("com.google.android.apps.bard") ? "installed" : "not installed or not visible") +
                "\nGemini phone entry: " + (launchable ? "available" : "unavailable") +
                "\nGemini microphone permission: " + microphoneState("com.google.android.apps.bard") +
                "\nGoogle app microphone permission: " + microphoneState("com.google.android.googlequicksearchbox") +
                "\nThese are Android package checks only. Live, audio routing and screen-off operation require a real session.";
        readiness.setText(base + "\nDriveBridge catalog: checking");
        catalogWorker.execute(() -> {
            String report;
            try {
                java.util.List<com.drivebridge.launcher.apps.AppEntry> catalog =
                        com.drivebridge.launcher.apps.AppCatalog.load(this);
                String approvedKey = com.drivebridge.launcher.apps.AppCatalog.selectPackageKey(
                        com.drivebridge.launcher.apps.AppCatalog.keys(catalog), "com.google.android.apps.bard",
                        preferred == null ? null : preferred.flattenToString());
                long approvedCount = catalog.stream().filter(entry ->
                        "com.google.android.apps.bard".equals(entry.component.getPackageName())).count();
                report = "\nDriveBridge approved entries: " + approvedCount +
                        "\nDriveBridge Home shortcut: " + (approvedKey != null ? approvedKey :
                            approvedCount > 1 ? "ambiguous; choose in the app drawer" : "unavailable");
            } catch (RuntimeException error) {
                report = "\nDriveBridge catalog: check failed";
            }
            final String result = report;
            runOnUiThread(() -> {
                if (!isDestroyed() && generation == readinessGeneration) readiness.setText(base + result);
            });
        });
        openGemini.setEnabled(launchable && !waiting);
        geminiSettings.setEnabled(installed("com.google.android.apps.bard") && !waiting);
        googleSettings.setEnabled(installed("com.google.android.googlequicksearchbox") && !waiting);
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(state.getInt(GeminiWidgetHost.ACTIVE, GeminiWidgetHost.NONE));
        int id = state.getInt(GeminiWidgetHost.ACTIVE, GeminiWidgetHost.NONE);
        status.setText(GeminiWidgetHost.supported(info) && NativeWidgetBindingPolicy.sameBinding(id, id,
                info.provider.flattenToString(), state.getString(GeminiWidgetHost.ACTIVE_PROVIDER, null))
            ? "Bound Google widget: " + info.loadLabel(getPackageManager()) + " | " + info.provider.flattenToString() + ". Display requires a connected DriveBridge Home."
            : "No Google widget bound. Install Gemini and choose its actual widget below. Google may require phone setup.");
        select.setEnabled(!waiting); remove.setEnabled(!waiting && state.contains(GeminiWidgetHost.ACTIVE));
    }
    private void choose() {
        List<AppWidgetProviderInfo> providers = new ArrayList<>();
        for (AppWidgetProviderInfo info : manager.getInstalledProviders())
            if (GeminiWidgetHost.supported(info)) providers.add(info);
        if (providers.isEmpty()) { status.setText("No compatible Google widget provider found on this phone."); return; }
        String[] labels = providers.stream().map(i -> i.loadLabel(getPackageManager()) + " — " + i.provider.flattenToString()).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Select an installed Google widget (verify Gemini identity)")
            .setItems(labels, (d, index) -> begin(providers.get(index)))
            .setNegativeButton(android.R.string.cancel, null).show();
    }
    private void begin(AppWidgetProviderInfo info) {
        if (waiting || !GeminiWidgetHost.supported(info)) return;
        int id = host.allocateAppWidgetId();
        if (!state.edit().putInt(GeminiWidgetHost.PENDING, id).putString(GeminiWidgetHost.PROVIDER, info.provider.flattenToString())
                .putInt(GeminiWidgetHost.STAGE, BIND).commit()) { delete(id); return; }
        waiting = true; refresh();
        try {
            if (manager.bindAppWidgetIdIfAllowed(id, info.provider)) configure(id);
            else startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), BIND);
        } catch (RuntimeException error) { cancelPending(); refresh(); status.setText("Widget binding unavailable."); }
    }
    private boolean valid(int id) {
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
        return GeminiWidgetHost.supported(info) && NativeWidgetBindingPolicy.sameBinding(id,
                state.getInt(GeminiWidgetHost.PENDING, GeminiWidgetHost.NONE),
                info.provider.flattenToString(), state.getString(GeminiWidgetHost.PROVIDER, null));
    }
    private void configure(int id) {
        if (!valid(id)) { cancelPending(); refresh(); return; }
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
        if (info.configure == null) { commit(id); return; }
        if (!state.edit().putInt(GeminiWidgetHost.STAGE, CONFIGURE).commit()) { cancelPending(); refresh(); return; }
        try { host.startAppWidgetConfigureActivityForResult(this, id, 0, CONFIGURE, null); }
        catch (RuntimeException error) { cancelPending(); refresh(); status.setText("Provider configuration unavailable."); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != BIND && request != CONFIGURE) return;
        int id = state.getInt(GeminiWidgetHost.PENDING, GeminiWidgetHost.NONE);
        if (!waiting || state.getInt(GeminiWidgetHost.STAGE, 0) != request || id == GeminiWidgetHost.NONE) return;
        Integer returnedId = data != null && data.hasExtra(AppWidgetManager.EXTRA_APPWIDGET_ID)
                ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, GeminiWidgetHost.NONE) : null;
        if (!NativeWidgetBindingPolicy.acceptsResult(waiting, state.getInt(GeminiWidgetHost.STAGE, 0),
                request, id, result == RESULT_OK, returnedId) || !valid(id)) {
            cancelPending(); refresh(); return;
        }
        if (request == BIND) configure(id); else commit(id);
    }
    private void commit(int id) {
        if (!valid(id)) { cancelPending(); refresh(); return; }
        int old = state.getInt(GeminiWidgetHost.ACTIVE, GeminiWidgetHost.NONE);
        if (state.edit().putInt(GeminiWidgetHost.ACTIVE, id)
                .putString(GeminiWidgetHost.ACTIVE_PROVIDER, state.getString(GeminiWidgetHost.PROVIDER, null))
                .remove(GeminiWidgetHost.PENDING)
                .remove(GeminiWidgetHost.PROVIDER).remove(GeminiWidgetHost.STAGE).commit()) {
            if (old != id) delete(old);
            waiting = false;
        } else cancelPending();
        refresh();
    }
    private void cancelPending() {
        int id = state.getInt(GeminiWidgetHost.PENDING, GeminiWidgetHost.NONE);
        if (id != state.getInt(GeminiWidgetHost.ACTIVE, GeminiWidgetHost.NONE)) delete(id);
        state.edit().remove(GeminiWidgetHost.PENDING).remove(GeminiWidgetHost.PROVIDER).remove(GeminiWidgetHost.STAGE).commit();
        waiting = false;
    }
    private void delete(int id) {
        if (id != GeminiWidgetHost.NONE) try { host.deleteAppWidgetId(id); } catch (RuntimeException ignored) { }
    }
}
