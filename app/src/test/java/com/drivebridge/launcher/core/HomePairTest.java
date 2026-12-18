package com.drivebridge.launcher.core;

import org.junit.Test;
import java.util.Set;
import static org.junit.Assert.*;

public class HomePairTest {
    private static final String A = "map/Map", B = "audio/Player", C = "phone/Call";

    @Test public void removedComponentFallsBackWithoutForgettingTheNewerPair() {
        SavedPairs pairs = new SavedPairs();
        assertNull(pairs.latestAvailable(Set.of(A,B,C)));
        assertTrue(pairs.save(A,B,400));
        assertTrue(pairs.save(A,C,600));
        assertEquals(400, pairs.latestAvailable(Set.of(A,B)).ratio);
        assertNull(pairs.latestAvailable(Set.of(B,C)));
        assertEquals(600, pairs.latestAvailable(Set.of(A,B,C)).ratio);
    }

    @Test public void changingRatioOrOrderInvalidatesVisibleChoice() {
        SavedPairs pairs = new SavedPairs();
        pairs.save(A,B,500);
        var installed = Set.of(A,B);
        var before = pairs.latestAvailable(installed);
        pairs.save(A,B,600);
        assertNotEquals(before, pairs.latestAvailable(installed));
        pairs.save(B,A,500);
        assertNotEquals(before, pairs.latestAvailable(installed));
        pairs.remove(B,A);
        assertEquals(600, pairs.latestAvailable(installed).ratio);
        pairs.remove(A,B);
        assertNull(pairs.latestAvailable(installed));
    }
}
