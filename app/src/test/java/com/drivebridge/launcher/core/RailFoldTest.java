package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class RailFoldTest {
    @Test public void restIsIdentityAndCreaseIsStationary() {
        float[] src={0,8,32,8,32,24,0,24},dst=new float[8];
        RailFold.project(src,dst,8,0);
        assertArrayEquals(src,dst,.0001f);
        for(int angle=-69;angle<=69;angle++) {
            RailFold.project(src,dst,8,angle);
            for(int i=0;i<4;i++)assertEquals(src[i],dst[i],.0001f);
            assertTrue(dst[4]>dst[6] && dst[5]>8 && dst[7]>8);
        }
    }

    @Test public void fourTilesFoldInOrderAndReturn() {
        for(int i=0;i<4;i++){
            assertEquals(0,RailFold.phase(0,i),.0001f);
            assertEquals(1,RailFold.phase(1,i),.0001f);
            if(i>0)assertTrue(RailFold.phase(.5f,i)<RailFold.phase(.5f,i-1));
        }
    }
}
