package com.drivebridge.launcher.core;

/** A divider gesture changes a requested ratio, never unconfirmed window bounds. */
public final class CatalogDrag {
    private CatalogDrag() {}
    public static int ratio(int axis, int catalogSize, float delta, boolean catalogTrailing) {
        if (axis <= 0 || catalogSize <= 0 || catalogSize >= axis || !Float.isFinite(delta)) return -1;
        double size = axis - catalogSize + (catalogTrailing ? delta : -delta);
        return (int)Math.max(250, Math.min(750, Math.round(size*1000/axis)));
    }
}
