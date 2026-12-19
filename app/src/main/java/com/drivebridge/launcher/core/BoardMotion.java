package com.drivebridge.launcher.core;

/** Dashboard interaction in local pixels. Never infer another page from a second pointer. */
public final class BoardMotion {
    public static final int FOLD_MS=115, UNFOLD_MS=165, SETTLE_MS=210;
    private float startX,startY,slop;
    private boolean tracking,dragging;

    /** The provider owns the entire gesture when DOWN is inside its local, half-open bounds. */
    public boolean beginOnCard(float x,float y,float slopPx,int left,int top,int right,int bottom) {
        if(x>=left && x<right && y>=top && y<bottom) {
            cancel();
            return false;
        }
        begin(x,y,slopPx);
        return true;
    }

    public void begin(float x,float y,float slopPx) {
        startX=x;
        startY=y;
        slop=Math.max(1,slopPx);
        tracking=true;
        dragging=false;
    }

    public boolean move(float x,float y) {
        if(!tracking)return false;
        float dx=Math.abs(x-startX),dy=Math.abs(y-startY);
        if(!dragging && Math.max(dx,dy)>=slop) {
            if(dx>1.5f*dy)dragging=true;
            else cancel(); // leave the entire gesture with the vertical scroller
        }
        return dragging;
    }

    public void cancel() { tracking=dragging=false; }

    /** Fractional page under the finger, clamped to a single neighbour. */
    public float position(int page,float x,int width) {
        if(!dragging || width<=0)return page;
        float offset=Math.max(-1,Math.min(1,(startX-x)/width));
        return Math.max(0,Math.min(2,page+offset));
    }

    public int finish(int page,float x,float y,float thresholdPx) {
        int to=dragging?BoardGeometry.swipe(page,x-startX,y-startY,thresholdPx):page;
        cancel();
        return to;
    }

    /** Two faces meet at x=0. Only the painted glyph moves, never the touch cell. */
    public static float faceWidth(float fold) { return 1f-.28f*fold; }
    public static float faceSlope(float fold) { return .26f*fold; }
    public static float lift(float fold) { return -.052f*fold; }
}
