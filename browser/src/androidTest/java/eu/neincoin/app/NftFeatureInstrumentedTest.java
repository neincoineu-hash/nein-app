package eu.neincoin.app;

import android.content.Context;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

public final class NftFeatureInstrumentedTest {
    private NftFeatureInstrumentedTest() {}

    public static void runAll(Context context) throws Exception {
        String suffix = Long.toString(System.nanoTime());
        String firstId = "nft-feature-a-" + suffix;
        String secondId = "nft-feature-b-" + suffix;
        String thirdId = "nft-feature-c-" + suffix;
        String symbol = "nft-feature-" + suffix;
        try {
            verifyAtomicPreferences(context, firstId, secondId);
            verifyFirstSeenAndSorting(context, firstId, secondId, thirdId);
            verifyPriceHistory(context, symbol);
            verifyBulkShare(context, firstId, secondId);
            verifyMediaShare(context, firstId, secondId);
        } finally {
            NftPreferencesStore.setHidden(context, Arrays.asList(firstId, secondId, thirdId), false);
            NftLocalHistoryStore.clearAsset(context, firstId);
            NftLocalHistoryStore.clearAsset(context, secondId);
            NftLocalHistoryStore.clearAsset(context, thirdId);
            NftPriceHistoryStore.clear(context, symbol);
        }
    }

    private static void verifyAtomicPreferences(Context context, String firstId, String secondId) {
        NftPreferencesStore.setHidden(context, Arrays.asList(firstId, secondId), true);
        check(NftPreferencesStore.isHidden(context, firstId)
                && NftPreferencesStore.isHidden(context, secondId), "Bulk hide did not persist every ID");
        NftPreferencesStore.setHidden(context, Arrays.asList(firstId, "missing", null), false);
        check(!NftPreferencesStore.isHidden(context, firstId)
                && NftPreferencesStore.isHidden(context, secondId), "Bulk unhide changed the wrong IDs");
    }

    private static void verifyFirstSeenAndSorting(Context context, String firstId, String secondId,
            String thirdId) {
        SolanaNfts.NftAsset first = asset(firstId, "Same", "Collection B");
        SolanaNfts.NftAsset second = asset(secondId, "Alpha", "Collection A");
        SolanaNfts.NftAsset third = asset(thirdId, "Same", "Collection A");
        NftLocalHistoryStore.observeAt(context, Arrays.asList(first, second), 200);
        NftLocalHistoryStore.observeAt(context, Arrays.asList(first), 100);
        check(NftLocalHistoryStore.firstSeen(context, firstId) == 200,
                "First-recorded timestamp was overwritten");

        ArrayList<SolanaNfts.NftAsset> byName = NftAssetSorter.sorted(
                Arrays.asList(first, third, second), NftAssetSorter.NAME,
                id -> NftLocalHistoryStore.firstSeen(context, id), Collator.getInstance(Locale.US));
        check(byName.get(0).id.equals(secondId) && byName.get(1).id.equals(firstId)
                && byName.get(2).id.equals(thirdId), "Name sort or asset ID tiebreak is not deterministic");
        ArrayList<SolanaNfts.NftAsset> byCollection = NftAssetSorter.sorted(
                Arrays.asList(first, second, third), NftAssetSorter.COLLECTION,
                id -> NftLocalHistoryStore.firstSeen(context, id), Collator.getInstance(Locale.US));
        check(byCollection.get(0).id.equals(secondId) && byCollection.get(1).id.equals(thirdId)
                && byCollection.get(2).id.equals(firstId), "Collection sort is not deterministic");
        ArrayList<SolanaNfts.NftAsset> byFirstSeen = NftAssetSorter.sorted(
                Arrays.asList(first, third, second), NftAssetSorter.FIRST_SEEN,
                id -> NftLocalHistoryStore.firstSeen(context, id), Collator.getInstance(Locale.US));
        check(byFirstSeen.get(0).id.equals(firstId) && byFirstSeen.get(1).id.equals(secondId)
                && byFirstSeen.get(2).id.equals(thirdId), "First-recorded sort is not chronological");
    }

    private static void verifyPriceHistory(Context context, String symbol) {
        NftPriceHistoryStore.recordAt(context, symbol.toUpperCase(Locale.ROOT), 2_000_000_000L, 200);
        NftPriceHistoryStore.recordAt(context, symbol, 1_000_000_000L, 100);
        NftPriceHistoryStore.recordAt(context, symbol, 3_000_000_000L, 200);
        ArrayList<NftPriceHistoryStore.Sample> samples = NftPriceHistoryStore.samples(context, symbol);
        check(samples.size() == 2, "Price history backfilled or failed to replace a same-time sample");
        check(samples.get(0).timestamp == 100 && samples.get(0).floorLamports == 1_000_000_000L
                && samples.get(1).timestamp == 200 && samples.get(1).floorLamports == 3_000_000_000L,
                "Price samples are not timestamped and ordered correctly");
    }

    private static void verifyBulkShare(Context context, String firstId, String secondId) {
        String text = NftActions.shareText(context, Arrays.asList(
                asset(firstId, "First", ""), asset(secondId, "Second", ""),
                asset(firstId, "Duplicate", "")));
        check(occurrences(text, "\n" + firstId + "\n") == 1
                && occurrences(text, "\n" + secondId + "\n") == 1,
                "Bulk share did not deduplicate asset IDs");
        check(occurrences(text, NftActions.shareUrl(firstId)) == 1
                && occurrences(text, NftActions.shareUrl(secondId)) == 1,
                "Bulk share did not include every NEIN URL exactly once");
        check(text.contains("First\n" + firstId) && text.contains("Second\n" + secondId),
                "Bulk share is missing a name or ID");
    }

    private static void verifyMediaShare(Context context, String firstId, String secondId) throws Exception {
        String imageUrl = "https://neincoin.eu/assets/nein_icon_64.png?nft-share-test=1";
        android.graphics.Bitmap source = android.graphics.Bitmap.createBitmap(32, 16,
                android.graphics.Bitmap.Config.ARGB_8888);
        try {
            java.io.ByteArrayOutputStream encoded = new java.io.ByteArrayOutputStream();
            check(source.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, encoded),
                    "Could not create NFT share test image");
            NftImageCache.write(context, imageUrl, encoded.toByteArray());
        } finally {
            source.recycle();
        }
        SolanaNfts.NftAsset firstAsset = new SolanaNfts.NftAsset(firstId, "First", "", imageUrl, "",
                "", "", false, new ArrayList<>());
        SolanaNfts.NftAsset secondAsset = new SolanaNfts.NftAsset(secondId, "Second", "", imageUrl, "",
                "", "", false, new ArrayList<>());
        NftActions.SharedImage first = NftActions.prepareImage(context, firstAsset);
        NftActions.SharedImage second = NftActions.prepareImage(context, secondAsset);
        check(first != null && second != null, "Cached NFT images were not prepared for sharing");
        check("image/png".equals(first.mimeType) && "image/png".equals(second.mimeType),
                "NFT share did not produce a compatible PNG MIME type");
        check("content".equals(first.uri.getScheme())
                        && "image/png".equals(context.getContentResolver().getType(first.uri)),
                "NFT image is not exposed through the read-only content provider");
        try (java.io.InputStream input = context.getContentResolver().openInputStream(first.uri)) {
            android.graphics.Bitmap decoded = android.graphics.BitmapFactory.decodeStream(input);
            check(decoded != null && decoded.getWidth() == 32 && decoded.getHeight() == 16,
                    "Shared NFT image bytes are not readable by the receiving app");
            if (decoded != null) decoded.recycle();
        }

        String text = NftActions.shareText(context, Arrays.asList(firstAsset, secondAsset));
        android.content.Intent single = NftActions.createShareIntent(context, text,
                new ArrayList<>(java.util.Collections.singletonList(first)));
        check(android.content.Intent.ACTION_SEND.equals(single.getAction())
                        && "image/png".equals(single.getType())
                        && first.uri.equals(single.getParcelableExtra(android.content.Intent.EXTRA_STREAM))
                        && single.getClipData() != null && single.getClipData().getItemCount() == 1
                        && (single.getFlags() & android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                        && text.equals(single.getStringExtra(android.content.Intent.EXTRA_TEXT)),
                "Single NFT share lost its image, text or URI permission");

        android.content.Intent multiple = NftActions.createShareIntent(context, text,
                new ArrayList<>(Arrays.asList(first, second)));
        ArrayList<android.net.Uri> streams = multiple.getParcelableArrayListExtra(
                android.content.Intent.EXTRA_STREAM);
        check(android.content.Intent.ACTION_SEND_MULTIPLE.equals(multiple.getAction())
                        && "image/*".equals(multiple.getType()) && streams != null && streams.size() == 2
                        && multiple.getClipData() != null && multiple.getClipData().getItemCount() == 2,
                "Bulk NFT share did not include every image and URI grant");

        SolanaNfts.NftAsset video = new SolanaNfts.NftAsset(firstId, "Video", "", imageUrl,
                "https://neincoin.eu/genesis/launch_video.mp4", "", "", false, new ArrayList<>());
        check(NftActions.prepareImage(context, video) == null,
                "Video NFT should share its link instead of an attachment");
        check(NftActions.prepareImage(context, asset(firstId, "No image", "")) == null,
                "NFT without an image did not use the text fallback");
        android.content.Intent fallback = NftActions.createShareIntent(context, text, new ArrayList<>());
        check(android.content.Intent.ACTION_SEND.equals(fallback.getAction())
                        && "text/plain".equals(fallback.getType())
                        && !fallback.hasExtra(android.content.Intent.EXTRA_STREAM)
                        && text.equals(fallback.getStringExtra(android.content.Intent.EXTRA_TEXT)),
                "Text-only NFT fallback is not intact");
    }

    private static SolanaNfts.NftAsset asset(String id, String name, String collection) {
        return new SolanaNfts.NftAsset(id, name, "", "", "", collection, "", false,
                new ArrayList<>());
    }

    private static int occurrences(String text, String value) {
        int count = 0;
        int offset = 0;
        while ((offset = text.indexOf(value, offset)) >= 0) {
            count++;
            offset += value.length();
        }
        return count;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
