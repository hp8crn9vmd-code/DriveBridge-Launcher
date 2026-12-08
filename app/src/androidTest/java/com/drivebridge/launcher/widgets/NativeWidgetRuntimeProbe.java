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
            positiveSecondary(current, context, allocator, manager, state, result);
        } catch (Throwable error) { result.putString("error", android.util.Log.getStackTraceString(error)); }
        finally {
            if (activity != null) { Activity ending = activity; runOnMainSync(ending::finish); }
            if (pending > 0 && contains(allocator, pending)) allocator.deleteAppWidgetId(pending);
            if (unbound > 0 && contains(allocator, unbound)) allocator.deleteAppWidgetId(unbound);
            state.edit().clear().commit();
        }
        finish(result.containsKey("error") ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
    }
    private void positiveSecondary(Activity owner, Context context, AppWidgetHost allocator, AppWidgetManager manager,
                                   SharedPreferences state, Bundle result) throws Exception {
        android.content.ComponentName provider = new android.content.ComponentName(
                "com.google.android.googlequicksearchbox",
                "com.google.android.googlequicksearchbox.SearchWidgetProvider");
        require(manager.getInstalledProviders().stream().anyMatch(info -> provider.equals(info.provider)),
                "Expected actual Google Search provider missing");
        int id = allocator.allocateAppWidgetId();
        android.media.ImageReader reader = null;
        android.hardware.display.VirtualDisplay secondary = null;
        AtomicReference<android.app.Presentation> presentation = new AtomicReference<>();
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
                    android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY |
                    android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
            require(secondary != null, "Secondary display creation failed");
            int displayId = secondary.getDisplay().getDisplayId();
            android.view.Display targetDisplay = secondary.getDisplay();
            AtomicReference<FrameLayout> slotRef = new AtomicReference<>();
            java.util.concurrent.atomic.AtomicInteger touchEvents = new java.util.concurrent.atomic.AtomicInteger();
            AtomicReference<Throwable> failure = new AtomicReference<>();
            runOnMainSync(() -> {
                try {
                    android.app.Presentation dialog = new android.app.Presentation(owner, targetDisplay);
                    presentation.set(dialog);
                    Context displayContext = dialog.getContext();
                    require(dialog.getDisplay().getDisplayId() == displayId &&
                            displayId != android.view.Display.DEFAULT_DISPLAY, "Presentation on wrong display");
                    FrameLayout root = new FrameLayout(displayContext);
                    root.setBackgroundColor(android.graphics.Color.rgb(17, 29, 43));
                    FrameLayout slot = new FrameLayout(displayContext) {
                        @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
                            int action = event.getActionMasked();
                            if (action == android.view.MotionEvent.ACTION_DOWN || action == android.view.MotionEvent.ACTION_UP)
                                touchEvents.incrementAndGet();
                            return super.dispatchTouchEvent(event);
                        }
                    };
                    slotRef.set(slot);
                    root.addView(slot, new FrameLayout.LayoutParams(-1, -1));
                    dialog.setContentView(root);
                    slot.setVisibility(View.GONE);
                    dialog.show();
                    android.view.Window window = dialog.getWindow();
                    if (window != null) window.setLayout(-1, -1);
                } catch (Throwable error) { failure.set(error); }
            });
            if (failure.get() != null) throw new IllegalStateException("Secondary host setup failed", failure.get());
            FrameLayout slot = slotRef.get();
            int[] baseline = null;
            long baselineDeadline = android.os.SystemClock.elapsedRealtime() + 5000;
            while (android.os.SystemClock.elapsedRealtime() < baselineDeadline) {
                int[] candidate = sampleFrame(reader, 300);
                if (candidate == null) continue;
                int solid = 0;
                for (int pixel : candidate) if (pixel == 0x111d2b) solid++;
                if (solid >= candidate.length * 9 / 10) { baseline = candidate; break; }
            }
            require(baseline != null, "No clean secondary display baseline");
            runOnMainSync(() -> {
                GeminiWidgetHost host = new GeminiWidgetHost(presentation.get().getContext(), slot);
                renderer.set(host);
                host.show();
            });
            long deadline = android.os.SystemClock.elapsedRealtime() + 10000;
            java.util.concurrent.atomic.AtomicBoolean observed = new java.util.concurrent.atomic.AtomicBoolean();
            int changed = 0;
            boolean providerResources = false;
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                int[] sample = sampleFrame(reader, 300);
                changed = Math.max(changed, changedSamples(baseline, sample));
                java.util.concurrent.atomic.AtomicBoolean resourceMatch = new java.util.concurrent.atomic.AtomicBoolean();
                runOnMainSync(() -> {
                    if (slot.getChildCount() != 1 || !(slot.getChildAt(0) instanceof android.appwidget.AppWidgetHostView)) return;
                    android.appwidget.AppWidgetHostView view = (android.appwidget.AppWidgetHostView) slot.getChildAt(0);
                    observed.set(view.isAttachedToWindow() && view.getDisplay() != null &&
                            view.getDisplay().getDisplayId() == displayId && view.getAppWidgetId() == id &&
                            view.getAppWidgetInfo() != null && provider.equals(view.getAppWidgetInfo().provider) &&
                            view.getWidth() > 0 && view.getHeight() > 0 && view.getChildCount() > 0);
                    resourceMatch.set(hasProviderResource(view, provider.getPackageName()));
                });
                providerResources |= resourceMatch.get();
                if (observed.get() && providerResources && changed >= 10) break;
                android.os.SystemClock.sleep(150);
            }
            result.putInt("secondaryChangedSamples", changed);
            result.putBoolean("providerResourceObserved", providerResources);
            require(observed.get(), "Bound Google host view not observed on exact secondary display");
            require(providerResources, "No provider-owned resource ID observed in widget view tree");
            require(changed >= 10, "Insufficient secondary display pixel change");
            result.putBoolean("secondaryPixelsChanged", true);
            result.putBoolean("boundSecondaryHostView", true);
            result.putString("secondaryHostType", "PRESENTATION");
            result.putInt("secondaryDisplayId", displayId);
            int completedCycles = 0;
            long totalOffMs = 0;
            for (int cycle = 1; cycle <= 3; cycle++) {
                verifyPanelOff(dm, targetDisplay, slot, id, provider, reader, baseline, result);
                totalOffMs += result.getLong("panelOffObservationMs");
                android.view.Display phone = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
                long wakeDeadline = android.os.SystemClock.elapsedRealtime() + 8000;
                while (phone.getState() != android.view.Display.STATE_ON &&
                        android.os.SystemClock.elapsedRealtime() < wakeDeadline) android.os.SystemClock.sleep(100);
                require(phone.getState() == android.view.Display.STATE_ON &&
                        targetDisplay.getState() == android.view.Display.STATE_ON, "Both displays must be ON after wake");
                java.util.concurrent.atomic.AtomicBoolean sameHost = new java.util.concurrent.atomic.AtomicBoolean();
                runOnMainSync(() -> {
                    if (slot.getChildCount() != 1 || !(slot.getChildAt(0) instanceof android.appwidget.AppWidgetHostView)) return;
                    android.appwidget.AppWidgetHostView view = (android.appwidget.AppWidgetHostView) slot.getChildAt(0);
                    sameHost.set(view.isAttachedToWindow() && view.isShown() && view.getAppWidgetId() == id &&
                            view.getDisplay() != null && view.getDisplay().getDisplayId() == displayId &&
                            view.getAppWidgetInfo() != null && provider.equals(view.getAppWidgetInfo().provider) &&
                            hasProviderResource(view, provider.getPackageName()));
                });
                require(sameHost.get(), "Bound host identity lost after wake");
                result.putInt("cycle_" + cycle + "_changedSamples", result.getInt("panelOffChangedSamples"));
                result.putLong("cycle_" + cycle + "_offMs", result.getLong("panelOffObservationMs"));
                result.putBoolean("cycle_" + cycle + "_wakeRetained", true);
                result.putInt("completedSleepWakeCycles", ++completedCycles);
            }
            result.putLong("totalPanelOffObservationMs", totalOffMs);
            require(completedCycles == 3, "Sleep/wake cycle count mismatch");
            result.putBoolean("repeatedSleepWakeRetained", true);
            verifyOwnedTouchPath(slot, displayId, result);
            observeSearchTouch(slot, displayId, provider.getPackageName(), touchEvents, result);
            runOnMainSync(() -> {
                renderer.get().stop();
                require(slot.getChildCount() == 0 && slot.getVisibility() == View.GONE, "Positive host stop failed");
            });
            result.putBoolean("boundHostStopCleared", true);
        } finally {
            runOnMainSync(() -> {
                if (renderer.get() != null) renderer.get().stop();
                if (presentation.get() != null) presentation.get().dismiss();
            });
            state.edit().remove(GeminiWidgetHost.ACTIVE).remove(GeminiWidgetHost.ACTIVE_PROVIDER).commit();
            if (contains(allocator, id)) allocator.deleteAppWidgetId(id);
            if (secondary != null) secondary.release();
            if (reader != null) reader.close();
        }
        require(!contains(allocator, id), "Positive widget allocation leaked");
        result.putBoolean("boundAllocationReleased", true);
    }
    /** Test-only local control: proves display-targeted input, never a Google action. */
    private void verifyOwnedTouchPath(FrameLayout slot, int displayId, Bundle result) {
        AtomicReference<android.widget.Button> buttonRef = new AtomicReference<>();
        AtomicReference<android.graphics.Rect> bounds = new AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger down = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger up = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger clicks = new java.util.concurrent.atomic.AtomicInteger();
        try {
            runOnMainSync(() -> {
                FrameLayout root = (FrameLayout) slot.getParent();
                android.widget.Button button = new android.widget.Button(slot.getContext());
                button.setText("QA touch");
                button.setOnClickListener(v -> clicks.incrementAndGet());
                button.setOnTouchListener((v, e) -> {
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) down.incrementAndGet();
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) up.incrementAndGet();
                    return false;
                });
                buttonRef.set(button);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(160, 80);
                lp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
                lp.leftMargin = 24;
                lp.topMargin = 24;
                root.addView(button, lp);
            });
            long until = android.os.SystemClock.elapsedRealtime() + 3000;
            while (bounds.get() == null && android.os.SystemClock.elapsedRealtime() < until) {
                runOnMainSync(() -> {
                    android.widget.Button button = buttonRef.get();
                    if (button == null || !button.isShown() || button.getDisplay() == null ||
                            button.getDisplay().getDisplayId() != displayId || button.getWidth() <= 0 ||
                            button.getHeight() <= 0) return;
                    int[] xy = new int[2];
                    android.graphics.Rect rect = new android.graphics.Rect();
                    button.getLocationOnScreen(xy);
                    if (button.getLocalVisibleRect(rect) && !rect.isEmpty()) {
                        rect.offset(xy[0], xy[1]);
                        bounds.set(rect);
                    }
                });
                if (bounds.get() == null) android.os.SystemClock.sleep(100);
            }
            android.graphics.Rect rect = bounds.get();
            if (rect == null) {
                result.putString("ownedTouchOutcome", "CONTROL_NOT_VISIBLE");
                return;
            }
            shellRead("input -d " + displayId + " tap " + rect.centerX() + " " + rect.centerY());
            long clickDeadline = android.os.SystemClock.elapsedRealtime() + 2000;
            while (clicks.get() == 0 && android.os.SystemClock.elapsedRealtime() < clickDeadline)
                android.os.SystemClock.sleep(100);
            result.putInt("ownedTouchDown", down.get());
            result.putInt("ownedTouchUp", up.get());
            result.putInt("ownedTouchClicks", clicks.get());
            result.putString("ownedTouchOutcome", down.get() == 1 && up.get() == 1 && clicks.get() == 1 ?
                    "CLICK_CONFIRMED" : "CLICK_NOT_CONFIRMED");
        } catch (Exception error) {
            result.putString("ownedTouchOutcome", "OBSERVATION_ERROR");
            result.putString("ownedTouchErrorType", error.getClass().getSimpleName());
        } finally {
            runOnMainSync(() -> {
                android.widget.Button button = buttonRef.get();
                if (button != null && button.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) button.getParent()).removeView(button);
            });
        }
    }
    // Observational only: Google decides the PendingIntent destination. No action is
    // intercepted, redirected, or synthesized; no text or account data is collected.
    private void observeSearchTouch(FrameLayout slot, int displayId, String pkg,
                                    java.util.concurrent.atomic.AtomicInteger touchEvents, Bundle result) {
        try {
            AtomicReference<android.graphics.Rect> target = new AtomicReference<>();
            runOnMainSync(() -> {
                java.util.ArrayList<android.graphics.Rect> matches = new java.util.ArrayList<>();
                collectSearchTargets(slot, pkg, matches);
                java.util.ArrayList<String> inventory = new java.util.ArrayList<>();
                collectProviderControls(slot, pkg, inventory);
                result.putInt("providerVisibleControlCount", inventory.size());
                for (int i = 0; i < Math.min(24, inventory.size()); i++)
                    result.putString("providerControl_" + i, inventory.get(i));
                result.putString("searchTargetResource", "googleapp_search_widget_ghost_text_search");
                result.putInt("searchActionCandidates", matches.size());
                if (matches.size() == 1) target.set(matches.get(0));
            });
            if (target.get() == null) {
                result.putString("searchTouchOutcome", "UNAVAILABLE_UNAMBIGUOUS_SEARCH_TARGET");
                return;
            }
            String beforeDump = shellRead("dumpsys activity activities");
            java.util.Set<Integer> before = resumedGoogleDisplays(beforeDump, pkg);
            java.util.Set<String> beforeComponents = resumedGoogleComponents(beforeDump, pkg);
            result.putString("searchBeforeResumedDisplayIds", before.toString());
            result.putInt("searchBeforeResumedComponentCount", beforeComponents.size());
            android.app.KeyguardManager keyguard = slot.getContext().getSystemService(android.app.KeyguardManager.class);
            if (keyguard != null) result.putBoolean("searchKeyguardLockedBefore", keyguard.isKeyguardLocked());
            android.graphics.Rect rect = target.get();
            int prior = touchEvents.get();
            shellRead("input -d " + displayId + " tap " + rect.centerX() + " " + rect.centerY());
            java.util.Set<Integer> newlyResumed = new java.util.TreeSet<>();
            java.util.Set<Integer> changedComponentDisplays = new java.util.TreeSet<>();
            java.util.Set<Integer> observedAfter = new java.util.TreeSet<>();
            int polls = 0;
            long until = android.os.SystemClock.elapsedRealtime() + 8000;
            while (android.os.SystemClock.elapsedRealtime() < until) {
                String dump = shellRead("dumpsys activity activities");
                java.util.Set<Integer> current = resumedGoogleDisplays(dump, pkg);
                observedAfter.addAll(current);
                newlyResumed.addAll(current);
                newlyResumed.removeAll(before);
                java.util.Set<String> components = resumedGoogleComponents(dump, pkg);
                components.removeAll(beforeComponents);
                for (String component : components)
                    changedComponentDisplays.add(Integer.parseInt(component.substring(0, component.indexOf(':'))));
                polls++;
                android.os.SystemClock.sleep(250);
            }
            result.putInt("searchObservationPolls", polls);
            result.putString("searchObservedAfterDisplayIds", observedAfter.toString());
            result.putString("searchChangedComponentDisplayIds", changedComponentDisplays.toString());
            if (keyguard != null) result.putBoolean("searchKeyguardLockedAfter", keyguard.isKeyguardLocked());
            int received = touchEvents.get() - prior;
            result.putInt("searchTouchEvents", received);
            result.putString("searchNewResumedDisplayIds", newlyResumed.toString());
            result.putString("searchTouchOutcome", received < 2 ? "TOUCH_NOT_CONFIRMED" :
                    newlyResumed.contains(displayId) && newlyResumed.size() == 1 ? "SECONDARY_ACTIVITY_OBSERVED" :
                    newlyResumed.contains(0) ? "PRIMARY_ACTIVITY_OBSERVED" : "TOUCH_RECEIVED_DESTINATION_UNCONFIRMED");
        } catch (Exception error) {
            result.putString("searchTouchOutcome", "OBSERVATION_ERROR");
            result.putString("searchTouchErrorType", error.getClass().getSimpleName());
        }
    }
    // Describe provider-owned UI structure only; never collect text or descriptions.
    private static void collectProviderControls(View view, String pkg, java.util.List<String> inventory) {
        if (!view.isShown()) return;
        if (view.getId() != View.NO_ID) {
            try {
                if (pkg.equals(view.getResources().getResourcePackageName(view.getId()))) {
                    String name = view.getResources().getResourceEntryName(view.getId());
                    CharSequence desc = view.getContentDescription();
                    inventory.add(name + "|clickable=" + view.isClickable() + "|enabled=" + view.isEnabled() +
                            "|hasDescription=" + (desc != null && desc.length() > 0) +
                            "|size=" + view.getWidth() + "x" + view.getHeight());
                }
            } catch (android.content.res.Resources.NotFoundException ignored) { }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectProviderControls(group.getChildAt(i), pkg, inventory);
        }
    }
    private static void collectSearchTargets(View view, String pkg, java.util.List<android.graphics.Rect> matches) {
        if (!view.isShown() || !view.isEnabled()) return;
        // Exact resource observed on the real Google Search provider in run 48109760479.
        // Do not guess coordinates, click unrelated controls or invoke private intents.
        if (view.isClickable() && view.getId() != View.NO_ID) {
            try {
                if (pkg.equals(view.getResources().getResourcePackageName(view.getId())) &&
                        "googleapp_search_widget_ghost_text_search".equals(
                                view.getResources().getResourceEntryName(view.getId()))) {
                    int[] xy = new int[2];
                    android.graphics.Rect visible = new android.graphics.Rect();
                    view.getLocationOnScreen(xy);
                    if (view.getLocalVisibleRect(visible) && !visible.isEmpty()) {
                        visible.offset(xy[0], xy[1]);
                        matches.add(visible);
                    }
                }
            } catch (android.content.res.Resources.NotFoundException ignored) { }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectSearchTargets(group.getChildAt(i), pkg, matches);
        }
    }
    private String shellRead(String command) throws java.io.IOException {
        try (android.os.ParcelFileDescriptor fd = getUiAutomation().executeShellCommand(command);
             java.io.InputStream stream = new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                     android.os.ParcelFileDescriptor.dup(fd.getFileDescriptor()))) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = stream.read(buffer)) != -1) bytes.write(buffer, 0, n);
            return bytes.toString(java.nio.charset.StandardCharsets.UTF_8.name());
        }
    }
    private static java.util.Set<Integer> resumedGoogleDisplays(String raw, String pkg) {
        java.util.Set<Integer> ids = new java.util.TreeSet<>();
        for (String component : resumedGoogleComponents(raw, pkg))
            ids.add(Integer.parseInt(component.substring(0, component.indexOf(':'))));
        return ids;
    }
    // Keep component identifiers only in memory; emit display IDs/counts, never raw dumps.
    private static java.util.Set<String> resumedGoogleComponents(String raw, String pkg) {
        java.util.Set<String> components = new java.util.TreeSet<>();
        java.util.regex.Pattern header = java.util.regex.Pattern.compile("^\\s*Display #(\\d+)\\b");
        java.util.regex.Pattern resumed = java.util.regex.Pattern.compile("\\b(?:topResumedActivity|mResumedActivity|ResumedActivity)\\s*[:=].*?(?<![\\w.])" +
                java.util.regex.Pattern.quote(pkg) + "/([\\w.$]+)");
        Integer display = null;
        for (String line : raw.split("\\n")) {
            java.util.regex.Matcher h = header.matcher(line);
            if (h.find()) display = Integer.parseInt(h.group(1));
            java.util.regex.Matcher r = resumed.matcher(line);
            if (display != null && r.find()) components.add(display + ":" + r.group(1));
        }
        return components;
    }
    private void verifyPanelOff(android.hardware.display.DisplayManager dm, android.view.Display secondary,
                                FrameLayout slot, int id, android.content.ComponentName provider,
                                android.media.ImageReader reader, int[] baseline, Bundle result) throws Exception {
        android.view.Display phone = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
        require(phone != null && phone.getState() == android.view.Display.STATE_ON,
                "Fresh emulator primary display must initially be ON");
        // Only called after disposable-emulator and fresh-state preconditions.
        // Do not grant extra permissions or disable secure lock.
        try {
            shellKey("KEYCODE_SLEEP");
            long deadline = android.os.SystemClock.elapsedRealtime() + 8000;
            while (phone.getState() != android.view.Display.STATE_OFF &&
                    android.os.SystemClock.elapsedRealtime() < deadline) android.os.SystemClock.sleep(100);
            result.putInt("primaryPanelStateAfterSleep", phone.getState());
            result.putInt("secondaryStateAfterSleep", secondary.getState());
            require(phone.getState() == android.view.Display.STATE_OFF, "Primary panel OFF not observed");
            require(secondary.getState() == android.view.Display.STATE_ON, "Secondary display not ON after sleep");
            // Discard queued frames from the previous panel-on observation.
            for (int i = 0; i < 4; i++) {
                try (android.media.Image queued = reader.acquireLatestImage()) {
                    if (queued == null) break;
                }
            }
            long start = android.os.SystemClock.elapsedRealtime();
            int observations = 0, changed = 0;
            for (int i = 0; i < 5; i++) {
                java.util.concurrent.atomic.AtomicBoolean retained = new java.util.concurrent.atomic.AtomicBoolean();
                runOnMainSync(() -> {
                    if (slot.getChildCount() != 1 || !(slot.getChildAt(0) instanceof android.appwidget.AppWidgetHostView)) return;
                    android.appwidget.AppWidgetHostView view = (android.appwidget.AppWidgetHostView) slot.getChildAt(0);
                    retained.set(view.isAttachedToWindow() && view.isShown() && view.getDisplay() != null &&
                            view.getDisplay().getDisplayId() == secondary.getDisplayId() && view.getAppWidgetId() == id &&
                            view.getAppWidgetInfo() != null && provider.equals(view.getAppWidgetInfo().provider) &&
                            hasProviderResource(view, provider.getPackageName()));
                    view.invalidate();
                });
                require(retained.get(), "Bound widget no longer retained on secondary display");
                require(phone.getState() == android.view.Display.STATE_OFF &&
                        secondary.getState() == android.view.Display.STATE_ON, "Panel/display state changed during observation");
                changed = Math.max(changed, changedSamples(baseline, sampleFrame(reader, 500)));
                observations++;
                android.os.SystemClock.sleep(1000);
            }
            require(phone.getState() == android.view.Display.STATE_OFF &&
                    secondary.getState() == android.view.Display.STATE_ON, "Panel/display state changed at final check");
            result.putInt("panelOffWidgetObservations", observations);
            result.putLong("panelOffObservationMs", android.os.SystemClock.elapsedRealtime() - start);
            result.putInt("panelOffChangedSamples", changed);
            require(changed >= 10, "No secondary visual evidence while primary panel OFF");
            result.putBoolean("boundWidgetRetainedWhilePanelOff", true);
        } finally {
            shellKey("KEYCODE_WAKEUP");
        }
    }
    private void shellKey(String key) throws java.io.IOException {
        try (android.os.ParcelFileDescriptor fd = getUiAutomation().executeShellCommand("input keyevent " + key);
             java.io.InputStream stream = new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                     android.os.ParcelFileDescriptor.dup(fd.getFileDescriptor()))) {
            byte[] buffer = new byte[256];
            while (stream.read(buffer) != -1) { /* Drain command output without retaining it. */ }
        }
    }
    private static int[] sampleFrame(android.media.ImageReader reader, long timeoutMs) {
        long until = android.os.SystemClock.elapsedRealtime() + timeoutMs;
        do {
            try (android.media.Image image = reader.acquireLatestImage()) {
                if (image != null) {
                    android.media.Image.Plane plane = image.getPlanes()[0];
                    java.nio.ByteBuffer pixels = plane.getBuffer();
                    int[] sample = new int[32 * 18];
                    int index = 0;
                    for (int y = 1; y <= 18; y++) for (int x = 1; x <= 32; x++) {
                        int offset = (y * image.getHeight() / 19) * plane.getRowStride()
                                + (x * image.getWidth() / 33) * plane.getPixelStride();
                        sample[index++] = ((pixels.get(offset) & 255) << 16)
                                | ((pixels.get(offset + 1) & 255) << 8) | (pixels.get(offset + 2) & 255);
                    }
                    return sample;
                }
            }
            android.os.SystemClock.sleep(30);
        } while (android.os.SystemClock.elapsedRealtime() < until);
        return null;
    }
    private static int changedSamples(int[] before, int[] after) {
        require(before != null, "No baseline compositor frame");
        if (after == null) return 0;
        int changed = 0;
        for (int i = 0; i < before.length; i++) if (before[i] != after[i]) changed++;
        return changed;
    }
    private static boolean hasProviderResource(View view, String packageName) {
        if (view.getId() != View.NO_ID) {
            try {
                if (packageName.equals(view.getResources().getResourcePackageName(view.getId()))) return true;
            } catch (android.content.res.Resources.NotFoundException ignored) { }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (hasProviderResource(group.getChildAt(i), packageName)) return true;
        }
        return false;
    }
    private static boolean contains(AppWidgetHost host, int id) {
        return Arrays.stream(host.getAppWidgetIds()).anyMatch(value -> value == id);
    }
    private static void require(boolean condition, String label) {
        if (!condition) throw new IllegalStateException(label);
    }
}
