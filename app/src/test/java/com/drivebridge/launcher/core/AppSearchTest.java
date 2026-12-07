package com.drivebridge.launcher.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppSearchTest {
    @Test public void emptyQueryMatchesEverything() {
        assertTrue(AppSearch.matches("Maps", "com.google.android.apps.maps", "  "));
    }

    @Test public void matchesLabelOrPackageIgnoringCaseAndAccents() {
        assertTrue(AppSearch.matches("Música", "com.example.player", "musica"));
        assertTrue(AppSearch.matches("Maps", "com.google.android.apps.maps", "GOOGLE"));
        assertTrue(AppSearch.matches("Yandex Navigator", "ru.yandex.yandexnavi", "nav yandex"));
    }

    @Test public void everyTokenMustMatch() {
        assertFalse(AppSearch.matches("Yandex Navigator", "ru.yandex.yandexnavi", "nav spotify"));
    }
}
