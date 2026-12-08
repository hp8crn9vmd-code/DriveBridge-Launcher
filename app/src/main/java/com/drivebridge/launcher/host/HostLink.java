package com.drivebridge.launcher.host;

import android.content.ComponentName;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.headswap.desk.component.api.ProfileContract;
import com.headswap.desk.component.api.ProfileNowPlaying;
import com.headswap.desk.component.api.ProfileSession;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Owns the temporary HeadSwap Desktop session. Every Binder call runs on one worker thread
 * in order; results are delivered on the main thread only while the same generation is live,
 * so answers from a previous USB session or a stopped Activity are dropped.
 */
public final class HostLink {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile ProfileSession session;
    private volatile int generation;
    private android.os.IBinder.DeathRecipient endpointDeath;
    private Runnable endpointLost;

    /** Set and attach on the main thread. Notification never outlives the attached endpoint. */
    public void setEndpointLostListener(Runnable listener) { endpointLost = listener; }

    /** Replaces the session (null on standalone launch) and invalidates pending results. */
    public int attach(ProfileSession next) {
        detachDeathWatch();
        session = next;
        int attached = ++generation;
        if (next != null) {
            android.os.IBinder.DeathRecipient recipient = () -> main.post(() -> {
                if (session != next || next.isEndpointAlive()) return;
                Runnable listener = endpointLost;
                if (listener != null) listener.run();
            });
            endpointDeath = recipient;
            if (!next.watchEndpointDeath(recipient) && !next.isEndpointAlive()) recipient.binderDied();
        }
        return attached;
    }

    /** Invalidates pending results without dropping the session, e.g. on onStop. */
    public int invalidate() { return ++generation; }

    public int generation() { return generation; }
    public boolean connected() { ProfileSession s = session; return s != null && s.isEndpointAlive(); }

    private void detachDeathWatch() {
        ProfileSession previous = session;
        if (previous != null && endpointDeath != null) previous.unwatchEndpointDeath(endpointDeath);
        endpointDeath = null;
    }

    public boolean canLaunch() { ProfileSession s = session; return s != null && s.canLaunchApps(); }
    public boolean canChrome() { ProfileSession s = session; return s != null && s.canUseProfileChrome(); }
    public boolean canSplit() { ProfileSession s = session; return s != null && s.canReadSplitStatus(); }
    public boolean canEdgeWorkspace() { ProfileSession s = session; return s != null && s.canUseEdgeWorkspace(); }

    public void requestWorkspace(int edge, int thickness, boolean visible, boolean split, int ratio, long revision, Consumer<Boolean> done) {
        call(s -> s.requestWorkspace(edge, thickness, visible, split, ratio, revision), false, done);
    }

    public boolean canCatalogWorkspace() {
        ProfileSession s = session;
        return s != null && s.canUseCatalogWorkspace();
    }

    public void requestCatalogWorkspace(int edge, int thickness, int ratio, boolean leading,
                                        long revision, Consumer<Boolean> done) {
        call(s -> s.requestCatalogWorkspace(edge, thickness, ratio, leading, revision), false, done);
    }

    public void workspaceStatus(Consumer<Bundle> done) { call(ProfileSession::getWorkspaceStatus, null, done); }

    public boolean canMedia() { ProfileSession s = session; return s != null && s.canUseMedia(); }
    public boolean canNotifications() {
        ProfileSession s = session; return s != null && s.supports(ProfileContract.CAP_NOTIFICATIONS);
    }

    public void setLayout(boolean music, boolean right, boolean target, int dockPx, Consumer<Boolean> done) {
        call(s -> s.setDashboardLayout(music, right, target, dockPx), false, done);
    }

    public void launch(ComponentName component, Consumer<Boolean> done) {
        call(s -> s.requestLaunch(component), false, done);
    }

    public void setSplitLayout(boolean enabled, int dividerPermille, int dockPx, Consumer<Boolean> done) {
        call(s -> s.setSplitLayout(enabled, dividerPermille, dockPx), false, done);
    }

    public void splitStatus(Consumer<Bundle> done) { call(ProfileSession::getSplitStatus, null, done); }

    public void launchInPane(int pane, ComponentName component, Consumer<Boolean> done) {
        call(s -> component != null && s.requestLaunchInPane(pane, component.getPackageName(), component.getClassName()), false, done);
    }

    public void back(Consumer<Boolean> done) { call(s -> s.sendDashboardAction(ProfileContract.DASH_BACK), false, done); }
    public void phoneScreen(Consumer<Boolean> done) { call(s -> s.sendDashboardAction(ProfileContract.DASH_PHONE_TOGGLE), false, done); }
    public void media(int command, Consumer<Boolean> done) { call(s -> s.sendMediaCommand(command), false, done); }
    public void nowPlaying(Consumer<ProfileNowPlaying> done) { call(ProfileSession::getNowPlaying, null, done); }
    public void notificationStatus(boolean visible, Consumer<Bundle> done) {
        call(s -> s.getNotificationStatus(visible), null, done);
    }
    public void openNotifications(Consumer<Boolean> done) { call(ProfileSession::openNotifications, false, done); }

    private interface Call<T> { T run(ProfileSession session); }

    private <T> void call(Call<T> call, T fallback, Consumer<T> done) {
        final ProfileSession current = session;
        final int run = generation;
        if (current == null) {
            if (done != null) main.post(() -> { if (run == generation) done.accept(fallback); });
            return;
        }
        worker.execute(() -> {
            if (run != generation) return;
            T result;
            try { result = call.run(current); } catch (RuntimeException failed) { result = fallback; }
            final T value = result;
            if (done != null) main.post(() -> { if (run == generation && current == session) done.accept(value); });
        });
    }

    /** Tells the host the native notification entry is hidden. Sent even after invalidate(). */
    public void hideNotificationEntry() {
        final ProfileSession current = session;
        if (current == null || !current.supports(ProfileContract.CAP_NOTIFICATIONS)) return;
        worker.execute(() -> { try { current.getNotificationStatus(false); } catch (RuntimeException ignored) { } });
    }

    public void close() {
        generation++;
        detachDeathWatch();
        endpointLost = null;
        session = null;
        worker.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }
}
