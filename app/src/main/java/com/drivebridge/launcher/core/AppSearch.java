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
            if (Character.isSpaceChar(c) || Character.isWhitespace(c)) {
                if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
            } else out.append(c);
        }
        return out.toString().toLowerCase(Locale.ROOT).trim();
    }

    // The first spelling is the canonical name. Only complete names can be exact aliases.
    private static final List<List<String>> NAMES = List.of(
            names("whatsapp", "واتساب", "واتس اب", "واتس اب مسنجر"),
            names("youtube", "يوتيوب", "يو تيوب"),
            names("spotify", "سبوتيفاي"),
            names("telegram", "تيليجرام", "تليجرام"),
            names("chrome", "كروم"),
            names("gemini", "جيمني", "جيميني", "جيميناي"),
            names("maps", "خرائط", "الخرائط"),
            names("google maps", "خرائط جوجل", "خرائط غوغل", "جوجل مابس")
    );

    private static List<String> names(String... spellings) {
        List<String> names = new ArrayList<>(spellings.length);
        for (String spelling : spellings) names.add(normalize(spelling));
        return List.copyOf(names);
    }

    private static String canonical(String name) {
        for (List<String> forms : NAMES) if (forms.contains(name)) return forms.get(0);
        return name;
    }

    public static boolean sameName(String first, String second) {
        String name = normalize(first);
        return !name.isEmpty() && canonical(name).equals(canonical(normalize(second)));
    }

    /** Expand whole words for discovery only. For example, YouTube Music is never exact for YouTube. */
    private static String searchable(String name) {
        String padded = " " + name + " ";
        StringBuilder out = new StringBuilder(name);
        for (List<String> forms : NAMES) {
            for (String form : forms) {
                if (!padded.contains(" " + form + " ")) continue;
                for (String alias : forms) if (!alias.equals(form)) out.append(' ').append(alias);
                break;
            }
        }
        return out.toString();
    }

    /** Prepare searchable text once per catalog entry, not once per keystroke. */
    public static String index(String label, String packageName) {
        return searchable(normalize(label)) + " " + normalize(packageName);
    }

    public static final class Query {
        private final String[] tokens;
        private final String normalized;
        private final String key;

        private Query(String query) {
            normalized = normalize(query);
            key = canonical(normalized);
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
        private record Row<T>(T item, String label, String key, String names, String combined) {}
        private final List<Row<T>> rows = new ArrayList<>();

        public Catalog(List<T> items, Function<T, String> label, Function<T, String> packageName) {
            for (T item : items) {
                String name = normalize(label.apply(item));
                String names = searchable(name);
                rows.add(new Row<>(item, name, canonical(name), names, names + " " + normalize(packageName.apply(item))));
            }
        }

        public List<T> search(String input) {
            Query query = compile(input);
            List<T> result = new ArrayList<>(), prefix = new ArrayList<>(),
                    labelHits = new ArrayList<>(), other = new ArrayList<>();
            for (Row<T> row : rows) {
                if (query.tokens.length == 0 || row.key.equals(query.key)) result.add(row.item);
                else if (row.label.startsWith(query.normalized)) prefix.add(row.item);
                else if (query.matchesIndexed(row.names)) labelHits.add(row.item);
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
