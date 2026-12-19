package com.drivebridge.launcher.apps;

import android.content.ComponentName;

/** One launchable activity. Icons are loaded separately through {@link IconCache}. */
public final class AppEntry {
    public final ComponentName component;
    public final String label;
    public final String key;

    public final String qualifier;

    public AppEntry(ComponentName component, String label) {
        this(component, label, null);
    }

    AppEntry(ComponentName component, String label, String qualifier) {
        this.qualifier = qualifier;
        this.component = component;
        this.label = label;
        this.key = component.flattenToString();
    }

    @Override public String toString() { return qualifier == null ? label : label + " · " + qualifier; }
}
