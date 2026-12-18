package com.drivebridge.launcher.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AppSearchTest {
    @Test public void emptyQueryMatchesEverything() {
        assertTrue(AppSearch.matches("Maps", "com.google.android.apps.maps", "  "));
    }

    @Test public void matchesLabelOrPackageIgnoringCaseAndAccents() {
        assertTrue(AppSearch.matches("Música", "com.example.player", "musica"));
        assertTrue(AppSearch.matches("Maps", "com.google.android.apps.maps", "GOOGLE"));
        assertTrue(AppSearch.matches("Google Maps", "com.google.android.apps.maps", "maps google"));
    }

    @Test public void everyTokenMustMatch() {
        assertFalse(AppSearch.matches("Google Maps", "com.google.android.apps.maps", "maps spotify"));
    }
    @Test public void compiledQueryCanBeReusedAcrossCatalogEntries() {
        var query = AppSearch.compile("  GOOGLE   maps ");
        assertTrue(query.matchesIndexed(AppSearch.index("Maps", "com.google.android.apps.maps")));
        assertFalse(query.matchesIndexed(AppSearch.index("YouTube", "com.google.android.youtube")));
        assertFalse(query.matchesIndexed(AppSearch.index("Maps", "org.example.maps")));
    }

    @Test public void preparedIndexPreservesMatchingBehavior() {
        for (String label : new String[]{"Maps", "Música", null}) {
            for (String query : new String[]{null, "", "  ", "music", "MÚSICA", "google maps", "unknown"}) {
                assertEquals(AppSearch.matches(label, "com.google.android.apps.maps", query),
                    AppSearch.compile(query).matchesIndexed(AppSearch.index(label, "com.google.android.apps.maps")));
            }
        }
        assertTrue(AppSearch.compile("MUSICA").matchesIndexed(AppSearch.index("Música", "com.example.player")));
    }

    @Test public void handlesArabicMarksSpacingAndNumeralsWithoutChangingLabels() {
        String label = "\u200f\u0625\u0644\u0640\u0649\u064e\u00a0\u0661\u0662";
        assertTrue(AppSearch.matches(label, "", "\u0627\u0644\u064a 12"));
        assertTrue(AppSearch.matches("Radio 42", "", "\u06f4\u0662"));
        assertFalse(AppSearch.matches("Radio 42", "", "\u0662\u0664"));
    }

    @Test public void exactPrefixLabelThenPackageWithStableTies() {
        var apps = java.util.List.of("Other", "My Maps", "Maps Z", "Maps", "Maps A");
        var index = new AppSearch.Catalog<>(apps, s -> s, s -> "com.maps");
        assertEquals(java.util.List.of("Maps", "Maps Z", "Maps A", "My Maps", "Other"),
                index.search("MAPS"));
        assertEquals(apps, index.search("  "));
        assertEquals(java.util.List.of("My Maps"), index.search("com my"));
        assertTrue(index.search("notfound").isEmpty());
    }

    @Test public void equalLabelsPreserveDistinctComponents() {
        var index = new AppSearch.Catalog<>(java.util.List.of("org.a", "org.b"), key -> "Maps", key -> key);
        assertEquals(java.util.List.of("org.a", "org.b"), index.search("maps"));
        assertEquals(java.util.List.of("org.b"), index.search("maps org.b"));
    }
}
