package com.drivebridge.launcher.core;

/** A short reconnect may restore the user's last observed pair, never an unconfirmed request. */
public final class SplitResumePolicy {
    private SplitResumePolicy() {}
    public static final long MAX_AGE_MS = 5 * 60 * 1000L;
    public static boolean eligible(long observedAt, long now, int ratio, String firstPackage, String secondPackage) {
        return observedAt > 0 && now >= observedAt && now - observedAt <= MAX_AGE_MS &&
                ratio >= 250 && ratio <= 750 && firstPackage != null && secondPackage != null &&
                !firstPackage.isEmpty() && !secondPackage.isEmpty() && !firstPackage.equals(secondPackage);
    }
}
