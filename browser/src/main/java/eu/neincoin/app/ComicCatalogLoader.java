package eu.neincoin.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class ComicCatalogLoader {
    private static final String CATALOG_URL = "https://neincoin.eu/comics/catalog.json";
    private static final String PREFERENCES = "comic-catalog";
    private static final String JSON_KEY = "json";
    private static final String PUBLIC_ROOT = "https://neincoin.eu/";

    private ComicCatalogLoader() {}

    interface TextLoader {
        String load(String location, int maximumBytes) throws IOException;
    }

    static List<ComicCatalog.Group> load(Context context) {
        return load(context, Http::text);
    }

    static List<ComicCatalog.Group> load(Context context, TextLoader network) {
        if (NetworkRules.canAutoRefresh(context)) {
            try {
                String json = network.load(CATALOG_URL, 1024 * 1024);
                List<ComicCatalog.Group> groups = parse(json);
                context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                        .edit().putString(JSON_KEY, json).apply();
                ComicCatalog.useGroups(groups);
                return groups;
            } catch (Exception ignored) {
            }
        }
        return cached(context);
    }

    static List<ComicCatalog.Group> cached(Context context) {
        String json = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getString(JSON_KEY, null);
        if (json != null) {
            try {
                List<ComicCatalog.Group> groups = parse(json);
                ComicCatalog.useGroups(groups);
                return groups;
            } catch (Exception ignored) {
                context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                        .edit().remove(JSON_KEY).apply();
            }
        }
        return ComicCatalog.currentGroups();
    }

    static List<ComicCatalog.Group> parse(String json) throws JSONException, IOException {
        JSONObject root = new JSONObject(json);
        if (root.optInt("schemaVersion") != 1) throw new IOException("Unknown catalog schema");
        JSONArray sourceGroups = root.getJSONArray("groups");
        if (sourceGroups.length() == 0 || sourceGroups.length() > 50) throw new IOException("Invalid group count");
        List<ComicCatalog.Group> groups = new ArrayList<>();
        for (int groupIndex = 0; groupIndex < sourceGroups.length(); groupIndex++) {
            JSONObject sourceGroup = sourceGroups.getJSONObject(groupIndex);
            String[] groupTitles = titles(sourceGroup.getJSONArray("titles"));
            JSONArray sourceEpisodes = sourceGroup.getJSONArray("episodes");
            if (sourceEpisodes.length() == 0 || sourceEpisodes.length() > 100) throw new IOException("Invalid episode count");
            List<ComicCatalog.Episode> episodes = new ArrayList<>();
            for (int episodeIndex = 0; episodeIndex < sourceEpisodes.length(); episodeIndex++) {
                JSONObject item = sourceEpisodes.getJSONObject(episodeIndex);
                String[] episodeTitles = titles(item.getJSONArray("titles"));
                String path = item.getString("path");
                String version = item.getString("version");
                int panelCount = item.getInt("panelCount");
                String extension = item.optString("extension", "webp");
                String publishedBase = item.isNull("publishedBase") ? null : item.getString("publishedBase");
                if (!path.matches("[a-z0-9-]+(?:/[a-z0-9-]+)*/?")) throw new IOException("Invalid episode path");
                if (!version.isEmpty() && !version.matches("v\\d+")) throw new IOException("Invalid episode version");
                if (panelCount < 1 || panelCount > 200) throw new IOException("Invalid panel count");
                if (!extension.matches("png|jpg|jpeg|webp")) throw new IOException("Invalid panel extension");
                if (publishedBase != null && !publishedBase.startsWith(PUBLIC_ROOT)) throw new IOException("Invalid published base");
                episodes.add(new ComicCatalog.Episode(episodeTitles, path, version, panelCount, extension, publishedBase));
            }
            groups.add(new ComicCatalog.Group(groupTitles, episodes));
        }
        return Collections.unmodifiableList(groups);
    }

    private static String[] titles(JSONArray source) throws JSONException, IOException {
        if (source.length() != 4) throw new IOException("Four translations required");
        String[] titles = new String[4];
        for (int index = 0; index < titles.length; index++) {
            titles[index] = source.getString(index).trim();
            if (titles[index].isEmpty()) throw new IOException("Empty translation");
        }
        return titles;
    }
}
