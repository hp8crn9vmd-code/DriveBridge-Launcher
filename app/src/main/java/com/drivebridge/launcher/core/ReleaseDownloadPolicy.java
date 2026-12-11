package com.drivebridge.launcher.core;

import java.net.URI;

/** Download locations are constructed locally, not taken from arbitrary release metadata. */
public final class ReleaseDownloadPolicy {
    private ReleaseDownloadPolicy(){}
    public static final String ROOT="https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/releases/download/";
    public static boolean validTag(String tag){
        return tag!=null&&tag.matches("v(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})");
    }
    public static String asset(String tag,String name){
        if(!validTag(tag)||name==null||!(name.equals("SHA256SUMS.txt")||name.equals("DriveBridge-Launcher-"+tag+".apk")))return null;
        return ROOT+tag+"/"+name;
    }
    public static boolean redirectAllowed(String location){
        if(location==null||location.length()>8192)return false;
        try{
            URI uri=URI.create(location);
            return "https".equals(uri.getScheme())&&uri.getUserInfo()==null&&uri.getPort()==-1
                    &&uri.getFragment()==null&&"release-assets.githubusercontent.com".equals(uri.getHost());
        }catch(IllegalArgumentException invalid){return false;}
    }
}
