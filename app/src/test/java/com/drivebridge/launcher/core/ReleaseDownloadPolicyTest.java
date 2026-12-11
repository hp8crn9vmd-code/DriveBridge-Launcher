package com.drivebridge.launcher.core;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseDownloadPolicyTest {
    @Test public void onlyExactOfficialAssetNames(){
        assertEquals(ReleaseDownloadPolicy.ROOT+"v0.2.1/DriveBridge-Launcher-v0.2.1.apk",ReleaseDownloadPolicy.asset("v0.2.1","DriveBridge-Launcher-v0.2.1.apk"));
        assertNotNull(ReleaseDownloadPolicy.asset("v0.2.1","SHA256SUMS.txt"));
        assertNull(ReleaseDownloadPolicy.asset("v0.2.1","../SHA256SUMS.txt"));
        assertNull(ReleaseDownloadPolicy.asset("v0.2.1","DriveBridge-Launcher-v0.2.2.apk"));
    }
    @Test public void rejectsMalformedOrPrereleaseTags(){
        for(String tag:new String[]{"v0.02.1","v0.2.1-beta.1","v0.2.1/other","https://example.invalid","0.2.1"})assertFalse(ReleaseDownloadPolicy.validTag(tag));
    }
    @Test public void redirectRequiresExactHttpsAssetHost(){
        assertTrue(ReleaseDownloadPolicy.redirectAllowed("https://release-assets.githubusercontent.com/path?token=example"));
        for(String url:new String[]{"http://release-assets.githubusercontent.com/path","https://release-assets.githubusercontent.com.evil.invalid/path","https://user@release-assets.githubusercontent.com/path","https://release-assets.githubusercontent.com:8443/path","https://github.com/path","//release-assets.githubusercontent.com/path","https://release-assets.githubusercontent.com/path#fragment"})assertFalse(url,ReleaseDownloadPolicy.redirectAllowed(url));
    }
}
