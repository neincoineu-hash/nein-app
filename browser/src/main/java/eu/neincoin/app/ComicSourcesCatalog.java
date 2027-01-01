package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class ComicSourcesCatalog {
    static final int SOURCE_NETWORK = 1;
    static final int SOURCE_CACHE = 2;
    static final int SOURCE_BUNDLED = 3;
    private static final String PREFERENCES = "comic-sources";
    private static final int MAXIMUM_BYTES = 2 * 1024 * 1024;
    private static final String[] LANGUAGES = {"sk", "en", "de", "ru"};

    static final class Result {
        final JSONObject data;
        final int source;

        Result(JSONObject data, int source) {
            this.data = data;
            this.source = source;
        }
    }

    private ComicSourcesCatalog() {}

    static Result load(Context context, ComicCatalog.Episode episode) throws IOException, JSONException {
        return load(context, episode, Http::text,
                (path, maximumBytes) -> readAsset(context, path));
    }

    static Result load(Context context, ComicCatalog.Episode episode,
                       ComicCatalogLoader.TextLoader network,
                       ComicCatalogLoader.TextLoader bundled) throws IOException, JSONException {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        if (NetworkRules.canAutoRefresh(context)) {
            try {
                String json = network.load(episode.sourcesUrl(), MAXIMUM_BYTES);
                JSONObject data = parse(episode, json);
                preferences.edit().putString(episode.path, json).apply();
                return new Result(data, SOURCE_NETWORK);
            } catch (Exception ignored) {
            }
        }
        String cached = preferences.getString(episode.path, null);
        if (cached != null) {
            try {
                return new Result(parse(episode, cached), SOURCE_CACHE);
            } catch (Exception ignored) {
                preferences.edit().remove(episode.path).apply();
            }
        }
        return new Result(parse(episode, bundled.load(episode.sourcesAssetPath(), MAXIMUM_BYTES)), SOURCE_BUNDLED);
    }

    static JSONObject parse(ComicCatalog.Episode episode, String json) throws JSONException, IOException {
        JSONObject root = new JSONObject(json);
        if (root.optInt("schemaVersion") != 1) throw new IOException("Unknown sources schema");
        if (!episode.path.equals(root.optString("path"))) throw new IOException("Sources episode mismatch");
        String kind = root.optString("kind");
        if (!kind.equals("documents") && !kind.equals("fiction")) throw new IOException("Invalid sources kind");
        translations(root.getJSONObject("episodeTitles"));
        JSONArray documents = root.getJSONArray("documents");
        if (documents.length() > 100) throw new IOException("Too many source documents");
        for (int index = 0; index < documents.length(); index++) {
            JSONObject document = documents.getJSONObject(index);
            if (!BrowserPolicy.isSafeHttpUrl(document.optString("url"))) throw new IOException("Invalid source URL");
            translations(document.getJSONObject("titles"));
            translations(document.getJSONObject("descriptions"));
            JSONArray panels = document.getJSONArray("panels");
            for (int panel = 0; panel < panels.length(); panel++) {
                int value = panels.getInt(panel);
                if (value < 1 || value > episode.panelCount) throw new IOException("Invalid source panel");
            }
        }
        translatedArray(root.getJSONObject("notices"));
        if (root.has("rules")) translatedArray(root.getJSONObject("rules"));
        if (root.has("article")) {
            JSONObject article = root.getJSONObject("article");
            if (!BrowserPolicy.isSafeHttpUrl(article.optString("url"))) throw new IOException("Invalid article URL");
            translations(article.getJSONObject("titles"));
            translations(article.getJSONObject("descriptions"));
        }
        if (root.has("artwork")) {
            JSONObject artwork = root.getJSONObject("artwork");
            translatedArray(artwork.getJSONObject("texts"));
            JSONArray links = artwork.getJSONArray("links");
            for (int index = 0; index < links.length(); index++) {
                JSONObject link = links.getJSONObject(index);
                if (link.optString("label").isEmpty() || !BrowserPolicy.isSafeHttpUrl(link.optString("url"))) {
                    throw new IOException("Invalid artwork link");
                }
            }
        }
        return root;
    }

    static String localized(JSONObject object, String language) {
        if (object == null) return "";
        String value = object.optString(language, "");
        return value.isEmpty() ? object.optString("en", "") : value;
    }

    static JSONArray localizedArray(JSONObject object, String language) {
        if (object == null) return new JSONArray();
        JSONArray values = object.optJSONArray(language);
        if (values == null) values = object.optJSONArray("en");
        return values == null ? new JSONArray() : values;
    }

    private static void translations(JSONObject object) throws JSONException, IOException {
        for (String language : LANGUAGES) {
            String value = object.getString(language).trim();
            if (value.isEmpty()) throw new IOException("Missing source translation");
        }
    }

    private static void translatedArray(JSONObject object) throws JSONException, IOException {
        for (String language : LANGUAGES) {
            JSONArray values = object.getJSONArray(language);
            if (values.length() == 0) throw new IOException("Missing source notes");
            for (int index = 0; index < values.length(); index++) {
                if (values.getString(index).trim().isEmpty()) throw new IOException("Empty source note");
            }
        }
    }

    private static String readAsset(Context context, String path) throws IOException {
        try (InputStream input = context.getAssets().open(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16384];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAXIMUM_BYTES) throw new IOException("Bundled sources are too large");
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
