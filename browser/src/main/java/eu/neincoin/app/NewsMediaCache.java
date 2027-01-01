package eu.neincoin.app;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

final class NewsMediaCache {
    static final int MAX_IMAGE_BYTES = 20 * 1024 * 1024;
    static final int MAX_VIDEO_BYTES = 64 * 1024 * 1024;
    private static final long MAX_DIRECTORY_BYTES = 256L * 1024 * 1024;
    private static final String DIRECTORY = "news-media-v1";
    private static final Object LOCK = new Object();

    private enum Kind { IMAGE, VIDEO }

    private NewsMediaCache() {}

    static boolean handles(String url) {
        return kind(url) != null;
    }

    static byte[] readImage(Context context, String url) {
        synchronized (LOCK) {
            File file = file(context, url, Kind.IMAGE);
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

    static File videoFile(Context context, String url) {
        synchronized (LOCK) {
            File file = file(context, url, Kind.VIDEO);
            if (file == null) return null;
            if (!validVideo(file)) {
                if (file.exists()) file.delete();
                return null;
            }
            file.setLastModified(System.currentTimeMillis());
            return file;
        }
    }

    static void writeImage(Context context, String url, byte[] data) throws IOException {
        validateImage(data);
        store(context, url, data, Kind.IMAGE);
    }

    static File writeVideo(Context context, String url, byte[] data) throws IOException {
        if (data == null || data.length == 0 || data.length > MAX_VIDEO_BYTES) {
            throw new IOException("Invalid news video size");
        }
        return store(context, url, data, Kind.VIDEO);
    }

    static long size(Context context) {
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

    static void clearAll(Context context) {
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

    private static File store(Context context, String url, byte[] data, Kind kind) throws IOException {
        File target = file(context, url, kind);
        if (target == null) throw new IOException("Invalid news media URL");
        synchronized (LOCK) {
            File parent = target.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("News cache unavailable");
            deleteTemporaryFiles(parent);
            File temporary = new File(parent, target.getName() + ".tmp");
            try {
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(data);
                    output.getFD().sync();
                }
                if (kind == Kind.VIDEO && !validVideo(temporary)) {
                    throw new IOException("Invalid news video data");
                }
                if (!temporary.renameTo(target)) throw new IOException("Cannot store news media");
                target.setLastModified(System.currentTimeMillis());
            } finally {
                if (temporary.exists()) temporary.delete();
            }
            trim(parent);
            if (!target.isFile()) throw new IOException("News media was evicted");
            return target;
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
            throw new IOException("Invalid news image size");
        }
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                throw new IOException("Invalid news image data");
            }
        } catch (RuntimeException error) {
            throw new IOException("Invalid news image data", error);
        }
    }

    private static boolean validVideo(File file) {
        if (!file.isFile() || file.length() == 0 || file.length() > MAX_VIDEO_BYTES) return false;
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            String width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return mime != null && mime.startsWith("video/")
                    && positive(width) && positive(duration);
        } catch (RuntimeException error) {
            return false;
        } finally {
            try {
                retriever.release();
            } catch (IOException | RuntimeException ignored) {
            }
        }
    }

    private static boolean positive(String value) {
        if (value == null) return false;
        try {
            return Long.parseLong(value) > 0;
        } catch (NumberFormatException error) {
            return false;
        }
    }

    private static Kind kind(String url) {
        if (url == null || !BrowserPolicy.isSafeHttpUrl(url)
                || !url.startsWith(BuildConfig.NEIN_NEWS_ROOT + "media/")) return null;
        try {
            String path = URI.create(url).getPath();
            if (path == null) return null;
            path = path.toLowerCase(Locale.ROOT);
            if (path.endsWith(".mp4")) return Kind.VIDEO;
            if (path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg")
                    || path.endsWith(".webp")) return Kind.IMAGE;
            return null;
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private static File directory(Context context) {
        return new File(context.getCacheDir(), DIRECTORY);
    }

    private static File file(Context context, String url, Kind expected) {
        if (kind(url) != expected) return null;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder(digest.length * 2);
            for (byte item : digest) key.append(String.format(Locale.ROOT, "%02x", item & 255));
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
