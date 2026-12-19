package com.drivebridge.launcher.core;

/** One owner for the dock, even while a Host window is pending or covers only part of Home. */
public enum DockMode {
    RECEIVER, REGULAR;

    public static DockMode choose(boolean board,boolean home,boolean target,
                                  boolean splitRequested,boolean splitPending,boolean catalog) {
        return board && home && !target && !splitRequested && !splitPending && !catalog
                ? RECEIVER : REGULAR;
    }
}
