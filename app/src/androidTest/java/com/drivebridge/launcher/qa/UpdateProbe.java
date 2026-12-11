package com.drivebridge.launcher.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import com.drivebridge.launcher.settings.ApkUpdateVerifier;
import com.drivebridge.launcher.core.ReleaseIntegrity;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import static com.drivebridge.launcher.settings.ApkUpdateVerifier.Result.*;

/** QA-only instrumentation against a non-debuggable installed release and real signed archives. */
public final class UpdateProbe extends Instrumentation {
    private final StringBuilder evidence=new StringBuilder();
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private File stage(Context target,String name)throws Exception{
        File file=new File(target.getCacheDir(),name);
        try(var in=getContext().getAssets().open(name);var out=new FileOutputStream(file)){in.transferTo(out);}
        return file;
    }
    private String checksum(File file,String tag)throws Exception{
        try(var in=new FileInputStream(file)){
            return ReleaseIntegrity.sha256(in,file.length())+"  DriveBridge-Launcher-"+tag+".apk\n";
        }
    }
    private void check(String label,boolean condition){
        if(!condition)throw new AssertionError(label);
        evidence.append("VERIFIED ").append(label).append('\n');
    }
    @Override public void onStart(){
        Bundle report=new Bundle();
        Context target=getTargetContext();
        File good=null,wrong=null,old=null,changed=null,external=null;
        try{
            var installed=target.getPackageManager().getPackageInfo(target.getPackageName(),0);
            check("installed_non_debuggable_v0_2_0",installed.getLongVersionCode()==2&&"0.2.0".equals(installed.versionName)
                &&(installed.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0);
            good=stage(target,"good.apk");
            wrong=stage(target,"wrong.apk");
            old=stage(target,"old.apk");
            String hash=checksum(good,"v0.2.1");
            check("real_same_signer_newer_apk",ApkUpdateVerifier.verify(target,good,good.length(),hash,"v0.2.1")==VERIFIED);
            check("real_wrong_signer_with_correct_checksum",ApkUpdateVerifier.verify(target,wrong,wrong.length(),checksum(wrong,"v0.2.1"),"v0.2.1")==INVALID_IDENTITY);
            check("real_same_version_rejected",ApkUpdateVerifier.verify(target,old,old.length(),checksum(old,"v0.2.0"),"v0.2.0")==INVALID_IDENTITY);
            check("release_tag_mismatch",ApkUpdateVerifier.verify(target,good,good.length(),checksum(good,"v0.2.2"),"v0.2.2")==INVALID_IDENTITY);
            check("duplicate_checksum_rejected",ApkUpdateVerifier.verify(target,good,good.length(),hash+hash,"v0.2.1")==INVALID_CHECKSUM);
            check("wrong_length_rejected",ApkUpdateVerifier.verify(target,good,good.length()+1,hash,"v0.2.1")==INVALID_CHECKSUM);
            changed=stage(target,"tampered.apk");
            check("tampered_bytes_original_checksum",ApkUpdateVerifier.verify(target,changed,changed.length(),hash,"v0.2.1")==INVALID_CHECKSUM);
            check("tampered_bytes_recomputed_checksum",ApkUpdateVerifier.verify(target,changed,changed.length(),checksum(changed,"v0.2.1"),"v0.2.1")!=VERIFIED);
            external=new File(target.getFilesDir(),"outside.apk");
            Files.copy(good.toPath(),external.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            check("outside_private_cache_rejected",ApkUpdateVerifier.verify(target,external,external.length(),hash,"v0.2.1")==INVALID_CHECKSUM);
            report.putString("stream","\n"+evidence+"ALL APK INTEGRITY CHECKS PASSED\n");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable error){
            report.putString("stream","\n"+evidence+"FAILED "+android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,report);
        }finally{
            for(File file:new File[]{good,wrong,old,changed,external})if(file!=null)file.delete();
        }
    }
}
