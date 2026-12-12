package com.drivebridge.launcher.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.util.LruCache;
import android.widget.ImageView;

import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.core.BoundedIconWork;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Exercises the actual cache on Android with reproducible worker saturation. */
public final class IconQueueProbe extends Instrumentation {
    private final StringBuilder evidence = new StringBuilder();
    private IconCache icons;
    private BoundedIconWork worker;
    private LruCache<?, ?> cache;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            runOnMainSync(() -> icons = new IconCache(context));
            worker = (BoundedIconWork) field("loader");
            cache = (LruCache<?, ?>) field("cache");
            ComponentName launcher = new ComponentName(context.getPackageName(),
                    "com.drivebridge.launcher.LauncherActivity");
            ComponentName other = new ComponentName("android", "qa.MissingActivity");
            checkSaturation(context, launcher);
            checkInvalidation(context, launcher, other);
            checkShutdown(context, launcher);
            result.putString("stream", "\n" + evidence);
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            if (icons != null) runOnMainSync(icons::shutdown);
            result.putString("stream", "\n" + evidence + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void checkSaturation(Context context, ComponentName component) {
        CountDownLatch running = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch drained = new CountDownLatch(64);
        ImageView[] target = new ImageView[1];
        try {
            submitBlocker(running, release);
            submitBlocker(running, release);
            await(running);
            for (int i = 0; i < 64; i++) check(worker.submit(drained::countDown), "queue filled early");
            runOnMainSync(() -> {
                target[0] = new ImageView(context);
                for (int i = 0; i < 1000; i++) {
                    icons.into(target[0], new ComponentName(context.getPackageName(), "qa.Missing" + i));
                    check(target[0].getDrawable() != null, "rejected request lacks a placeholder");
                }
                icons.into(target[0], component);
                verified(target[0].getDrawable() != null && worker.pending() == 64 && cache.size() == 0,
                        "saturated_placeholders");
            });
        } finally {
            release.countDown();
        }
        await(drained);
        runOnMainSync(() -> {
            icons.into(target[0], component);
            // An accepted request clears the overload placeholder before loading its icon.
            check(target[0].getDrawable() == null, "rebinding did not submit a fresh request");
        });
        awaitIcon(target[0], component, "rejected_ticket_retries");
    }

    private void checkInvalidation(Context context, ComponentName component, ComponentName other) {
        ImageView[] views = new ImageView[3];
        runOnMainSync(() -> {
            for (int i = 0; i < views.length; i++) views[i] = new ImageView(context);
            icons.into(views[2], other);
        });
        awaitIcon(views[2], other, "unrelated_package_kept");

        CountDownLatch running = new CountDownLatch(2);
        CountDownLatch first = new CountDownLatch(1);
        CountDownLatch second = new CountDownLatch(1);
        CountDownLatch oldLoadReturned = new CountDownLatch(1);
        CountDownLatch holdAfterOld = new CountDownLatch(1);
        try {
            submitBlocker(running, first);
            submitBlocker(running, second);
            await(running);
            runOnMainSync(() -> {
                icons.invalidatePackage(component.getPackageName());
                check(!cached(component) && cached(other), "invalidation evicted the wrong cache entries");
                icons.into(views[0], component);
                submitBlocker(oldLoadReturned, holdAfterOld);
                icons.invalidatePackage(component.getPackageName());
                icons.into(views[1], component);
                icons.into(views[0], other);
            });
            first.countDown();
            await(oldLoadReturned);
            runOnMainSync(() -> {
                verified(views[1].getDrawable() == null && !cached(component),
                        "stale_package_completion_ignored");
                verified(views[0].getDrawable() != null && other.flattenToString().equals(views[0].getTag())
                        && cached(other), "rebound_view_kept");
            });
        } finally {
            first.countDown();
            second.countDown();
            holdAfterOld.countDown();
        }
        awaitIcon(views[1], component, "current_package_completion_delivered");
    }

    private void checkShutdown(Context context, ComponentName component) {
        CountDownLatch running = new CountDownLatch(2);
        CountDownLatch first = new CountDownLatch(1);
        CountDownLatch second = new CountDownLatch(1);
        CountDownLatch loadReturned = new CountDownLatch(1);
        ImageView[] target = new ImageView[1];
        try {
            submitBlocker(running, first);
            submitBlocker(running, second);
            await(running);
            runOnMainSync(() -> {
                icons.invalidatePackage(component.getPackageName());
                target[0] = new ImageView(context);
                icons.into(target[0], component);
                check(worker.submit(loadReturned::countDown), "shutdown marker was rejected");
                first.countDown();
                // The worker has posted its completion while this UI runnable is still active.
                await(loadReturned);
                icons.shutdown();
            });
            runOnMainSync(() -> verified(target[0].getDrawable() == null && cache.size() == 0,
                    "shutdown_ignores_completion"));
        } finally {
            first.countDown();
            second.countDown();
        }
    }

    private void submitBlocker(CountDownLatch entered, CountDownLatch release) {
        check(worker.submit(() -> {
            entered.countDown();
            try {
                release.await();
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }), "worker barrier was rejected");
    }

    private boolean cached(ComponentName component) {
        return cache.snapshot().containsKey(component.flattenToString());
    }

    private void awaitIcon(ImageView view, ComponentName component, String label) {
        long deadline = android.os.SystemClock.elapsedRealtime() + 10000;
        boolean[] ready = {false};
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            runOnMainSync(() -> ready[0] = view.getDrawable() != null && cached(component));
            if (ready[0]) break;
            android.os.SystemClock.sleep(25);
        }
        verified(ready[0], label);
    }

    private Object field(String name) throws ReflectiveOperationException {
        Field field = IconCache.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(icons);
    }

    private static void await(CountDownLatch latch) {
        try {
            check(latch.await(10, TimeUnit.SECONDS), "worker barrier timed out");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new AssertionError(stopped);
        }
    }

    private void verified(boolean passed, String label) {
        check(passed, label);
        evidence.append("VERIFIED ").append(label).append('\n');
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}
