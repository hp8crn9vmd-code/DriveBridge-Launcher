package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockModeTest {
    @Test public void onlyUnobstructedReceiverHomeUsesTheRail() {
        for(int flags=0;flags<64;flags++) {
            var mode=DockMode.choose((flags&1)!=0,(flags&2)!=0,(flags&4)!=0,
                    (flags&8)!=0,(flags&16)!=0,(flags&32)!=0);
            assertEquals(flags==3?DockMode.RECEIVER:DockMode.REGULAR,mode);
        }
    }

    @Test public void homeReturnsToTheRailOnlyAfterLeavingSplitAndCatalog() {
        assertEquals(DockMode.RECEIVER,DockMode.choose(true,true,false,false,false,false));
        assertEquals(DockMode.REGULAR,DockMode.choose(true,true,false,false,true,false));
        assertEquals(DockMode.REGULAR,DockMode.choose(true,true,true,true,false,false));
        assertEquals(DockMode.REGULAR,DockMode.choose(true,true,false,true,false,false));
        assertEquals(DockMode.REGULAR,DockMode.choose(true,true,false,false,false,true));
        assertEquals(DockMode.RECEIVER,DockMode.choose(true,true,false,false,false,false));
    }
}
