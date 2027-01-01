package eu.neincoin.app;

import android.content.Context;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

public final class ComicOfflineStore {
    private static final String PREFERENCES = "comic-offline-v1";
    private static final String COMPLETE_PREFIX = "complete.";
    private static final byte[] FORMAT = "comic-offline-url-list-v1".getBytes(StandardCharsets.UTF_8);

    private ComicOfflineStore() {}

    public static String key(List<String> urls) {
        if (urls == null || urls.isEmpty()) throw new IllegalArgumentException("Empty comic URL list");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            update(digest, FORMAT);
            updateInt(digest, urls.size());
            for (String url : urls) {
                if (url == null || url.isEmpty()) throw new IllegalArgumentException("Invalid comic URL");
                update(digest, url.getBytes(StandardCharsets.UTF_8));
            }
            byte[] bytes = digest.digest();
            StringBuilder key = new StringBuilder(bytes.length * 2);
            for (byte item : bytes) key.append(String.format("%02x", item & 255));
            return key.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    public static boolean isComplete(Context context, List<String> urls) {
        String key = key(urls);
        if (!context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(COMPLETE_PREFIX + key, false)) return false;
        for (String url : urls) {
            if (!ComicImageCache.contains(context, url)) return false;
        }
        return true;
    }

    public static void markComplete(Context context, List<String> urls, boolean complete) {
        String key = key(urls);
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
                .putBoolean(COMPLETE_PREFIX + key, complete)
                .apply();
    }

    public static void clearAll(Context context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().clear().apply();
    }

    private static void update(MessageDigest digest, byte[] bytes) {
        updateInt(digest, bytes.length);
        digest.update(bytes);
    }

    private static void updateInt(MessageDigest digest, int value) {
        digest.update((byte) (value >>> 24));
        digest.update((byte) (value >>> 16));
        digest.update((byte) (value >>> 8));
        digest.update((byte) value);
    }
}
