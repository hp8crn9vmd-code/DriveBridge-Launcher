package com.drivebridge.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;

import com.drivebridge.launcher.apps.AppCatalog;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.settings.Prefs;
import com.drivebridge.launcher.settings.Weather;
import com.drivebridge.launcher.ui.SettingsPanel;
import com.drivebridge.launcher.ui.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Phone-side settings. The same values drive the car screen through shared preferences. */
public final class PhoneSettingsActivity extends Activity {
    private static final int LOCATION_REQUEST = 7;

    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private final ExecutorService updateWorker = Executors.newSingleThreadExecutor();
    private boolean updateStarted, verificationRunning;
    private com.drivebridge.launcher.core.ReleaseVersion.Result discovered;
    private final Handler main = new Handler(Looper.getMainLooper());
    private IconCache icons;
    private SettingsPanel panel;
    private List<AppEntry> apps = new ArrayList<>();
    private Consumer<Boolean> pendingLocation;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(com.drivebridge.launcher.ui.EnglishUi.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        icons = new IconCache(this);
        Prefs prefs = new Prefs(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        root.setFitsSystemWindows(true);
        panel = new SettingsPanel(this, prefs, icons, () -> apps, new SettingsPanel.Hooks() {
            @Override public Runnable phoneScreen() { return null; }
            @Override public void verifyUpdate() { verifyAvailableUpdate(); }
            @Override public void weatherEnabled(Consumer<Boolean> granted) {
                if (Weather.hasPermission(PhoneSettingsActivity.this)) { granted.accept(true); return; }
                pendingLocation = granted;
                requestPermissions(new String[] { Manifest.permission.ACCESS_COARSE_LOCATION }, LOCATION_REQUEST);
            }
        }, true);
        root.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        background.execute(() -> {
            List<AppEntry> loaded = AppCatalog.load(this);
            main.post(() -> {
                if (isDestroyed()) return;
                apps = loaded;
                panel.rebuild();
            });
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != LOCATION_REQUEST || pendingLocation == null) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        Consumer<Boolean> callback = pendingLocation;
        pendingLocation = null;
        callback.accept(granted);
    }

    @Override protected void onStart() {
        super.onStart();
        icons.foreground(true);
        if (!updateStarted) {
            updateStarted = true;
            updateWorker.execute(() -> {
                var result = com.drivebridge.launcher.settings.ReleaseCheck.fetch(BuildConfig.VERSION_NAME);
                main.post(() -> { if (!isDestroyed()) { discovered=result; panel.setUpdateResult(result); } });
            });
        }
    }

    private void verifyAvailableUpdate() {
        if (verificationRunning || discovered==null ||
                discovered.status()!=com.drivebridge.launcher.core.ReleaseVersion.Status.AVAILABLE) return;
        verificationRunning=true;
        panel.setVerificationState(R.string.update_verifying,true);
        final String tag=discovered.version();
        updateWorker.execute(() -> {
            var result=com.drivebridge.launcher.settings.UpdateDownload.verifyLatest(getApplicationContext(),tag);
            main.post(() -> {
                if(isDestroyed())return;
                verificationRunning=false;
                int label=switch(result){
                    case VERIFIED->R.string.update_verified;
                    case NOT_CURRENT->R.string.update_changed;
                    case INVALID->R.string.update_invalid;
                    case UNAVAILABLE->R.string.update_verification_failed;
                };
                panel.setVerificationState(label,false);
            });
        });
    }

    @Override protected void onStop() {
        icons.foreground(false);
        super.onStop();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (icons != null) icons.trimMemory(level);
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        pendingLocation = null;
        background.shutdownNow();
        updateWorker.shutdownNow();
        icons.shutdown();
        super.onDestroy();
    }
}
