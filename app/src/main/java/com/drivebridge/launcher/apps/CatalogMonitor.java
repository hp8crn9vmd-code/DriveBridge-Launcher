package com.drivebridge.launcher.apps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import com.drivebridge.launcher.core.CatalogLabelCache;
import com.drivebridge.launcher.core.CatalogRefresh;
import com.drivebridge.launcher.core.LatestCatalogWork;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** One monitor per activity. Keep cache invalidation live while stopped, scan only while started. */
public final class CatalogMonitor {
    private final Context context;
    private final IconCache icons;
    private final Consumer<List<AppEntry>> publish;
    private final BiConsumer<String, Boolean> packageChange;
    private final Runnable failed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LatestCatalogWork work = new LatestCatalogWork();
    private final CatalogLabelCache labels = new CatalogLabelCache(256, 120_000L);
    private final CatalogRefresh refresh = new CatalogRefresh();
    private final Runnable scan = () -> submit(true);
    private final Runnable retry = () -> submit(false);

    public CatalogMonitor(Context owner, IconCache icons, Consumer<List<AppEntry>> publish,
                          BiConsumer<String, Boolean> packageChange, Runnable failed) {
        this.context = owner;
        this.icons = icons;
        this.publish = publish;
        this.packageChange = packageChange;
        this.failed = failed;
        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_REPLACED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addDataScheme("package");
        owner.registerReceiver(changes, packages, Context.RECEIVER_NOT_EXPORTED);
    }

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context owner, Intent intent) {
            String name = intent.getData() == null ? null : intent.getData().getSchemeSpecificPart();
            if (name == null || name.isEmpty()) return;
            refresh.changed(name);
            cancelQueued();
            labels.clear();
            icons.invalidatePackage(name);
            boolean removed = Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction());
            boolean replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false);
            packageChange.accept(name, removed && !replacing);
            // Prefer the following ADDED/REPLACED scan. Recover even if it never arrives.
            if (refresh.active()) main.postDelayed(scan, removed && replacing ? 1200L : 180L);
        }
    };

    public void start() {
        cancelQueued();
        refresh.start();
        submit(true);
    }

    public boolean available(String packageName) { return refresh.available(packageName); }

    private void submit(boolean allowRetry) {
        var ticket = refresh.begin();
        if (ticket == null) return;
        work.submit(() -> {
            List<AppEntry> apps;
            try {
                apps = AppCatalog.load(context, labels);
            } catch (RuntimeException unavailable) {
                // Keep the last good catalog on a package manager or resource failure.
                main.post(() -> {
                    if (!refresh.finish(ticket, false)) return;
                    if (allowRetry) main.postDelayed(retry, 800L);
                    else failed.run();
                });
                return;
            }
            main.post(() -> {
                if (refresh.finish(ticket, true)) publish.accept(apps);
            });
        });
    }

    private void cancelQueued() {
        main.removeCallbacks(scan);
        main.removeCallbacks(retry);
        work.discardPending();
    }

    public void stop() {
        refresh.stop();
        cancelQueued();
    }

    public void close() {
        stop();
        context.unregisterReceiver(changes);
        work.close();
        labels.clear();
        main.removeCallbacksAndMessages(null);
    }
}
