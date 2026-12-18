package com.drivebridge.launcher.core;

/** Breakpoints use the measured launcher viewport after the host reserves its panels. */
public record DriveLayout(boolean stacked, boolean horizontalRail, int heroDp) {
    public static DriveLayout measure(int width, int height) {
        boolean stacked = width < 680 || height > width;
        boolean horizontal = width < 480 || (stacked && width < 680);
        int hero = Math.max(190, Math.min(stacked ? 300 : 420,
                Math.round(Math.max(0, height) * (stacked ? .29f : .52f))));
        return new DriveLayout(stacked, horizontal, hero);
    }
}
