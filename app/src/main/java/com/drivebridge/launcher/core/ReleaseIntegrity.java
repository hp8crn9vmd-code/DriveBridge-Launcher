package com.drivebridge.launcher.core;

import java.io.InputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Fail-closed update verification primitives. The installed signer is the trust anchor. */
public final class ReleaseIntegrity {
    private ReleaseIntegrity(){}
    public static final long MAX_APK_BYTES=32L*1024*1024;
    private static final Pattern HASH=Pattern.compile("[0-9a-fA-F]{64}");
    private static final Pattern LINE=Pattern.compile("([0-9a-fA-F]{64}) [ *]([A-Za-z0-9._-]{1,120})");

    public static String expectedHash(String manifest,String asset){
        if(manifest==null||manifest.length()>16384||asset==null||asset.isEmpty())return null;
        String selected=null;
        Set<String> names=new HashSet<>();
        for(String line:manifest.split("\\R",-1)){
            if(line.isEmpty())continue;
            var match=LINE.matcher(line);
            if(!match.matches()||!names.add(match.group(2)))return null;
            if(asset.equals(match.group(2)))selected=match.group(1).toLowerCase(Locale.ROOT);
        }
        return selected;
    }

    public static String sha256(InputStream in,long expectedBytes) throws IOException {
        if(expectedBytes<=0||expectedBytes>MAX_APK_BYTES)throw new IOException("Invalid APK size");
        MessageDigest digest=newDigest();
        byte[] buffer=new byte[16384];
        long count=0;
        for(int n;(n=in.read(buffer))!=-1;){
            if(Thread.currentThread().isInterrupted())throw new IOException("Interrupted");
            count+=n;
            if(count>expectedBytes)throw new IOException("APK exceeds expected size");
            digest.update(buffer,0,n);
        }
        if(count!=expectedBytes)throw new IOException("Truncated APK");
        return hex(digest.digest());
    }

    public static String certificateDigest(byte[] certificate){
        return hex(newDigest().digest(certificate));
    }

    public static boolean matchesHash(String expected,String measured){
        return expected!=null&&measured!=null&&HASH.matcher(expected).matches()&&HASH.matcher(measured).matches()
                &&MessageDigest.isEqual(expected.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                    measured.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    public static boolean validUpgrade(String installedPackage,long installedCode,Set<String> installedSigners,
                                       String candidatePackage,long candidateCode,Set<String> candidateSigners,
                                       boolean debuggable,String installedVersion,String candidateVersion,String releaseTag){
        return installedPackage!=null&&!installedPackage.isEmpty()&&installedPackage.equals(candidatePackage)
                &&installedCode>0&&candidateCode>installedCode&&!debuggable
                &&installedSigners!=null&&!installedSigners.isEmpty()&&candidateSigners!=null
                &&installedSigners.stream().allMatch(v->v!=null&&HASH.matcher(v).matches())
                &&installedSigners.equals(candidateSigners)
                &&candidateVersion!=null&&releaseTag!=null
                &&(releaseTag.equals(candidateVersion)||releaseTag.equals("v"+candidateVersion))
                &&ReleaseVersion.compare(installedVersion,releaseTag,false,false,true).status()==ReleaseVersion.Status.AVAILABLE;
    }

    private static MessageDigest newDigest(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static String hex(byte[] value){
        StringBuilder out=new StringBuilder(value.length*2);
        for(byte b:value){int n=b&255;out.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}
        return out.toString();
    }
}
