package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class BrowserPolicyTest {
    @Test public void acceptsOnlyHttpsWithHost() {
        assertTrue(BrowserPolicy.isSafeHttpUrl("https://neincoin.eu/news/"));
        assertFalse(BrowserPolicy.isSafeHttpUrl("http://neincoin.eu/"));
        assertFalse(BrowserPolicy.isSafeHttpUrl("file:///sdcard/test.pdf"));
        assertFalse(BrowserPolicy.isSafeHttpUrl("https:///missing-host"));
        assertFalse(BrowserPolicy.isSafeHttpUrl("javascript:alert(1)"));
        assertFalse(BrowserPolicy.isSafeHttpUrl(null));
    }

    @Test public void detectsPdfByPathNotQuery() {
        assertTrue(BrowserPolicy.isPdf("https://neincoin.eu/document.pdf"));
        assertTrue(BrowserPolicy.isPdf("https://neincoin.eu/document.pdf?download=1"));
        assertFalse(BrowserPolicy.isPdf("https://neincoin.eu/document.txt"));
        assertFalse(BrowserPolicy.isPdf("https://neincoin.eu/?file=document.pdf"));
    }

    @Test public void detectsAudioAndVideoByPath() {
        assertTrue(BrowserPolicy.isVideo("https://neincoin.eu/media/video.mp4"));
        assertTrue(BrowserPolicy.isVideo("https://neincoin.eu/media/stream.m3u8?quality=high"));
        assertTrue(BrowserPolicy.isAudio("https://neincoin.eu/media/song.mp3"));
        assertTrue(BrowserPolicy.isAudio("https://neincoin.eu/media/song.flac?download=1"));
        assertFalse(BrowserPolicy.isVideo("https://neincoin.eu/media/song.mp3"));
        assertFalse(BrowserPolicy.isAudio("https://neincoin.eu/media/video.mp4"));
        assertFalse(BrowserPolicy.isVideo("https://neincoin.eu/?file=video.mp4"));
        assertFalse(BrowserPolicy.isAudio("not a url"));
    }

    @Test public void exposesOnlyHostAndRejectsCredentialsAndNonstandardPorts() {
        assertTrue(BrowserPolicy.host("HTTPS://NeinCoin.eu/path").equals("neincoin.eu"));
        assertTrue(BrowserPolicy.host("https://neincoin.eu").isEmpty() == false);
        assertTrue(BrowserPolicy.isSafeHttpUrl("https://neincoin.eu:443/path"));
        assertFalse(BrowserPolicy.isSafeHttpUrl("https://user:pass@neincoin.eu/path"));
        assertFalse(BrowserPolicy.isSafeHttpUrl("https://neincoin.eu:8443/path"));
        assertTrue(BrowserPolicy.host("not a url").isEmpty());
    }

    @Test public void permitsOnlyExplicitExternalSchemes() {
        assertTrue(BrowserPolicy.isAllowedExternalScheme("mailto:user@example.com"));
        assertTrue(BrowserPolicy.isAllowedExternalScheme("tel:+421900000000"));
        assertTrue(BrowserPolicy.isAllowedExternalScheme("solana:recipient"));
        assertFalse(BrowserPolicy.isAllowedExternalScheme("https://neincoin.eu"));
        assertFalse(BrowserPolicy.isAllowedExternalScheme("javascript:alert(1)"));
        assertFalse(BrowserPolicy.isAllowedExternalScheme("file:///sdcard/test.pdf"));
        assertFalse(BrowserPolicy.isAllowedExternalScheme("content://contacts"));
        assertFalse(BrowserPolicy.isAllowedExternalScheme(null));
    }
}
