package com.drivebridge.launcher.apps;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.SystemClock;
import com.drivebridge.launcher.core.AppLabels;
import com.drivebridge.launcher.core.CatalogLabelCache;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import com.drivebridge.launcher.ui.EnglishUi;
import android.text.TextUtils;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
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
        return load(context,null);
    }

    /** Always query current launchable activities; only successful resource strings may be reused. */
    public static List<AppEntry> load(Context context, CatalogLabelCache labels) {
        PackageManager pm = context.getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> matches = pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0));
        List<AppEntry> entries = new ArrayList<>(matches.size());
        Set<String> seen = new HashSet<>();
        Map<String, Resources> englishResources = new HashMap<>();
        LabelScan labelScan = new LabelScan(context,pm,labels);
        Configuration english = new Configuration();
        english.setLocales(new LocaleList(Locale.ENGLISH));
        english.setLayoutDirection(Locale.ENGLISH);
        for (ResolveInfo match : matches) {
            ActivityInfo info = match.activityInfo;
            if (info == null || !info.exported || !info.enabled || info.applicationInfo == null ||
                    !info.applicationInfo.enabled || !TextUtils.isEmpty(info.permission) ||
                    info.packageName.equals(context.getPackageName()) || EXCLUDED.contains(info.packageName)) continue;
            ComponentName component = new ComponentName(info.packageName, info.name);
            if (!seen.add(component.flattenToString())) continue;
            CharSequence label = englishLabel(context, pm, match, englishResources, english,labelScan);
            entries.add(new AppEntry(component, label == null ? info.packageName : label.toString()));
        }
        Collator collator = Collator.getInstance(Locale.ENGLISH);
        collator.setStrength(Collator.PRIMARY);
        Collections.sort(entries, (a, b) -> {
            int order = collator.compare(a.label, b.label);
            return order == 0 ? a.key.compareTo(b.key) : order;
        });
        Map<String, String> qualifiers = AppLabels.qualifiers(entries, app -> app.key, app -> app.label);
        entries.replaceAll(app -> qualifiers.containsKey(app.key)
                ? new AppEntry(app.component, app.label, qualifiers.get(app.key)) : app);
        return entries;
    }

    /** Prefer the app author's English label resource; preserve literal and unavailable labels. */
    private static CharSequence englishLabel(Context context, PackageManager pm, ResolveInfo match,
                                            Map<String, Resources> resources, Configuration english, LabelScan scan) {
        ActivityInfo info = match.activityInfo;
        if (match.nonLocalizedLabel != null) return match.nonLocalizedLabel;
        CharSequence label = englishText(context, pm, resources, english, info.applicationInfo,
                match.resolvePackageName != null ? match.resolvePackageName : info.packageName, match.labelRes,scan);
        if (!TextUtils.isEmpty(label)) return label;
        if (info.nonLocalizedLabel != null) return info.nonLocalizedLabel;
        label = englishText(context, pm, resources, english, info.applicationInfo, info.packageName, info.labelRes,scan);
        if (!TextUtils.isEmpty(label)) return label;
        if (info.applicationInfo.nonLocalizedLabel != null) return info.applicationInfo.nonLocalizedLabel;
        label = englishText(context, pm, resources, english, info.applicationInfo, info.packageName, info.applicationInfo.labelRes,scan);
        return !TextUtils.isEmpty(label) ? label : match.loadLabel(pm);
    }

    private static CharSequence englishText(Context context, PackageManager pm, Map<String, Resources> cache,
                                           Configuration english, ApplicationInfo owner, String packageName, int id, LabelScan scan) {
        if (id == 0 || packageName == null) return null;
        CatalogLabelCache.Key key=scan.key(owner,packageName,id);
        String remembered=scan.get(key);
        if(remembered!=null)return remembered;
        try {
            Resources resources = cache.get(packageName);
            if (resources == null) {
                // API 31+: localized resources without creating two Context objects per package.
                // Preserve a narrow fallback for vendor implementations lacking the public overload.
                try {
                    ApplicationInfo app = packageName.equals(owner.packageName) ? owner :
                            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0));
                    resources = pm.getResourcesForApplication(app, new Configuration(english));
                } catch (UnsupportedOperationException unavailable) {
                    resources = EnglishUi.wrap(context.createPackageContext(packageName, 0)).getResources();
                }
                cache.put(packageName, resources);
            }
            CharSequence value=resources.getText(id);
            if(value!=null)scan.put(key,value.toString());
            return value;
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException | SecurityException unavailable) {
            return null;
        }
    }

    /** Per-scan package metadata; no long-lived package or Resources references. */
    private static final class LabelScan {
        private final PackageManager pm;
        private final CatalogLabelCache cache;
        private final long generation;
        private final String configuration;
        private final Map<String,PackageInfo> packages=new HashMap<>();
        LabelScan(Context context,PackageManager pm,CatalogLabelCache cache){
            this.pm=pm;this.cache=cache;
            generation=cache==null?-1:cache.generation();
            configuration=context.getResources().getConfiguration().toString()+"|"+Resources.getSystem().getConfiguration();
        }
        CatalogLabelCache.Key key(ApplicationInfo owner,String pkg,int id){
            // Cross-package resolve labels may have different overlay/ownership semantics.
            if(cache==null||!pkg.equals(owner.packageName))return null;
            if(!packages.containsKey(pkg)){
                PackageInfo info=null;
                try{info=pm.getPackageInfo(pkg,PackageManager.PackageInfoFlags.of(0));}
                catch(PackageManager.NameNotFoundException|SecurityException unavailable){}
                packages.put(pkg,info);
            }
            PackageInfo info=packages.get(pkg);
            if(info==null||info.applicationInfo==null||info.lastUpdateTime<=0)return null;
            ApplicationInfo current=info.applicationInfo;
            String paths=paths(owner);
            if(!paths.equals(paths(current)))return null;
            return new CatalogLabelCache.Key(pkg,info.getLongVersionCode(),info.lastUpdateTime,paths,id,configuration);
        }
        private static String paths(ApplicationInfo info){
            return info.sourceDir+"|"+info.publicSourceDir+"|"+
                    java.util.Arrays.toString(info.splitSourceDirs)+"|"+java.util.Arrays.toString(info.splitPublicSourceDirs);
        }
        String get(CatalogLabelCache.Key key){return cache==null?null:cache.get(key,generation,SystemClock.elapsedRealtime());}
        void put(CatalogLabelCache.Key key,String text){if(cache!=null)cache.put(key,text,generation,SystemClock.elapsedRealtime());}
    }

    public static Set<String> keys(List<AppEntry> entries) {
        Set<String> keys = new HashSet<>();
        for (AppEntry entry : entries) keys.add(entry.key);
        return keys;
    }

    public static AppEntry find(List<AppEntry> entries, String key) {
        if (key == null) return null;
        for (AppEntry entry : entries) if (entry.key.equals(key)) return entry;
        return null;
    }
}
