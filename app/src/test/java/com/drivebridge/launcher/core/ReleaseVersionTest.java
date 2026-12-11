package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.drivebridge.launcher.core.ReleaseVersion.Status.*;

public class ReleaseVersionTest {
    @Test public void comparesNumericallyAndNeverDowngrades(){
        assertEquals(AVAILABLE,ReleaseVersion.compare("0.2.9","v0.2.10",false,false,true).status());
        assertEquals(CURRENT,ReleaseVersion.compare("0.2.1","v0.2.0",false,false,true).status());
        assertEquals(CURRENT,ReleaseVersion.compare("0.2.0","v0.2.0",false,false,true).status());
    }
    @Test public void stableReleaseSupersedesSameBaseBeta(){
        assertEquals(AVAILABLE,ReleaseVersion.compare("0.2.1-beta.1","v0.2.1",false,false,true).status());
        assertEquals(CURRENT,ReleaseVersion.compare("0.2.1-beta.1","v0.2.0",false,false,true).status());
    }
    @Test public void refusesUnpublishedOrMissingApk(){
        assertEquals(UNAVAILABLE,ReleaseVersion.compare("0.2.0","v0.2.1",true,false,true).status());
        assertEquals(UNAVAILABLE,ReleaseVersion.compare("0.2.0","v0.2.1",false,true,true).status());
        assertEquals(UNAVAILABLE,ReleaseVersion.compare("0.2.0","v0.2.1",false,false,false).status());
    }
    @Test public void malformedTagsCannotBecomeUpdates(){
        for(String tag:new String[]{"latest","v0.2.1-beta.1","v0.02.1","v9999999.0.1","https://example.invalid","v0.2.1/other"}){
            assertEquals(UNAVAILABLE,ReleaseVersion.compare("0.2.0",tag,false,false,true).status());
        }
    }
}
