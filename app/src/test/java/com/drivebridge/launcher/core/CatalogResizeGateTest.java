package com.drivebridge.launcher.core;

import static org.junit.Assert.*;
import org.junit.Test;

public class CatalogResizeGateTest {
    @Test public void completedGestureCommitsOnlyOnce() {
        var gate = new CatalogResizeGate();
        gate.configure(true, 500);
        gate.start();
        assertEquals(600, gate.finish(600));
        assertEquals(-1, gate.finish(650));
    }

    @Test public void cancellationAndReconfigurationDiscardOldGesture() {
        var gate = new CatalogResizeGate();
        gate.configure(true, 500);
        gate.start();
        gate.cancel();
        assertEquals(-1, gate.finish(600));
        gate.start();
        gate.configure(true, 550);
        assertEquals(-1, gate.finish(650));
        assertEquals(550, gate.baseline());
    }

    @Test public void disabledAndNoOpGesturesNeverCommit() {
        var gate = new CatalogResizeGate();
        gate.configure(false, 500);
        gate.start();
        assertEquals(-1, gate.finish(650));
        gate.configure(true, 500);
        gate.start();
        assertEquals(-1, gate.finish(500));
        gate.start();
        assertEquals(-1, gate.finish(751));
        gate.start();
        assertEquals(-1, gate.finish(249));
    }
}
