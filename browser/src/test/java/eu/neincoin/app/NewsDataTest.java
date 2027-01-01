package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class NewsDataTest {
    @Test public void collapsesOnlyLongArticles() {
        String longText = "x".repeat(701);
        assertTrue(NewsData.shouldCollapseText(longText));
        assertFalse(NewsData.shouldCollapseText("x".repeat(700)));
        assertFalse(NewsData.shouldCollapseText("Short video description"));
        assertFalse(NewsData.shouldCollapseText(null));
    }

    @Test public void keepsFirstParagraphVisibleAndCollapsesRemainder() {
        NewsData.ArticleParts parts = NewsData.splitArticleText(
                "First paragraph.\n\nSecond paragraph.\n\nThird paragraph.");
        assertEquals("First paragraph.", parts.preview);
        assertEquals("Second paragraph.\n\nThird paragraph.", parts.remainder);
        NewsData.ArticleParts single = NewsData.splitArticleText("One paragraph");
        assertEquals("One paragraph", single.preview);
        assertEquals("", single.remainder);
    }

    @Test public void splitsLongTextWithoutParagraphsAtAWordBoundary() {
        String text = "word ".repeat(180).trim();
        NewsData.ArticleParts parts = NewsData.splitArticleText(text);

        assertTrue(parts.preview.length() >= 500 && parts.preview.length() <= 700);
        assertTrue(parts.preview.endsWith("word"));
        assertFalse(parts.remainder.isEmpty());
        assertTrue(parts.remainder.startsWith("word"));
        assertEquals(text, parts.preview + " " + parts.remainder);
    }

    @Test public void splitsOversizedFirstParagraphBeforeShowingRemainder() {
        String first = "word ".repeat(180).trim();
        NewsData.ArticleParts parts = NewsData.splitArticleText(first + "\n\nSecond paragraph.");

        assertTrue(parts.preview.length() >= 500 && parts.preview.length() <= 700);
        assertTrue(parts.remainder.endsWith("Second paragraph."));
        assertFalse(parts.remainder.isEmpty());
    }

    @Test public void acceptsAnEmptyPublishedFeed() throws Exception {
        assertTrue(NewsData.parseFeed("{\"schemaVersion\":1,\"posts\":[]}").isEmpty());
    }

    @Test public void buildsSafeStaticPermalinksOnlyForValidIds() {
        String id = "77967d79fa49249d96b4c1f2";
        assertEquals(BuildConfig.NEIN_NEWS_ROOT + "p/" + id + "/", NewsData.permalinkUrl(id));
        assertEquals("", NewsData.permalinkUrl("not-an-id"));
        assertEquals("", NewsData.permalinkUrl(null));
    }
}
