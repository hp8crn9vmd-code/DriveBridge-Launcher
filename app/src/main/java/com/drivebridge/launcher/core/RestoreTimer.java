package com.drivebridge.launcher.core;

import java.util.function.Consumer;

/** One polling callback per restore attempt. All calls run on the owner thread. */
public final class RestoreTimer implements Runnable {
    public enum State { STOPPED, EXPIRED, ACTIVE }
    public static final long POLL_MS=400;
    private final int session;
    private final long startedAt;
    private Consumer<RestoreTimer> tick;

    public RestoreTimer(int session,long elapsedMillis,Consumer<RestoreTimer> tick) {
        this.session=session;
        this.startedAt=elapsedMillis;
        this.tick=tick;
    }

    public State state(boolean started,int currentSession,long elapsedMillis) {
        if(tick==null || !started || session!=currentSession)return State.STOPPED;
        return elapsedMillis-startedAt>=45_000L ? State.EXPIRED : State.ACTIVE;
    }

    public void cancel() { tick=null; }

    @Override public void run() {
        if(tick!=null)tick.accept(this);
    }
}
