package com.drivebridge.launcher.core;

import java.util.regex.Pattern;

/** Stable release comparison; prereleases are never selected as an automatic update. */
public final class ReleaseVersion {
    private ReleaseVersion(){}
    private static final Pattern VERSION=Pattern.compile("(?:v)?(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})(-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?");
    public enum Status { AVAILABLE, CURRENT, UNAVAILABLE }
    public record Result(Status status,String version){}
    public static Result unavailable(){return new Result(Status.UNAVAILABLE,"");}

    public static Result compare(String installed,String published,boolean draft,boolean prerelease,boolean apkPresent){
        if(draft||prerelease||!apkPresent||installed==null||published==null||installed.length()>80||published.length()>80)return unavailable();
        var a=VERSION.matcher(installed);
        var b=VERSION.matcher(published);
        if(!a.matches()||!b.matches()||b.group(4)!=null)return unavailable();
        int comparison=0;
        for(int i=1;i<=3;i++){
            comparison=Integer.compare(Integer.parseInt(b.group(i)),Integer.parseInt(a.group(i)));
            if(comparison!=0)break;
        }
        boolean newer=comparison>0 || comparison==0 && a.group(4)!=null;
        return new Result(newer?Status.AVAILABLE:Status.CURRENT,published);
    }
}
