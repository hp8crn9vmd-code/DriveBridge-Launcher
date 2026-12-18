package com.drivebridge.launcher.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Case- and accent-insensitive matching of an app against a search query. */
public final class AppSearch {
    private AppSearch() {}

    public static String normalize(String text) {
        if (text == null) return "";
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK || c == '\u0640'
                    || c == '\u200e' || c == '\u200f' || c == '\u061c') continue;
            if (c == '\u0649') c = '\u064a';
            if (c >= '\u0660' && c <= '\u0669') c = (char) ('0' + c - '\u0660');
            if (c >= '\u06f0' && c <= '\u06f9') c = (char) ('0' + c - '\u06f0');
            out.append(Character.isSpaceChar(c) ? ' ' : c);
        }
        return out.toString().toLowerCase(Locale.ROOT).trim();
    }

    /** Prepare searchable text once per catalog entry, not once per keystroke. */
    public static String index(String label, String packageName) {
        return normalize(label) + " " + normalize(packageName);
    }

    public static final class Query {
        private final String[] tokens;
        private final String normalized;

        private Query(String query) {
            normalized = normalize(query);
            tokens = normalized.isEmpty() ? new String[0] : normalized.split("\\s+");
        }

        public boolean matchesIndexed(String indexed) {
            for (String token : tokens) {
                if (!indexed.contains(token)) return false;
            }
            return true;
        }
    }

    /** Stable relevance buckets. Labels are prepared only when the catalog changes. */
    public static final class Catalog<T> {
        private record Row<T>(T item, String label, String combined) {}
        private final List<Row<T>> rows = new ArrayList<>();

        public Catalog(List<T> items, Function<T, String> label, Function<T, String> packageName) {
            for (T item : items) {
                String name = normalize(label.apply(item));
                rows.add(new Row<>(item, name, name + " " + normalize(packageName.apply(item))));
            }
        }

        public List<T> search(String input) {
            Query query = compile(input);
            List<T> result = new ArrayList<>(), prefix = new ArrayList<>(),
                    labelHits = new ArrayList<>(), other = new ArrayList<>();
            for (Row<T> row : rows) {
                if (query.tokens.length == 0 || row.label.equals(query.normalized)) result.add(row.item);
                else if (row.label.startsWith(query.normalized)) prefix.add(row.item);
                else if (query.matchesIndexed(row.label)) labelHits.add(row.item);
                else if (query.matchesIndexed(row.combined)) other.add(row.item);
            }
            result.addAll(prefix);
            result.addAll(labelHits);
            result.addAll(other);
            return result;
        }
    }

    public static Query compile(String query) { return new Query(query); }

    /** Every whitespace-separated query token must appear in the label or the package name. */
    public static boolean matches(String label, String packageName, String query) {
        return compile(query).matchesIndexed(index(label, packageName));
    }
}
