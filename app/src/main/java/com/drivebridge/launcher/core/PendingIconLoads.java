package com.drivebridge.launcher.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** UI-thread-owned coalescing of icon requests with identity-checked completions. */
public final class PendingIconLoads<T> {
    /** Unique identity, never reused after invalidation. */
    public static final class Ticket {
        private Ticket() {}
    }

    private static final class Load<T> {
        final Ticket ticket = new Ticket();
        final WeakHashMap<T, Boolean> targets = new WeakHashMap<>();
    }

    private final Map<String, Load<T>> loads = new HashMap<>();

    /** Returns a new ticket for worker submission, or null when joining an existing request. */
    public Ticket add(String key, T target) {
        var load = loads.get(key);
        boolean first = load == null;
        if (first) {
            load = new Load<>();
            loads.put(key, load);
        }
        load.targets.put(target, Boolean.TRUE);
        return first ? load.ticket : null;
    }

    /** Null means obsolete; an empty list means a valid request with no reachable targets. */
    public List<T> complete(String key, Ticket ticket) {
        var load = loads.get(key);
        if (load == null || load.ticket != ticket) return null;
        loads.remove(key);
        return new ArrayList<>(load.targets.keySet());
    }

    /** Invalidate one package, not similarly prefixed package names. */
    public void invalidatePackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) return;
        String prefix = packageName + "/";
        loads.keySet().removeIf(key -> key.startsWith(prefix));
    }

    public void clear() { loads.clear(); }
}
