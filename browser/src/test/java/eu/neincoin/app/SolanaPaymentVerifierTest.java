package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public final class SolanaPaymentVerifierTest {
    private static final String RECIPIENT = SolanaPay.NEIN_MINT;
    private static final String REFERENCE = "11111111111111111111111111111111";
    private static final String OTHER = Base58.encode(new byte[]{0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1});
    private static final String SIGNATURE = "finalized-payment-signature";

    @Test public void verifiesFinalizedSolAndIsRepeatable() throws Exception {
        FakeRpc rpc = new FakeRpc()
                .response("getSignaturesForAddress", signatures("finalized", JSONObject.NULL))
                .response("getTransaction", solTransaction(RECIPIENT, REFERENCE, "1234567891"));
        for (int attempt = 0; attempt < 2; attempt++) {
            SolanaPaymentVerifier.Verification result = SolanaPaymentVerifier.verify(
                    RECIPIENT, "SOL", "1.234567891", REFERENCE, rpc);
            assertEquals(SIGNATURE, result.signature);
            assertEquals(1_700_000_000_000L, result.paidAt);
        }
        assertEquals(2, rpc.count("getSignaturesForAddress"));
        assertEquals(2, rpc.count("getTransaction"));
    }

    @Test public void verifiesNeinUsingExactRawBaseUnits() throws Exception {
        FakeRpc rpc = new FakeRpc()
                .response("getSignaturesForAddress", signatures("finalized", JSONObject.NULL))
                .response("getTransaction", neinTransaction(RECIPIENT, REFERENCE,
                        SolanaPay.NEIN_MINT, "1"));
        SolanaPaymentVerifier.Verification result = SolanaPaymentVerifier.verify(
                RECIPIENT, "NEIN", "0.000001", REFERENCE, rpc);
        assertEquals(SIGNATURE, result.signature);
    }

    @Test public void inspectReportsCheckingFinalizedNotFoundAndRpcError() throws Exception {
        assertEquals(SolanaPaymentVerifier.InspectStatus.CHECKING,
                SolanaPaymentVerifier.Inspection.checking().status);

        FakeRpc finalized = new FakeRpc()
                .response("getSignaturesForAddress", signatures("finalized", JSONObject.NULL))
                .response("getTransaction", solTransaction(RECIPIENT, REFERENCE, "1250000000"));
        SolanaPaymentVerifier.Inspection found = SolanaPaymentVerifier.inspect(
                RECIPIENT, "SOL", "1.25", REFERENCE, finalized);
        assertEquals(SolanaPaymentVerifier.InspectStatus.FINALIZED, found.status);
        assertEquals(SIGNATURE, found.signature);
        assertEquals(1_700_000_000_000L, found.paidAt);

        FakeRpc empty = new FakeRpc().response("getSignaturesForAddress",
                new JSONObject().put("result", new JSONArray()));
        SolanaPaymentVerifier.Inspection notFound = SolanaPaymentVerifier.inspect(
                RECIPIENT, "SOL", "1.25", REFERENCE, empty);
        assertEquals(SolanaPaymentVerifier.InspectStatus.NOT_FOUND_YET, notFound.status);
        assertEquals("", notFound.signature);

        SolanaPaymentVerifier.Inspection network = SolanaPaymentVerifier.inspect(
                RECIPIENT, "SOL", "1.25", REFERENCE, new FakeRpc().failure(new IOException("offline")));
        assertEquals(SolanaPaymentVerifier.InspectStatus.RPC_ERROR, network.status);
        assertEquals(SolanaPaymentVerifier.InspectStatus.RPC_ERROR,
                SolanaPaymentVerifier.inspect(RECIPIENT, "SOL", "1.25", REFERENCE,
                        new FakeRpc().failure(new IOException(
                                "No finalized transaction matches this invoice"))).status);

        FakeRpc malformed = new FakeRpc().response("getSignaturesForAddress", new JSONObject());
        assertEquals(SolanaPaymentVerifier.InspectStatus.RPC_ERROR,
                SolanaPaymentVerifier.inspect(RECIPIENT, "SOL", "1.25", REFERENCE, malformed).status);
    }

    @Test public void inspectNeverFinalizesNearMatches() throws Exception {
        assertInspectNotFound("SOL", "1.25", solTransaction(OTHER, REFERENCE, "1250000000"));
        assertInspectNotFound("SOL", "1.25", solTransaction(RECIPIENT, REFERENCE, "1249999999"));
        assertInspectNotFound("SOL", "1.25", solTransaction(RECIPIENT, OTHER, "1250000000"));
        assertInspectNotFound("NEIN", "1.25", neinTransaction(RECIPIENT, REFERENCE, OTHER, "1250000"));
        assertInspectNotFound("NEIN", "1.25", neinTransaction(RECIPIENT, REFERENCE,
                SolanaPay.NEIN_MINT, "1250001"));
    }

    @Test public void rejectsWrongRecipientAmountMintOrMissingReference() throws Exception {
        assertRejected("SOL", "1.25", solTransaction(OTHER, REFERENCE, "1250000000"));
        assertRejected("SOL", "1.25", solTransaction(RECIPIENT, REFERENCE, "1249999999"));
        assertRejected("SOL", "1.25", solTransaction(RECIPIENT, OTHER, "1250000000"));
        assertRejected("NEIN", "1.25", neinTransaction(OTHER, REFERENCE,
                SolanaPay.NEIN_MINT, "1250000"));
        assertRejected("NEIN", "1.25", neinTransaction(RECIPIENT, REFERENCE, OTHER, "1250000"));
        assertRejected("NEIN", "1.25", neinTransaction(RECIPIENT, REFERENCE,
                SolanaPay.NEIN_MINT, "1250001"));
    }

    @Test public void rejectsFailedAndUnfinalizedTransactions() throws Exception {
        FakeRpc failed = new FakeRpc()
                .response("getSignaturesForAddress", signatures("finalized", new JSONObject().put("code", 1)))
                .response("getTransaction", solTransaction(RECIPIENT, REFERENCE, "1250000000"));
        assertRejected("SOL", "1.25", failed);
        assertEquals(0, failed.count("getTransaction"));

        FakeRpc unfinalized = new FakeRpc()
                .response("getSignaturesForAddress", signatures("confirmed", JSONObject.NULL))
                .response("getTransaction", solTransaction(RECIPIENT, REFERENCE, "1250000000"));
        assertRejected("SOL", "1.25", unfinalized);
        assertEquals(0, unfinalized.count("getTransaction"));

        JSONObject failedTransaction = solTransaction(RECIPIENT, REFERENCE, "1250000000");
        failedTransaction.getJSONObject("result").getJSONObject("meta").put("err", new JSONObject());
        assertRejected("SOL", "1.25", failedTransaction);
    }

    @Test public void propagatesNetworkAndMalformedFailures() throws Exception {
        FakeRpc network = new FakeRpc().failure(new IOException("offline"));
        assertRejected("SOL", "1.25", network);

        FakeRpc malformed = new FakeRpc().response("getSignaturesForAddress", new JSONObject());
        assertRejected("SOL", "1.25", malformed);

        FakeRpc invalidAmount = new FakeRpc();
        assertRejected("SOL", "0.0000000001", invalidAmount);
        assertEquals(0, invalidAmount.count("getSignaturesForAddress"));
    }

    private static void assertInspectNotFound(String asset, String amount, JSONObject transaction)
            throws Exception {
        FakeRpc rpc = new FakeRpc()
                .response("getSignaturesForAddress", signatures("finalized", JSONObject.NULL))
                .response("getTransaction", transaction);
        SolanaPaymentVerifier.Inspection result = SolanaPaymentVerifier.inspect(
                RECIPIENT, asset, amount, REFERENCE, rpc);
        assertEquals(SolanaPaymentVerifier.InspectStatus.NOT_FOUND_YET, result.status);
        assertEquals("", result.signature);
    }

    private static void assertRejected(String asset, String amount, JSONObject transaction) throws Exception {
        FakeRpc rpc = new FakeRpc()
                .response("getSignaturesForAddress", signatures("finalized", JSONObject.NULL))
                .response("getTransaction", transaction);
        assertRejected(asset, amount, rpc);
    }

    private static void assertRejected(String asset, String amount, FakeRpc rpc) throws Exception {
        try {
            SolanaPaymentVerifier.verify(RECIPIENT, asset, amount, REFERENCE, rpc);
            fail("Accepted an invalid payment");
        } catch (IOException expected) {
        }
    }

    private static JSONObject signatures(String status, Object error) throws JSONException {
        return new JSONObject().put("result", new JSONArray().put(new JSONObject()
                .put("signature", SIGNATURE)
                .put("confirmationStatus", status)
                .put("err", error)
                .put("blockTime", 1_700_000_000L)));
    }

    private static JSONObject solTransaction(String recipient, String reference, String lamports)
            throws JSONException {
        JSONObject parsed = new JSONObject().put("type", "transfer").put("info", new JSONObject()
                .put("destination", recipient).put("lamports", lamports));
        return transaction(reference, new JSONObject().put("program", "system").put("parsed", parsed));
    }

    private static JSONObject neinTransaction(String recipient, String reference, String mint, String amount)
            throws JSONException {
        JSONObject parsed = new JSONObject().put("type", "transferChecked").put("info", new JSONObject()
                .put("destination", OTHER)
                .put("mint", mint)
                .put("tokenAmount", new JSONObject().put("amount", amount)));
        JSONObject result = transaction(reference,
                new JSONObject().put("program", "spl-token").put("parsed", parsed));
        result.getJSONObject("result").getJSONObject("transaction").getJSONObject("message")
                .getJSONArray("accountKeys").put(OTHER);
        result.getJSONObject("result").getJSONObject("meta").put("postTokenBalances",
                new JSONArray().put(new JSONObject().put("accountIndex", 2)
                        .put("mint", mint).put("owner", recipient)));
        return result;
    }

    private static JSONObject transaction(String reference, JSONObject instruction) throws JSONException {
        JSONObject message = new JSONObject()
                .put("accountKeys", new JSONArray().put(RECIPIENT).put(reference))
                .put("instructions", new JSONArray().put(instruction));
        return new JSONObject().put("result", new JSONObject()
                .put("blockTime", 1_700_000_000L)
                .put("meta", new JSONObject().put("err", JSONObject.NULL))
                .put("transaction", new JSONObject().put("message", message)));
    }

    private static final class FakeRpc implements SolanaPaymentVerifier.Rpc {
        private final Map<String, JSONObject> responses = new HashMap<>();
        private final Map<String, Integer> requests = new HashMap<>();
        private IOException failure;

        FakeRpc response(String method, JSONObject response) {
            responses.put(method, response);
            return this;
        }

        FakeRpc failure(IOException error) {
            failure = error;
            return this;
        }

        int count(String method) {
            return requests.getOrDefault(method, 0);
        }

        @Override public JSONObject request(String method, JSONArray params) throws IOException {
            requests.put(method, count(method) + 1);
            if (failure != null) throw failure;
            JSONObject response = responses.get(method);
            if (response == null) throw new IOException("Unexpected RPC method: " + method);
            return response;
        }
    }
}
