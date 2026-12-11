package com.drivebridge.launcher.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import com.drivebridge.launcher.LauncherActivity;
import com.drivebridge.launcher.ui.SettingsPanel;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

/** QA-only: inspect real view lifecycle and exercise the actual settings controls. */
public final class LazySettingsProbe extends Instrumentation {
    private final StringBuilder evidence=new StringBuilder();
    private void require(boolean value,String label){
        if(!value)throw new AssertionError(label);
        evidence.append("VERIFIED ").append(label).append('\n');
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private Object value(Field f,Object obj){
        try{return f.get(obj);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private Switch clock(View root){
        if(root instanceof Switch s && s.getText().toString().contains("24"))return s;
        if(root instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++){
                Switch found=clock(group.getChildAt(i));
                if(found!=null)return found;
            }
        return null;
    }
    @Override public void onStart(){
        Bundle report=new Bundle();
        try{
            Context context=getTargetContext();
            var prefs=context.getSharedPreferences("launcher",Context.MODE_PRIVATE);
            prefs.edit().putBoolean("clock_24h",false).commit();
            LauncherActivity activity=(LauncherActivity)startActivitySync(new Intent(context,LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Field panel=LauncherActivity.class.getDeclaredField("settings");
            panel.setAccessible(true);
            Field loaded=LauncherActivity.class.getDeclaredField("appsLoaded");
            loaded.setAccessible(true);
            long deadline=SystemClock.elapsedRealtime()+20000;
            while(SystemClock.elapsedRealtime()<deadline){
                var ready=new AtomicReference<Boolean>();
                runOnMainSync(()->ready.set((Boolean)value(loaded,activity)));
                if(ready.get())break;
                SystemClock.sleep(100);
            }
            runOnMainSync(()->{
                require((Boolean)value(loaded,activity),"catalog_loaded");
                require(value(panel,activity)==null,"settings_not_created_on_startup");
                activity.settings();
                SettingsPanel first=(SettingsPanel)value(panel,activity);
                require(first!=null&&first.isShown(),"settings_created_on_first_open");
                Switch control=clock(first);
                require(control!=null&&!control.isChecked(),"initial_clock_value_correct");
                control.performClick();
                require(prefs.getBoolean("clock_24h",false),"real_control_persists_preference");
                activity.home();
                require(!first.isShown(),"settings_hidden_on_home");
                prefs.edit().putBoolean("clock_24h",false).commit();
                activity.settings();
                SettingsPanel reopened=(SettingsPanel)value(panel,activity);
                require(first==reopened&&reopened.isShown(),"settings_instance_reused");
                Switch refreshed=clock(reopened);
                require(refreshed!=null&&!refreshed.isChecked(),"reopened_settings_reflect_latest_preferences");
                activity.finish();
            });
            report.putString("stream","\n"+evidence+"ALL LAZY SETTINGS CHECKS PASSED\n");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable error){
            report.putString("stream","\n"+evidence+"FAILED "+android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,report);
        }
    }
}
