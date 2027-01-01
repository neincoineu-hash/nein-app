package eu.neincoin.app;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;

final class NftImageCache {
    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private static final long MAX_DIRECTORY_BYTES = 100L * 1024 * 1024;
    private static final Object LOCK = new Object();

    private NftImageCache() {}

    static byte[] read(Context context, String url) {
        synchronized (LOCK) {
            File file = file(context, url);
            if (!file.isFile() || file.length() > MAX_IMAGE_BYTES) return null;
            try (FileInputStream input = new FileInputStream(file);
                 java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                return output.toByteArray();
            } catch (IOException | RuntimeException error) {
                return null;
            }
        }
    }

    static void write(Context context, String url, byte[] data) throws IOException {
        if (data == null || data.length == 0 || data.length > MAX_IMAGE_BYTES) {
            throw new IOException("Invalid NFT image size");
        }
        synchronized (LOCK) {
            File target = file(context, url);
            File parent = target.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Image cache unavailable");
            File temporary = new File(parent, target.getName() + ".tmp");
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                output.write(data);
                output.getFD().sync();
            }
            if (target.exists() && !target.delete()) throw new IOException("Cannot replace image cache");
            if (!temporary.renameTo(target)) throw new IOException("Cannot store image cache");
            trim(parent);
        }
    }

    static long size(Context context) {
        synchronized (LOCK) {
            long total = 0;
            File[] files = new File(context.getCacheDir(), "nft-images-v1").listFiles();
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
            File[] files = new File(context.getCacheDir(), "nft-images-v1").listFiles(
                    (directory, name) -> name.endsWith(".bin") || name.endsWith(".tmp"));
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) file.delete();
                }
            }
        }
    }

    static void prune(Context context, java.util.HashSet<String> validUrls) {
        if (validUrls == null) return;
        synchronized (LOCK) {
            java.util.HashSet<String> validNames = new java.util.HashSet<>();
            for (String url : validUrls) {
                if (url != null) validNames.add(file(context, url).getName());
            }
            File[] files = new File(context.getCacheDir(), "nft-images-v1").listFiles(
                    (directory, name) -> name.endsWith(".bin") || name.endsWith(".tmp"));
            if (files != null) {
                for (File file : files) {
                    if (!file.isFile()) continue;
                    String name = file.getName();
                    String imageName = name.endsWith(".tmp")
                            ? name.substring(0, name.length() - 4) : name;
                    if (!validNames.contains(imageName)) file.delete();
                }
            }
        }
    }

    private static File file(Context context, String url) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder();
            for (byte item : digest) key.append(String.format("%02x", item & 255));
            return new File(new File(context.getCacheDir(), "nft-images-v1"), key + ".bin");
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static void trim(File directory) {
        File[] files = directory.listFiles();
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        long total = 0;
        for (File file : files) total += file.length();
        for (File file : files) {
            if (total <= MAX_DIRECTORY_BYTES) break;
            long size = file.length();
            if (file.delete()) total -= size;
        }
    }
}
