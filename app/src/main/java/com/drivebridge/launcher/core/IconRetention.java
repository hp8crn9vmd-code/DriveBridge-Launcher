package com.drivebridge.launcher.core;

/** Main-thread cache admission policy. A completed pre-trim load cannot repopulate the cache. */
public final class IconRetention {
    private long generation;
    private boolean foreground = true;
    private boolean allow = true;

    public long generation(){return generation;}

    public boolean canRetain(long stamp){return foreground && allow && stamp==generation;}

    public void trim(boolean allowNew){
        generation++;
        allow=allowNew;
    }

    public void foreground(boolean visible){
        if(foreground==visible && (!visible || allow))return;
        generation++;
        foreground=visible;
        allow=visible;
    }
}
