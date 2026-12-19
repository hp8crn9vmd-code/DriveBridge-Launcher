package com.drivebridge.launcher.core;

/**
 * DB-P11 reduced motion. Only direct interaction feedback and finite page transitions are used.
 * It is removed when the user keeps "Reduce motion" on (the default), when Android's
 * "Remove animations" is on, or when a verified source reports the vehicle moving.
 * Unknown driving state is not treated as parked: it follows the user's setting,
 * which defaults to reduced.
 */
public final class MotionPolicy {
    /** Default for the "Reduce motion" setting: on, because the driving state is unknown. */
    public static final boolean DEFAULT_REDUCED = true;

    private MotionPolicy() {}

    public static boolean reduced(boolean setting, boolean systemAnimationsEnabled, EditingContext.DrivingState state) {
        if (!systemAnimationsEnabled) return true;
        if (state == EditingContext.DrivingState.MOVING) return true;
        return setting;
    }
}
