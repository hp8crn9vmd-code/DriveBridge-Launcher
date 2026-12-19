package com.drivebridge.launcher.core;

import org.junit.Test;

import static org.junit.Assert.*;

public class CatalogRefreshTest {
    @Test public void packageEventBlocksOnlyAffectedAppAndRejectsOldScanBeforeDebounce() {
        var state = new CatalogRefresh();
        state.start();
        var old = state.begin();
        state.changed("org.radio");
        assertFalse(state.available("org.radio"));
        assertTrue(state.available("org.radio.pro"));
        assertFalse(state.finish(old, true));
        assertFalse(state.available("org.radio"));
        var next = state.begin();
        assertTrue(state.finish(next, true));
        assertFalse(state.finish(next, true));
        assertTrue(state.available("org.radio"));
    }

    @Test public void updateBurstAndLateFailureDoNotConsumeLatestScan() {
        var state = new CatalogRefresh();
        state.start();
        state.changed("first");
        var removal = state.begin();
        state.changed("first");
        state.changed("second");
        var installed = state.begin();
        assertFalse(state.finish(removal, false));
        assertFalse(state.available("first"));
        assertFalse(state.available("second"));
        assertTrue(state.finish(installed, true));
        assertTrue(state.available("first"));
        assertTrue(state.available("second"));
    }

    @Test public void failedScanRetainsBlocksAndCanRetry() {
        var state = new CatalogRefresh();
        state.start();
        state.changed("maps");
        var failed = state.begin();
        assertTrue(state.finish(failed, false));
        assertFalse(state.finish(failed, true));
        assertFalse(state.available("maps"));
        assertTrue(state.finish(state.begin(), true));
        assertTrue(state.available("maps"));
    }

    @Test public void backgroundEventRequiresFreshForegroundResult() {
        var state = new CatalogRefresh();
        state.start();
        var first = state.begin();
        state.stop();
        state.changed("second");
        assertNull(state.begin());
        assertFalse(state.available("first"));
        state.start();
        var second = state.begin();
        assertFalse(state.finish(first, true));
        assertFalse(state.available("second"));
        assertTrue(state.finish(second, true));
        assertTrue(state.available("second"));
    }

    @Test public void changedPendingComponentCannotClaimNewerChoice() {
        var requests = new LaunchRequestGate<String>();
        var earlier = requests.begin(4, "a/Main");
        assertEquals("a/Main", requests.pendingApp());
        assertTrue(requests.invalidate());
        assertNull(requests.pendingApp());
        var latest = requests.begin(4, "b/Main");
        assertFalse(requests.complete(earlier, 4));
        assertEquals("b/Main", requests.pendingApp());
        assertTrue(requests.complete(latest, 4));
        assertNull(requests.pendingApp());
    }
}
