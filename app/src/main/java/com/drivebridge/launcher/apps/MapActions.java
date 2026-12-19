package com.drivebridge.launcher.apps;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import com.drivebridge.launcher.core.CatalogIndex;
import com.drivebridge.launcher.core.NavigationPlan;
import com.drivebridge.launcher.core.VoiceCommand;
import com.drivebridge.launcher.settings.Prefs;

/** Resolve against the current launcher inventory. Do not send queries to a system chooser. */
public final class MapActions {
    private MapActions() {}

    private static NavigationPlan.Provider provider(AppEntry entry) {
        return entry==null?null:new NavigationPlan.Provider(entry.key,entry.component.getPackageName(),entry.label);
    }

    public static NavigationPlan.Result resolve(VoiceCommand command,Prefs prefs,CatalogIndex<AppEntry> catalog) {
        ComponentName choice=prefs.navigationApp();
        String key=choice==null?null:choice.flattenToString();
        AppEntry google=null;
        if(key==null || !command.appName().isEmpty()) {
            for(AppEntry entry:catalog.entries()) {
                if(NavigationPlan.GOOGLE_MAPS.equals(entry.component.getPackageName())) {
                    google=entry;
                    break;
                }
            }
        }
        return NavigationPlan.resolve(command,key,provider(catalog.find(key)),provider(google),prefs::place);
    }

    public static Intent intent(NavigationPlan plan) {
        return new Intent(Intent.ACTION_VIEW,Uri.parse(plan.uri(Uri::encode)));
    }

    /** Check the package-specific public activity before Host launch and again before sharing data. */
    public static ComponentName handler(PackageManager pm,Intent request,String packageName) {
        try {
            var query=new Intent(request).setComponent(null).setPackage(packageName);
            var resolved=pm.resolveActivity(query,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY));
            var info=resolved==null?null:resolved.activityInfo;
            if(info==null || !info.enabled || !info.exported || info.applicationInfo==null
                    || !info.applicationInfo.enabled || !android.text.TextUtils.isEmpty(info.permission)
                    || !packageName.equals(info.packageName))return null;
            return new ComponentName(info.packageName,info.name);
        } catch(SecurityException | IllegalArgumentException unavailable) {
            return null;
        }
    }
}
