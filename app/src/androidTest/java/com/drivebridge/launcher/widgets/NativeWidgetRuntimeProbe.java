package com.drivebridge.launcher.widgets;

import android.app.Activity;
import android.app.Instrumentation;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

/** Actual Android AppWidget service, disposable emulator only; no account or binding grant. */
public final class NativeWidgetRuntimeProbe extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        Context context = getTargetContext();
        if (!("ranchu".equals(Build.HARDWARE) || "goldfish".equals(Build.HARDWARE))) {
            result.putString("error", "Disposable emulator required");
            finish(Activity.RESULT_CANCELED, result); return;
        }
        SharedPreferences state = GeminiWidgetHost.state(context);
        AppWidgetHost allocator = new AppWidgetHost(context, GeminiWidgetHost.HOST_ID);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (!state.getAll().isEmpty() || allocator.getAppWidgetIds().length != 0) {
            result.putString("error", "Fresh fixture required; existing widget state left intact");
            finish(Activity.RESULT_CANCELED, result); return;
        }
        Activity activity = null;
        int pending = GeminiWidgetHost.NONE, unbound = GeminiWidgetHost.NONE;
        try {
            pending = allocator.allocateAppWidgetId();
            require(pending > 0 && contains(allocator, pending), "Actual pending allocation missing");
            require(state.edit().putInt(GeminiWidgetHost.PENDING, pending)
                    .putString(GeminiWidgetHost.PROVIDER, "com.google.android.apps.bard/.UnboundQaOnly")
                    .putInt(GeminiWidgetHost.STAGE, 731).commit(), "Pending fixture write failed");
            activity = startActivitySync(new Intent(context, GeminiWidgetSetupActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            require(!state.contains(GeminiWidgetHost.PENDING) && !contains(allocator, pending), "Abandoned allocation not removed");
            result.putBoolean("abandonedAllocationReleased", true);
            unbound = allocator.allocateAppWidgetId();
            require(contains(allocator, unbound) && manager.getAppWidgetInfo(unbound) == null, "Expected real unbound widget ID");
            java.util.List<String> providers = new java.util.ArrayList<>();
            for (android.appwidget.AppWidgetProviderInfo info : manager.getInstalledProviders()) {
                if (!GeminiWidgetHost.supported(info)) continue;
                String label = info.loadLabel(context.getPackageManager());
                providers.add(info.provider.flattenToShortString() + " | " + label);
            }
            java.util.Collections.sort(providers);
            result.putInt("installedGoogleWidgetProviders", providers.size());
            for (int i = 0; i < providers.size(); i++) result.putString("provider_" + i, providers.get(i));
            Intent gemini = context.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
            android.content.ComponentName entry = gemini == null ? null : gemini.getComponent();
            result.putString("geminiLaunchComponent", entry == null ? "UNAVAILABLE" : entry.flattenToString());
            result.putBoolean("geminiApprovedCatalogEntry", entry != null &&
                com.drivebridge.launcher.apps.AppCatalog.find(
                    com.drivebridge.launcher.apps.AppCatalog.load(context), entry.flattenToString()) != null);
            require(state.edit().putInt(GeminiWidgetHost.ACTIVE, unbound)
                    .putString(GeminiWidgetHost.ACTIVE_PROVIDER, "com.google.android.apps.bard/.UnboundQaOnly").commit(), "Unbound fixture write failed");
            Activity current = activity;
            AtomicReference<Throwable> failure = new AtomicReference<>();
            runOnMainSync(() -> {
                FrameLayout slot = new FrameLayout(current);
                GeminiWidgetHost renderer = new GeminiWidgetHost(current, slot);
                try {
                    for (int i = 0; i < 10; i++) {
                        renderer.show();
                        require(slot.getVisibility() == View.VISIBLE && slot.getChildCount() == 1 &&
                                !(slot.getChildAt(0) instanceof android.appwidget.AppWidgetHostView),
                                "Unbound widget must not be rendered");
                        renderer.stop();
                        require(slot.getVisibility() == View.GONE && slot.getChildCount() == 0, "Stop did not clear view");
                    }
                    require(state.edit().remove(GeminiWidgetHost.ACTIVE).remove(GeminiWidgetHost.ACTIVE_PROVIDER).commit(), "Clear fixture failed");
                    renderer.show();
                    require(slot.getVisibility() == View.GONE && slot.getChildCount() == 0, "Missing binding rendered");
                } catch (Throwable error) { failure.set(error); }
                finally { renderer.stop(); }
            });
            if (failure.get() != null) throw new IllegalStateException("Host lifecycle failed", failure.get());
            result.putBoolean("unboundWidgetRejected", true);
            result.putInt("hostLifecycleCycles", 10);
            result.putBoolean("missingBindingHidden", true);
            result.putString("scope", "Actual Android allocation, negative host lifecycle and bound Google Search secondary-display host; not Gemini");
            positiveSecondary(context, allocator, manager, state, result);
        } catch (Throwable error) { result.putString("error", android.util.Log.getStackTraceString(error)); }
        finally {
            if (activity != null) { Activity ending = activity; runOnMainSync(ending::finish); }
            if (pending > 0 && contains(allocator, pending)) allocator.deleteAppWidgetId(pending);
            if (unbound > 0 && contains(allocator, unbound)) allocator.deleteAppWidgetId(unbound);
            state.edit().clear().commit();
        }
        finish(result.containsKey("error") ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
    }
    private void positiveSecondary(Context context, AppWidgetHost allocator, AppWidgetManager manager,
                                   SharedPreferences state, Bundle result) throws Exception {
        android.content.ComponentName provider = new android.content.ComponentName(
                "com.google.android.googlequicksearchbox",
                "com.google.android.googlequicksearchbox.SearchWidgetProvider");
        require(manager.getInstalledProviders().stream().anyMatch(info -> provider.equals(info.provider)),
                "Expected actual Google Search provider missing");
        int id = allocator.allocateAppWidgetId();
        android.media.ImageReader reader = null;
        android.hardware.display.VirtualDisplay secondary = null;
        Activity displayActivity = null;
        AtomicReference<GeminiWidgetHost> renderer = new AtomicReference<>();
        try {
            require(manager.bindAppWidgetIdIfAllowed(id, provider), "Emulator QA binding not allowed");
            require(manager.getAppWidgetInfo(id) != null && provider.equals(manager.getAppWidgetInfo(id).provider),
                    "Actual provider identity mismatch");
            result.putBoolean("googleSearchBound", true);
            require(state.edit().putInt(GeminiWidgetHost.ACTIVE, id)
                    .putString(GeminiWidgetHost.ACTIVE_PROVIDER, provider.flattenToString()).commit(), "Binding state write failed");
            reader = android.media.ImageReader.newInstance(800, 480, android.graphics.PixelFormat.RGBA_8888, 2);
            android.hardware.display.DisplayManager dm = context.getSystemService(android.hardware.display.DisplayManager.class);
            secondary = dm.createVirtualDisplay("DriveBridge QA widget", 800, 480, 160, reader.getSurface(),
                    android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
            require(secondary != null, "Secondary display creation failed");
            int displayId = secondary.getDisplay().getDisplayId();
            android.app.ActivityOptions options = android.app.ActivityOptions.makeBasic().setLaunchDisplayId(displayId);
            displayActivity = startActivitySync(new Intent(context, GeminiWidgetSetupActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK), options.toBundle());
            Activity current = displayActivity;
            FrameLayout slot = new FrameLayout(current);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            runOnMainSync(() -> {
                try {
                    require(current.getDisplay() != null && current.getDisplay().getDisplayId() == displayId &&
                            displayId != android.view.Display.DEFAULT_DISPLAY, "Activity not on exact secondary display");
                    current.setContentView(slot);
                    GeminiWidgetHost host = new GeminiWidgetHost(current, slot);
                    renderer.set(host);
                    host.show();
                } catch (Throwable error) { failure.set(error); }
            });
            if (failure.get() != null) throw new IllegalStateException("Secondary host setup failed", failure.get());
            long deadline = android.os.SystemClock.elapsedRealtime() + 10000;
            java.util.concurrent.atomic.AtomicBoolean observed = new java.util.concurrent.atomic.AtomicBoolean();
            while (!observed.get() && android.os.SystemClock.elapsedRealtime() < deadline) {
                try (android.media.Image image = reader.acquireLatestImage()) { /* Drain compositor buffers. */ }
                runOnMainSync(() -> {
                    if (slot.getChildCount() != 1 || !(slot.getChildAt(0) instanceof android.appwidget.AppWidgetHostView)) return;
                    android.appwidget.AppWidgetHostView view = (android.appwidget.AppWidgetHostView) slot.getChildAt(0);
                    observed.set(view.isAttachedToWindow() && view.getDisplay() != null &&
                            view.getDisplay().getDisplayId() == displayId && view.getAppWidgetId() == id &&
                            view.getAppWidgetInfo() != null && provider.equals(view.getAppWidgetInfo().provider) &&
                            view.getWidth() > 0 && view.getHeight() > 0 && view.getChildCount() > 0);
                });
                if (!observed.get()) android.os.SystemClock.sleep(200);
            }
            require(observed.get(), "Bound Google host view not observed on exact secondary display");
            result.putBoolean("boundSecondaryHostView", true);
            result.putInt("secondaryDisplayId", displayId);
            runOnMainSync(() -> {
                renderer.get().stop();
                require(slot.getChildCount() == 0 && slot.getVisibility() == View.GONE, "Positive host stop failed");
            });
            result.putBoolean("boundHostStopCleared", true);
        } finally {
            Activity ending = displayActivity;
            runOnMainSync(() -> {
                if (renderer.get() != null) renderer.get().stop();
                if (ending != null) ending.finish();
            });
            state.edit().remove(GeminiWidgetHost.ACTIVE).remove(GeminiWidgetHost.ACTIVE_PROVIDER).commit();
            if (contains(allocator, id)) allocator.deleteAppWidgetId(id);
            if (secondary != null) secondary.release();
            if (reader != null) reader.close();
        }
        require(!contains(allocator, id), "Positive widget allocation leaked");
        result.putBoolean("boundAllocationReleased", true);
    }
    private static boolean contains(AppWidgetHost host, int id) {
        return Arrays.stream(host.getAppWidgetIds()).anyMatch(value -> value == id);
    }
    private static void require(boolean condition, String label) {
        if (!condition) throw new IllegalStateException(label);
    }
}
