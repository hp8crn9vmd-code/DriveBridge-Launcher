package com.drivebridge.launcher.settings;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import com.drivebridge.launcher.core.ReleaseIntegrity;
import java.io.*;
import java.security.MessageDigest;

/** App-private self-update session. Android remains the installer and must obtain user consent. */
public final class UpdateInstaller {
    private UpdateInstaller(){}
    public record Preparation(UpdateDownload.Result result,int sessionId){}
    public static Preparation prepare(Context context,String tag){
        if(!context.getPackageManager().canRequestPackageInstalls())return new Preparation(UpdateDownload.Result.UNAVAILABLE,-1);
        int[] id={-1};
        UpdateDownload.Result result=UpdateDownload.verifyLatest(context,tag,(apk,size,hash)->id[0]=stage(context,apk,size,hash));
        if(result!=UpdateDownload.Result.VERIFIED&&id[0]>=0){abandon(context,id[0]);id[0]=-1;}
        return new Preparation(result,id[0]);
    }

    static int stage(Context context,File apk,long size,String expectedHash)throws Exception{
        var installer=context.getPackageManager().getPackageInstaller();
        var params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setSize(size);
        params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id=installer.createSession(params);
        boolean complete=false;
        try(var session=installer.openSession(id)){
            var digest=MessageDigest.getInstance("SHA-256");
            try(var in=new FileInputStream(apk);var out=session.openWrite("base.apk",0,size)){
                long total=0;
                byte[] buffer=new byte[16384];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new IOException("Interrupted");
                    total+=n;
                    if(total>size||total>ReleaseIntegrity.MAX_APK_BYTES)throw new IOException("Unexpected size");
                    digest.update(buffer,0,n);
                    out.write(buffer,0,n);
                }
                if(total!=size||!ReleaseIntegrity.matchesHash(expectedHash,hex(digest.digest())))throw new IOException("Verified bytes changed");
                session.fsync(out);
            }
            // Verify the exact bytes in the platform-owned staging session.
            try(var staged=session.openRead("base.apk")){
                if(!ReleaseIntegrity.matchesHash(expectedHash,ReleaseIntegrity.sha256(staged,size)))throw new IOException("Staged bytes changed");
            }
            complete=true;
            return id;
        }finally{if(!complete)abandon(context,id);}
    }

    public static void commit(Context context,int id)throws Exception{
        if(!context.getPackageManager().canRequestPackageInstalls())throw new SecurityException("Install permission not granted");
        var installer=context.getPackageManager().getPackageInstaller();
        var info=installer.getSessionInfo(id);
        if(info==null||!context.getPackageName().equals(info.getAppPackageName()))throw new SecurityException("Not a self-update session");
        Intent intent=new Intent(context,UpdateResultReceiver.class)
                .setAction(UpdateResultReceiver.ACTION)
                .setData(android.net.Uri.parse("drivebridge-update://session/"+id));
        PendingIntent pending=PendingIntent.getBroadcast(context,id,intent,PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        try(var session=installer.openSession(id)){
            session.commit(pending.getIntentSender());
        }catch(Exception failed){pending.cancel();throw failed;}
    }

    public static void abandon(Context context,int id){
        if(id<0)return;
        Intent intent=new Intent(context,UpdateResultReceiver.class).setAction(UpdateResultReceiver.ACTION)
                .setData(android.net.Uri.parse("drivebridge-update://session/"+id));
        PendingIntent pending=PendingIntent.getBroadcast(context,id,intent,PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_NO_CREATE);
        if(pending!=null)pending.cancel();
        try{context.getPackageManager().getPackageInstaller().abandonSession(id);}catch(RuntimeException ignored){}
    }

    private static String hex(byte[] bytes){
        StringBuilder out=new StringBuilder(bytes.length*2);
        for(byte b:bytes){int n=b&255;out.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}
        return out.toString();
    }
}
