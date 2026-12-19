package com.drivebridge.launcher.core;

/**
 * A visible dock can request the Host shade. It receives only availability and a bounded count.
 * Mutations run on the UI thread. The worker rechecks ticket identity and time before Binder.
 */
public final class NotificationAccess {
    public static final long INTERVAL = 1000L;
    private static final long LIFETIME = 2000L;
    private final PollGate polls = new PollGate();
    private volatile Read reading;
    private volatile Grant grant;
    private volatile Open opening;
    private int count;

    public record Read(PollGate.Ticket ticket, int session, long deadline) {}
    public static final class Grant {
        private final int session;
        private volatile long expires;
        private Grant(int session) { this.session = session; }
    }
    public record Open(Grant grant, long deadline) {}

    public static boolean eligible(boolean foreground, boolean supported, boolean dockVisible, boolean changing) {
        return foreground && supported && dockVisible && !changing;
    }

    public Read begin(int session, long now) {
        if (!available(session, now)) revoke();
        if (reading != null && (reading.session() != session || now >= reading.deadline())) {
            polls.invalidate();
            reading = null;
        }
        var ticket = polls.begin(session, now, INTERVAL);
        if (ticket == null) return null;
        return reading = new Read(ticket, session, now + LIFETIME);
    }

    public boolean current(Read read, long now) {
        return read != null && read == reading && now < read.deadline();
    }

    public boolean observe(Read read, int session, long now, boolean enabled, boolean connected, int reported) {
        if (read == null || read != reading || !polls.complete(read.ticket(), session)) return false;
        reading = null;
        if (now < read.deadline() - LIFETIME || now >= read.deadline() || !enabled || !connected || reported < 0) {
            revoke();
            return true;
        }
        if (!available(session, now)) {
            revoke();
            grant = new Grant(session);
        }
        grant.expires = now + LIFETIME;
        count = Math.min(999, reported);
        return true;
    }

    public boolean available(int session, long now) {
        Grant live = grant;
        return live != null && live.session == session && now < live.expires;
    }

    public int count(int session, long now) { return available(session, now) ? count : 0; }

    public Grant review(int session, long now) { return available(session, now) ? grant : null; }

    public Open confirm(Grant reviewed, int session, long now) {
        if (reviewed == null || reviewed != grant || !available(session, now)
                || (opening != null && now < opening.deadline())) return null;
        return opening = new Open(reviewed, now + LIFETIME);
    }

    public boolean current(Open open, long now) {
        return open != null && open == opening && open.grant() == grant
                && now < open.deadline() && now < open.grant().expires;
    }

    public boolean finish(Open open, long now) {
        if (!current(open, now)) return false;
        // The next user request needs a new observation and a fresh confirmation.
        revoke();
        return true;
    }

    private void revoke() {
        grant = null;
        opening = null;
        count = 0;
    }

    public void hide() {
        reading = null;
        polls.invalidate();
        revoke();
    }
}
