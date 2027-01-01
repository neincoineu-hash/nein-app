package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public final class ComicNetworkRulesTest {
    @Test public void catalogSkipsNetworkWithoutAllowedWifiAndUsesCache() throws Exception {
        List<ComicCatalog.Group> original = ComicCatalog.currentGroups();
        try {
            InMemoryContext context = new InMemoryContext();
            NetworkRules.setWifiOnly(context, true);
            context.getSharedPreferences("comic-catalog", 0)
                    .edit().putString("json", catalogJson("Cached")).commit();
            int[] networkCalls = {0};

            List<ComicCatalog.Group> result = ComicCatalogLoader.load(context, (url, maximumBytes) -> {
                networkCalls[0]++;
                return catalogJson("Network");
            });

            assertEquals(0, networkCalls[0]);
            assertEquals("Cached", result.get(0).title("en"));
        } finally {
            ComicCatalog.useGroups(original);
        }
    }

    @Test public void catalogStillLoadsNetworkWhenAutoRefreshIsAllowed() throws Exception {
        List<ComicCatalog.Group> original = ComicCatalog.currentGroups();
        try {
            InMemoryContext context = new InMemoryContext();
            int[] networkCalls = {0};

            List<ComicCatalog.Group> result = ComicCatalogLoader.load(context, (url, maximumBytes) -> {
                networkCalls[0]++;
                return catalogJson("Network");
            });

            assertEquals(1, networkCalls[0]);
            assertEquals("Network", result.get(0).title("en"));
            assertEquals(catalogJson("Network"), context.getSharedPreferences("comic-catalog", 0)
                    .getString("json", ""));
        } finally {
            ComicCatalog.useGroups(original);
        }
    }

    @Test public void catalogWithoutCacheKeepsBundledGroupsOffline() throws Exception {
        List<ComicCatalog.Group> original = ComicCatalog.currentGroups();
        try {
            InMemoryContext context = new InMemoryContext();
            NetworkRules.setWifiOnly(context, true);
            int[] networkCalls = {0};

            List<ComicCatalog.Group> result = ComicCatalogLoader.load(context, (url, maximumBytes) -> {
                networkCalls[0]++;
                return catalogJson("Network");
            });

            assertEquals(0, networkCalls[0]);
            assertSame(original, result);
        } finally {
            ComicCatalog.useGroups(original);
        }
    }

    @Test public void sourcesSkipNetworkWithoutAllowedWifiAndUseCache() throws Exception {
        InMemoryContext context = new InMemoryContext();
        NetworkRules.setWifiOnly(context, true);
        ComicCatalog.Episode episode = episode();
        context.getSharedPreferences("comic-sources", 0)
                .edit().putString(episode.path, sourcesJson(episode, "cache")).commit();
        int[] networkCalls = {0};
        int[] bundledCalls = {0};

        ComicSourcesCatalog.Result result = ComicSourcesCatalog.load(context, episode,
                (url, maximumBytes) -> {
                    networkCalls[0]++;
                    return sourcesJson(episode, "network");
                }, (path, maximumBytes) -> {
                    bundledCalls[0]++;
                    return sourcesJson(episode, "bundled");
                });

        assertEquals(ComicSourcesCatalog.SOURCE_CACHE, result.source);
        assertEquals(0, networkCalls[0]);
        assertEquals(0, bundledCalls[0]);
        assertEquals("cache", notice(result.data));
    }

    @Test public void sourcesWithoutCacheUseBundledDataOffline() throws Exception {
        InMemoryContext context = new InMemoryContext();
        NetworkRules.setWifiOnly(context, true);
        ComicCatalog.Episode episode = episode();
        int[] networkCalls = {0};

        ComicSourcesCatalog.Result result = ComicSourcesCatalog.load(context, episode,
                (url, maximumBytes) -> {
                    networkCalls[0]++;
                    return sourcesJson(episode, "network");
                }, (path, maximumBytes) -> sourcesJson(episode, "bundled"));

        assertEquals(ComicSourcesCatalog.SOURCE_BUNDLED, result.source);
        assertEquals(0, networkCalls[0]);
        assertEquals("bundled", notice(result.data));
    }

    @Test public void sourcesKeepNetworkAndCacheFallbackWhenAutoRefreshIsAllowed() throws Exception {
        InMemoryContext context = new InMemoryContext();
        ComicCatalog.Episode episode = episode();
        ComicSourcesCatalog.Result network = ComicSourcesCatalog.load(context, episode,
                (url, maximumBytes) -> sourcesJson(episode, "network"),
                (path, maximumBytes) -> sourcesJson(episode, "bundled"));
        assertEquals(ComicSourcesCatalog.SOURCE_NETWORK, network.source);
        assertEquals("network", notice(network.data));

        ComicSourcesCatalog.Result cached = ComicSourcesCatalog.load(context, episode,
                (url, maximumBytes) -> {
                    throw new IOException("offline");
                }, (path, maximumBytes) -> sourcesJson(episode, "bundled"));
        assertEquals(ComicSourcesCatalog.SOURCE_CACHE, cached.source);
        assertEquals("network", notice(cached.data));
    }

    private static ComicCatalog.Episode episode() {
        return new ComicCatalog.Episode(new String[]{"Diel", "Episode", "Episode", "Эпизод"},
                "episode-01/", "", 1);
    }

    private static String catalogJson(String title) {
        try {
            JSONArray titles = new JSONArray().put(title).put(title).put(title).put(title);
            JSONObject episode = new JSONObject().put("titles", titles).put("path", "present/episode-02/")
                    .put("version", "v1").put("panelCount", 1).put("extension", "png")
                    .put("publishedBase", JSONObject.NULL);
            JSONObject group = new JSONObject().put("titles", titles)
                    .put("episodes", new JSONArray().put(episode));
            return new JSONObject().put("schemaVersion", 1)
                    .put("groups", new JSONArray().put(group)).toString();
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    private static String sourcesJson(ComicCatalog.Episode episode, String marker) {
        try {
            JSONObject titles = new JSONObject();
            JSONObject notices = new JSONObject();
            for (String language : new String[]{"sk", "en", "de", "ru"}) {
                titles.put(language, "Title");
                notices.put(language, new JSONArray().put(marker));
            }
            return new JSONObject().put("schemaVersion", 1).put("path", episode.path)
                    .put("kind", "documents").put("episodeTitles", titles)
                    .put("documents", new JSONArray()).put("notices", notices).toString();
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    private static String notice(JSONObject data) throws Exception {
        return data.getJSONObject("notices").getJSONArray("en").getString(0);
    }
}
