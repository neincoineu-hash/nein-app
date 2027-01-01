package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ComicCatalogTest {
    @Test public void containsOnlyPublishedEpisodesInEveryLanguage() {
        int episodes = 0;
        for (ComicCatalog.Group group : ComicCatalog.GROUPS) {
            for (String language : LanguageStore.languages()) {
                assertFalse(group.title(language).isEmpty());
            }
            for (ComicCatalog.Episode episode : group.episodes) {
                episodes++;
                assertTrue(episode.panelCount > 0);
                assertTrue(episode.coverUrl().startsWith("https://neincoin.eu/"));
                for (String language : LanguageStore.languages()) {
                    assertFalse(episode.title(language).isEmpty());
                    assertTrue(episode.panelUrl(language, 1).contains("panel-01."));
                    assertTrue(episode.panelUrl(language, episode.panelCount).contains("panel-"));
                }
            }
        }
        assertEquals(12, episodes);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingPanel() {
        ComicCatalog.GROUPS.get(0).episodes.get(0).panelUrl("sk", 25);
    }
}
