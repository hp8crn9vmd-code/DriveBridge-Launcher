package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class DriveLayoutTest {
    @Test public void wideUsesTwoCardsAndLeftRail() {
        var wide = DriveLayout.measure(960, 485);
        assertFalse(wide.stacked());
        assertFalse(wide.horizontalRail());
    }

    @Test public void portraitPreservesVerticalRailWhenItFits() {
        assertTrue(DriveLayout.measure(685,1000).stacked());
        assertFalse(DriveLayout.measure(685,1000).horizontalRail());
        assertTrue(DriveLayout.measure(360,800).horizontalRail());
    }

    @Test public void boundsAcrossOrientationAndSizeChanges() {
        for(int w=240;w<=2160;w+=24) for(int h=240;h<=2160;h+=24) {
            var plan=DriveLayout.measure(w,h);
            assertTrue(plan.heroDp()>=190 && plan.heroDp()<=(plan.stacked()?300:420));
            if(!plan.stacked()) assertTrue(w>=680 && w>=h);
            if(plan.horizontalRail()) assertTrue(plan.stacked());
        }
    }
}
