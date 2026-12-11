package com.drivebridge.launcher.settings;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import com.drivebridge.launcher.core.ReleaseIntegrity;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashSet;
import java.util.Set;

/** Verify a privately staged APK before any future installer hand-off.
 * The caller must preserve the same verified bytes and Android must still validate installation.
 * Publisher checksums are integrity metadata, not a replacement for the installed signing identity.
 */
public final class ApkUpdateVerifier {
    private ApkUpdateVerifier(){}
    public enum Result { VERIFIED, INVALID_CHECKSUM, INVALID_IDENTITY, UNAVAILABLE }

    public static Result verify(Context context, File apk, long expectedSize, String checksumManifest,String releaseTag){
        if(apk==null||releaseTag==null||!releaseTag.matches("v?[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))return Result.INVALID_IDENTITY;
        String expected=ReleaseIntegrity.expectedHash(checksumManifest,"DriveBridge-Launcher-"+releaseTag+".apk");
        if(expected==null)return Result.INVALID_CHECKSUM;
        try{
            // Accept only regular files in this application's private cache directory.
            File root=context.getCacheDir().getCanonicalFile();
            File staged=apk.getCanonicalFile();
            if(!staged.getPath().startsWith(root.getPath()+File.separator)||!staged.isFile()
                    ||staged.length()!=expectedSize)return Result.INVALID_CHECKSUM;
            String measured;
            try(var in=new FileInputStream(staged)){measured=ReleaseIntegrity.sha256(in,expectedSize);}
            if(!ReleaseIntegrity.matchesHash(expected,measured))return Result.INVALID_CHECKSUM;
            PackageManager pm=context.getPackageManager();
            PackageInfo installed=pm.getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo candidate=pm.getPackageArchiveInfo(staged.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
            if(candidate==null||candidate.applicationInfo==null||installed.applicationInfo==null)return Result.INVALID_IDENTITY;
            boolean debug=((candidate.applicationInfo.flags|installed.applicationInfo.flags)&ApplicationInfo.FLAG_DEBUGGABLE)!=0;
            if(!ReleaseIntegrity.validUpgrade(installed.packageName,installed.getLongVersionCode(),signers(installed),
                    candidate.packageName,candidate.getLongVersionCode(),signers(candidate),debug,
                    installed.versionName,candidate.versionName,releaseTag))return Result.INVALID_IDENTITY;
            // Re-read after archive parsing; the later installer must also consume these exact bytes.
            try(var in=new FileInputStream(staged)){
                if(!ReleaseIntegrity.matchesHash(expected,ReleaseIntegrity.sha256(in,expectedSize)))return Result.INVALID_CHECKSUM;
            }
            return Result.VERIFIED;
        }catch(Exception unavailable){return Result.UNAVAILABLE;}
    }

    private static Set<String> signers(PackageInfo info){
        Set<String> result=new HashSet<>();
        if(info.signingInfo==null)return result;
        Signature[] signatures=info.signingInfo.getApkContentsSigners();
        if(signatures!=null)for(Signature signature:signatures){
            if(signature==null)return Set.of();
            result.add(ReleaseIntegrity.certificateDigest(signature.toByteArray()));
        }
        return result;
    }
}
