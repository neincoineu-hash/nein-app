package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class MagicEdenApiTest {
    @Test public void parsesPopularCollections() throws Exception {
        JSONArray response = new JSONArray()
                .put(new JSONObject()
                        .put("symbol", "nein_genesis")
                        .put("name", "NEIN Genesis")
                        .put("description", "Genesis collection")
                        .put("image", "ipfs://bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/genesis.png")
                        .put("floorPrice", 1_250_000_000L)
                        .put("listedCount", "42")
                        .put("volumeAll", 9_876_543_210L)
                        .put("hasCNFTs", true))
                .put("malformed");

        ArrayList<MagicEdenApi.Collection> parsed = MagicEdenApi.parsePopular(response);
        assertEquals(1, parsed.size());
        MagicEdenApi.Collection collection = parsed.get(0);
        assertEquals("nein_genesis", collection.symbol);
        assertEquals("NEIN Genesis", collection.name);
        assertEquals("Genesis collection", collection.description);
        assertEquals("https://ipfs.io/ipfs/bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/genesis.png", collection.imageUrl);
        assertEquals(1_250_000_000L, collection.floorLamports);
        assertEquals(42L, collection.listedCount);
        assertEquals(9_876_543_210L, collection.volumeLamports);
        assertTrue(collection.hasCnft);
    }

    @Test public void parsesStatsAsLamports() throws Exception {
        MagicEdenApi.Collection stats = MagicEdenApi.parseStats("nein_genesis", new JSONObject()
                .put("floorPrice", "1500000000")
                .put("listedCount", 17)
                .put("volumeAll", 123_456_789_012L));

        assertEquals("nein_genesis", stats.symbol);
        assertEquals(1_500_000_000L, stats.floorLamports);
        assertEquals(17L, stats.listedCount);
        assertEquals(123_456_789_012L, stats.volumeLamports);
    }

    @Test public void parsesListingSolAndRawLamportPrices() throws Exception {
        JSONObject direct = new JSONObject()
                .put("price", 1.75)
                .put("listStatus", "listed")
                .put("token", new JSONObject()
                        .put("mintAddress", "mint-direct")
                        .put("name", "Direct SOL")
                        .put("image", "https://cdn.neincoin.eu/direct.png"));
        JSONObject raw = new JSONObject()
                .put("tokenMint", "mint-raw")
                .put("title", "Raw lamports")
                .put("price", 99)
                .put("priceInfo", new JSONObject().put("solPrice", new JSONObject()
                        .put("rawAmount", "2500000000")))
                .put("currentListing", new JSONObject())
                .put("seller", "seller-address");

        ArrayList<MagicEdenApi.Token> parsed = MagicEdenApi.parseListings(
                new JSONArray().put(direct).put(raw));
        assertEquals(2, parsed.size());
        assertEquals(new BigDecimal("1.75"), parsed.get(0).priceSol);
        assertTrue(parsed.get(0).listed);
        assertEquals("mint-direct", parsed.get(0).id);
        assertEquals("Direct SOL", parsed.get(0).name);
        assertEquals("https://cdn.neincoin.eu/direct.png", parsed.get(0).imageUrl);
        assertEquals(new BigDecimal("2.5"), parsed.get(1).priceSol);
        assertTrue(parsed.get(1).listed);
        assertEquals("mint-raw", parsed.get(1).id);
        assertEquals("Raw lamports", parsed.get(1).name);
        assertEquals("seller-address", parsed.get(1).owner);
    }

    @Test public void parsesUnlistedTokenWithoutTreatingPriceAsListing() throws Exception {
        MagicEdenApi.Token token = MagicEdenApi.parseToken(new JSONObject()
                .put("mintAddress", "mint-unlisted")
                .put("name", "Unlisted")
                .put("description", "Not for sale")
                .put("image", "ar://Tx_123-abc")
                .put("animationUrl", "ipfs://bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/launch.mp4")
                .put("collection", "nein_genesis")
                .put("collectionName", "NEIN Genesis")
                .put("owner", "owner-address")
                .put("compression", new JSONObject().put("compressed", true))
                .put("listStatus", "unlisted")
                .put("price", 0.75)
                .put("attributes", new JSONArray()
                        .put(new JSONObject().put("trait_type", "Edition").put("value", "Genesis"))
                        .put(new JSONObject().put("trait_type", "Number").put("value", 1))));

        assertEquals("mint-unlisted", token.id);
        assertEquals("Unlisted", token.name);
        assertEquals("Not for sale", token.description);
        assertEquals("https://arweave.net/Tx_123-abc", token.imageUrl);
        assertEquals("https://ipfs.io/ipfs/bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/launch.mp4", token.animationUrl);
        assertEquals("nein_genesis", token.collectionSymbol);
        assertEquals("NEIN Genesis", token.collectionName);
        assertEquals("owner-address", token.owner);
        assertTrue(token.compressed);
        assertFalse(token.listed);
        assertEquals(new BigDecimal("0.75"), token.priceSol);
        assertEquals(2, token.attributes.size());
        assertEquals("Edition: Genesis", token.attributes.get(0));
        assertEquals("Number: 1", token.attributes.get(1));
    }

    @Test public void emptyTokenHasSafeDefaults() {
        MagicEdenApi.Token token = MagicEdenApi.parseToken(new JSONObject());

        assertEquals("", token.id);
        assertEquals("", token.name);
        assertEquals("", token.description);
        assertEquals("", token.imageUrl);
        assertEquals("", token.animationUrl);
        assertEquals("", token.collectionSymbol);
        assertEquals("", token.collectionName);
        assertEquals("", token.owner);
        assertFalse(token.compressed);
        assertFalse(token.listed);
        assertEquals(BigDecimal.ZERO, token.priceSol);
        assertTrue(token.attributes.isEmpty());
    }

    @Test public void safeAndEmptyResponsesDoNotThrow() throws Exception {
        assertTrue(MagicEdenApi.parsePopular(null).isEmpty());
        assertTrue(MagicEdenApi.parsePopular(new JSONArray().put("invalid")).isEmpty());
        assertTrue(MagicEdenApi.parseListings(null).isEmpty());
        assertEquals(1, MagicEdenApi.parseListings(new JSONArray()
                .put("invalid").put(new JSONObject())).size());

        MagicEdenApi.Collection stats = MagicEdenApi.parseStats("fallback", null);
        assertEquals("fallback", stats.symbol);
        assertEquals(0L, stats.floorLamports);
        MagicEdenApi.Token token = MagicEdenApi.parseToken(new JSONObject()
                .put("image", "file:///sdcard/private.png")
                .put("animationUrl", "https://127.0.0.1/private.mp4")
                .put("priceInfo", new JSONObject().put("solPrice", new JSONObject()
                        .put("rawAmount", "not-a-number"))));
        assertEquals("", token.imageUrl);
        assertEquals("", token.animationUrl);
        assertEquals(BigDecimal.ZERO, token.priceSol);
        assertFalse(token.listed);
    }

    @Test public void parsesMintTransferAndSaleActivities() throws Exception {
        JSONArray response = new JSONArray()
                .put(new JSONObject()
                        .put("type", "mint")
                        .put("blockTime", 1_700_000_000L)
                        .put("source", "metaplex")
                        .put("signature", "mint-signature")
                        .put("to", "mint-recipient")
                        .put("price", 0))
                .put(new JSONObject()
                        .put("type", "transfer")
                        .put("blockTime", JSONObject.NULL)
                        .put("time", "1700000001")
                        .put("source", "solana")
                        .put("signature", "transfer-signature")
                        .put("from", "previous-owner")
                        .put("to", "next-owner"))
                .put(new JSONObject()
                        .put("type", "buyNow")
                        .put("timestamp", 1_700_000_002L)
                        .put("source", "magiceden")
                        .put("signature", "sale-signature")
                        .put("buyer", "buyer-address")
                        .put("seller", "seller-address")
                        .put("from", "seller-address")
                        .put("to", "buyer-address")
                        .put("priceInfo", new JSONObject().put("solPrice", new JSONObject()
                                .put("rawAmount", "2500000000"))));

        ArrayList<MagicEdenApi.Activity> parsed = MagicEdenApi.parseActivities(response);
        assertEquals(3, parsed.size());

        MagicEdenApi.Activity mint = parsed.get(0);
        assertEquals("mint", mint.type);
        assertEquals(1_700_000_000L, mint.time);
        assertEquals("metaplex", mint.source);
        assertEquals("mint-signature", mint.signature);
        assertEquals("mint-recipient", mint.to);
        assertEquals(BigDecimal.ZERO, mint.priceSol);

        MagicEdenApi.Activity transfer = parsed.get(1);
        assertEquals("transfer", transfer.type);
        assertEquals(1_700_000_001L, transfer.time);
        assertEquals("solana", transfer.source);
        assertEquals("transfer-signature", transfer.signature);
        assertEquals("previous-owner", transfer.from);
        assertEquals("next-owner", transfer.to);
        assertEquals(BigDecimal.ZERO, transfer.priceSol);

        MagicEdenApi.Activity sale = parsed.get(2);
        assertEquals("buyNow", sale.type);
        assertEquals(1_700_000_002L, sale.time);
        assertEquals("magiceden", sale.source);
        assertEquals("sale-signature", sale.signature);
        assertEquals("buyer-address", sale.buyer);
        assertEquals("seller-address", sale.seller);
        assertEquals("seller-address", sale.from);
        assertEquals("buyer-address", sale.to);
        assertEquals(new BigDecimal("2.5"), sale.priceSol);
    }

    @Test public void parsesDirectActivityPriceAndMissingFields() throws Exception {
        ArrayList<MagicEdenApi.Activity> parsed = MagicEdenApi.parseActivities(
                new JSONArray().put(new JSONObject().put("price", "1.75")));

        assertEquals(1, parsed.size());
        MagicEdenApi.Activity activity = parsed.get(0);
        assertEquals("", activity.type);
        assertEquals(0L, activity.time);
        assertEquals("", activity.source);
        assertEquals("", activity.signature);
        assertEquals("", activity.buyer);
        assertEquals("", activity.seller);
        assertEquals("", activity.from);
        assertEquals("", activity.to);
        assertEquals(new BigDecimal("1.75"), activity.priceSol);
    }

    @Test public void emptyActivityResponsesAreSafe() throws Exception {
        assertTrue(MagicEdenApi.parseActivities(null).isEmpty());
        assertTrue(MagicEdenApi.parseActivities(new JSONArray()).isEmpty());
        assertTrue(MagicEdenApi.parseActivities(new JSONArray().put("invalid")).isEmpty());
    }

    @Test public void directPriceResolvesHighPrecisionActivityRawAmount() throws Exception {
        ArrayList<MagicEdenApi.Activity> parsed = MagicEdenApi.parseActivities(new JSONArray()
                .put(new JSONObject()
                        .put("type", "mint")
                        .put("price", 0.00286736)
                        .put("priceInfo", new JSONObject().put("solPrice", new JSONObject()
                                .put("rawAmount", "2867360000000000")
                                .put("decimals", 9)))));

        assertEquals(new BigDecimal("0.00286736"), parsed.get(0).priceSol);
    }

    @Test public void activityPagesUseOffsetsAndDeduplicateOverlap() {
        String url = MagicEdenApi.activitiesUrl(SolanaNfts.GENESIS_ID, 200, 100);
        assertEquals("https://api-mainnet.magiceden.dev/v2/tokens/" + SolanaNfts.GENESIS_ID
                + "/activities?offset=200&limit=100", url);

        MagicEdenApi.Activity first = new MagicEdenApi.Activity("buyNow", 10, "magiceden",
                "signature", "buyer", "seller", "seller", "buyer", new BigDecimal("2.5"));
        MagicEdenApi.Activity second = new MagicEdenApi.Activity("transfer", 9, "solana",
                "other-signature", "", "", "seller", "buyer", BigDecimal.ZERO);
        ArrayList<MagicEdenApi.Activity> initial = new ArrayList<>();
        initial.add(first);
        ArrayList<MagicEdenApi.Activity> overlap = new ArrayList<>();
        overlap.add(first);
        overlap.add(second);
        ArrayList<MagicEdenApi.Activity> merged = MagicEdenApi.mergeActivities(initial, overlap);
        assertEquals(2, merged.size());
        assertEquals(first, merged.get(0));
        assertEquals(second, merged.get(1));

        MagicEdenApi.ActivityPage page = new MagicEdenApi.ActivityPage(merged, 100, 2);
        assertEquals(102, page.nextOffset);
        assertTrue(page.hasMore);
        NftActivityHistory history = new NftActivityHistory();
        history.apply(page, true);
        ArrayList<MagicEdenApi.Activity> duplicatePage = new ArrayList<>();
        duplicatePage.add(second);
        history.apply(new MagicEdenApi.ActivityPage(duplicatePage, 102, 2), false);
        assertEquals(2, history.items.size());
        assertEquals(103, history.nextOffset);
        assertFalse(history.hasMore);
        MagicEdenApi.ActivityPage partiallyParsed = new MagicEdenApi.ActivityPage(
                new ArrayList<>(), 200, 100, 100);
        assertEquals(300, partiallyParsed.nextOffset);
        assertTrue(partiallyParsed.hasMore);
    }

    @Test(expected = IllegalArgumentException.class)
    public void activityRejectsNegativeOffset() {
        MagicEdenApi.activitiesUrl(SolanaNfts.GENESIS_ID, -1, 100);
    }

    @Test public void buildsMarketplaceUrls() {
        assertEquals("https://magiceden.io/item-details/mint-123", MagicEdenApi.itemUrl("mint-123"));
        assertEquals("https://magiceden.io/marketplace/nein_genesis",
                MagicEdenApi.collectionUrl("nein_genesis"));
    }
}
