package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

final class NftLocalHistoryStore {
    private static final String PREFERENCES = "nein-nft-local-history";
    private static final String FIRST_SEEN_PREFIX = "first-seen:";
    private static final Object LOCK = new Object();

    private NftLocalHistoryStore() {}

    static void observe(Context context, Iterable<SolanaNfts.NftAsset> assets) {
        observeAt(context, assets, System.currentTimeMillis());
    }

    static void observeAt(Context context, Iterable<SolanaNfts.NftAsset> assets, long timestamp) {
        if (assets == null || timestamp < 0) return;
        synchronized (LOCK) {
            SharedPreferences preferences = preferences(context);
            SharedPreferences.Editor editor = preferences.edit();
            boolean changed = false;
            for (SolanaNfts.NftAsset asset : assets) {
                if (asset == null || asset.id == null || asset.id.isEmpty()) continue;
                String key = FIRST_SEEN_PREFIX + asset.id;
                if (preferences.contains(key)) continue;
                editor.putLong(key, timestamp);
                changed = true;
            }
            if (changed) editor.commit();
        }
    }

    static long firstSeen(Context context, String assetId) {
        if (assetId == null || assetId.isEmpty()) return Long.MAX_VALUE;
        synchronized (LOCK) {
            return preferences(context).getLong(FIRST_SEEN_PREFIX + assetId, Long.MAX_VALUE);
        }
    }

    static void clearAsset(Context context, String assetId) {
        if (assetId == null || assetId.isEmpty()) return;
        synchronized (LOCK) {
            preferences(context).edit().remove(FIRST_SEEN_PREFIX + assetId).commit();
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
