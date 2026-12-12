package com.drivebridge.launcher.core;

/**
 * DB-P11 automatic update check. Metadata only: the official stable release is looked up at most
 * once a day while the car screen starts, and a newer version is announced once per version.
 * Download, verification and installation stay user-started on the phone; nothing installs silently.
 */
public final class UpdateSchedule {
    public static final long INTERVAL_MS = 24L * 60 * 60 * 1000;

    private UpdateSchedule() {}

    /** A clock moved backwards also makes a check due, so a wrong clock cannot block checks forever. */
    public static boolean due(boolean enabled, long lastCheckMs, long nowMs) {
        if (!enabled) return false;
        return lastCheckMs <= 0 || nowMs < lastCheckMs || nowMs - lastCheckMs >= INTERVAL_MS;
    }

    /** Announce an available version once; a later version is announced again. */
    public static boolean announce(ReleaseVersion.Result result, String lastAnnounced) {
        return result != null && result.status() == ReleaseVersion.Status.AVAILABLE
                && result.version() != null && !result.version().equals(lastAnnounced);
    }
}
