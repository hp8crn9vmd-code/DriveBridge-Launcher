package com.drivebridge.launcher.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Distinguish duplicate display labels without changing the name used for voice or ranking. */
public final class AppLabels {
    private AppLabels() {}

    public static <T> Map<String, String> qualifiers(List<T> items, Function<T, String> key,
                                                  Function<T, String> label) {
        Map<String, Integer> totals = new HashMap<>();
        Map<String, Integer> byPackage = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        for (T item : items) {
            String component = key.apply(item);
            String name = AppSearch.normalize(label.apply(item));
            if (names.putIfAbsent(component, name) != null) continue;
            String pkg = component.substring(0, component.indexOf('/'));
            totals.merge(name, 1, Integer::sum);
            byPackage.merge(name + "\n" + pkg, 1, Integer::sum);
        }
        Map<String, String> result = new HashMap<>();
        names.forEach((component, name) -> {
            if (totals.get(name) < 2) return;
            String pkg = component.substring(0, component.indexOf('/'));
            result.put(component, byPackage.get(name + "\n" + pkg) > 1 ? component : pkg);
        });
        return result;
    }
}
