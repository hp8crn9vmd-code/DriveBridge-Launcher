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

    @Test public void backdropMatchesExposedMarginsAndGap() {
        // Reference luminance near the middle of each static patch (8-bit sRGB).
        int[][] patches={{97,6,38},{427,16,54},{580,28,46},{420,110,59},
            {419,240,12},{436,205,41},{554,205,16},{636,205,9},{96,310,31},{583,310,6}};
        for(int[] patch:patches) {
            int actual=green(BoardColors.background(patch[0]/710f,patch[1]/319f));
            assertTrue(Math.abs(patch[2]-actual)<=5);
        }
    }

    @Test public void voiceBubbleAndBothPalettesRemainLegible() {
        for(int x=10;x<=314;x+=4)for(int y=82;y<194;y+=4) {
            int color=BoardColors.voice(x,y);
            int bg=0xff000000;
            for(int shift=0;shift<24;shift+=8) {
                int channel=(color>>>shift)&255;
                int tint=(BoardColors.PROMPT_TINT>>>shift)&255;
                int alpha=BoardColors.PROMPT_TINT>>>24;
                bg|=Math.round((channel*(255-alpha)+tint*alpha)/255f)<<shift;
            }
            assertTrue(Contrast.ratio(0xffffffff,bg)>=Contrast.AA_TEXT);
        }
        for(var palette:Palette.ALL) {
            assertTrue(Contrast.ratio(palette.text(),0xff030407)>=Contrast.AA_TEXT);
            assertTrue(Contrast.ratio(palette.text(),0xff232d42)>=Contrast.AA_TEXT);
        }
    }
}
