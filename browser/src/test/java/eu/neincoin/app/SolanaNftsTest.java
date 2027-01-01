package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class SolanaNftsTest {
    private static final String OWNER = "6jd34eyvc8qKtZbwtxLbzJ8uHLZ8EQdiF8nRmoQkEEo8";
    private static final String COLLECTION = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
    private static final String TOKEN_2022 = "So11111111111111111111111111111111111111112";

    @Test public void parsesGenesisCoreAsset() throws Exception {
        JSONObject asset = asset(SolanaNfts.GENESIS_ID, "MplCoreAsset")
                .put("content", new JSONObject()
                        .put("links", new JSONObject()
                                .put("image", "ipfs://bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/genesis.png")
                                .put("animation_url", "ar://Tx_123-abc"))
                        .put("metadata", new JSONObject()
                                .put("name", "NEIN Genesis")
                                .put("description", "Genesis Core asset")
                                .put("attributes", new JSONArray()
                                        .put(new JSONObject().put("trait_type", "Edition").put("value", "Genesis"))
                                        .put(new JSONObject().put("trait_type", "Number").put("value", 1)))))
                .put("grouping", new JSONArray().put(new JSONObject()
                        .put("group_key", "collection").put("group_value", COLLECTION)))
                .put("ownership", new JSONObject().put("owner", OWNER))
                .put("compression", new JSONObject().put("compressed", false));

        SolanaNfts.NftAsset parsed = page(1, 1, asset).items.get(0);
        assertEquals(SolanaNfts.GENESIS_ID, parsed.id);
        assertEquals("NEIN Genesis", parsed.name);
        assertEquals("Genesis Core asset", parsed.description);
        assertEquals("https://ipfs.io/ipfs/bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/genesis.png", parsed.imageUrl);
        assertEquals("https://arweave.net/Tx_123-abc", parsed.videoUrl);
        assertEquals(COLLECTION, parsed.collection);
        assertEquals(OWNER, parsed.owner);
        assertEquals("MplCoreAsset", parsed.interfaceName);
        assertFalse(parsed.compressed);
        assertEquals(2, parsed.attributes.size());
        assertEquals("Edition: Genesis", parsed.attributes.get(0));
        assertEquals("Number: 1", parsed.attributes.get(1));
    }

    @Test public void keepsStandardCompressedAndToken2022Nfts() throws Exception {
        JSONObject standard = asset(OWNER, "V1_NFT")
                .put("content", new JSONObject()
                        .put("links", new JSONObject().put("image", "https://cdn.neincoin.eu/standard.png"))
                        .put("metadata", new JSONObject()
                                .put("name", "Standard NFT")
                                .put("collection", new JSONObject().put("name", "Standard Collection"))));
        JSONObject compressed = asset("11111111111111111111111111111111", "V1_NFT")
                .put("content", new JSONObject().put("metadata", new JSONObject().put("name", "Compressed NFT")))
                .put("compression", new JSONObject().put("compressed", true).put("tree", COLLECTION));
        JSONObject token2022 = asset(TOKEN_2022, "V1_NFT")
                .put("content", new JSONObject()
                        .put("links", new JSONObject().put("animation_url", "https://cdn.neincoin.eu/token-2022.mp4"))
                        .put("metadata", new JSONObject().put("name", "Token-2022 NFT")))
                .put("token_info", new JSONObject().put("token_program", "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"));

        SolanaNfts.Page parsed = page(1, 3, standard, compressed, token2022);
        assertEquals(3, parsed.items.size());
        assertEquals("Standard NFT", parsed.items.get(0).name);
        assertEquals("Standard Collection", parsed.items.get(0).collection);
        assertEquals("https://cdn.neincoin.eu/standard.png", parsed.items.get(0).imageUrl);
        assertTrue(parsed.items.get(1).compressed);
        assertEquals(TOKEN_2022, parsed.items.get(2).id);
        assertEquals("https://cdn.neincoin.eu/token-2022.mp4", parsed.items.get(2).videoUrl);
    }

    @Test public void readsMediaFromDasFilesWhenLinksAreMissing() throws Exception {
        JSONObject asset = asset(SolanaNfts.GENESIS_ID, "MplCoreAsset")
                .put("content", new JSONObject()
                        .put("files", new JSONArray()
                                .put(new JSONObject().put("uri", "ipfs://bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/genesis.png")
                                        .put("mime", "image/png"))
                                .put(new JSONObject().put("uri", "https://neincoin.eu/genesis/launch_video.mp4")
                                        .put("mime", "video/mp4")))
                        .put("metadata", new JSONObject().put("name", "NEIN Genesis")));

        SolanaNfts.NftAsset parsed = page(1, 1, asset).items.get(0);
        assertEquals("https://ipfs.io/ipfs/bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/genesis.png", parsed.imageUrl);
        assertEquals("https://neincoin.eu/genesis/launch_video.mp4", parsed.videoUrl);
    }

    @Test public void readsMissingImageFromExternalNftMetadata() throws Exception {
        SolanaNfts.NftAsset asset = new SolanaNfts.NftAsset(
                "FLgAsX9emBiZfJM9dnSKewDbUNHiViN48HmPDWrwAnLi", "$JUP", "",
                "", "", "", "V1_NFT", true, new ArrayList<>(), OWNER,
                "https://gateway.pinata.cloud/ipfs/bafkreia3vckgpepr6spohgfn5iyyuud5i2t6x7jb2zd6lzdbb4dh46l7uq");
        JSONObject metadata = new JSONObject()
                .put("name", "$JUP")
                .put("symbol", "JUP")
                .put("image", "https://gateway.pinata.cloud/ipfs/bafybeig7qggxvxq6vwmzigyraqjt2zuf2ibeq5tmjmffuocrukl4psxhue")
                .put("properties", new JSONObject().put("category", "image"));

        SolanaNfts.NftAsset parsed = SolanaNfts.mergeExternalMetadata(asset, metadata);
        assertEquals("$JUP", parsed.name);
        assertEquals("https://gateway.pinata.cloud/ipfs/bafybeig7qggxvxq6vwmzigyraqjt2zuf2ibeq5tmjmffuocrukl4psxhue", parsed.imageUrl);
        assertEquals(OWNER, parsed.owner);
        assertTrue(parsed.compressed);
    }

    @Test public void filtersBurntAndMalformedEntriesWithoutDroppingValidOnes() throws Exception {
        JSONObject burnt = asset(OWNER, "V1_NFT").put("burnt", true);
        JSONObject invalidId = asset("not-a-solana-address", "V1_NFT");
        JSONObject missingInterface = new JSONObject().put("id", TOKEN_2022);
        JSONObject unsafeMedia = asset(SolanaNfts.GENESIS_ID, "MplCoreAsset")
                .put("content", new JSONObject().put("links", new JSONObject()
                        .put("image", "file:///sdcard/image.png")
                        .put("animation_url", "https://127.0.0.1/video.mp4")));

        SolanaNfts.Page parsed = page(1, 6, new JSONArray().put("malformed"), burnt, invalidId,
                missingInterface, unsafeMedia);
        assertEquals(1, parsed.items.size());
        assertEquals(SolanaNfts.GENESIS_ID, parsed.items.get(0).id);
        assertEquals("", parsed.items.get(0).imageUrl);
        assertEquals("", parsed.items.get(0).videoUrl);
        assertEquals(6, parsed.total);
    }

    @Test public void preservesDasPagination() throws Exception {
        SolanaNfts.Page middle = page(2, 250);
        assertEquals(2, middle.page);
        assertEquals(250, middle.total);
        assertTrue(middle.hasMore);
        assertTrue(middle.items.isEmpty());

        SolanaNfts.Page last = page(3, 250);
        assertEquals(3, last.page);
        assertFalse(last.hasMore);
    }

    @Test(expected = IOException.class)
    public void rejectsRpcError() throws Exception {
        SolanaNfts.parsePage(new JSONObject().put("error", new JSONObject().put("code", -32602)), 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidRequestedPage() throws Exception {
        SolanaNfts.parsePage(new JSONObject(), 0);
    }

    private static SolanaNfts.Page page(int page, int total, Object... entries) throws Exception {
        JSONArray items = new JSONArray();
        for (Object entry : entries) {
            if (entry instanceof JSONArray) {
                JSONArray values = (JSONArray) entry;
                for (int index = 0; index < values.length(); index++) items.put(values.get(index));
            } else {
                items.put(entry);
            }
        }
        JSONObject response = new JSONObject().put("result", new JSONObject()
                .put("items", items).put("total", total).put("page", page));
        return SolanaNfts.parsePage(response, page);
    }

    private static JSONObject asset(String id, String interfaceName) throws Exception {
        return new JSONObject().put("id", id).put("interface", interfaceName).put("burnt", false);
    }
}
