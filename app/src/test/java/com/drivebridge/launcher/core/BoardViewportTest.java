package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class BoardViewportTest {
    @Test public void neverChargeAnAlreadyInsetPaneTwice() {
        var bars=new BoardViewport(32,20,18,16);
        assertEquals(bars,bars.local(760,355,0,0,760,355));
        assertEquals(BoardViewport.NONE,bars.local(760,355,32,20,710,319));
        assertEquals(new BoardViewport(16,0,0,8),bars.local(760,355,16,40,650,307));
        assertEquals(new BoardViewport(0,0,18,16),bars.local(760,355,140,80,620,275));
        assertEquals(bars.fit(760,355,1,1),BoardViewport.NONE.fit(710,319,1,1));
    }

    @Test public void densityIsAppliedAfterTrimmingPhysicalPixels() {
        var size=new BoardViewport(26,10,20,8).fit(1466,656,2,1);
        assertEquals(710,size.widthDp());
        assertEquals(319,size.heightDp());
        assertEquals(638,size.contentPx());
        assertEquals(size.contentPx(),size.railPx());
        var geometry=BoardGeometry.at(size.widthDp(),size.heightDp());
        assertEquals(77,geometry.rail());
        assertEquals(323,geometry.voiceWidth());
        assertEquals(84,geometry.musicHeight());
    }

    @Test public void shortViewportPinsRailUntilItsLastCellCanScrollIntoView() {
        var sized=BoardViewport.NONE.fit(360,310,1,1);
        assertEquals(512,sized.contentPx());
        assertEquals(310,sized.railPx());
        assertEquals(0,sized.railOffset(-20));
        assertEquals(80,sized.railOffset(80));
        assertEquals(202,sized.railOffset(300));
        var small=BoardViewport.NONE.fit(360,185,1,1);
        assertEquals(268,small.railPx());
        assertEquals(185,small.railOffset(327)+small.railPx()-327);
    }

    @Test public void contentAndFiveFullCellsAcrossWindowMatrix() {
        int[][] sizes={{710,319},{703,395},{800,480},{1024,600},{1280,720},{1920,720},
                       {900,1400},{1080,1920},{480,300},{530,531},{490,270},{560,300}};
        for(int[] size:sizes)for(float d:new float[]{1,1.25f,1.5f,2,2.625f})
            for(float scale:new float[]{1,1.3f,1.6f,2})
                for(var insets:new BoardViewport[]{BoardViewport.NONE,new BoardViewport(8,12,8,16)}) {
                    var s=insets.fit(size[0],size[1],d,scale);
                    var g=BoardGeometry.at(s.widthDp(),s.heightDp(),scale);
                    assertTrue(s.contentPx()>=size[1]-insets.top()-insets.bottom());
                    assertTrue(s.railPx()<=s.contentPx());
                    assertTrue(s.railPx()-Math.round(g.clockHeight()*d)>=5*Math.round(48*d));
                    int room=s.heightDp()-g.top()-g.bottom()-g.gap();
                    int map=(g.portrait()?Math.round(.6f*room)-g.gap():room)-g.musicHeight();
                    assertTrue("map height "+map,map>=100);
                    assertTrue(g.musicHeight()>=84+BoardGeometry.extraTextSpace(scale));
                    int right=s.widthDp()-g.left()-g.right()-g.rail()-(g.portrait()?0:g.voiceWidth()+g.gap());
                    assertTrue("media width "+right,right>=100);
                }
    }

    @Test public void preserveTheExampleBeforeClippingItUnderRefresh() {
        assertEquals(3,BoardGeometry.headingLines(137,16,25));
        assertEquals(2,BoardGeometry.headingLines(88,16,36));
        assertEquals(0,BoardGeometry.headingLines(87,16,36));
        assertEquals(0,BoardGeometry.headingLines(-12,16,36));
    }

    @Test public void mapOwnsDownIncludingFractionalBoundaryCoordinates() {
        var m=new BoardMotion();
        m.begin(0,0,12);
        assertTrue(m.move(90,0));
        assertFalse(m.beginOnCard(334,0,12,334,0,601,165));
        assertFalse(m.move(1,0));
        assertFalse(m.beginOnCard(600.9f,164.9f,12,334,0,601,165));
        assertTrue(m.beginOnCard(333.9f,0,12,334,0,601,165));
        assertTrue(m.beginOnCard(601,0,12,334,0,601,165));
        assertTrue(m.beginOnCard(334,165,12,334,0,601,165));
        assertTrue(m.beginOnCard(334,-.1f,12,334,0,601,165));
        assertTrue(m.beginOnCard(350,60,12,0,0,0,0));
    }

    @Test public void oneThousandSyntheticLocalGesturesKeepTheirOriginalOwner() {
        var m=new BoardMotion();
        for(int i=0;i<1000;i++){
            float density=new float[]{1,1.25f,1.5f,2,2.625f}[i%5];
            int left=Math.round(334*density),bottom=Math.round(165*density);
            int right=Math.round(601*density);
            float x=left+((i%2==0)?1:-1)*(.5f+i%100);
            float y=bottom*(i%97)/97f;
            boolean card=i%2!=0;
            assertEquals(card,m.beginOnCard(x,y,12*density,left,0,right,bottom));
            assertEquals(card,m.move(x-60*density,y));
            assertEquals(card?1:0,m.finish(0,x-60*density,y,48*density));
            assertFalse(m.move(0,0));
        }
    }
}
