package eu.neincoin.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class NewsData {
    static final String MEDIA_VERSION = "2";
    private static final String FEED_URL = BuildConfig.NEIN_NEWS_ROOT + "feed.json";
    private static final int MAX_FEED_BYTES = 4 * 1024 * 1024;
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;
    private static final Object DISK_LOCK = new Object();
    private static List<Post> cached;
    private static long cachedAt;

    private NewsData() {}

    static synchronized List<Post> load(Context context) throws IOException {
        long now = android.os.SystemClock.elapsedRealtime();
        if (cached != null && now - cachedAt < CACHE_TTL_MS) return cached;
        Context application = context.getApplicationContext();
        if (!NetworkRules.canAutoRefresh(application)) {
            try {
                List<Post> restored = readPersistent(application);
                cached = restored;
                cachedAt = now;
                return restored;
            } catch (IOException | JSONException error) {
                if (cached != null) return cached;
                throw new IOException("Offline news refresh disabled", error);
            }
        }
        IOException networkFailure;
        try {
            String json = Http.text(FEED_URL, MAX_FEED_BYTES);
            List<Post> loaded = parseFeed(json);
            cached = loaded;
            cachedAt = now;
            try {
                writePersistent(application, json);
            } catch (IOException | RuntimeException ignored) {
            }
            return loaded;
        } catch (IOException | JSONException error) {
            networkFailure = error instanceof IOException
                    ? (IOException) error : new IOException("Invalid feed", error);
        }
        try {
            List<Post> restored = readPersistent(application);
            cached = restored;
            cachedAt = now;
            return restored;
        } catch (IOException | JSONException error) {
            if (cached != null) return cached;
            networkFailure.addSuppressed(error);
            throw networkFailure;
        }
    }

    static List<Post> parseFeed(String json) throws JSONException {
        JSONObject feed = new JSONObject(json);
        if (feed.optInt("schemaVersion") != 1) throw new JSONException("Unknown feed");
        JSONArray items = feed.getJSONArray("posts");
        if (items.length() > 100) throw new JSONException("Invalid post count");
        List<Post> posts = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            Post post = parsePost(item);
            if (!post.id.isEmpty()) posts.add(post);
        }
        if (items.length() > 0 && posts.isEmpty()) throw new JSONException("Feed has no valid posts");
        return Collections.unmodifiableList(posts);
    }

    static String permalinkUrl(String id) {
        if (id == null || !id.matches("[a-f0-9]{24}")) return "";
        return BuildConfig.NEIN_NEWS_ROOT + "p/" + id + "/";
    }

    static List<Post> readPersistent(Context context) throws IOException, JSONException {
        synchronized (DISK_LOCK) {
            File file = persistentFile(context);
            if (!file.isFile() || file.length() == 0 || file.length() > MAX_FEED_BYTES) {
                throw new IOException("No persistent news feed");
            }
            try (FileInputStream input = new FileInputStream(file);
                 ByteArrayOutputStream output = new ByteArrayOutputStream((int) file.length())) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() > MAX_FEED_BYTES - count) throw new IOException("Feed too large");
                    output.write(buffer, 0, count);
                }
                try {
                    return parseFeed(output.toString(StandardCharsets.UTF_8.name()));
                } catch (JSONException error) {
                    file.delete();
                    throw error;
                }
            }
        }
    }

    static void writePersistent(Context context, String json) throws IOException, JSONException {
        if (json == null || json.getBytes(StandardCharsets.UTF_8).length > MAX_FEED_BYTES) {
            throw new IOException("Invalid feed size");
        }
        parseFeed(json);
        synchronized (DISK_LOCK) {
            File target = persistentFile(context);
            File parent = target.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Feed cache unavailable");
            File temporary = new File(parent, target.getName() + ".tmp");
            try {
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(json.getBytes(StandardCharsets.UTF_8));
                    output.getFD().sync();
                }
                if (!temporary.renameTo(target)) throw new IOException("Cannot store news feed");
            } finally {
                if (temporary.exists()) temporary.delete();
            }
        }
    }

    static long persistentSize(Context context) {
        synchronized (DISK_LOCK) {
            File file = persistentFile(context);
            return file.isFile() && file.length() <= MAX_FEED_BYTES ? file.length() : 0;
        }
    }

    static void clearPersistent(Context context) {
        synchronized (DISK_LOCK) {
            File file = persistentFile(context);
            if (file.exists()) file.delete();
            File temporary = new File(file.getParentFile(), file.getName() + ".tmp");
            if (temporary.exists()) temporary.delete();
        }
        clearMemoryCache();
    }

    static synchronized void clearMemoryCache() {
        cached = null;
        cachedAt = 0;
    }

    private static File persistentFile(Context context) {
        return new File(new File(context.getFilesDir(), "news-v1"), "feed.json");
    }

    private static Post parsePost(JSONObject item) throws JSONException {
        JSONObject translations = item.getJSONObject("translations");
        String[] titles = new String[4];
        String[] texts = new String[4];
        for (String language : LanguageStore.languages()) {
            int index = LanguageStore.index(language);
            JSONObject selected = translations.optJSONObject(language);
            JSONObject english = translations.optJSONObject("en");
            titles[index] = text(selected, "title", text(english, "title", ""));
            texts[index] = text(selected, "text", text(english, "text", ""));
        }
        List<Source> sources = new ArrayList<>();
        JSONArray sourceItems = item.optJSONArray("sources");
        if (sourceItems != null) {
            for (int i = 0; i < Math.min(12, sourceItems.length()); i++) {
                JSONObject source = sourceItems.optJSONObject(i);
                if (source == null) continue;
                String url = source.optString("url");
                String label = source.optString("label").trim();
                if (BrowserPolicy.isSafeHttpUrl(url) && !label.isEmpty()) sources.add(new Source(label, url));
            }
        }
        String id = item.optString("id");
        JSONObject youtube = item.optJSONObject("youtube");
        String videoId = youtube == null ? "" : youtube.optString("videoId");
        boolean validVideo = id.matches("[a-f0-9]{24}") && videoId.matches("[A-Za-z0-9_-]{11}");
        String videoUrl = validVideo ? "https://www.youtube.com/watch?v=" + videoId : "";
        String thumbnailUrl = validVideo ? "https://neincoin.eu/news/media/" + id + ".jpg" : "";
        String[] nativeVideos = null;
        String[] nativePosters = null;
        if ("video".equals(item.optString("type")) && id.matches("[a-f0-9]{24}")) {
            videoUrl = BuildConfig.NEIN_NEWS_ROOT + "video.html?id=" + id;
            thumbnailUrl = BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-en-poster.webp?v=" + MEDIA_VERSION;
            nativeVideos = new String[4];
            nativePosters = new String[4];
            JSONObject media = item.optJSONObject("media");
            for (String language : LanguageStore.languages()) {
                int index = LanguageStore.index(language);
                String videoFallback = "media/nein-3d-" + language + ".mp4?v=" + MEDIA_VERSION;
                String posterFallback = "media/nein-3d-" + language + "-poster.webp?v=" + MEDIA_VERSION;
                nativeVideos[index] = mediaUrl(media, "video", language, videoFallback);
                nativePosters[index] = mediaUrl(media, "poster", language, posterFallback);
            }
        }
        return new Post(id.matches("[a-f0-9]{24}") ? id : "", titles, texts,
                item.optString("publishedAt", item.optString("createdAt")), sources, videoUrl, thumbnailUrl,
                nativeVideos, nativePosters);
    }

    private static String mediaUrl(JSONObject media, String kind, String language, String fallback) {
        JSONObject values = media == null ? null : media.optJSONObject(kind);
        String path = values == null ? "" : values.optString(language, "").trim();
        if (path.isEmpty() && values != null) path = values.optString("en", "").trim();
        if (!safeMediaPath(path)) path = fallback;
        return BuildConfig.NEIN_NEWS_ROOT + path;
    }

    private static boolean safeMediaPath(String value) {
        if (value == null || value.isEmpty() || value.length() > 256 || !value.startsWith("media/")
                || value.contains("..") || value.contains("\\") || value.contains("//")
                || value.contains("%")) return false;
        String path = value;
        int query = value.indexOf('?');
        if (query >= 0) {
            if (!value.substring(query + 1).matches("v=[A-Za-z0-9._-]+")) return false;
            path = value.substring(0, query);
        }
        return path.matches("media/[A-Za-z0-9._/-]+\\.(?:mp4|webp|png|jpg|jpeg)");
    }

    private static String text(JSONObject object, String key, String fallback) {
        if (object == null) return fallback;
        String value = object.optString(key).trim();
        return value.isEmpty() ? fallback : value;
    }

    static boolean shouldCollapseText(String text) {
        return text != null && text.length() > 700;
    }

    static ArticleParts splitArticleText(String text) {
        if (text == null) return new ArticleParts("", "");
        int boundary = text.indexOf("\n\n");
        if (boundary >= 0 && boundary <= 700) {
            return new ArticleParts(text.substring(0, boundary), text.substring(boundary + 2));
        }
        if (text.length() <= 700) return new ArticleParts(text, "");
        boundary = wordBoundary(text);
        if (boundary < 0) return new ArticleParts(text, "");
        String preview = text.substring(0, boundary).trim();
        String remainder = text.substring(boundary).trim();
        if (preview.isEmpty() || remainder.isEmpty()) return new ArticleParts(text, "");
        return new ArticleParts(preview, remainder);
    }

    private static int wordBoundary(String text) {
        int first = 0;
        while (first < text.length() && Character.isWhitespace(text.charAt(first))) first++;
        int last = text.length() - 1;
        while (last > first && Character.isWhitespace(text.charAt(last))) last--;
        int latest = Math.min(700, last - 1);
        for (int index = latest; index > first; index--) {
            if (Character.isWhitespace(text.charAt(index))) return index;
        }
        for (int index = Math.max(first + 1, latest + 1); index < last; index++) {
            if (Character.isWhitespace(text.charAt(index))) return index;
        }
        return -1;
    }

    static final class ArticleParts {
        final String preview;
        final String remainder;

        ArticleParts(String preview, String remainder) {
            this.preview = preview;
            this.remainder = remainder;
        }
    }

    static final class Post {
        final String id;
        final String[] titles;
        final String[] texts;
        final String publishedAt;
        final List<Source> sources;
        final String videoUrl;
        final String thumbnailUrl;
        private final String[] nativeVideos;
        private final String[] nativePosters;

        Post(String id, String[] titles, String[] texts, String publishedAt, List<Source> sources,
                String videoUrl, String thumbnailUrl) {
            this(id, titles, texts, publishedAt, sources, videoUrl, thumbnailUrl, null, null);
        }

        Post(String id, String[] titles, String[] texts, String publishedAt, List<Source> sources,
                String videoUrl, String thumbnailUrl, String[] nativeVideos, String[] nativePosters) {
            this.id = id;
            this.titles = titles;
            this.texts = texts;
            this.publishedAt = publishedAt;
            this.sources = Collections.unmodifiableList(sources);
            this.videoUrl = videoUrl;
            this.thumbnailUrl = thumbnailUrl;
            this.nativeVideos = nativeVideos;
            this.nativePosters = nativePosters;
        }

        String title(String language) { return titles[LanguageStore.index(language)]; }
        String text(String language) { return texts[LanguageStore.index(language)]; }
        String mediaUrl(String language) {
            return nativeVideos == null ? videoUrl : nativeVideos[LanguageStore.index(language)];
        }
        String posterUrl(String language) {
            return nativePosters == null ? thumbnailUrl : nativePosters[LanguageStore.index(language)];
        }

        String date(String language) {
            try {
                java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter
                        .ofLocalizedDate(java.time.format.FormatStyle.LONG)
                        .withLocale(new java.util.Locale(language))
                        .withZone(java.time.ZoneId.systemDefault());
                return formatter.format(Instant.parse(publishedAt));
            } catch (RuntimeException error) {
                return "";
            }
        }
    }

    static final class Source {
        final String label;
        final String url;

        Source(String label, String url) {
            this.label = label;
            this.url = url;
        }
    }
}
