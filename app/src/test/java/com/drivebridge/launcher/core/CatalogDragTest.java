package com.drivebridge.launcher.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class CatalogDragTest {
    @Test public void trailingHandleGrowsAppInPositiveDirection(){
        assertEquals(650,CatalogDrag.ratio(1000,400,50,true));
        assertEquals(500,CatalogDrag.ratio(1000,400,-100,true));
    }
    @Test public void leadingHandleReversesDirectionAndClamps(){
        assertEquals(700,CatalogDrag.ratio(1000,400,-100,false));
        assertEquals(750,CatalogDrag.ratio(1000,400,10000,true));
        assertEquals(250,CatalogDrag.ratio(1000,400,-10000,true));
    }
    @Test public void invalidGestureIsNotSubmitted(){
        assertEquals(-1,CatalogDrag.ratio(0,0,10,true));
        assertEquals(-1,CatalogDrag.ratio(1000,1000,10,true));
        assertEquals(-1,CatalogDrag.ratio(1000,400,Float.NaN,true));
    }
}
