package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class IconRetentionTest {
    @Test public void preTrimLoadsCannotRepopulateCache(){
        var policy=new IconRetention();
        long old=policy.generation();
        assertTrue(policy.canRetain(old));
        policy.trim(true);
        assertFalse(policy.canRetain(old));
        assertTrue(policy.canRetain(policy.generation()));
    }
    @Test public void criticalTrimBlocksNewAdmissionUntilForeground(){
        var policy=new IconRetention();
        policy.trim(false);
        assertFalse(policy.canRetain(policy.generation()));
        policy.foreground(true);
        assertTrue(policy.canRetain(policy.generation()));
    }
    @Test public void hiddenActivityCannotRetainIcons(){
        var policy=new IconRetention();
        long old=policy.generation();
        policy.foreground(false);
        assertFalse(policy.canRetain(old));
        assertFalse(policy.canRetain(policy.generation()));
        policy.foreground(true);
        assertFalse(policy.canRetain(old));
        assertTrue(policy.canRetain(policy.generation()));
    }
    @Test public void repeatedForegroundDoesNotInvalidateValidLoads(){
        var policy=new IconRetention();
        long old=policy.generation();
        policy.foreground(true);
        assertTrue(policy.canRetain(old));
    }
}
