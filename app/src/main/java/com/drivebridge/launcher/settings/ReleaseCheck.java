package com.drivebridge.launcher.settings;

import com.drivebridge.launcher.core.ReleaseVersion;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Metadata discovery only: no automatic APK download, installation, or trust of unsigned manifests. */
public final class ReleaseCheck {
    public static final String RELEASES_PAGE="https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/releases";
    private static final String ENDPOINT="https://api.github.com/repos/hp8crn9vmd-code/DriveBridge-Launcher/releases/latest";
    private ReleaseCheck(){}
    public static ReleaseVersion.Result fetch(String installed){
        HttpURLConnection connection=null;
        try{
            connection=(HttpURLConnection)new URL(ENDPOINT).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("Accept","application/vnd.github+json");
            connection.setRequestProperty("User-Agent","DriveBridge-Launcher");
            if(connection.getResponseCode()!=200)return ReleaseVersion.unavailable();
            byte[] buffer=new byte[4096];
            var out=new ByteArrayOutputStream();
            try(var in=connection.getInputStream()){
                int n;
                while((n=in.read(buffer))!=-1){
                    if(out.size()+n>256*1024 || Thread.currentThread().isInterrupted())return ReleaseVersion.unavailable();
                    out.write(buffer,0,n);
                }
            }
            var release=new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
            String tag=release.getString("tag_name");
            var assets=release.getJSONArray("assets");
            boolean apk=false;
            for(int i=0;i<assets.length();i++){
                var item=assets.getJSONObject(i);
                String name=item.getString("name");
                if(name.equals("DriveBridge-Launcher-"+tag+".apk") && item.getLong("size")>0 && "uploaded".equals(item.getString("state")))apk=true;
            }
            return ReleaseVersion.compare(installed,tag,release.getBoolean("draft"),release.getBoolean("prerelease"),apk);
        }catch(Exception unavailable){
            return ReleaseVersion.unavailable();
        }finally{
            if(connection!=null)connection.disconnect();
        }
    }
}
