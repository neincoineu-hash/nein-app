package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class SolanaPayTest {
    private static final String ADDRESS = SolanaPay.NEIN_MINT;
    private static final String OTHER = "11111111111111111111111111111111";

    @Test public void parsesSolTransferAndPreservesOriginalUri() {
        String uri = "solana:" + ADDRESS + "?amount=1.230000000&reference=" + OTHER
                + "&label=Coffee%20%26%20tea&message=Thank%20you%20%2B%20friends&memo=Table%207";
        SolanaPay.Transfer transfer = SolanaPay.parseTransferUri(uri);
        assertEquals(uri, transfer.originalUri);
        assertEquals(ADDRESS, transfer.address);
        assertEquals(SolanaPay.Asset.SOL, transfer.asset);
        assertEquals("1.23", transfer.amount);
        assertEquals(OTHER, transfer.reference);
        assertEquals("Coffee & tea", transfer.label);
        assertEquals("Thank you + friends", transfer.message);
        assertEquals("Table 7", transfer.memo);
    }

    @Test public void parsesNeinTransferAndOptionalAmount() {
        String uri = "solana:" + ADDRESS + "?spl-token=" + SolanaPay.NEIN_MINT + "&amount=0.000001";
        SolanaPay.Transfer transfer = SolanaPay.parseTransferUri(uri);
        assertEquals(SolanaPay.Asset.NEIN, transfer.asset);
        assertEquals("0.000001", transfer.amount);
        assertEquals("", SolanaPay.parseTransferUri("solana:" + ADDRESS).amount);
        assertEquals(SolanaPay.Asset.SOL, SolanaPay.parseTransferUri("solana:" + ADDRESS).asset);
    }

    @Test public void createsUriWithReferenceAndGeneratesSecureReferences() {
        String reference = Base58.randomAddress();
        assertTrue(reference, Base58.isSolanaAddress(reference));
        assertFalse(reference.equals(Base58.randomAddress()));
        String uri = SolanaPay.createUri(ADDRESS, SolanaPay.Asset.NEIN, "2.500000",
                "Shop", "Invoice", reference);
        assertEquals("solana:" + ADDRESS + "?amount=2.5&spl-token=" + SolanaPay.NEIN_MINT
                + "&label=Shop&message=Invoice&reference=" + reference, uri);
        assertEquals(reference, SolanaPay.parseTransferUri(uri).reference);
        try {
            SolanaPay.createUri(ADDRESS, SolanaPay.Asset.SOL, "1", "", "", "invalid");
            fail("Accepted invalid reference");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test public void rejectsNonTransferAndMalformedUris() {
        assertInvalid(null);
        assertInvalid("");
        assertInvalid("https://example.com/pay");
        assertInvalid("SOLANA:" + ADDRESS);
        assertInvalid("solana:https%3A%2F%2Fexample.com%2Fpay");
        assertInvalid("solana:not-an-address?amount=1");
        assertInvalid("solana:" + ADDRESS + "#fragment");
        assertInvalid("solana:" + ADDRESS + "?amount=1&unknown=value");
        assertInvalid("solana:" + ADDRESS + "?amount=1&amount=2");
        assertInvalid("solana:" + ADDRESS + "?amount=1&%61mount=2");
        assertInvalid("solana:" + ADDRESS + "?label=%ZZ");
        assertInvalid("solana:" + ADDRESS + "?amount=");
        assertInvalid("solana:" + ADDRESS + "?spl-token=");
        assertInvalid("solana:" + ADDRESS + "?reference=invalid");
        StringBuilder tooLong = new StringBuilder("solana:").append(ADDRESS).append("?label=");
        while (tooLong.length() <= 2048) tooLong.append('a');
        assertInvalid(tooLong.toString());
    }

    @Test public void rejectsInvalidAmountsAndWrongMint() {
        String[] amounts = {"0", "0.0", "-1", "+1", "1e2", "NaN", "1,2", "1.", ".1",
                "1.0000000001"};
        for (String amount : amounts) {
            assertInvalid("solana:" + ADDRESS + "?amount=" + amount);
        }
        assertInvalid("solana:" + ADDRESS + "?spl-token=" + SolanaPay.NEIN_MINT
                + "&amount=0.0000001");
        assertInvalid("solana:" + ADDRESS + "?spl-token=" + OTHER + "&amount=1");
    }

    private static void assertInvalid(String uri) {
        try {
            SolanaPay.parseTransferUri(uri);
            fail("Accepted invalid Solana Pay URI: " + uri);
        } catch (IllegalArgumentException expected) {
        }
    }
}
