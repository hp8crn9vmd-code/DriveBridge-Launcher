package com.drivebridge.launcher.settings;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Non-exported explicit receiver; never starts an Activity from the background.
 * The phone settings UI consumes the system confirmation only after a fresh user tap.
 */
public final class UpdateResultReceiver extends BroadcastReceiver {
    public static final String ACTION="com.drivebridge.launcher.UPDATE_RESULT";
    private static int owner=-1;
    private static int status=Integer.MIN_VALUE;
    private static Intent confirmation;
    public static synchronized void track(int id){
        owner=id;status=Integer.MIN_VALUE;confirmation=null;
    }
    public static synchronized int status(int id){return id==owner?status:Integer.MIN_VALUE;}
    public static synchronized boolean hasConfirmation(int id){
        return id==owner&&status==PackageInstaller.STATUS_PENDING_USER_ACTION&&confirmation!=null;
    }
    public static synchronized Intent takeConfirmation(int id){
        if(id!=owner||status!=PackageInstaller.STATUS_PENDING_USER_ACTION||confirmation==null)return null;
        Intent result=confirmation;confirmation=null;return result;
    }
    public static synchronized void forget(int id){if(id==owner){owner=-1;status=Integer.MIN_VALUE;confirmation=null;}}
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!ACTION.equals(intent.getAction())||intent.getData()==null)return;
        int id=intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1);
        if(id<0||!Integer.toString(id).equals(intent.getData().getLastPathSegment()))return;
        synchronized(UpdateResultReceiver.class){
            if(id!=owner||(status!=Integer.MIN_VALUE&&status!=PackageInstaller.STATUS_PENDING_USER_ACTION))return;
            status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
            confirmation=status==PackageInstaller.STATUS_PENDING_USER_ACTION?
                    intent.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class):null;
        }
    }
}
