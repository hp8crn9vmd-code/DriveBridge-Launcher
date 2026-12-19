package com.drivebridge.launcher.core;

import com.headswap.desk.component.api.ProfileContract;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One foreground player for the Board, widgets, side panel and voice. Only the Host chooses a session. */
public final class MediaPlayback<A> {
    public enum Surface { HIDDEN, NO_ACCESS, SHORTCUT, PLAYER }
    public enum Request { PREVIOUS, PLAY, PAUSE, TOGGLE, NEXT }
    public enum Notice { UNAVAILABLE, NO_TRACK, CHANGED, DECLINED, TIMEOUT }

    public record Track<A>(String title, String artist, boolean playing, A artwork) {
        // The SDK has no session identifier. A label change can invalidate a choice, never prove identity.
        boolean sameLabels(Track<?> other) {
            return other != null && title.equals(other.title()) && artist.equals(other.artist());
        }
    }
    public record Frame<A>(Surface surface, Track<A> track, boolean busy,
                           boolean previous, boolean toggle, boolean next) {
        public static <A> Frame<A> empty(Surface surface) {
            return new Frame<>(surface, null, false, false, false, false);
        }
        public boolean anyControl() { return previous || toggle || next; }
    }

    public interface Port<A> {
        void read(BooleanSupplier current, Consumer<Track<A>> reply);
        void command(int code, BooleanSupplier current, Consumer<Boolean> reply);
    }
    /** A single replaceable main-thread alarm. now() is monotonic and safe on the Host worker. */
    public interface Alarm {
        long now();
        void replace(long delayMs, Runnable action);
        void cancel();
    }

    private static final long READ_GAP = 800L, POLL = 1500L, FRESH = 500L;
    private static final long DISPATCH_AGE = 1000L, TIMEOUT = 2500L, REFUSAL = 15_000L;
    private final Port<A> port;
    private final Alarm alarm;
    private final Consumer<Frame<A>> render;
    private final Consumer<Notice> notice;
    private final long[] refusedUntil = new long[3];
    private Surface surface = Surface.HIDDEN;
    private Track<A> track;
    private Frame<A> lastFrame;
    private Request request;
    private BooleanSupplier owner;
    private boolean settling;
    private long observedAt, nextReadAt;
    // A worker reads this identity immediately before Binder. All state changes run on the UI thread.
    private volatile Call inFlight;
    private record Call(long deadline) {}

    public MediaPlayback(Port<A> port, Alarm alarm, Consumer<Frame<A>> render, Consumer<Notice> notice) {
        this.port = port;
        this.alarm = alarm;
        this.render = render;
        this.notice = notice;
    }

    /** A legacy dashboard can expose its music card even when no side column fits. */
    public static boolean reportMusic(boolean column, boolean homeCard, boolean target, boolean split) {
        return !split && (column || (homeCard && !target));
    }

    public static Surface surface(boolean foreground, boolean permission, boolean edge, boolean split,
                                  boolean visibleColumn, boolean visibleCard) {
        if (!foreground || split || !(visibleColumn || visibleCard)) return Surface.HIDDEN;
        if (!permission) return Surface.NO_ACCESS;
        // The current Host explicitly clears musicVisible when it applies an edge workspace.
        return edge ? Surface.SHORTCUT : Surface.PLAYER;
    }

    public void show(Surface next) {
        if (next == surface) return;
        alarm.cancel();
        // An older read may have reached the worker just before this surface was covered.
        if (inFlight != null) nextReadAt = Math.max(nextReadAt, alarm.now() + READ_GAP);
        inFlight = null;
        surface = next;
        clear();
        publish();
        if (next == Surface.PLAYER) readWhenReady();
    }

    private void clear() {
        track = null;
        finishRequest();
        settling = false;
        java.util.Arrays.fill(refusedUntil, 0L);
    }

    public boolean busy() { return request != null || settling; }

    private void finishRequest() {
        request = null;
        owner = null;
    }

    private void publish() {
        long now = alarm.now();
        var frame = new Frame<>(surface, track, busy(), track != null && now >= refusedUntil[0],
                track != null && now >= refusedUntil[1], track != null && now >= refusedUntil[2]);
        if (frame.equals(lastFrame)) return;
        lastFrame = frame;
        render.accept(frame);
    }

    public void tap(int code) {
        if (track == null) return;
        switch (code) {
            case ProfileContract.MEDIA_PREVIOUS -> request(Request.PREVIOUS);
            case ProfileContract.MEDIA_NEXT -> request(Request.NEXT);
            case ProfileContract.MEDIA_PLAY_PAUSE -> request(track.playing() ? Request.PAUSE : Request.PLAY);
            default -> { } // Never send unknown or unsupported operations.
        }
    }

    /** Never queue a second tap or replay a command after a timeout. */
    private void request(Request action) { request(action, () -> true, false); }

    /** Explicit voice commands share an active poll or request a fresh observation before any toggle. */
    public void voice(Request action, BooleanSupplier stillSelected) { request(action, stillSelected, true); }

    private void request(Request action, BooleanSupplier stillSelected, boolean requireRead) {
        if (surface != Surface.PLAYER) { notice.accept(Notice.UNAVAILABLE); return; }
        if (busy() || !stillSelected.getAsBoolean()) return;
        if (alarm.now() < refusedUntil[slot(action)]) { notice.accept(Notice.DECLINED); return; }
        owner = stillSelected;
        request = action == Request.TOGGLE && track != null
                ? (track.playing() ? Request.PAUSE : Request.PLAY) : action;
        publish();
        if (inFlight != null) return; // The pending poll is the preflight.
        if (!requireRead && track != null && alarm.now() - observedAt <= FRESH) dispatch();
        else readWhenReady();
    }

    private static int slot(Request action) {
        return switch (action) {
            case PREVIOUS -> 0;
            case PLAY, PAUSE, TOGGLE -> 1;
            case NEXT -> 2;
        };
    }

    private Call begin() {
        Call call = new Call(alarm.now() + TIMEOUT);
        inFlight = call;
        alarm.replace(TIMEOUT, () -> expire(call));
        return call;
    }

    private boolean current(Call call) {
        return inFlight == call && alarm.now() < call.deadline();
    }

    private boolean consume(Call call) {
        if (inFlight != call) return false;
        if (!current(call)) { expire(call); return false; }
        inFlight = null;
        alarm.cancel();
        return true;
    }

    private void expire(Call call) {
        if (inFlight != call) return;
        inFlight = null;
        boolean report = busy();
        clear();
        publish();
        if (report) notice.accept(Notice.TIMEOUT);
        poll();
    }

    private void readWhenReady() {
        if (surface != Surface.PLAYER || inFlight != null) return;
        long now = alarm.now();
        if (now < nextReadAt) {
            alarm.replace(nextReadAt - now, this::readWhenReady);
            return;
        }
        nextReadAt = now + READ_GAP;
        Call call = begin();
        port.read(() -> current(call), value -> {
            if (!consume(call)) return;
            observedAt = alarm.now();
            nextReadAt = observedAt + READ_GAP;
            boolean changed = track != null && value != null && (!track.sameLabels(value) || track.playing() != value.playing());
            if (changed) java.util.Arrays.fill(refusedUntil, 0L);
            track = value;
            settling = false;
            if (value == null || changed && request != null) {
                boolean waiting = request != null && owner.getAsBoolean();
                if (value == null) clear();
                else finishRequest();
                publish();
                if (waiting) notice.accept(value == null ? Notice.NO_TRACK : Notice.CHANGED);
                poll();
            } else if (request != null) dispatch();
            else { publish(); poll(); }
        });
    }

    private void poll() {
        if (surface == Surface.PLAYER) alarm.replace(POLL, this::readWhenReady);
    }

    private void dispatch() {
        Request action = request;
        // API v1 exposes a toggle only. An explicit play/pause must never invert an observed match.
        if (!owner.getAsBoolean() || (action == Request.PLAY && track.playing())
                || (action == Request.PAUSE && !track.playing())) {
            finishRequest();
            publish();
            poll();
            return;
        }
        int code = switch (action) {
            case PREVIOUS -> ProfileContract.MEDIA_PREVIOUS;
            case PLAY, PAUSE, TOGGLE -> ProfileContract.MEDIA_PLAY_PAUSE;
            case NEXT -> ProfileContract.MEDIA_NEXT;
        };
        Call call = begin();
        long freshUntil = observedAt + DISPATCH_AGE;
        port.command(code, () -> current(call) && alarm.now() <= freshUntil, accepted -> {
            if (!consume(call)) return;
            finishRequest();
            settling = true;
            if (!accepted) {
                // API v1 has no action bitmap. A refusal can be temporary, so suppress only this action.
                refusedUntil[slot(action)] = alarm.now() + REFUSAL;
                notice.accept(Notice.DECLINED);
            }
            publish(); // Acceptance alone cannot change the icon, title or artwork.
            alarm.replace(Math.max(300L, nextReadAt - alarm.now()), this::readWhenReady);
        });
    }
}
