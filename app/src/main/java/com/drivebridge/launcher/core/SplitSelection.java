package com.drivebridge.launcher.core;

import java.util.ArrayList;
import java.util.List;

/** A split request is transient until the same ordered pair is visible at the requested ratio. */
public record SplitSelection(String first, String second, int ratio, boolean rememberPair) {
    public enum Observation { MISMATCH, HIDDEN, VISIBLE }

    public Observation observe(boolean enabled, boolean visible, boolean target,
                               String observedFirst, String observedSecond, int observedRatio) {
        if (!enabled || !SavedPairs.valid(first, second, ratio) || observedRatio != ratio
                || !first.equals(observedFirst) || !second.equals(observedSecond)) {
            return Observation.MISMATCH;
        }
        return visible && target ? Observation.VISIBLE : Observation.HIDDEN;
    }

    public boolean owns(String firstKey, String secondKey) {
        return first != null && second != null && first.equals(firstKey) && second.equals(secondKey);
    }

    /** New choices cover 30/70 through 70/30. An existing custom or legacy value stays selectable. */
    public static List<Integer> choices(int current) {
        List<Integer> ratios = new ArrayList<>(List.of(300, 333, 400, 500, 600, 667, 700));
        if (current >= SavedPairs.MIN_RATIO && current <= SavedPairs.MAX_RATIO && !ratios.contains(current)) {
            ratios.add(current);
            ratios.sort(null);
        }
        return List.copyOf(ratios);
    }

    public static String label(int ratio) {
        if (ratio % 10 != 0) {
            return String.format(java.util.Locale.ROOT, "%.1f / %.1f", ratio / 10f, (1000 - ratio) / 10f);
        }
        int share = Math.round(ratio / 10f);
        return share + " / " + (100 - share);
    }
}
