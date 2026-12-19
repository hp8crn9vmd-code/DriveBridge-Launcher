package com.drivebridge.launcher.host;

import android.content.ComponentName;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.drivebridge.launcher.core.PaneTransition;
import com.drivebridge.launcher.core.PaneTransition.Stage;
import com.drivebridge.launcher.core.PaneTransition.Ticket;
import com.headswap.desk.component.api.ProfileContract;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Bridges one pane transaction to the existing authenticated Host session. Main thread only. */
public final class PaneRunner {
    public interface Layout { void request(boolean split, Consumer<Boolean> done); }

    private final Handler timer = new Handler(Looper.getMainLooper());
    private final PaneTransition change;
    private final HostLink host;
    private final Layout layout;
    private final BooleanSupplier live;
    private final Consumer<Stage> finish;
    private boolean layoutSent;

    public PaneRunner(PaneTransition change, HostLink host, Layout layout,
                      BooleanSupplier live, Consumer<Stage> finish) {
        this.change = change;
        this.host = host;
        this.layout = layout;
        this.live = live;
        this.finish = finish;
    }

    public void start() { schedule(change.ticket()); }

    /** A cancelled preflight can leave the covered apps untouched. */
    public boolean checkingSource() {
        return !layoutSent && change.action() != PaneTransition.Action.OPEN;
    }

    public void cancel() {
        timer.removeCallbacksAndMessages(null);
        change.cancel();
    }

    private void complete(Stage result) {
        cancel();
        finish.accept(result);
    }

    private void schedule(Ticket ticket) {
        if (!change.owns(ticket)) return;
        timer.removeCallbacksAndMessages(null);
        if (!live.getAsBoolean()) {
            complete(checkingSource() ? Stage.UNVERIFIED : Stage.FAILED);
            return;
        }
        switch (ticket.stage()) {
            case PAIR_REQUESTED, SINGLE, KEEP_SOURCE, UNVERIFIED, FAILED -> complete(ticket.stage());
            default -> {
                timer.postDelayed(() -> schedule(change.expire(ticket, SystemClock.elapsedRealtime())),
                        Math.max(0L, ticket.deadlineMs() - SystemClock.elapsedRealtime()));
                timer.postDelayed(() -> dispatch(ticket), ticket.delayMs());
            }
        }
    }

    private void dispatch(Ticket ticket) {
        if (!change.owns(ticket)) return;
        if (!live.getAsBoolean()) {
            complete(checkingSource() ? Stage.UNVERIFIED : Stage.FAILED);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now >= ticket.deadlineMs()) { schedule(change.expire(ticket, now)); return; }
        Consumer<Boolean> done = ok -> schedule(change.acknowledged(ticket, ok, SystemClock.elapsedRealtime()));
        BooleanSupplier allowed = () -> change.dispatchable(ticket, SystemClock.elapsedRealtime());
        switch (ticket.stage()) {
            case CHECK_SOURCE, CHECK_RELEASE, CHECK_LAYOUT, CHECK_FIRST, CHECK_EXPAND ->
                host.splitStatus(state -> schedule(change.observed(ticket, read(state), SystemClock.elapsedRealtime())));
            case RELEASE, EXPAND, LAYOUT -> {
                layoutSent = true;
                layout.request(ticket.stage() == Stage.LAYOUT, done);
            }
            case LAUNCH_FIRST -> host.launchInPane(ProfileContract.PANE_FIRST,
                    ComponentName.unflattenFromString(change.goal().first()), allowed, done);
            case LAUNCH_SECOND -> host.launchInPane(ProfileContract.PANE_SECOND,
                    ComponentName.unflattenFromString(change.goal().second()), allowed, done);
            default -> throw new IllegalStateException("Terminal pane command");
        }
    }

    private static PaneTransition.Status read(Bundle state) {
        if (state == null || !state.containsKey(ProfileContract.SPLIT_ENABLED)
                || !state.containsKey(ProfileContract.SPLIT_VISIBLE)) return null;
        return new PaneTransition.Status(state.getBoolean(ProfileContract.SPLIT_ENABLED, true),
                state.getBoolean(ProfileContract.SPLIT_VISIBLE), state.getString(ProfileContract.SPLIT_FIRST),
                state.getString(ProfileContract.SPLIT_SECOND), state.getInt(ProfileContract.SPLIT_RATIO, -1));
    }
}
