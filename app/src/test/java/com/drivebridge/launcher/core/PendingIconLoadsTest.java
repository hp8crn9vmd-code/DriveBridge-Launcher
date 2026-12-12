package com.drivebridge.launcher.core;

import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class PendingIconLoadsTest {
    @Test public void duplicateRequestsShareOneWorkerAndOneTargetEntry() {
        var loads = new PendingIconLoads<Object>();
        Object first = new Object(), second = new Object();
        var ticket = loads.add("maps/Main", first);
        assertNotNull(ticket);
        assertNull(loads.add("maps/Main", first));
        assertNull(loads.add("maps/Main", second));
        assertEquals(Set.of(first, second), new HashSet<>(loads.complete("maps/Main", ticket)));
        assertNull(loads.complete("maps/Main", ticket));
    }

    @Test public void distinctKeysAreIndependentAndCompletedKeysCanRetry() {
        var loads = new PendingIconLoads<Object>();
        Object first = new Object(), second = new Object();
        var maps = loads.add("maps/Main", first);
        var music = loads.add("music/Main", second);
        assertNotNull(maps);
        assertNotNull(music);
        assertEquals(Set.of(first), new HashSet<>(loads.complete("maps/Main", maps)));
        assertNotNull(loads.add("maps/Main", first));
        assertEquals(Set.of(second), new HashSet<>(loads.complete("music/Main", music)));
    }

    @Test public void clearingDoesNotAllowOldCompletionToConsumeNewTargets() {
        var loads = new PendingIconLoads<Object>();
        Object old = new Object(), fresh = new Object();
        var stale = loads.add("maps/Main", old);
        loads.clear();
        var current = loads.add("maps/Main", fresh);
        assertNotSame(stale, current);
        assertNull(loads.complete("maps/Main", stale));
        assertEquals(Set.of(fresh), new HashSet<>(loads.complete("maps/Main", current)));
    }

    @Test public void packageUpdateInvalidatesEveryActivityButNotSimilarPackages() {
        var loads = new PendingIconLoads<Object>();
        Object first = new Object(), second = new Object(), other = new Object(), fresh = new Object();
        var a = loads.add("com.maps/Main", first);
        var b = loads.add("com.maps/Other", second);
        var c = loads.add("com.maps.extra/Main", other);
        loads.invalidatePackage("com.maps");
        var updated = loads.add("com.maps/Main", fresh);
        assertNotNull(updated);
        assertNull(loads.complete("com.maps/Main", a));
        assertNull(loads.complete("com.maps/Other", b));
        assertEquals(Set.of(other), new HashSet<>(loads.complete("com.maps.extra/Main", c)));
        assertEquals(Set.of(fresh), new HashSet<>(loads.complete("com.maps/Main", updated)));
    }

    @Test public void duplicateCompletionCannotConsumeLaterRequest() {
        var loads = new PendingIconLoads<Object>();
        Object first = new Object(), second = new Object();
        var old = loads.add("maps/Main", first);
        assertEquals(Set.of(first), new HashSet<>(loads.complete("maps/Main", old)));
        var next = loads.add("maps/Main", second);
        assertNull(loads.complete("maps/Main", old));
        assertEquals(Set.of(second), new HashSet<>(loads.complete("maps/Main", next)));
    }
}
