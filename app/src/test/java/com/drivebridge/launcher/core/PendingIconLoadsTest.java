package com.drivebridge.launcher.core;

import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class PendingIconLoadsTest {
    @Test public void duplicateRequestsShareOneWorkerAndOneTargetEntry() {
        var loads = new PendingIconLoads<Object>();
        Object first = new Object(), second = new Object();
        assertTrue(loads.add("maps/Main", first));
        assertFalse(loads.add("maps/Main", first));
        assertFalse(loads.add("maps/Main", second));
        assertEquals(Set.of(first, second), new HashSet<>(loads.complete("maps/Main")));
        assertTrue(loads.complete("maps/Main").isEmpty());
    }

    @Test public void distinctKeysAreIndependentAndCompletedKeysCanRetry() {
        var loads = new PendingIconLoads<Object>();
        Object first = new Object(), second = new Object();
        assertTrue(loads.add("maps/Main", first));
        assertTrue(loads.add("music/Main", second));
        assertEquals(Set.of(first), new HashSet<>(loads.complete("maps/Main")));
        assertTrue(loads.add("maps/Main", first));
        assertEquals(Set.of(second), new HashSet<>(loads.complete("music/Main")));
    }

    @Test public void clearingDropsAllPendingTargets() {
        var loads = new PendingIconLoads<Object>();
        Object target = new Object();
        assertTrue(loads.add("maps/Main", target));
        loads.clear();
        assertTrue(loads.complete("maps/Main").isEmpty());
        assertTrue(loads.add("maps/Main", target));
    }
}
