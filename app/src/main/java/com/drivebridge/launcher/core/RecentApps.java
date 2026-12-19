package com.drivebridge.launcher.core;

import java.util.ArrayList;
import java.util.List;

/** Recent accepted requests in this connection only. No intent, query, label or timestamp. */
public final class RecentApps {
    private static final int LIMIT = 5;
    private final List<String> keys = new ArrayList<>();

    public void record(String component) {
        if (!Favorites.isComponent(component)) return;
        keys.remove(component);
        keys.add(0, component);
        if (keys.size() > LIMIT) keys.remove(LIMIT);
    }

    public void uninstall(String packageName) {
        keys.removeIf(key -> key.startsWith(packageName + "/"));
    }

    public void clear() { keys.clear(); }
    public List<String> keys() { return List.copyOf(keys); }
}
