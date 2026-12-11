package com.drivebridge.launcher.core;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import static org.junit.Assert.*;

public class ReleaseIntegrityTest {
    private static final String HASH="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String NAME="DriveBridge-Launcher-v0.2.1.apk";
    private static final String PKG="com.drivebridge.launcher";
    private static final Set<String> SIGNERS=Set.of(HASH);
    @Test public void exactAssetAndStrictChecksumSyntax(){
        assertEquals(HASH,ReleaseIntegrity.expectedHash(HASH+"  "+NAME+"\n",NAME));
        assertEquals(HASH,ReleaseIntegrity.expectedHash(HASH.toUpperCase(java.util.Locale.ROOT)+" *"+NAME+"\r\n",NAME));
        assertNull(ReleaseIntegrity.expectedHash(HASH+"  "+NAME+"\n"+HASH+"  "+NAME,NAME));
        assertNull(ReleaseIntegrity.expectedHash(HASH+"  ../"+NAME,NAME));
        assertNull(ReleaseIntegrity.expectedHash(HASH+"  another.apk",NAME));
    }
    @Test public void digestVerifiesExactBytes()throws Exception{
        assertEquals(HASH,ReleaseIntegrity.sha256(new ByteArrayInputStream("abc".getBytes(StandardCharsets.US_ASCII)),3));
        assertTrue(ReleaseIntegrity.matchesHash(HASH,HASH));
        assertFalse(ReleaseIntegrity.matchesHash(HASH,"0".repeat(64)));
    }
    @Test public void truncatedOrOversizedFileRejected(){
        for(long size:new long[]{0,2,4,ReleaseIntegrity.MAX_APK_BYTES+1}){
            assertThrows(IOException.class,()->ReleaseIntegrity.sha256(new ByteArrayInputStream(new byte[]{1,2,3}),size));
        }
    }
    @Test public void upgradeRequiresMatchingPackageCodeSignerAndVersion(){
        assertTrue(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,3,SIGNERS,false,"0.2.0","0.2.1","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,"other.package",3,SIGNERS,false,"0.2.0","0.2.1","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,2,SIGNERS,false,"0.2.0","0.2.1","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,3,Set.of("0".repeat(64)),false,"0.2.0","0.2.1","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,3,Set.of(),false,"0.2.0","0.2.1","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,3,SIGNERS,true,"0.2.0","0.2.1","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,3,SIGNERS,false,"0.2.0","0.2.2","v0.2.1"));
        assertFalse(ReleaseIntegrity.validUpgrade(PKG,2,SIGNERS,PKG,3,SIGNERS,false,"0.2.2","0.2.1","v0.2.1"));
    }
}
