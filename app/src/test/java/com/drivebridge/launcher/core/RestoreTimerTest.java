package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.drivebridge.launcher.core.RestoreTimer.State.*;

public class RestoreTimerTest {
    @Test public void sessionAndStopOverrideTimeout() {
        var timer=new RestoreTimer(12,750,t->{});
        assertEquals(ACTIVE,timer.state(true,12,45749));
        assertEquals(EXPIRED,timer.state(true,12,45750));
        assertEquals(STOPPED,timer.state(false,12,45750));
        assertEquals(STOPPED,timer.state(true,13,45750));
    }

    @Test public void lateTickCannotAdvanceReplacementInSameSession() {
        int[] calls={0};
        var old=new RestoreTimer(7,0,t->calls[0]++);
        old.cancel();
        var replacement=new RestoreTimer(7,100,t->{calls[0]++;t.cancel();});
        old.run();
        assertEquals(0,calls[0]);
        assertEquals(STOPPED,old.state(true,7,200));
        replacement.run();
        replacement.run();
        assertEquals(1,calls[0]);
    }
}
