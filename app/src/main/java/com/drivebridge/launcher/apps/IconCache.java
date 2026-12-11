package com.drivebridge.launcher.apps;

import android.content.ComponentName;
import android.content.Context;
import android.content.ComponentCallbacks2;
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
    private static final int MAX_ENTRIES = 160;
    private final LruCache<String, Drawable.ConstantState> cache = new LruCache<>(MAX_ENTRIES);
    private final com.drivebridge.launcher.core.IconRetention retention = new com.drivebridge.launcher.core.IconRetention();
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
        Drawable.ConstantState cached = cache.get(key);
        if (cached != null) { view.setImageDrawable(cached.newDrawable(context.getResources()).mutate()); return; }
        view.setImageDrawable(null);
        if (!pending.add(key, view)) return;
        final long stamp = retention.generation();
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
                Drawable.ConstantState state = result.getConstantState();
                if (state != null && retention.canRetain(stamp)) cache.put(key, state);
                // Non-cloneable drawables must not share mutable bounds or callbacks.
                boolean used = false;
                for (ImageView target : waiting) {
                    if (!key.equals(target.getTag())) continue;
                    if (state != null) target.setImageDrawable(state.newDrawable(context.getResources()).mutate());
                    else if (!used) { target.setImageDrawable(result); used = true; }
                    else target.setImageDrawable(null);
                }
            });
        });
    }

    /** Discard cache ownership without touching drawables already attached to visible views. */
    public void trimMemory(int level) {
        if (closed) return;
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            retention.trim(false);
            cache.evictAll();
        } else if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            retention.trim(true);
            cache.trimToSize(MAX_ENTRIES / 4);
        }
    }

    public void foreground(boolean visible) {
        if (closed) return;
        retention.foreground(visible);
        if (!visible) cache.evictAll();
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
