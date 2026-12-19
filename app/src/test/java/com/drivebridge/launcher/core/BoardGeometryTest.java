package com.drivebridge.launcher.core;
import org.junit.Test;
import static org.junit.Assert.*;

public class BoardGeometryTest {
    @Test public void referenceReceiver() {
        BoardGeometry p=BoardGeometry.at(710,319);
        assertFalse(p.portrait());
        assertEquals(77,p.rail());
        assertEquals(35,p.top());
        assertEquals(24,p.bottom());
        assertEquals(323,p.voiceWidth());
        assertEquals(84,p.musicHeight());
        assertEquals(267,710-p.rail()-p.left()-p.right()-p.gap()-p.voiceWidth());
    }

    @Test public void touchCellsStayReachable() {
        for(int w=300;w<=1920;w+=20)for(int h=300;h<=1400;h+=20){
            var p=BoardGeometry.at(w,h);
            assertTrue(p.rail()>=48);
            int width=w-p.rail()-p.left()-p.right();
            if(!p.portrait())width-=p.gap()+p.voiceWidth();
            assertTrue(width>=200);
            if(!p.portrait())assertTrue(h-p.top()-p.bottom()-p.gap()-p.musicHeight()>=100);
        }
    }

    @Test public void swipesStayBoundedAndVerticalScrollDoesNotTurnPages(){
        assertEquals(1,BoardGeometry.swipe(0,-72,10,48));
        assertEquals(2,BoardGeometry.swipe(2,-82,10,48));
        assertEquals(0,BoardGeometry.swipe(1,80,10,48));
        assertEquals(0,BoardGeometry.swipe(0,81,10,48));
        assertEquals(1,BoardGeometry.swipe(1,-30,10,48));
        assertEquals(1,BoardGeometry.swipe(1,60,80,48));
    }

    @Test public void primaryReferenceMatchesCardAndIconBounds() {
        var g=BoardGeometry.at(710,319);
        assertEquals(91,g.rail()+g.left());
        assertEquals(425,g.rail()+g.left()+g.voiceWidth()+g.gap());
        assertEquals(165,319-g.top()-g.bottom()-g.musicHeight()-g.gap());
        assertEquals(211,319-g.bottom()-g.musicHeight());
        assertEquals(32,g.glyph());
        assertEquals(31,g.clockHeight());
        assertFalse(g.headerClock());
        assertEquals(17,g.corner());
    }

    @Test public void alternateReferenceExcludesWhiteViewerFrame() {
        var g=BoardGeometry.at(703,395);
        assertTrue(g.headerClock());
        assertEquals(0,g.clockHeight());
        assertEquals(84,g.rail());
        assertEquals(101,g.rail()+g.left());
        assertEquals(40,g.top());
        assertEquals(325,g.voiceWidth());
        assertEquals(439,g.rail()+g.left()+g.voiceWidth()+g.gap());
        assertEquals(246,703-g.right()-439);
        assertEquals(217,395-g.top()-g.bottom()-g.musicHeight()-g.gap());
        assertEquals(270,395-g.bottom()-g.musicHeight());
        assertEquals(95,g.musicHeight());
        assertEquals(37,g.glyph());
    }

    @Test public void referenceMatrixUsesUsableBoundsAndKeepsButtonTargets() {
        int[][] sizes={{710,319},{703,395},{800,480},{1024,600},{1280,720},{1920,720},
                       {900,1400},{1080,1920},{480,300},{300,500},{530,300},{530,531}};
        for(int[] size:sizes)for(float density:new float[]{1,1.25f,1.5f,2,2.625f}) {
            int w=(int)(size[0]/density);
            if(w<300)continue;
            int h=Math.round(size[1]/density);
            h=Math.max(h,BoardGeometry.minHeight(w,h));
            var g=BoardGeometry.at(w,h);
            int cell=(h-g.clockHeight())/5;
            assertTrue(cell>=48 && g.glyph()<=cell-8 && g.glyph()<g.rail());
            int body=w-g.left()-g.right()-g.rail();
            int right=g.portrait()?body:body-g.gap()-g.voiceWidth();
            int room=h-g.top()-g.bottom()-g.gap();
            int map=(g.portrait()?Math.round(.6f*room)-g.gap():room)-g.musicHeight();
            assertTrue(right>=206 && map>=100);
            if(!g.portrait())assertTrue(g.voiceWidth()>=180);
        }
    }

    @Test public void smallPanesKeepUsableHeight() {
        assertEquals(300,BoardGeometry.minHeight(490,310));
        assertFalse(BoardGeometry.at(490,310).portrait());
        assertEquals(512,BoardGeometry.minHeight(320,490));
    }
}
