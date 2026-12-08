package com.drivebridge.launcher.apps;

import org.junit.Test;
import java.util.Set;
import static org.junit.Assert.*;

public final class PackageShortcutTest {
    private static final String PKG = "com.google.android.apps.bard";
    private static final String A = PKG + "/.First", B = PKG + "/.Second";
    @Test public void approvedPreferredWins() {
        assertEquals(B, AppCatalog.selectPackageKey(Set.of(A, B), PKG, B));
    }
    @Test public void uniqueApprovedFallbackWhenInfoNotApproved() {
        assertEquals(A, AppCatalog.selectPackageKey(Set.of(A), PKG, PKG + "/.Info"));
    }
    @Test public void uniqueApprovedWithoutPreferred() {
        assertEquals(A, AppCatalog.selectPackageKey(Set.of(A), PKG, null));
    }
    @Test public void ambiguityFailsClosed() {
        assertNull(AppCatalog.selectPackageKey(Set.of(A, B), PKG, PKG + "/.Info"));
    }
    @Test public void unrelatedAndLookalikePackagesRejected() {
        assertNull(AppCatalog.selectPackageKey(Set.of(PKG + ".fake/.Entry", "com.google.android.googlequicksearchbox/.Main"), PKG, "com.google.android.googlequicksearchbox/.Main"));
    }
    @Test public void emptyCatalogRejected() {
        assertNull(AppCatalog.selectPackageKey(Set.of(), PKG, A));
    }
}
