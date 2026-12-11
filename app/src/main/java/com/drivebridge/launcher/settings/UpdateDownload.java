package com.drivebridge.launcher.settings;

import android.content.Context;
import com.drivebridge.launcher.core.ReleaseDownloadPolicy;
import com.drivebridge.launcher.core.ReleaseIntegrity;
import com.drivebridge.launcher.core.ReleaseVersion;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** User-requested verification download. Private temporary files are deleted on every exit.
 * This stage never starts an installer or grants another app access to the APK.
 */
public final class UpdateDownload {
    private UpdateDownload(){}
    public enum Result { VERIFIED, NOT_CURRENT, INVALID, UNAVAILABLE }

    public static Result verifyLatest(Context context,String expectedTag){
        return verifyLatest(context,expectedTag,null);
    }

    /** Called synchronously only while the verified private file still exists. */
    interface VerifiedConsumer { void accept(File apk,long size,String hash) throws Exception; }

    static Result verifyLatest(Context context,String expectedTag,VerifiedConsumer consumer){
        if(!ReleaseDownloadPolicy.validTag(expectedTag))return Result.INVALID;
        File temp=null;
        try{
            // Re-read official metadata to prevent downloading a stale selection.
            String metadata=readText(ReleaseCheck.ENDPOINT,256*1024,false);
            JSONObject release=new JSONObject(metadata);
            if(!expectedTag.equals(release.getString("tag_name"))||release.getBoolean("draft")||release.getBoolean("prerelease"))return Result.NOT_CURRENT;
            String filename="DriveBridge-Launcher-"+expectedTag+".apk";
            long apkSize=-1,manifestSize=-1;
            var assets=release.getJSONArray("assets");
            for(int i=0;i<assets.length();i++){
                var asset=assets.getJSONObject(i);
                String name=asset.getString("name");
                if(!"uploaded".equals(asset.getString("state")))continue;
                if(filename.equals(name)){
                    if(apkSize!=-1)return Result.INVALID;
                    apkSize=asset.getLong("size");
                }else if("SHA256SUMS.txt".equals(name)){
                    if(manifestSize!=-1)return Result.INVALID;
                    manifestSize=asset.getLong("size");
                }
            }
            if(apkSize<=0||apkSize>ReleaseIntegrity.MAX_APK_BYTES||manifestSize<=0||manifestSize>16384)return Result.INVALID;
            String manifest=readText(ReleaseDownloadPolicy.asset(expectedTag,"SHA256SUMS.txt"),16384,true);
            if(ReleaseIntegrity.expectedHash(manifest,filename)==null)return Result.INVALID;
            temp=File.createTempFile("verified-update-", ".apk",context.getCacheDir());
            try(var out=new FileOutputStream(temp)){
                transfer(ReleaseDownloadPolicy.asset(expectedTag,filename),out,apkSize,true,true);
                out.getFD().sync();
            }
            return switch(ApkUpdateVerifier.verify(context,temp,apkSize,manifest,expectedTag)){
                case VERIFIED->{
                    if(consumer!=null)consumer.accept(temp,apkSize,ReleaseIntegrity.expectedHash(manifest,filename));
                    yield Result.VERIFIED;
                }
                case INVALID_CHECKSUM,INVALID_IDENTITY->Result.INVALID;
                case UNAVAILABLE->Result.UNAVAILABLE;
            };
        }catch(Exception unavailable){
            return Result.UNAVAILABLE;
        }finally{
            if(temp!=null&&!temp.delete())temp.deleteOnExit();
        }
    }

    private static String readText(String address,long limit,boolean allowRedirect)throws IOException{
        var out=new ByteArrayOutputStream();
        transfer(address,out,limit,allowRedirect,false);
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private static void transfer(String address,OutputStream out,long limit,boolean allowRedirect,boolean exact)throws IOException{
        if(address==null)throw new IOException("Missing source");
        HttpURLConnection connection=null;
        long deadline=android.os.SystemClock.elapsedRealtime()+60000;
        try{
            for(int redirects=0;;redirects++){
                connection=(HttpURLConnection)new URL(address).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestProperty("User-Agent","DriveBridge-Launcher");
                connection.setRequestProperty("Accept-Encoding","identity");
                int status=connection.getResponseCode();
                if(status==200)break;
                String next=connection.getHeaderField("Location");
                if(!allowRedirect||redirects!=0||(status!=301&&status!=302&&status!=303&&status!=307&&status!=308)
                        ||!ReleaseDownloadPolicy.redirectAllowed(next))throw new IOException("Unexpected download response");
                connection.disconnect();
                connection=null;
                address=next;
            }
            long declared=connection.getContentLengthLong();
            if(declared>limit||(exact&&declared>=0&&declared!=limit))throw new IOException("Unexpected length");
            try(var in=connection.getInputStream()){
                byte[] buffer=new byte[16384];
                long total=0;
                for(int n;(n=in.read(buffer))!=-1;){
                    if(Thread.currentThread().isInterrupted()||android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("Cancelled or timed out");
                    total+=n;
                    if(total>limit)throw new IOException("Download too large");
                    out.write(buffer,0,n);
                }
                if(exact&&total!=limit)throw new IOException("Incomplete download");
            }
        }finally{
            if(connection!=null)connection.disconnect();
        }
    }
}
