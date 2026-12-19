package com.drivebridge.launcher.voice;

/** Main-thread gate shared by consecutive panels. A finished download cannot overwrite a retry. */
final class NanoRequest {
    private long revision;
    private boolean busy;

    long begin() {
        if(busy)return 0;
        busy=true;
        return ++revision;
    }

    boolean active(long token) { return busy && token==revision; }

    boolean finish(long token) {
        if(!active(token))return false;
        busy=false;
        return true;
    }
}
