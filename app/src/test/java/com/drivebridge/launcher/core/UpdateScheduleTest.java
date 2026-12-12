package com.drivebridge.launcher.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class UpdateScheduleTest {
    private static final long DAY = UpdateSchedule.INTERVAL_MS;

    @Test public void dueOncePerDayWhenEnabled() {
        assertTrue(UpdateSchedule.due(true, 0, 1_000));
        assertFalse(UpdateSchedule.due(true, 10 * DAY, 10 * DAY + DAY - 1));
        assertTrue(UpdateSchedule.due(true, 10 * DAY, 11 * DAY));
        assertFalse(UpdateSchedule.due(false, 0, 1_000));
        assertFalse(UpdateSchedule.due(false, 10 * DAY, 20 * DAY));
    }

    @Test public void clockMovedBackMakesACheckDue() {
        assertTrue(UpdateSchedule.due(true, 10 * DAY, 9 * DAY));
    }

    @Test public void announceEachNewVersionOnce() {
        var available = new ReleaseVersion.Result(ReleaseVersion.Status.AVAILABLE, "1.2.0");
        assertTrue(UpdateSchedule.announce(available, null));
        assertFalse(UpdateSchedule.announce(available, "1.2.0"));
        assertTrue(UpdateSchedule.announce(new ReleaseVersion.Result(ReleaseVersion.Status.AVAILABLE, "1.3.0"), "1.2.0"));
        assertFalse(UpdateSchedule.announce(new ReleaseVersion.Result(ReleaseVersion.Status.CURRENT, "1.2.0"), null));
        assertFalse(UpdateSchedule.announce(new ReleaseVersion.Result(ReleaseVersion.Status.UNAVAILABLE, null), null));
        assertFalse(UpdateSchedule.announce(null, null));
    }
}
