package com.drivebridge.launcher.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.LocaleList;
import java.util.Locale;
import java.util.List;
import java.util.HashSet;
import com.drivebridge.launcher.apps.AppCatalog;
import com.drivebridge.launcher.apps.AppEntry;

public final class LocalizedCatalogProbe extends Instrumentation {
    private final StringBuilder evidence=new StringBuilder();
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void require(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
        evidence.append("VERIFIED ").append(name).append('\n');
    }
    @Override public void onStart(){
        Bundle report=new Bundle();
        try{
            Context context=getTargetContext();
            Configuration ar=new Configuration();
            ar.setLocales(new LocaleList(Locale.forLanguageTag("ar-JO")));
            Context arabic=context.createConfigurationContext(ar);
            String fixture=getContext().getPackageName();
            ComponentName localized=new ComponentName(fixture,"com.drivebridge.launcher.qa.LabelFixtureActivity");
            ComponentName literal=new ComponentName(fixture,"com.drivebridge.launcher.qa.LiteralLabelFixture");
            var pm=arabic.getPackageManager();
            var info=pm.getActivityInfo(localized,PackageManager.ComponentInfoFlags.of(0));
            var resources=pm.getResourcesForApplication(info.applicationInfo,ar);
            require("اسم عربي للاختبار".contentEquals(resources.getText(info.labelRes)),"fixture_has_distinct_arabic_resource");
            require("ar".equals(arabic.getResources().getConfiguration().getLocales().get(0).getLanguage()),"arabic_configuration_active");
            List<AppEntry> entries=AppCatalog.load(arabic);
            AppEntry translated=AppCatalog.find(entries,localized.flattenToString());
            require(translated!=null&&"English Fixture".equals(translated.label),"actual_catalog_english_resource");
            AppEntry unchanged=AppCatalog.find(entries,literal.flattenToString());
            require(unchanged!=null&&"Literal Fixture".equals(unchanged.label),"literal_label_preserved");
            var keys=new HashSet<String>();
            boolean unique=true;
            boolean selfExcluded=true;
            for(AppEntry entry:entries){
                unique&=keys.add(entry.key);
                selfExcluded&=!context.getPackageName().equals(entry.component.getPackageName());
            }
            require(unique,"unique_component_keys");
            require(selfExcluded,"self_package_excluded");
            var again=AppCatalog.load(arabic);
            require(entries.stream().map(e->e.key+"="+e.label).toList().equals(again.stream().map(e->e.key+"="+e.label).toList()),"repeat_catalog_order_and_labels_stable");
            require("ar".equals(arabic.getResources().getConfiguration().getLocales().get(0).getLanguage()),"caller_locale_not_modified");
            var labels=new com.drivebridge.launcher.core.CatalogLabelCache(256,120000L);
            var cold=AppCatalog.load(arabic,labels);
            int count=labels.size();
            require(count>0&&count<=256,"actual_scan_caches_bounded_strings");
            var warm=AppCatalog.load(arabic,labels);
            require(cold.stream().map(e->e.key+"="+e.label).toList().equals(warm.stream().map(e->e.key+"="+e.label).toList()),"cached_scan_matches_uncached_labels");
            require(entries.stream().map(e->e.key+"="+e.label).toList().equals(warm.stream().map(e->e.key+"="+e.label).toList()),"cached_scan_matches_original_catalog");
            require("English Fixture".equals(AppCatalog.find(warm,localized.flattenToString()).label),"cached_english_fixture_preserved");
            require("Literal Fixture".equals(AppCatalog.find(warm,literal.flattenToString()).label),"cached_literal_fixture_preserved");
            labels.clear();
            require(labels.size()==0,"cache_invalidation_clears_strings");
            var refreshed=AppCatalog.load(arabic,labels);
            require(labels.size()>0&&refreshed.stream().map(e->e.key+"="+e.label).toList().equals(warm.stream().map(e->e.key+"="+e.label).toList()),"fresh_scan_after_invalidation");
            report.putString("stream","\n"+evidence+"ALL LOCALIZED CATALOG CHECKS PASSED\n");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable error){
            report.putString("stream","\n"+evidence+"FAILED "+android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,report);
        }
    }
}
