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
            result.putString("scope", "Actual Android allocation and negative host lifecycle; no Gemini rendering or clicks");
        } catch (Throwable error) { result.putString("error", android.util.Log.getStackTraceString(error)); }
        finally {
            if (activity != null) { Activity ending = activity; runOnMainSync(ending::finish); }
            if (pending > 0 && contains(allocator, pending)) allocator.deleteAppWidgetId(pending);
            if (unbound > 0 && contains(allocator, unbound)) allocator.deleteAppWidgetId(unbound);
            state.edit().clear().commit();
        }
        finish(result.containsKey("error") ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
    }
    private static boolean contains(AppWidgetHost host, int id) {
        return Arrays.stream(host.getAppWidgetIds()).anyMatch(value -> value == id);
    }
    private static void require(boolean condition, String label) {
        if (!condition) throw new IllegalStateException(label);
    }
}
