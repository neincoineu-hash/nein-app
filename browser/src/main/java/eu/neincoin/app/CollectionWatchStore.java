package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class CollectionWatchStore {
    private static final String PREFERENCES = "nein-collection-watch";
    private static final String WATCHED_SYMBOLS = "watched-symbols";
    private static final Object LOCK = new Object();

    private CollectionWatchStore() {}

    static boolean isWatched(Context context, String symbol) {
        String normalized = normalize(symbol);
        if (normalized.isEmpty()) return false;
        synchronized (LOCK) {
            Set<String> symbols = preferences(context).getStringSet(WATCHED_SYMBOLS, null);
            return symbols != null && symbols.contains(normalized);
        }
    }

    static void toggleWatched(Context context, String symbol) {
        String normalized = normalize(symbol);
        if (normalized.isEmpty()) return;
        synchronized (LOCK) {
            SharedPreferences preferences = preferences(context);
            Set<String> stored = preferences.getStringSet(WATCHED_SYMBOLS, null);
            HashSet<String> symbols = stored == null ? new HashSet<>() : new HashSet<>(stored);
            if (!symbols.add(normalized)) symbols.remove(normalized);
            preferences.edit().putStringSet(WATCHED_SYMBOLS, symbols).commit();
        }
    }

    private static String normalize(String symbol) {
        return symbol == null ? "" : symbol.trim().toLowerCase(Locale.ROOT);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
