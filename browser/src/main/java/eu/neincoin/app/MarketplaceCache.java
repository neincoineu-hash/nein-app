package eu.neincoin.app;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class MarketplaceCache {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final Object LOCK = new Object();

    private MarketplaceCache() {}

    static void save(Context context, String key, JSONObject value) throws IOException {
        if (key == null || value == null) throw new IllegalArgumentException("Missing cache value");
        synchronized (LOCK) {
            File target = file(context, key);
            File parent = target.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("Marketplace cache unavailable");
            }
            byte[] data;
            try {
                data = new JSONObject()
                        .put("savedAt", System.currentTimeMillis())
                        .put("value", value)
                        .toString().getBytes(StandardCharsets.UTF_8);
            } catch (JSONException error) {
                throw new IOException("Cannot serialize marketplace cache", error);
            }
            if (data.length > MAX_BYTES) throw new IOException("Marketplace cache entry too large");
            File temporary = new File(parent, target.getName() + ".tmp");
            boolean moved = false;
            try {
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(data);
                    output.getFD().sync();
                }
                try {
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException error) {
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                moved = true;
            } finally {
                if (!moved) temporary.delete();
            }
        }
    }

    static JSONObject load(Context context, String key) {
        if (key == null) return null;
        synchronized (LOCK) {
            try {
                File file = file(context, key);
                if (!file.isFile() || file.length() > MAX_BYTES) return null;
                JSONObject root = new JSONObject(new String(read(file), StandardCharsets.UTF_8));
                if (root.getLong("savedAt") < 0) return null;
                return root.getJSONObject("value");
            } catch (IOException | JSONException | RuntimeException error) {
                return null;
            }
        }
    }

    static void clear(Context context, String key) {
        if (key == null) return;
        synchronized (LOCK) {
            File file = file(context, key);
            file.delete();
            new File(file.getParentFile(), file.getName() + ".tmp").delete();
        }
    }

    static long size(Context context) {
        synchronized (LOCK) {
            long total = 0;
            File[] files = new File(context.getCacheDir(), "marketplace-v1").listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) total += file.length();
                }
            }
            return total;
        }
    }

    static void clearAll(Context context) {
        synchronized (LOCK) {
            File[] files = new File(context.getCacheDir(), "marketplace-v1").listFiles(
                    (directory, name) -> name.endsWith(".json") || name.endsWith(".tmp"));
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) file.delete();
                }
            }
        }
    }

    private static File file(Context context, String key) {
        return new File(new File(context.getCacheDir(), "marketplace-v1"), hash(key) + ".json");
    }

    private static String hash(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8));
            char[] hex = "0123456789abcdef".toCharArray();
            char[] result = new char[digest.length * 2];
            for (int index = 0; index < digest.length; index++) {
                int value = digest[index] & 255;
                result[index * 2] = hex[value >>> 4];
                result[index * 2 + 1] = hex[value & 15];
            }
            return new String(result);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static byte[] read(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BYTES) throw new IOException("Marketplace cache entry too large");
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }
}
