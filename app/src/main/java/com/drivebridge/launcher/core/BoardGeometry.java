package com.drivebridge.launcher.core;

/** Measured from the supplied 710 x 319 receiver viewport, excluding the image viewer. */
public record BoardGeometry(int rail, int left, int right, int top, int bottom, int gap,
                            int voiceWidth, int musicHeight, boolean portrait) {
    public static BoardGeometry at(int w,int h) {
        boolean portrait = h > w || w < 530;
        int rail = clamp(Math.round(w * .108f), 54, 136);
        int left = Math.max(8, Math.round(w * .020f));
        int right = Math.max(8, Math.round(w * .025f));
        int gap = Math.max(8, Math.round(w * .015f));
        int top = clamp(Math.round(h * .11f), 28, 68);
        int bottom = clamp(Math.round(h * .075f), 20, 42);
        int width = Math.max(1,w-rail-left-right-gap);
        int voice = Math.min(Math.round(width * .548f),Math.max(1,width-206));
        int music = Math.max(84,Math.round((h-top-bottom-gap)*(portrait?.18f:.333f)));
        return new BoardGeometry(rail,left,right,top,bottom,gap,voice,music,portrait);
    }
    public static int swipe(int page, float dx, float dy, float threshold) {
        if(Math.abs(dx)<threshold || Math.abs(dx)<=Math.abs(dy)*1.5f) return page;
        return clamp(page+(dx<0?1:-1),0,2);
    }
    private static int clamp(int n,int lo,int hi){ return Math.max(lo,Math.min(hi,n)); }
}
