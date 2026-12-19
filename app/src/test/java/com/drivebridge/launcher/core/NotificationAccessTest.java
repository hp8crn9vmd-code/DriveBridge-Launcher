package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class NotificationAccessTest {
    private final NotificationAccess access = new NotificationAccess();

    private NotificationAccess.Grant received(int session, long now, int count) {
        var read = access.begin(session, now);
        assertTrue(access.current(read, now));
        assertTrue(access.observe(read, session, now, true, true, count));
        return access.review(session, now);
    }

    @Test public void onlyTheSupportedVisibleForegroundDockPolls() {
        for (int mask = 0; mask < 16; mask++) {
            assertEquals(mask == 7, NotificationAccess.eligible((mask & 1) != 0,
                    (mask & 2) != 0, (mask & 4) != 0, (mask & 8) != 0));
        }
    }

    @Test public void permissionAndConnectionBothMatterEvenWhenThereIsACount() {
        for (int i = 0; i < 3; i++) {
            var read = access.begin(1, i * 1000);
            assertTrue(access.observe(read, 1, i * 1000, i == 1, i == 2, 12));
            assertFalse(access.available(1, i * 1000));
            assertEquals(0, access.count(1, i * 1000));
            assertNull(access.review(1, i * 1000));
            assertNull(access.confirm(null, 1, i * 1000));
        }
    }

    @Test public void countIsBoundedAndMalformedOrExpiredStatusClearsIt() {
        assertNotNull(received(3, 0, Integer.MAX_VALUE));
        assertEquals(999, access.count(3, 10));
        assertEquals(0, access.count(4, 10));
        assertNull(received(3, 1000, -1));
        assertEquals(0, access.count(3, 1001));
        assertNotNull(received(3, 2000, 0));
        assertTrue(access.available(3, 3999));
        assertFalse(access.available(3, 4000));
        assertNull(access.review(3, 4000));
    }

    @Test public void missingReplyExpiresWithoutFreezingThePoll() {
        var late = access.begin(1, 0);
        assertNull(access.begin(1, 1000));
        assertFalse(access.current(late, 2000));
        var fresh = access.begin(1, 2000);
        assertNotNull(fresh);
        assertFalse(access.observe(late, 1, 2100, true, true, 37));
        assertTrue(access.observe(fresh, 1, 2100, true, true, 2));
        assertEquals(2, access.count(1, 2200));
        assertFalse(access.observe(fresh, 1, 2200, true, true, 50));
    }

    @Test public void hideInvalidatesTheWorkerAndRetainsTheOneSecondLimit() {
        var read = access.begin(7, 10);
        access.hide();
        assertFalse(access.current(read, 30));
        assertNull(access.begin(7, 1009));
        assertFalse(access.observe(read, 7, 500, true, true, 40));
        assertNotNull(received(7, 1010, 7));
        var open = access.confirm(access.review(7, 1050), 7, 1050);
        assertTrue(access.current(open, 1051));
        access.hide();
        assertFalse(access.current(open, 1052));
        assertFalse(access.finish(open, 1053));
        assertEquals(0, access.count(7, 1054));
    }

    @Test public void staleReviewCannotOpenAcrossAReconnectOrRevokedPermission() {
        var old = received(7, 0, 4);
        assertNull(access.confirm(old, 8, 50));
        var pending = access.confirm(old, 7, 100);
        var invalid = access.begin(7, 1000);
        assertTrue(access.observe(invalid, 7, 1000, true, false, 4));
        assertFalse(access.current(pending, 1001));
        var again = received(7, 2000, 6);
        assertNull(access.confirm(old, 7, 2001));
        assertNotNull(access.confirm(again, 7, 2001));
        var next = received(8, 3000, 10);
        assertNull(access.confirm(again, 8, 3000));
        assertNotNull(access.confirm(next, 8, 3000));
    }

    @Test public void freshStatusKeepsAReviewAliveButOnlyOneOpenCanRun() {
        var review = received(1, 0, 5);
        assertSame(review, received(1, 1000, 8));
        var open = access.confirm(review, 1, 2100);
        assertNotNull(open);
        assertNull(access.confirm(review, 1, 2101));
        assertTrue(access.finish(open, 2102));
        assertFalse(access.finish(open, 2103));
        assertNull(access.confirm(review, 1, 2104));
        assertNull(access.review(1, 2105));
    }

    @Test public void queuedOpenExpiresEvenWhenTheHostContinuesToRespond() {
        var grant = received(4, 0, 1);
        var open = access.confirm(grant, 4, 0);
        assertSame(grant, received(4, 1000, 1));
        assertSame(grant, received(4, 2000, 2));
        assertFalse(access.current(open, 2000));
        assertFalse(access.finish(open, 2000));
        assertFalse(access.current(access.begin(4, 3000), 5000));
    }

    @Test public void expiredOrWrongSessionReadCannotRestoreABadge() {
        var read = access.begin(1, 0);
        assertFalse(access.observe(read, 2, 500, true, true, 123));
        assertTrue(access.observe(read, 1, 2000, true, true, 123));
        assertFalse(access.available(1, 2000));
        assertEquals(0, access.count(1, 2000));
    }
}
