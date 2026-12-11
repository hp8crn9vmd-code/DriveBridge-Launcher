package com.drivebridge.launcher.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** UI-thread-owned coalescing of pending icon requests without retaining obsolete views. */
public final class PendingIconLoads<T> {
    private final Map<String, WeakHashMap<T, Boolean>> loads = new HashMap<>();

    /** Returns true only when a new worker request is required for this key. */
    public boolean add(String key, T target) {
        var waiting = loads.get(key);
        boolean first = waiting == null;
        if (first) {
            waiting = new WeakHashMap<>();
            loads.put(key, waiting);
        }
        waiting.put(target, Boolean.TRUE);
        return first;
    }

    /** Remove the request and return a snapshot of targets still reachable. */
    public List<T> complete(String key) {
        var waiting = loads.remove(key);
        return waiting == null ? List.of() : new ArrayList<>(waiting.keySet());
    }

    public void clear() { loads.clear(); }
}
