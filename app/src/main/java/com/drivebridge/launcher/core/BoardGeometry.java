package com.drivebridge.launcher.core;

/** Dashboard dimensions in dp. The two reference viewports exclude the phone viewer. */
public record BoardGeometry(int rail, int left, int right, int top, int bottom, int gap,
                            int voiceWidth, int musicHeight, boolean portrait,
                            boolean headerClock, int glyph, int corner, int clockHeight) {
    private static boolean stacked(int w,int h) { return h>w || w<480; }

    /** Preserve 48 dp controls. A narrow landscape pane should not force the tall layout. */
    public static int minHeight(int w,int h) {
        return stacked(w,h) ? 512 : 300;
    }

    public static BoardGeometry at(int w,int h) {
        return at(w,h,1f);
    }

    static int extraTextSpace(float scale) {
        return Math.round(48*Math.max(0,Math.min(1,scale-1)));
    }

    public static BoardGeometry at(int w,int h,float fontScale) {
        boolean portrait=stacked(w,h);
        float aspect=w/(float)Math.max(1,h);
        // The taller landscape reference has a top-right clock and a wider voice panel.
        float t=portrait ? 0 : Math.max(0,Math.min(1,(710f/319-aspect)/(710f/319-703f/395)));
        boolean headerClock=!portrait && t>=.55f;
        int rail=clamp(Math.round(w*mix(77f/710,84f/703,t)),54,144);
        int left=clamp(Math.round(w*mix(14f/710,17f/703,t)),8,42);
        int right=clamp(Math.round(w*mix(18f/710,18f/703,t)),8,50);
        int top=clamp(Math.round(h*mix(35f/319,40f/395,t)),28,80);
        int bottom=clamp(Math.round(h*mix(24f/319,30f/395,t)),20,54);
        int gap=clamp(Math.round(w*mix(11f/710,13f/703,t)),8,26);
        int width=Math.max(1,w-rail-left-right-gap);
        int voice=Math.min(Math.round(width*mix(323f/590,325f/571,t)),Math.max(1,width-206));
        int music=clamp(Math.round((h-top-bottom-gap)*(portrait?.18f:mix(84f/249,95f/312,t))),
                84+extraTextSpace(fontScale),Math.max(84,h-top-bottom-gap-104));
        int clock=headerClock?0:clamp(Math.round(31*rail/77f),28,48);
        int cell=Math.max(1,(h-clock)/5);
        int glyph=clamp(Math.round(rail*mix(32f/77,37f/84,t)),30,Math.min(62,cell-8));
        int corner=Math.round(mix(17,3,t));
        return new BoardGeometry(rail,left,right,top,bottom,gap,voice,music,portrait,
                headerClock,glyph,corner,clock);
    }

    /** Drop the optional introduction before crowding the command example. */
    public static int headingLines(int remainingPx,int marginPx,int linePx) {
        int lines=(remainingPx-marginPx)/Math.max(1,linePx);
        return lines<2?0:Math.min(3,lines);
    }

    private static float mix(float a,float b,float t) { return a+(b-a)*t; }

    public static int swipe(int page, float dx, float dy, float threshold) {
        if(Math.abs(dx)<threshold || Math.abs(dx)<=Math.abs(dy)*1.5f) return page;
        return clamp(page+(dx<0?1:-1),0,2);
    }
    private static int clamp(int n,int lo,int hi){ return Math.max(lo,Math.min(hi,n)); }
}
