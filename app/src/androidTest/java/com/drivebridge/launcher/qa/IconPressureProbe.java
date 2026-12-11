package com.drivebridge.launcher.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.LruCache;
import android.widget.ImageView;
import com.drivebridge.launcher.apps.IconCache;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** QA only: actual Android cache and worker pipeline with controlled trim callbacks.
 * Distinct nonexistent components exercise the real platform fallback drawable.
 * This is not an OS-wide low-memory stress test or measurement of real icon bytes.
 */
public final class IconPressureProbe extends Instrumentation {
    private final StringBuilder evidence=new StringBuilder();
    private IconCache icons;
    private LruCache<?,?> cache;
    private final List<ImageView> targets=new ArrayList<>();
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void require(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        evidence.append("VERIFIED ").append(label).append('\n');
    }
    private void load(Context context,int start,int count)throws Exception{
        runOnMainSync(()->{
            targets.clear();
            for(int i=start;i<start+count;i++){
                ImageView view=new ImageView(context);
                targets.add(view);
                icons.into(view,new ComponentName(context.getPackageName(),"qa.missing.Icon"+i));
            }
        });
        long end=SystemClock.elapsedRealtime()+30000;
        while(SystemClock.elapsedRealtime()<end){
            var complete=new java.util.concurrent.atomic.AtomicBoolean();
            runOnMainSync(()->complete.set(targets.stream().allMatch(v->v.getDrawable()!=null)));
            if(complete.get())return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Icon requests did not complete");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context context=getTargetContext();
            runOnMainSync(()->icons=new IconCache(context));
            Field field=IconCache.class.getDeclaredField("cache");
            field.setAccessible(true);
            cache=(LruCache<?,?>)field.get(icons);
            load(context,0,180);
            require(cache.maxSize()==160&&cache.size()==160,"normal_cache_160");
            runOnMainSync(()->icons.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW));
            require(cache.maxSize()==40&&cache.size()==40,"low_trim_reduces_actual_capacity");
            load(context,180,100);
            require(cache.maxSize()==40&&cache.size()==40,"new_requests_cannot_refill_to_160");
            runOnMainSync(()->icons.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL));
            require(cache.size()==0,"critical_trim_evicts_cache");
            load(context,280,50);
            require(cache.size()==0,"critical_requests_render_without_cache_admission");
            runOnMainSync(()->icons.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW));
            load(context,330,50);
            require(cache.size()==0,"low_signal_cannot_undo_critical_pressure");
            runOnMainSync(()->icons.foreground(false));
            load(context,380,50);
            require(cache.size()==0,"hidden_requests_do_not_repopulate_cache");
            runOnMainSync(()->icons.foreground(true));
            load(context,430,180);
            require(cache.maxSize()==160&&cache.size()==160,"foreground_recovers_normal_capacity");
            runOnMainSync(()->icons.shutdown());
            require(cache.size()==0,"shutdown_releases_cache");
            result.putString("stream","\n"+evidence+"ALL ICON PRESSURE CHECKS PASSED\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable error){
            result.putString("stream","\n"+evidence+"FAILED "+android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
