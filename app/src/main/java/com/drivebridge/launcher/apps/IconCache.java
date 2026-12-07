package com.drivebridge.launcher.apps;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads activity icons off the main thread and keeps recent ones in memory. */
public final class IconCache {
    private final Context context;
    private final LruCache<String, Drawable> cache = new LruCache<>(160);
    private final ExecutorService loader = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());

    public IconCache(Context context) { this.context = context.getApplicationContext(); }

    public void into(ImageView view, ComponentName component) {
        String key = component.flattenToString();
        view.setTag(key);
        Drawable cached = cache.get(key);
        if (cached != null) { view.setImageDrawable(copy(cached)); return; }
        view.setImageDrawable(null);
        loader.execute(() -> {
            Drawable icon;
            try {
                icon = context.getPackageManager().getActivityIcon(component);
            } catch (PackageManager.NameNotFoundException | RuntimeException gone) {
                icon = context.getPackageManager().getDefaultActivityIcon();
            }
            Drawable result = icon;
            cache.put(key, result);
            main.post(() -> { if (key.equals(view.getTag())) view.setImageDrawable(copy(result)); });
        });
    }

    /** A drawable instance may only have one set of bounds, so each view gets its own copy. */
    private static Drawable copy(Drawable drawable) {
        Drawable.ConstantState state = drawable.getConstantState();
        return state == null ? drawable : state.newDrawable().mutate();
    }

    public void shutdown() { loader.shutdownNow(); }
}
