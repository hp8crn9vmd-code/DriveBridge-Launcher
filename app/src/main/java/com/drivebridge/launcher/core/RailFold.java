package com.drivebridge.launcher.core;

/** Coordinates are in the icon's 32-unit viewport. No change to button hit bounds. */
public final class RailFold {
    private RailFold() {}

    public static float phase(float progress,int index) {
        return Math.max(0f, Math.min(1f,(progress-.13f*index)/(1f-.13f*index)));
    }

    /** Project a point rotated about a horizontal hinge onto the icon plane. */
    public static void project(float[] src,float[] dst,float axis,float degrees) {
        double radians=Math.toRadians(degrees);
        float cos=(float)Math.cos(radians),sin=(float)Math.sin(radians);
        for (int i=0;i<src.length;i+=2) {
            float distance=src[i+1]-axis;
            float perspective=56f/(56f-distance*sin);
            dst[i]=16+(src[i]-16)*perspective;
            dst[i+1]=axis+distance*cos*perspective;
        }
    }
}
