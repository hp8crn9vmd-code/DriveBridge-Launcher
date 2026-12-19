package com.drivebridge.launcher.core;

/** Intersect the dashboard pane with the safe window in physical pixels before converting to dp. */
public record BoardViewport(int left, int top, int right, int bottom) {
    public static final BoardViewport NONE = new BoardViewport(0,0,0,0);

    public BoardViewport local(int windowWidth, int windowHeight, int x, int y, int width, int height) {
        if (width<=0 || height<=0 || windowWidth<=0 || windowHeight<=0) return NONE;
        int l = Math.min(width, Math.max(0, left-x));
        int t = Math.min(height, Math.max(0, top-y));
        int r = Math.min(width-l, Math.max(0, x+width-(windowWidth-right)));
        int b = Math.min(height-t, Math.max(0, y+height-(windowHeight-bottom)));
        return new BoardViewport(l,t,r,b);
    }

    public record Size(int widthDp, int heightDp, int contentPx, int railPx) {
        /** Keep the rail in view. If even five touch targets do not fit, scroll through them. */
        public int railOffset(int scrollY) {
            return Math.min(Math.max(0,scrollY),contentPx-railPx);
        }
    }

    public Size fit(int width, int height, float density, float fontScale) {
        int w = Math.max(0,width-left-right);
        int h = Math.max(0,height-top-bottom);
        int dp = (int)(w/density);
        int minimum = BoardGeometry.minHeight(dp,Math.round(h/density));
        int extra = BoardGeometry.extraTextSpace(fontScale);
        int content = Math.max(h,Math.round((minimum+extra)*density));
        int heightDp = Math.round(content/density);
        BoardGeometry geometry = BoardGeometry.at(dp,heightDp,fontScale);
        int rail = Math.max(h,Math.round(geometry.clockHeight()*density)+5*Math.round(48*density));
        return new Size(dp,heightDp,content,Math.min(content,rail));
    }
}
