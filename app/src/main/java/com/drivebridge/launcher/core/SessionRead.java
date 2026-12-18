package com.drivebridge.launcher.core;

/** UI-thread ownership for replaceable reads. Never reuse a ticket across restarts. */
public final class SessionRead {
    public static final class Ticket {
        private final int session;
        private Ticket(int session) { this.session = session; }
    }
    private Ticket active;

    public Ticket begin(int session) {
        return active = new Ticket(session);
    }

    public void invalidate() { active = null; }

    /** Consume even a hidden result, but never let an old reply consume a newer read. */
    public boolean complete(Ticket ticket, int session, boolean visible) {
        if (ticket == null || ticket != active) return false;
        active = null;
        return visible && ticket.session == session;
    }
}
