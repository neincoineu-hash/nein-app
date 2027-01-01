package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class NftGalleryActivityTest {
    @Test public void restoredCacheIsMarkedOfflineOnlyWhenRefreshIsUnavailable() {
        assertTrue(NftGalleryActivity.showOfflineCopy(true, false));
        assertFalse(NftGalleryActivity.showOfflineCopy(true, true));
        assertFalse(NftGalleryActivity.showOfflineCopy(false, false));
        assertFalse(NftGalleryActivity.showOfflineCopy(false, true));
    }
}
