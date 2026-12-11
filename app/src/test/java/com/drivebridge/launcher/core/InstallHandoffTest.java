package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class InstallHandoffTest {
    @Test public void deliveryTransfersOwnershipExactlyOnce(){
        var gate=new InstallHandoff();
        assertTrue(gate.offer(10));
        assertEquals(10,gate.take());
        assertEquals(-1,gate.take());
        assertEquals(-1,gate.close());
    }
    @Test public void closingCollectsUndeliveredSession(){
        var gate=new InstallHandoff();
        assertTrue(gate.offer(10));
        assertEquals(10,gate.close());
        assertEquals(-1,gate.take());
        assertEquals(-1,gate.close());
        assertFalse(gate.offer(11));
    }
    @Test public void lateWorkerCannotPublishAfterDestroy(){
        var gate=new InstallHandoff();
        assertEquals(-1,gate.close());
        assertFalse(gate.offer(10));
        assertEquals(-1,gate.take());
    }
    @Test public void refusesOverwriteOfUndeliveredOwnership(){
        var gate=new InstallHandoff();
        assertFalse(gate.offer(-1));
        assertTrue(gate.offer(10));
        assertFalse(gate.offer(11));
        assertEquals(10,gate.take());
        assertTrue(gate.offer(12));
        assertEquals(12,gate.close());
    }
}
