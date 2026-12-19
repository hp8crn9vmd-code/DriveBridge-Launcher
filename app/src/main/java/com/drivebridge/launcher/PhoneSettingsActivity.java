package com.drivebridge.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;

import com.drivebridge.launcher.apps.CatalogMonitor;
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

    private CatalogMonitor catalogMonitor;
    private final ExecutorService updateWorker = Executors.newSingleThreadExecutor();
    private boolean updateStarted, verificationRunning, phoneResumed, committed;
    private int installSession=-1;
    private final com.drivebridge.launcher.core.InstallHandoff installHandoff=new com.drivebridge.launcher.core.InstallHandoff();
    private long commitDeadline;
    private boolean consentOpened;
    private volatile boolean destroyed;
    private final Runnable installPoll=this::refreshInstallState;
    private com.drivebridge.launcher.core.ReleaseVersion.Result discovered;
    private final Handler main = new Handler(Looper.getMainLooper());
    private IconCache icons;
    private SettingsPanel panel;
    private List<AppEntry> apps = new ArrayList<>();
    private Consumer<Boolean> pendingLocation;
    private com.drivebridge.launcher.settings.NativeWidgetFlow nativeWidgetFlow;

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (nativeWidgetFlow != null) nativeWidgetFlow.onActivityResult(requestCode, resultCode);
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(com.drivebridge.launcher.ui.EnglishUi.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        icons = new IconCache(this);
        Prefs prefs = new Prefs(this);
        Ui.setPalette(prefs.palette());
        Ui.applyWindow(getWindow());
        nativeWidgetFlow = new com.drivebridge.launcher.settings.NativeWidgetFlow(this, prefs, () -> { if (panel != null) panel.rebuild(); });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        root.setFitsSystemWindows(true);
        panel = new SettingsPanel(this, prefs, icons, () -> apps, new SettingsPanel.Hooks() {
            @Override public boolean appAvailable(AppEntry app) {
                return catalogMonitor.available(app.component.getPackageName());
            }
            @Override public Runnable phoneScreen() { return null; }
            @Override public void verifyUpdate() { verifyAvailableUpdate(); }
            @Override public void installUpdate() { installAvailableUpdate(); }
            @Override public com.drivebridge.launcher.settings.NativeWidgetFlow nativeWidgets() { return nativeWidgetFlow; }
            @Override public void weatherEnabled(Consumer<Boolean> granted) {
                if (Weather.hasPermission(PhoneSettingsActivity.this)) { granted.accept(true); return; }
                pendingLocation = granted;
                requestPermissions(new String[] { Manifest.permission.ACCESS_COARSE_LOCATION }, LOCATION_REQUEST);
            }
        }, true);
        root.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        catalogMonitor = new CatalogMonitor(this, icons, loaded -> {
            apps = loaded;
            panel.rebuild();
        }, (name, uninstalled) -> {}, () -> android.widget.Toast.makeText(this,
                R.string.apps_refresh_failed, android.widget.Toast.LENGTH_SHORT).show());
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
        catalogMonitor.start();
        if (!updateStarted) {
            updateStarted = true;
            updateWorker.execute(() -> {
                var result = com.drivebridge.launcher.settings.ReleaseCheck.fetch(BuildConfig.VERSION_NAME);
                main.post(() -> { if (!isDestroyed()) { discovered=result; panel.setUpdateResult(result); } });
            });
        }
    }

    private void verifyAvailableUpdate() {
        if (!phoneResumed || destroyed || installSession>=0 || verificationRunning || discovered==null ||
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

    @Override protected void onResume() {
        super.onResume();
        phoneResumed=true;
        refreshInstallState();
    }

    @Override protected void onPause() {
        phoneResumed=false;
        main.removeCallbacks(installPoll);
        super.onPause();
    }

    private void installAvailableUpdate() {
        if(!phoneResumed||verificationRunning||destroyed)return;
        if(installSession>=0){
            if(!committed){
                try{
                    com.drivebridge.launcher.settings.UpdateResultReceiver.track(installSession);
                    com.drivebridge.launcher.settings.UpdateInstaller.commit(this,installSession);
                    committed=true;
                    commitDeadline=android.os.SystemClock.elapsedRealtime()+30000;
                    refreshInstallState();
                }catch(Exception failed){
                    discardInstall();
                    panel.setInstallState(R.string.update_install_failed,R.string.update_install,true);
                }
            }else{
                Intent confirmation=com.drivebridge.launcher.settings.UpdateResultReceiver.takeConfirmation(installSession);
                if(confirmation!=null){
                    try{
                        startActivity(confirmation);
                        consentOpened=true;
                        panel.setInstallState(R.string.update_install_waiting,R.string.update_install,false);
                    }catch(RuntimeException failed){
                        discardInstall();
                        panel.setInstallState(R.string.update_install_failed,R.string.update_install,true);
                    }
                }
            }
            return;
        }
        if(discovered==null||discovered.status()!=com.drivebridge.launcher.core.ReleaseVersion.Status.AVAILABLE)return;
        if(!getPackageManager().canRequestPackageInstalls()){
            try{
                startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:"+getPackageName())));
                panel.setInstallState(R.string.update_install_permission,R.string.update_install,true);
            }catch(RuntimeException unavailable){panel.setInstallState(R.string.update_install_failed,R.string.update_install,true);}
            return;
        }
        verificationRunning=true;
        panel.setVerificationState(R.string.update_verifying,true);
        panel.setInstallState(R.string.update_install_preparing,R.string.update_install,false);
        String tag=discovered.version();
        updateWorker.execute(()->{
            var result=com.drivebridge.launcher.settings.UpdateInstaller.prepare(getApplicationContext(),tag);
            int staged=result.sessionId();
            if(staged>=0&&!installHandoff.offer(staged)){
                com.drivebridge.launcher.settings.UpdateInstaller.abandon(getApplicationContext(),staged);
                return;
            }
            main.post(()->{
                if(destroyed)return;
                verificationRunning=false;
                installSession=installHandoff.take();
                committed=false;
                panel.setVerificationState(0,false);
                panel.setInstallState(installSession>=0?R.string.update_install_ready:R.string.update_install_failed,
                        installSession>=0?R.string.update_install_continue:R.string.update_install,true);
            });
        });
    }

    private void refreshInstallState(){
        main.removeCallbacks(installPoll);
        if(!phoneResumed||installSession<0||!committed)return;
        int status=com.drivebridge.launcher.settings.UpdateResultReceiver.status(installSession);
        if(status==android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION){
            boolean available=com.drivebridge.launcher.settings.UpdateResultReceiver.hasConfirmation(installSession);
            if(available&&!consentOpened)panel.setInstallState(R.string.update_install_confirm,R.string.update_install_confirm_button,true);
            else panel.setInstallState(R.string.update_install_waiting,R.string.update_install,false);
            if(!available&&!consentOpened&&android.os.SystemClock.elapsedRealtime()>=commitDeadline){
                discardInstall();
                panel.setInstallState(R.string.update_install_failed,R.string.update_install,true);
                return;
            }
        }else if(status==Integer.MIN_VALUE){
            if(!consentOpened&&android.os.SystemClock.elapsedRealtime()>=commitDeadline){
                discardInstall();
                panel.setInstallState(R.string.update_install_failed,R.string.update_install,true);
                return;
            }
            panel.setInstallState(R.string.update_install_waiting,R.string.update_install,false);
        }else{
            discardInstall();
            panel.setInstallState(status==android.content.pm.PackageInstaller.STATUS_SUCCESS?
                    R.string.update_install_success:R.string.update_install_failed,R.string.update_install,true);
            return;
        }
        main.postDelayed(installPoll,500);
    }

    private void discardInstall(){
        int id=installSession;
        installSession=-1;committed=false;consentOpened=false;commitDeadline=0;
        main.removeCallbacks(installPoll);
        com.drivebridge.launcher.settings.UpdateResultReceiver.forget(id);
        com.drivebridge.launcher.settings.UpdateInstaller.abandon(this,id);
    }

    @Override protected void onStop() {
        catalogMonitor.stop();
        icons.foreground(false);
        super.onStop();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (icons != null) icons.trimMemory(level);
    }

    @Override protected void onDestroy() {
        destroyed=true;
        com.drivebridge.launcher.settings.UpdateInstaller.abandon(this,installHandoff.close());
        discardInstall();
        main.removeCallbacksAndMessages(null);
        pendingLocation = null;
        catalogMonitor.close();
        updateWorker.shutdownNow();
        icons.shutdown();
        super.onDestroy();
    }
}
