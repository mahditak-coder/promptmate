package ir.promptmate.app.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure filtering logic for the history list, so it can be tested on the JVM. */
public final class HistorySearch {
    private HistorySearch() {
    }

    /**
     * Every word of the query must appear in the request, the prompt, the model or the provider.
     * Persian and Arabic letter variants (ي/ی, ك/ک) and the half-space (ZWNJ) are ignored.
     */
    public static boolean matches(SettingsStore.HistoryItem item, String query) {
        if (item == null) return false;
        String q = norm(query);
        if (q.isEmpty()) return true;
        String hay = norm(item.request) + "\n" + norm(item.prompt) + "\n" + norm(item.model) + "\n" + norm(item.provider);
        for (String word : q.split(" ")) {
            if (word.isEmpty()) continue;
            if (!hay.contains(word)) return false;
        }
        return true;
    }

    public static List<SettingsStore.HistoryItem> filter(List<SettingsStore.HistoryItem> items,
                                                         String query, boolean favoritesOnly) {
        List<SettingsStore.HistoryItem> out = new ArrayList<>();
        if (items == null) return out;
        for (SettingsStore.HistoryItem h : items) {
            if (favoritesOnly && !h.favorite) continue;
            if (!matches(h, query)) continue;
            out.add(h);
        }
        return out;
    }

    static String norm(String s) {
        if (s == null) return "";
        return s.replace('\u064A', '\u06CC').replace('\u0643', '\u06A9')
                .replace('\u200C', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }
}
