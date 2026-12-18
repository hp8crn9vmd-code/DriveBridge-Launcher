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
}
