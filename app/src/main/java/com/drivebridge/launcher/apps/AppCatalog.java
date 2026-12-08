package com.drivebridge.launcher.apps;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.text.TextUtils;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Lists apps the host is allowed to open: exported, enabled MAIN/LAUNCHER activities without a permission. */
public final class AppCatalog {
    /** The host app and known desktop profiles are never offered as targets. */
    private static final Set<String> EXCLUDED = Set.of("com.headswap.desk", "ru.drivedeck.headswap");

    private AppCatalog() {}

    /** Call on a worker thread. */
    public static List<AppEntry> load(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> matches = pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0));
        List<AppEntry> entries = new ArrayList<>(matches.size());
        Set<String> seen = new HashSet<>();
        for (ResolveInfo match : matches) {
            ActivityInfo info = match.activityInfo;
            if (info == null || !info.exported || !info.enabled || info.applicationInfo == null ||
                    !info.applicationInfo.enabled || !TextUtils.isEmpty(info.permission) ||
                    info.packageName.equals(context.getPackageName()) || EXCLUDED.contains(info.packageName)) continue;
            ComponentName component = new ComponentName(info.packageName, info.name);
            if (!seen.add(component.flattenToString())) continue;
            CharSequence label = match.loadLabel(pm);
            entries.add(new AppEntry(component, label == null ? info.packageName : label.toString()));
        }
        Collator collator = Collator.getInstance(Locale.getDefault());
        collator.setStrength(Collator.PRIMARY);
        Collections.sort(entries, (a, b) -> collator.compare(a.label, b.label));
        return entries;
    }

    public static Set<String> keys(List<AppEntry> entries) {
        Set<String> keys = new HashSet<>();
        for (AppEntry entry : entries) keys.add(entry.key);
        return keys;
    }

    /** Only approved MAIN/LAUNCHER entries may be selected, never an INFO-only activity. */
    public static String selectPackageKey(Set<String> approved, String packageName, String preferredKey) {
        if (packageName == null || packageName.isEmpty()) return null;
        String prefix = packageName + "/";
        if (preferredKey != null && preferredKey.startsWith(prefix) && approved.contains(preferredKey))
            return preferredKey;
        String only = null;
        for (String key : approved) {
            if (!key.startsWith(prefix)) continue;
            if (only != null) return null; // Ambiguous: retain the ordinary app drawer choice.
            only = key;
        }
        return only;
    }

    public static AppEntry find(List<AppEntry> entries, String key) {
        if (key == null) return null;
        for (AppEntry entry : entries) if (entry.key.equals(key)) return entry;
        return null;
    }
}
