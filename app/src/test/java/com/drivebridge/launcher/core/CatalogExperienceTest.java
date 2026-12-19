package com.drivebridge.launcher.core;

import java.util.List;
import java.util.Map;

import org.junit.Test;

import static org.junit.Assert.*;

public class CatalogExperienceTest {
    private record App(String key, String label) {}
    private static final App FIRST = new App("org.first/Main", "Maps");
    private static final App SECOND = new App("org.second/Main", "MAPS");
    private static final App PLAYER = new App("org.audio/Play", "Radio");
    private static CatalogIndex<App> catalog(App... items) {
        return CatalogIndex.of(List.of(items), App::key);
    }

    @Test public void exactEnglishArabicThenPrefixAndPackageMatches() {
        var search = new AppSearch.Catalog<>(List.of("Player", "YouTube Music", "YouTube", "يو تيوب"),
                label -> label, label -> "com.youtube");
        assertEquals(List.of("YouTube", "يو تيوب", "YouTube Music", "Player"), search.search("youtube"));
        assertEquals(List.of("YouTube", "يو تيوب", "YouTube Music"), search.search("  يُو    تيُوب "));
        assertEquals(List.of("YouTube Music"), search.search("يوت music"));
        assertEquals(List.of("YouTube", "يو تيوب", "YouTube Music"), search.search("يوتيوب"));
        assertEquals(List.of("YouTube Music"), search.search("youtube music"));
    }

    @Test public void mixedScriptTokensAndAccentsDoNotChangeRawLabel() {
        String label = "WhatsApp  Búsiness 42";
        assertTrue(AppSearch.matches(label, "com.chat", "وَاتـس اب ۴٢ business"));
        assertTrue(AppSearch.matches("واتساب", "org.chat", "what"));
        assertFalse(AppSearch.matches("NotWhatsApp", "", "واتس"));
        assertFalse(AppSearch.matches("YouTube", "org.video", "يوتيوب music"));
        assertEquals("radio 12", AppSearch.normalize("  Radio\t\u00a0 ١۲  "));
        assertEquals("WhatsApp  Búsiness 42", label);
    }

    @Test public void prefixDoesNotBeatExactAfterSpaceFolding() {
        var order = List.of("Google Maps Go", "Google  Maps", "Other");
        var search = new AppSearch.Catalog<>(order, name -> name, name -> "com.maps.google");
        assertEquals(List.of("Google  Maps", "Google Maps Go", "Other"), search.search("google\u00a0  maps"));
        assertEquals(List.of("Google  Maps", "Google Maps Go"), search.search("خرائط جوجل"));
    }

    @Test public void ambiguousAliasesAndPartialsNeverBecomeUniqueExactCommands() {
        var command = VoiceCommand.parse("افتح يو تيوب");
        assertEquals(List.of(0, 2), command.matches(List.of("YouTube", "YouTube Music", "يوتيوب")));
        assertFalse(command.exact("YouTube Music"));
        var partial = VoiceCommand.parse("افتح واتس");
        assertEquals(List.of(0), partial.matches(List.of("WhatsApp")));
        assertFalse(partial.exact("WhatsApp"));
        assertTrue(VoiceCommand.parse("افتح جيميني").exact("Gemini"));
        assertTrue(VoiceCommand.parse("open radio ۱۲").exact("Radio 12"));
        assertFalse(AppSearch.sameName("", ""));
    }

    @Test public void packageOnlyHitsAreDiscoverableButNeverAnAutomaticOpen() {
        List<String> names = List.of("Local Player");
        var search = new AppSearch.Catalog<>(names, name -> name, name -> "org.youtube");
        assertEquals(names, search.search("youtube"));
        assertTrue(VoiceCommand.parse("open youtube").matches(names).isEmpty());
        assertTrue(new VoiceCommand(VoiceCommand.Action.OPEN, "\u200f").matches(names).isEmpty());
    }

    @Test public void sameLabelAndActivitiesInOnePackageRemainDistinguishable() {
        var third = new App("org.first/Alt", "Máps");
        var labels = AppLabels.qualifiers(List.of(FIRST, FIRST, SECOND, PLAYER, third), App::key, App::label);
        assertEquals(Map.of(FIRST.key, FIRST.key, third.key, third.key, SECOND.key, "org.second"), labels);
        assertTrue(AppLabels.qualifiers(List.of(FIRST, FIRST), App::key, App::label).isEmpty());
    }

    @Test public void temporaryAbsenceNeverReassignsSameLabelFavoriteOrRecent() {
        var favorites = Favorites.decode(FIRST.key + "\n" + PLAYER.key);
        var recent = new RecentApps();
        recent.record(FIRST.key);
        var missing = catalog(SECOND, PLAYER);
        assertEquals(List.of(PLAYER), missing.resolve(favorites.items()));
        assertTrue(missing.resolve(recent.keys()).isEmpty());
        var updated = new App(FIRST.key, "Roads");
        var returned = catalog(SECOND, PLAYER, updated);
        assertEquals(List.of(updated, PLAYER), returned.resolve(favorites.items()));
        assertEquals(List.of(updated), returned.resolve(recent.keys()));
        assertEquals(FIRST.key + "\n" + PLAYER.key, favorites.encode());
    }

    @Test public void componentSelectionSurvivesInsertRenameAndRemovalAroundIt() {
        var before = List.of(FIRST, SECOND, PLAYER);
        var renamed = new App(SECOND.key, "Roads");
        assertEquals(2, CatalogIndex.remap(before, 1, List.of(PLAYER, FIRST, renamed), App::key));
        assertEquals(0, CatalogIndex.remap(before, 1, List.of(SECOND, PLAYER), App::key));
        assertEquals(1, CatalogIndex.remap(before, 2, List.of(FIRST, SECOND), App::key));
        assertEquals(-1, CatalogIndex.remap(before, 1, List.of(), App::key));
        assertEquals(-1, CatalogIndex.remap(before, -1, before, App::key));
    }

    @Test public void fiveAcceptedRequestsDeduplicateMoveEvictAndClear() {
        var recent = new RecentApps();
        for (String name : List.of("a", "b", "c", "d", "e", "c", "c")) recent.record(name + "/Main");
        var snapshot = recent.keys();
        assertEquals(List.of("c/Main", "e/Main", "d/Main", "b/Main", "a/Main"), snapshot);
        recent.record("f/Main");
        recent.record("invalid");
        assertEquals(List.of("f/Main", "c/Main", "e/Main", "d/Main", "b/Main"), recent.keys());
        recent.clear();
        assertTrue(recent.keys().isEmpty());
        assertEquals(5, snapshot.size());
    }

    @Test public void uninstallDropsAllActivitiesButKeepsSimilarPackage() {
        var recent = new RecentApps();
        recent.record("org.first/Main");
        recent.record("org.first.pro/Main");
        recent.record("org.first/Other");
        recent.uninstall("org.first");
        assertEquals(List.of("org.first.pro/Main"), recent.keys());
    }

    @Test public void missingFavoriteCanBeRemovedFromAFullList() {
        var favorites = Favorites.decode("a/Main\nb/Main\nc/Main\nd/Main\ne/Main\nf/Main");
        assertTrue(favorites.isFull());
        assertTrue(favorites.remove("a/Main"));
        assertTrue(favorites.add("g/Main"));
        assertEquals("g/Main", favorites.items().get(5));
    }
}
