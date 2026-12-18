package com.drivebridge.launcher.core;

import static org.junit.Assert.*;
import org.junit.Test;

public class BoardColorsTest {
    private static int green(int color) { return (color >>> 8) & 255; }

    @Test public void diagonalMeetsDarkFoldAtReferenceHeight() {
        for(int x:new int[]{154,190,220,264}) {
            float edge=237.5f-.387f*x;
            int peak=green(BoardColors.voice(x,edge-1));
            assertTrue(peak>green(BoardColors.voice(x,edge+4))+65);
            assertTrue(peak>green(BoardColors.voice(x,edge-32))+20);
        }
    }

    @Test public void noShowThroughOrTransparentSeams() {
        for(int x=0;x<324;x+=5)for(int y=0;y<261;y+=5)
            assertEquals(255,BoardColors.voice(x,y)>>>24);
        assertTrue(green(BoardColors.background(.62f,.3f))>green(BoardColors.background(.94f,.94f)));
    }
}
