package com.drivebridge.launcher.core;

/** Ownership of a staged install session between a worker and a phone Activity.
 * Closing transfers any undelivered ID to the caller for abandonment.
 */
public final class InstallHandoff {
    private int pending=-1;
    private boolean closed;
    public synchronized boolean offer(int id){
        if(id<0||closed||pending>=0)return false;
        pending=id;
        return true;
    }
    public synchronized int take(){
        int id=pending;
        pending=-1;
        return id;
    }
    public synchronized int close(){
        closed=true;
        return take();
    }
}
