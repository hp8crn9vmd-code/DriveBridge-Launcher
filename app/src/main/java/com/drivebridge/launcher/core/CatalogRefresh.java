package com.drivebridge.launcher.core;

import java.util.HashSet;
import java.util.Set;

/** Main-thread ownership of the visible catalog. Invalidate on the event, before debounce. */
public final class CatalogRefresh {
    private final SessionRead reads = new SessionRead();
    private final Set<String> changed = new HashSet<>();
    private int session;
    private boolean active;

    public void start() {
        reads.invalidate();
        session++;
        active = true;
    }

    public void stop() {
        active = false;
        reads.invalidate();
    }

    public void changed(String packageName) {
        changed.add(packageName);
        reads.invalidate();
    }

    public boolean active() { return active; }
    public boolean available(String packageName) { return active && !changed.contains(packageName); }
    public SessionRead.Ticket begin() { return active ? reads.begin(session) : null; }

    /** A failed read leaves changed packages blocked until a successful scan. */
    public boolean finish(SessionRead.Ticket ticket, boolean success) {
        if (!reads.complete(ticket, session, active)) return false;
        if (success) changed.clear();
        return true;
    }
}
