package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class BoardMotionTest {
    @Test public void movesWithFingerAndReversesBeforeRelease() {
        var m=new BoardMotion();
        m.begin(300,120,12);
        assertFalse(m.move(292,124));
        assertTrue(m.move(150,126));
        assertEquals(.25,m.position(0,150,600),.0001);
        assertEquals(0,m.finish(0,281,126,48));
        assertFalse(m.move(30,120));
    }

    @Test public void noPageWrapOrDoubleJump() {
        var m=new BoardMotion();
        for(int page=0;page<3;page++)for(int direction:new int[]{-1,1}) {
            m.begin(0,40,12);
            assertTrue(m.move(direction*1200,40));
            int expected=Math.min(2,Math.max(0,page-direction));
            assertEquals(expected,m.position(page,direction*1200,300),0);
            assertEquals(expected,m.finish(page,direction*1200,40,48));
        }
    }

    @Test public void scrollOrCanceledGestureDoesNotTurnAPage() {
        var m=new BoardMotion();
        m.begin(90,20,12);
        assertFalse(m.move(80,45));
        assertFalse(m.move(2,45));
        assertEquals(1,m.finish(1,2,45,48));
        m.begin(290,20,12);
        assertTrue(m.move(100,20));
        m.cancel();
        assertEquals(1,m.finish(1,0,20,48));
        assertEquals(1,m.position(1,0,300),0);
    }

    @Test public void creaseStaysInsideOpticalBoxAndResets() {
        assertEquals(1,BoardMotion.faceWidth(0),0);
        assertEquals(0,BoardMotion.faceSlope(0),0);
        assertEquals(0,BoardMotion.lift(0),0);
        for(int n=0;n<=100;n++) {
            float t=n*.01f;
            float width=BoardMotion.faceWidth(t);
            assertTrue(width>=.7f && width<=1);
            assertTrue(BoardMotion.faceSlope(t)>=0);
            // Tallest facet spans y=4..28.35 in the 32-unit asset.
            assertTrue(4+32*BoardMotion.lift(t)>=0);
            assertTrue(28.35+32*BoardMotion.lift(t)+16*BoardMotion.faceSlope(t)<32);
        }
    }
}
