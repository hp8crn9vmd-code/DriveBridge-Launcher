package com.drivebridge.launcher.apps;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import com.drivebridge.launcher.core.PendingIconLoads;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads activity icons off the main thread and keeps recent ones in memory. */
public final class IconCache {
    private final Context context;
    private final LruCache<String, Drawable> cache = new LruCache<>(160);
    private final ExecutorService loader = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PendingIconLoads<ImageView> pending = new PendingIconLoads<>();
    private boolean closed;

    public IconCache(Context context) { this.context = context.getApplicationContext(); }

    /** Called on the UI thread; one worker request serves all current views of a component. */
    public void into(ImageView view, ComponentName component) {
        if (closed) return;
        String key = component.flattenToString();
        view.setTag(key);
        Drawable cached = cache.get(key);
        if (cached != null) { view.setImageDrawable(copy(cached)); return; }
        view.setImageDrawable(null);
        if (!pending.add(key, view)) return;
        loader.execute(() -> {
            Drawable icon = null;
            try {
                icon = context.getPackageManager().getActivityIcon(component);
            } catch (PackageManager.NameNotFoundException | RuntimeException gone) {
                try {
                    icon = context.getPackageManager().getDefaultActivityIcon();
                } catch (RuntimeException unavailable) {
                    // Leave the icon empty and allow a later request to retry.
                }
            }
            Drawable result = icon;
            main.post(() -> {
                if (closed) return;
                var waiting = pending.complete(key);
                if (result == null) return;
                cache.put(key, result);
                for (ImageView target : waiting) {
                    if (key.equals(target.getTag())) target.setImageDrawable(copy(result));
                }
            });
        });
    }

    /** A drawable instance may only have one set of bounds, so each view gets its own copy. */
    private static Drawable copy(Drawable drawable) {
        Drawable.ConstantState state = drawable.getConstantState();
        return state == null ? drawable : state.newDrawable().mutate();
    }

    /** Called on the UI thread. Late worker completions cannot update destroyed views. */
    public void shutdown() {
        if (closed) return;
        closed = true;
        pending.clear();
        cache.evictAll();
        loader.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }
}
