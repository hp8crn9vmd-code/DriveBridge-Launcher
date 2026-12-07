package com.drivebridge.launcher.core;

import java.text.Normalizer;
import java.util.Locale;

/** Case- and accent-insensitive matching of an app against a search query. */
public final class AppSearch {
    private AppSearch() {}

    public static String normalize(String text) {
        if (text == null) return "";
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            if (Character.getType(c) != Character.NON_SPACING_MARK) out.append(c);
        }
        return out.toString().toLowerCase(Locale.ROOT).trim();
    }

    /** Every whitespace-separated query token must appear in the label or the package name. */
    public static boolean matches(String label, String packageName, String query) {
        String q = normalize(query);
        if (q.isEmpty()) return true;
        String haystack = normalize(label) + " " + normalize(packageName);
        for (String token : q.split("\\s+")) {
            if (!haystack.contains(token)) return false;
        }
        return true;
    }
}
