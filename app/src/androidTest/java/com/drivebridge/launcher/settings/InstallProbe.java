package com.drivebridge.launcher.settings;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import com.drivebridge.launcher.core.ReleaseIntegrity;
import com.drivebridge.launcher.PhoneSettingsActivity;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicReference;

/** QA-only: production installer, real signed fixtures, actual Android consent UI. */
public final class InstallProbe extends Instrumentation {
    private static final String LOG="DBInstallQA";
    private static final String LAYOUT="v5;FAVORITES,1,1;CLOCK,1,0;NAVIGATION,1,0;WEATHER,0,0;MUSIC,1,1;VOICE,0,0;CONNECTION,0,0;PHONE,0,0";
    private String mode;
    private final StringBuilder evidence=new StringBuilder();
    @Override public void onCreate(Bundle args){super.onCreate(args);mode=args.getString("mode","deny");start();}
    private void mark(String value){evidence.append("VERIFIED ").append(value).append('\n');Log.i(LOG,"VERIFIED "+value);}
    private void require(boolean value,String name){if(!value)throw new AssertionError(name);mark(name);}
    @Override public void onStart(){
        Bundle report=new Bundle();
        Context target=getTargetContext();
        int id=-1;
        File file=null;
        try{
            var pm=target.getPackageManager();
            var prefs=target.getSharedPreferences("launcher",Context.MODE_PRIVATE);
            var info=pm.getPackageInfo(target.getPackageName(),0);
            if("deny".equals(mode)){
                require(!pm.canRequestPackageInstalls(),"permission_denied");
                var preparation=UpdateInstaller.prepare(target,"v0.2.1");
                require(preparation.sessionId()==-1&&preparation.result()==UpdateDownload.Result.UNAVAILABLE,"denied_preparation_refused");
                boolean refused=false;
                try{UpdateInstaller.commit(target,-1);}catch(SecurityException expected){refused=true;}
                require(refused,"denied_commit_refused");
            }else if("handoff".equals(mode)){
                require(pm.canRequestPackageInstalls(),"handoff_permission_granted");
                file=new File(target.getCacheDir(),"qa-handoff.apk");
                try(var in=getContext().getAssets().open("good.apk");var out=new FileOutputStream(file)){in.transferTo(out);}
                String hash;
                try(var in=new FileInputStream(file)){hash=ReleaseIntegrity.sha256(in,file.length());}
                require(ApkUpdateVerifier.verify(target,file,file.length(),hash+"  DriveBridge-Launcher-v0.2.1.apk\n","v0.2.1")==ApkUpdateVerifier.Result.VERIFIED,"handoff_real_candidate_verified");
                var installer=pm.getPackageInstaller();
                var handoff=new com.drivebridge.launcher.core.InstallHandoff();
                id=UpdateInstaller.stage(target,file,file.length(),hash);
                require(handoff.offer(id)&&installer.getSessionInfo(id)!=null,"handoff_owns_real_staged_session");
                int abandoned=handoff.close();
                require(abandoned==id&&handoff.take()==-1,"close_transfers_undelivered_session");
                UpdateInstaller.abandon(target,abandoned);
                long deadline=SystemClock.elapsedRealtime()+8000;
                while(installer.getSessionInfo(abandoned)!=null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(150);
                require(installer.getSessionInfo(abandoned)==null,"undelivered_real_session_abandoned");
                id=-1;
                id=UpdateInstaller.stage(target,file,file.length(),hash);
                require(!handoff.offer(id),"closed_handoff_rejects_late_worker");
                UpdateInstaller.abandon(target,id);
                deadline=SystemClock.elapsedRealtime()+8000;
                while(installer.getSessionInfo(id)!=null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(150);
                require(installer.getSessionInfo(id)==null,"late_real_session_abandoned");
                id=-1;
                require(pm.getPackageInfo(target.getPackageName(),0).getLongVersionCode()==2,"handoff_cleanup_never_installs");
            }else if("check".equals(mode)){
                require(info.getLongVersionCode()==3&&"0.2.1".equals(info.versionName),"real_upgrade_installed");
                require(prefs.getBoolean("clock_24h",false)&&LAYOUT.equals(prefs.getString("home_widget_layout","")),"preferences_preserved_after_upgrade");
            }else{
                require(info.getLongVersionCode()==2,"old_version_installed");
                require(pm.canRequestPackageInstalls(),"permission_granted");
                if("cancel".equals(mode)){
                    require(prefs.edit().putBoolean("clock_24h",true).putString("home_widget_layout",LAYOUT).commit(),"fixture_preferences_saved");
                }else require(prefs.getBoolean("clock_24h",false)&&LAYOUT.equals(prefs.getString("home_widget_layout","")),"preferences_preserved_before_approval");
                file=new File(target.getCacheDir(),"qa-candidate.apk");
                try(var in=getContext().getAssets().open("good.apk");var out=new FileOutputStream(file)){in.transferTo(out);}
                String hash;
                try(var in=new FileInputStream(file)){hash=ReleaseIntegrity.sha256(in,file.length());}
                String manifest=hash+"  DriveBridge-Launcher-v0.2.1.apk\n";
                require(ApkUpdateVerifier.verify(target,file,file.length(),manifest,"v0.2.1")==ApkUpdateVerifier.Result.VERIFIED,"real_candidate_verified");
                var installer=pm.getPackageInstaller();
                java.util.Set<Integer> existing=new java.util.HashSet<>();
                for(var sessionInfo:installer.getMySessions())existing.add(sessionInfo.getSessionId());
                boolean badRejected=false;
                try{
                    int unexpected=UpdateInstaller.stage(target,file,file.length(),"0".repeat(64));
                    UpdateInstaller.abandon(target,unexpected);
                }catch(java.io.IOException expected){
                    if(!"Verified bytes changed".equals(expected.getMessage()))throw expected;
                    badRejected=true;
                }
                require(badRejected,"changed_stage_digest_rejected");
                // Android can retire an earlier cancelled session asynchronously.
                // Compare identities, not total count, and allow platform cleanup to settle.
                long cleanupDeadline=SystemClock.elapsedRealtime()+8000;
                java.util.Set<Integer> unexpectedSessions=new java.util.HashSet<>();
                do{
                    unexpectedSessions.clear();
                    for(var sessionInfo:installer.getMySessions())
                        if(!existing.contains(sessionInfo.getSessionId()))unexpectedSessions.add(sessionInfo.getSessionId());
                    if(unexpectedSessions.isEmpty())break;
                    SystemClock.sleep(150);
                }while(SystemClock.elapsedRealtime()<cleanupDeadline);
                Log.i(LOG,"Session cleanup: before="+existing+"; unexpected="+unexpectedSessions);
                require(unexpectedSessions.isEmpty(),"changed_stage_rejected_and_abandoned");
                id=UpdateInstaller.stage(target,file,file.length(),hash);
                require(pm.getPackageInstaller().getSessionInfo(id)!=null,"real_session_staged");
                final int session=id;
                Intent launch=new Intent(target,PhoneSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity foreground=startActivitySync(launch);
                UpdateResultReceiver.track(id);
                UpdateInstaller.commit(target,id);
                long deadline=SystemClock.elapsedRealtime()+25000;
                Intent confirmation=null;
                while(SystemClock.elapsedRealtime()<deadline){
                    if(UpdateResultReceiver.hasConfirmation(id)){
                        confirmation=UpdateResultReceiver.takeConfirmation(id);
                        if(confirmation!=null)break;
                    }
                    if(UpdateResultReceiver.status(id)!=Integer.MIN_VALUE&&UpdateResultReceiver.status(id)!=PackageInstaller.STATUS_PENDING_USER_ACTION)break;
                    SystemClock.sleep(150);
                }
                require(confirmation!=null,"android_requires_user_consent");
                require(!UpdateResultReceiver.hasConfirmation(id)&&UpdateResultReceiver.takeConfirmation(id)==null,"confirmation_consumed_once");
                require(pm.getPackageInfo(target.getPackageName(),0).getLongVersionCode()==2,"no_install_before_consent");
                final Intent approvedUi=confirmation;
                runOnMainSync(()->foreground.startActivity(approvedUi));
                mark("system_confirmation_opened");
                deadline=SystemClock.elapsedRealtime()+90000;
                while(SystemClock.elapsedRealtime()<deadline){
                    int status=UpdateResultReceiver.status(session);
                    if("cancel".equals(mode)&&status==PackageInstaller.STATUS_FAILURE_ABORTED){
                        mark("android_reported_cancelled");
                        require(pm.getPackageInfo(target.getPackageName(),0).getLongVersionCode()==2,"cancel_kept_old_version");
                        require(prefs.getBoolean("clock_24h",false)&&LAYOUT.equals(prefs.getString("home_widget_layout","")),"cancel_preserved_preferences");
                        break;
                    }
                    if("approve".equals(mode)&&status==PackageInstaller.STATUS_SUCCESS){
                        mark("android_reported_success");
                        break;
                    }
                    if(status!=Integer.MIN_VALUE&&status!=PackageInstaller.STATUS_PENDING_USER_ACTION)throw new AssertionError("Unexpected installer status "+status);
                    SystemClock.sleep(250);
                }
                require(SystemClock.elapsedRealtime()<deadline,"installer_terminal_response");
            }
            report.putString("stream","\n"+evidence+"ALL INSTALL PROBE CHECKS PASSED\n");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable error){
            Log.e(LOG,"FAILED "+mode,error);
            report.putString("stream","\n"+evidence+"FAILED "+Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,report);
        }finally{
            if(file!=null)file.delete();
            if(id>=0){UpdateResultReceiver.forget(id);UpdateInstaller.abandon(target,id);}
        }
    }
}
