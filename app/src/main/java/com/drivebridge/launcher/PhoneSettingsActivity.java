package com.drivebridge.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;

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
    private final Handler main = new Handler(Looper.getMainLooper());
    private IconCache icons;
    private SettingsPanel panel;
    private List<AppEntry> apps = new ArrayList<>();
    private Consumer<Boolean> pendingLocation;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        icons = new IconCache(this);
        Prefs prefs = new Prefs(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        root.setFitsSystemWindows(true);
        TextView intro = Ui.text(this, getString(R.string.phone_intro), 15, false, R.color.text_muted);
        intro.setMaxLines(8);
        int pad = Ui.dp(this, 20);
        intro.setPadding(pad, pad, pad, 0);
        root.addView(intro);
        android.widget.Button widget = new android.widget.Button(this);
        widget.setText("Native Gemini widget");
        widget.setOnClickListener(v -> startActivity(new android.content.Intent(this,
                com.drivebridge.launcher.widgets.GeminiWidgetSetupActivity.class)));
        root.addView(widget);

        panel = new SettingsPanel(this, prefs, icons, () -> apps, new SettingsPanel.Hooks() {
            @Override public Runnable phoneScreen() { return null; }
            @Override public void weatherEnabled(Consumer<Boolean> granted) {
                if (Weather.hasPermission(PhoneSettingsActivity.this)) { granted.accept(true); return; }
                pendingLocation = granted;
                requestPermissions(new String[] { Manifest.permission.ACCESS_COARSE_LOCATION }, LOCATION_REQUEST);
            }
        });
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

    @Override protected void onDestroy() {
        background.shutdownNow();
        icons.shutdown();
        super.onDestroy();
    }
}
