package eu.neincoin.app;

import org.junit.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.Assert.assertEquals;

public final class ComicCatalogLoaderTest {
    @Test public void parsesRemoteEpisodeWithoutChangingBundledCatalog() throws Exception {
        String json = "{\"schemaVersion\":1,\"groups\":[{\"titles\":[\"Štvrtá\",\"Fourth\",\"Vierte\",\"Четвёртая\"],\"episodes\":[{\"titles\":[\"Nový\",\"New\",\"Neu\",\"Новый\"],\"path\":\"present/episode-02/\",\"version\":\"v1\",\"panelCount\":7,\"extension\":\"png\",\"publishedBase\":null}]}]}";
        List<ComicCatalog.Group> groups = ComicCatalogLoader.parse(json);
        ComicCatalog.Episode episode = groups.get(0).episodes.get(0);
        assertEquals("New", episode.title("en"));
        assertEquals("https://neincoin.eu/comics/present/episode-02/v1/panels/panel-01.png", episode.panelUrl("sk", 1));
        assertEquals("https://neincoin.eu/comics/present/episode-02/v1/en/panels/panel-07.png", episode.panelUrl("en", 7));
    }

    @Test(expected = IOException.class) public void rejectsExternalPublishedBase() throws Exception {
        String json = "{\"schemaVersion\":1,\"groups\":[{\"titles\":[\"A\",\"B\",\"C\",\"D\"],\"episodes\":[{\"titles\":[\"A\",\"B\",\"C\",\"D\"],\"path\":\"episode-01/\",\"version\":\"v1\",\"panelCount\":1,\"publishedBase\":\"https://example.com/\"}]}]}";
        ComicCatalogLoader.parse(json);
    }
}
