package com.drivebridge.launcher.widgets;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Renders only the actual user-bound Google RemoteViews; never reimplements Gemini. */
public final class GeminiWidgetHost {
    static final int HOST_ID = 7319;
    static final String ACTIVE = "active_widget";
    static final String ACTIVE_PROVIDER = "active_provider";
    static final String PENDING = "pending_widget";
    static final String PROVIDER = "pending_provider";
    static final String STAGE = "pending_stage";
    static final int NONE = AppWidgetManager.INVALID_APPWIDGET_ID;
    public static SharedPreferences bindingPreferences(Context c) {
        return c.getSharedPreferences("native_gemini_widget", Context.MODE_PRIVATE);
    }
    static SharedPreferences state(Context c) { return bindingPreferences(c); }
    static boolean supported(AppWidgetProviderInfo info) {
        return info != null && info.provider != null && NativeWidgetBindingPolicy.googlePackage(info.provider.getPackageName());
    }
    private final Activity activity;
    private final FrameLayout slot;
    private static final class LocalHost extends AppWidgetHost {
        LocalHost(Context context) { super(context, HOST_ID); }
        void releaseViews() { clearViews(); }
    }
    private final LocalHost host;
    private final AppWidgetManager manager;
    private int displayed = NONE;
    private String displayedProvider;
    private boolean listening;
    private AppWidgetHostView activeView;
    private int lastWidth, lastHeight;
    private final View.OnLayoutChangeListener resize = (v, l, t, r, b, ol, ot, or, ob) -> updateSize();
    public GeminiWidgetHost(Activity activity, FrameLayout slot) {
        this.activity = activity; this.slot = slot;
        host = new LocalHost(activity);
        manager = AppWidgetManager.getInstance(activity);
    }
    public void show() {
        int id = state(activity).getInt(ACTIVE, NONE);
        if (id == NONE) { stop(); return; }
        try {
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
            String expected = state(activity).getString(ACTIVE_PROVIDER, null);
            if (!supported(info) || !NativeWidgetBindingPolicy.sameBinding(id, id,
                    info.provider.flattenToString(), expected)) { stop(); unavailable(); return; }
            if (listening && displayed == id && expected.equals(displayedProvider)) {
                updateSize();
                return;
            }
            stop();
            AppWidgetHostView view = host.createView(activity, id, info);
            view.setAppWidget(id, info);
            slot.addView(view, new FrameLayout.LayoutParams(-1, -1));
            slot.setVisibility(View.VISIBLE);
            displayed = id;
            displayedProvider = expected;
            activeView = view;
            // Mark the listening attempt before the Binder call so partial failure is
            // also cleaned up by stop().
            listening = true;
            host.startListening();
            slot.addOnLayoutChangeListener(resize);
            slot.post(this::updateSize);
        } catch (RuntimeException error) { stop(); unavailable(); }
    }
    private void updateSize() {
        AppWidgetHostView view = activeView;
        if (!listening || view == null) return;
        float density = activity.getResources().getDisplayMetrics().density;
        int width = Math.round(slot.getWidth() / density);
        int height = Math.round(slot.getHeight() / density);
        if (width <= 0 || height <= 0 || (width == lastWidth && height == lastHeight)) return;
        try {
            view.updateAppWidgetSize(null, width, height, width, height);
            // Cache only an update accepted without an exception. A later layout/show
            // can retry the same dimensions if the provider service was unavailable.
            lastWidth = width; lastHeight = height;
        } catch (RuntimeException ignored) { /* Keep the actual provider view. */ }
    }
    private void unavailable() {
        TextView message = new TextView(activity);
        message.setText("Native widget unavailable. Review widget setup on the phone.");
        slot.addView(message);
        slot.setVisibility(View.VISIBLE);
    }
    public void stop() {
        if (listening) {
            try { host.stopListening(); } catch (RuntimeException ignored) { }
        }
        listening = false;
        activeView = null;
        lastWidth = lastHeight = 0;
        slot.removeOnLayoutChangeListener(resize);
        displayed = NONE;
        displayedProvider = null;
        host.releaseViews();
        slot.removeAllViews();
        slot.setVisibility(View.GONE);
    }
}
