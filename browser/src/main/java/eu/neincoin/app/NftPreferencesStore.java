package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class NftPreferencesStore {
    private static final String PREFERENCES = "nein-nft-preferences";
    private static final String FAVORITE_IDS = "favorite-ids";
    private static final String HIDDEN_IDS = "hidden-ids";
    private static final String FAVORITE_COLLECTIONS = "favorite-collections";
    private static final Object LOCK = new Object();

    private NftPreferencesStore() {}

    static boolean isFavorite(Context context, String assetId) {
        return contains(context, FAVORITE_IDS, assetId);
    }

    static boolean isHidden(Context context, String assetId) {
        return contains(context, HIDDEN_IDS, assetId);
    }

    static void toggleFavorite(Context context, String assetId) {
        toggle(context, FAVORITE_IDS, assetId);
    }

    static void toggleHidden(Context context, String assetId) {
        toggle(context, HIDDEN_IDS, assetId);
    }

    static void setHidden(Context context, Iterable<String> assetIds, boolean hidden) {
        if (assetIds == null) return;
        synchronized (LOCK) {
            SharedPreferences preferences = preferences(context);
            Set<String> stored = preferences.getStringSet(HIDDEN_IDS, null);
            HashSet<String> ids = stored == null ? new HashSet<>() : new HashSet<>(stored);
            for (String assetId : assetIds) {
                if (assetId == null || assetId.isEmpty()) continue;
                if (hidden) ids.add(assetId);
                else ids.remove(assetId);
            }
            preferences.edit().putStringSet(HIDDEN_IDS, ids).commit();
        }
    }

    static boolean isCollectionFavorite(Context context, String collection) {
        return contains(context, FAVORITE_COLLECTIONS, normalizeCollection(collection));
    }

    static void toggleCollectionFavorite(Context context, String collection) {
        toggle(context, FAVORITE_COLLECTIONS, normalizeCollection(collection));
    }

    static void hideSuspicious(Context context, Iterable<SolanaNfts.NftAsset> assets) {
        synchronized (LOCK) {
            SharedPreferences preferences = preferences(context);
            Set<String> stored = preferences.getStringSet(HIDDEN_IDS, null);
            HashSet<String> ids = stored == null ? new HashSet<>() : new HashSet<>(stored);
            for (SolanaNfts.NftAsset asset : assets) {
                if (NftSafety.isSuspicious(asset)) ids.add(asset.id);
            }
            preferences.edit().putStringSet(HIDDEN_IDS, ids).commit();
        }
    }

    static void showAll(Context context) {
        synchronized (LOCK) {
            preferences(context).edit().remove(HIDDEN_IDS).commit();
        }
    }

    private static String normalizeCollection(String collection) {
        return collection == null ? "" : collection.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean contains(Context context, String key, String assetId) {
        if (assetId == null || assetId.isEmpty()) return false;
        synchronized (LOCK) {
            Set<String> ids = preferences(context).getStringSet(key, null);
            return ids != null && ids.contains(assetId);
        }
    }

    private static void toggle(Context context, String key, String assetId) {
        if (assetId == null || assetId.isEmpty()) return;
        synchronized (LOCK) {
            SharedPreferences preferences = preferences(context);
            Set<String> stored = preferences.getStringSet(key, null);
            HashSet<String> ids = stored == null ? new HashSet<>() : new HashSet<>(stored);
            if (!ids.add(assetId)) ids.remove(assetId);
            preferences.edit().putStringSet(key, ids).commit();
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
