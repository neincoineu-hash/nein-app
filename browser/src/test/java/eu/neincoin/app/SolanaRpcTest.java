package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class SolanaRpcTest {
    @Test public void convertsLamportsToSol() throws Exception {
        JSONObject response = new JSONObject().put("result", new JSONObject().put("value", 736549834L));
        assertEquals(new BigDecimal("0.736549834"), SolanaRpc.solBalance(response));
    }

    @Test public void sumsNeinAccounts() throws Exception {
        JSONArray accounts = new JSONArray();
        accounts.put(account("100.25"));
        accounts.put(account("2.75"));
        JSONObject response = new JSONObject().put("result", new JSONObject().put("value", accounts));
        assertEquals(new BigDecimal("103.00"), SolanaRpc.neinBalance(response));
    }

    @Test public void parsesExactSolNeinAndNftMovementsFromFixture() throws Exception {
        String wallet = SolanaPay.NEIN_MINT;
        String other = "11111111111111111111111111111111";
        byte[] nftKey = new byte[32];
        nftKey[31] = 7;
        String nftMint = Base58.encode(nftKey);
        JSONObject transaction = new JSONObject()
                .put("blockTime", 1700000000L)
                .put("message", new JSONObject()
                        .put("accountKeys", new JSONArray()
                                .put(new JSONObject().put("pubkey", wallet))
                                .put(new JSONObject().put("pubkey", other))
                                .put("nein-token-account").put("nft-token-account"))
                        .put("instructions", new JSONArray()))
                .put("meta", new JSONObject()
                        .put("preBalances", new JSONArray().put(1000000000L).put(2000000000L)
                                .put(0).put(0))
                        .put("postBalances", new JSONArray().put(750000000L).put(3000000000L)
                                .put(0).put(0))
                        .put("preTokenBalances", new JSONArray()
                                .put(tokenBalance(2, SolanaPay.NEIN_MINT, wallet, "1000000", 6))
                                .put(tokenBalance(3, nftMint, wallet, "1", 0)))
                        .put("postTokenBalances", new JSONArray()
                                .put(tokenBalance(2, SolanaPay.NEIN_MINT, wallet, "2500000", 6)))
                        .put("innerInstructions", new JSONArray()));

        SolanaHistory.Entry entry = SolanaHistory.parseTransaction(wallet, "fixture-signature",
                new JSONObject().put("result", transaction));
        assertEquals(1700000000L, entry.blockTime);
        assertEquals(3, entry.movements.size());
        assertMovement(entry.movements.get(0), SolanaHistory.Asset.SOL, "-0.25");
        assertMovement(entry.movements.get(1), SolanaHistory.Asset.NEIN, "1.5");
        assertMovement(entry.movements.get(2), SolanaHistory.Asset.NFT, "-1");
        assertFalse(entry.movements.get(0).incoming());
        assertTrue(entry.movements.get(1).incoming());
        assertFalse(entry.partial);
    }

    @Test public void deduplicatesPagesAndFlagsCompressedNftFixture() throws Exception {
        ArrayList<SolanaHistory.Movement> noMovements = new ArrayList<>();
        SolanaHistory.Entry first = new SolanaHistory.Entry("one", 1, "finalized", false,
                false, noMovements);
        SolanaHistory.Entry replacement = new SolanaHistory.Entry("one", 2, "finalized", false,
                false, noMovements);
        SolanaHistory.Page merged = SolanaHistory.merge(
                new SolanaHistory.Page(new ArrayList<>(java.util.Collections.singletonList(first)),
                        "one", true, false),
                new SolanaHistory.Page(new ArrayList<>(java.util.Collections.singletonList(replacement)),
                        "next", false, true));
        assertEquals(1, merged.items.size());
        assertEquals(2, merged.items.get(0).blockTime);
        assertEquals("next", merged.nextBefore);
        assertTrue(merged.partial);

        String wallet = SolanaPay.NEIN_MINT;
        JSONObject compressed = new JSONObject()
                .put("message", new JSONObject()
                        .put("accountKeys", new JSONArray().put(wallet))
                        .put("instructions", new JSONArray().put(new JSONObject()
                                .put("programId", "BGUMAp9Gq7iTEuizy4pqaxsTyUCBK68MDfK752saRPUY"))))
                .put("meta", new JSONObject()
                        .put("preBalances", new JSONArray().put(1))
                        .put("postBalances", new JSONArray().put(1)));
        assertTrue(SolanaHistory.parseTransaction(wallet, "compressed", 0, "finalized",
                false, compressed).partial);
    }

    private static JSONObject tokenBalance(int accountIndex, String mint, String owner,
                                           String amount, int decimals) throws Exception {
        return new JSONObject()
                .put("accountIndex", accountIndex)
                .put("mint", mint)
                .put("owner", owner)
                .put("uiTokenAmount", new JSONObject()
                        .put("amount", amount)
                        .put("decimals", decimals));
    }

    private static void assertMovement(SolanaHistory.Movement movement, SolanaHistory.Asset asset,
                                       String amount) {
        assertEquals(asset, movement.asset);
        assertEquals(0, new BigDecimal(amount).compareTo(movement.amount));
    }

    private static JSONObject account(String amount) throws Exception {
        JSONObject tokenAmount = new JSONObject().put("tokenAmount", new JSONObject().put("uiAmountString", amount));
        JSONObject info = new JSONObject().put("info", tokenAmount);
        JSONObject parsed = new JSONObject().put("parsed", info);
        JSONObject data = new JSONObject().put("data", parsed);
        return new JSONObject().put("account", data);
    }
}
