package eu.neincoin.app;

import android.content.Context;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;

public final class ComicImageCache {
    static final int MAX_IMAGE_BYTES = 20 * 1024 * 1024;
    private static final long MAX_DIRECTORY_BYTES = 512L * 1024 * 1024;
    private static final String DIRECTORY = "comic-offline-images-v1";
    private static final Object LOCK = new Object();

    private ComicImageCache() {}

    public static byte[] read(Context context, String url) {
        synchronized (LOCK) {
            File file = file(context, url);
            if (file == null) return null;
            byte[] data = readValidImage(file);
            if (data == null) {
                if (file.exists()) file.delete();
                return null;
            }
            file.setLastModified(System.currentTimeMillis());
            return data;
        }
    }

    public static void write(Context context, String url, byte[] data) throws IOException {
        if (file(context, url) == null) throw new IOException("Invalid comic image URL");
        validateImage(data);
        synchronized (LOCK) {
            File target = file(context, url);
            File parent = target.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("Comic image cache unavailable");
            }
            deleteTemporaryFiles(parent);
            File temporary = new File(parent, target.getName() + ".tmp");
            try {
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(data);
                    output.getFD().sync();
                }
                if (!temporary.renameTo(target)) throw new IOException("Cannot store comic image");
                target.setLastModified(System.currentTimeMillis());
            } finally {
                if (temporary.exists()) temporary.delete();
            }
            trim(parent);
        }
    }

    public static boolean contains(Context context, String url) {
        return read(context, url) != null;
    }

    public static long size(Context context) {
        synchronized (LOCK) {
            long total = 0;
            File[] files = directory(context).listFiles(
                    (parent, name) -> name.endsWith(".bin") || name.endsWith(".tmp"));
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) total += file.length();
                }
            }
            return total;
        }
    }

    public static void clearAll(Context context) {
        synchronized (LOCK) {
            File[] files = directory(context).listFiles(
                    (parent, name) -> name.endsWith(".bin") || name.endsWith(".tmp"));
            if (files != null) {
                for (File file : files) {
                    if (file.isFile()) file.delete();
                }
            }
        }
    }

    private static byte[] readValidImage(File file) {
        if (!file.isFile() || file.length() == 0 || file.length() > MAX_IMAGE_BYTES) return null;
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream((int) file.length())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() > MAX_IMAGE_BYTES - count) return null;
                output.write(buffer, 0, count);
            }
            byte[] data = output.toByteArray();
            validateImage(data);
            return data;
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    private static void validateImage(byte[] data) throws IOException {
        if (data == null || data.length == 0 || data.length > MAX_IMAGE_BYTES) {
            throw new IOException("Invalid comic image size");
        }
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                throw new IOException("Invalid comic image data");
            }
        } catch (RuntimeException error) {
            throw new IOException("Invalid comic image data", error);
        }
    }

    private static File directory(Context context) {
        return new File(context.getCacheDir(), DIRECTORY);
    }

    private static File file(Context context, String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder(digest.length * 2);
            for (byte item : digest) key.append(String.format("%02x", item & 255));
            return new File(directory(context), key + ".bin");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void deleteTemporaryFiles(File directory) {
        File[] files = directory.listFiles((parent, name) -> name.endsWith(".tmp"));
        if (files != null) {
            for (File file : files) {
                if (file.isFile()) file.delete();
            }
        }
    }

    private static void trim(File directory) {
        File[] files = directory.listFiles((parent, name) -> name.endsWith(".bin"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
        long total = 0;
        for (File file : files) {
            if (file.isFile()) total += file.length();
        }
        for (File file : files) {
            if (total <= MAX_DIRECTORY_BYTES) break;
            if (!file.isFile()) continue;
            long size = file.length();
            if (file.delete()) total -= size;
        }
    }
}
