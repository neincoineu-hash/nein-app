package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class SolanaNftTransferVerifier {
    enum Status {
        PENDING,
        CONFIRMED,
        FINALIZED,
        FAILED,
        EXPIRED,
        MISMATCH,
        UNKNOWN
    }

    static final class Result {
        final Status status;
        final String signature;

        Result(Status status, String signature) {
            this.status = status;
            this.signature = signature;
        }
    }

    private SolanaNftTransferVerifier() {}

    static Result verify(String signature, NftTransfer.Preflight expected, NftTransfer.Rpc rpc) {
        if (!validSignature(signature) || expected == null || rpc == null) {
            return new Result(Status.UNKNOWN, signature == null ? "" : signature);
        }
        try {
            JSONObject statusResponse = rpc.request("getSignatureStatuses", new JSONArray()
                    .put(new JSONArray().put(signature))
                    .put(new JSONObject().put("searchTransactionHistory", true)));
            JSONArray values = statusResponse.getJSONObject("result").getJSONArray("value");
            if (values.length() != 1) return expiryOrPending(signature, expected, rpc);
            JSONObject status = values.optJSONObject(0);
            if (status == null) return expiryOrPending(signature, expected, rpc);
            if (status.has("err") && !status.isNull("err")) return new Result(Status.FAILED, signature);
            String confirmation = status.optString("confirmationStatus");
            if ("processed".equals(confirmation)) return new Result(Status.PENDING, signature);
            if ("confirmed".equals(confirmation)) return new Result(Status.CONFIRMED, signature);
            if (!"finalized".equals(confirmation)) return expiryOrPending(signature, expected, rpc);

            JSONObject transactionResponse = rpc.request("getTransaction", new JSONArray()
                    .put(signature).put(new JSONObject().put("encoding", "jsonParsed")
                            .put("maxSupportedTransactionVersion", 0).put("commitment", "finalized")));
            if (transactionResponse.isNull("result")) return new Result(Status.UNKNOWN, signature);
            JSONObject transaction = transactionResponse.getJSONObject("result");
            JSONObject meta = transaction.getJSONObject("meta");
            if (!meta.isNull("err")) return new Result(Status.FAILED, signature);
            return new Result(matchesExactMovement(transaction, meta, expected)
                    ? Status.FINALIZED : Status.MISMATCH, signature);
        } catch (IOException | JSONException | RuntimeException error) {
            return new Result(Status.UNKNOWN, signature);
        }
    }

    private static Result expiryOrPending(String signature, NftTransfer.Preflight expected,
            NftTransfer.Rpc rpc) {
        try {
            JSONObject height = rpc.request("getBlockHeight", new JSONArray()
                    .put(new JSONObject().put("commitment", "finalized")));
            long current = height.getLong("result");
            if (expected.lastValidBlockHeight > 0 && current > expected.lastValidBlockHeight) {
                return new Result(Status.EXPIRED, signature);
            }
            return new Result(Status.PENDING, signature);
        } catch (IOException | JSONException | RuntimeException error) {
            return new Result(Status.UNKNOWN, signature);
        }
    }

    private static boolean matchesExactMovement(JSONObject transaction, JSONObject meta,
            NftTransfer.Preflight expected) throws JSONException {
        JSONArray accountKeys = transaction.getJSONObject("transaction").getJSONObject("message")
                .getJSONArray("accountKeys");
        int sourceIndex = uniqueAccountIndex(accountKeys, expected.sourceToken);
        int destinationIndex = uniqueAccountIndex(accountKeys, expected.destinationToken);
        if (sourceIndex < 0 || destinationIndex < 0 || sourceIndex == destinationIndex) return false;

        Map<Integer, Balance> pre = balances(meta.optJSONArray("preTokenBalances"), expected.assetId);
        Map<Integer, Balance> post = balances(meta.optJSONArray("postTokenBalances"), expected.assetId);
        if (pre == null || post == null) return false;
        Balance sourcePre = pre.get(sourceIndex);
        Balance sourcePost = post.get(sourceIndex);
        Balance destinationPost = post.get(destinationIndex);
        Balance destinationPre = pre.get(destinationIndex);
        if (!validEndpoint(sourcePre, expected.source) || !validEndpoint(sourcePost, expected.source)
                || !validEndpoint(destinationPost, expected.recipient)
                || destinationPre != null && !validEndpoint(destinationPre, expected.recipient)) {
            return false;
        }
        if (!amount(sourcePre).equals(BigInteger.ONE) || !amount(sourcePost).equals(BigInteger.ZERO)
                || !amount(destinationPost).equals(BigInteger.ONE)
                || destinationPre != null && !amount(destinationPre).equals(BigInteger.ZERO)) {
            return false;
        }

        Set<Integer> indexes = new HashSet<>();
        indexes.addAll(pre.keySet());
        indexes.addAll(post.keySet());
        for (Integer index : indexes) {
            if (index == sourceIndex || index == destinationIndex) continue;
            BigInteger before = pre.containsKey(index) ? amount(pre.get(index)) : BigInteger.ZERO;
            BigInteger after = post.containsKey(index) ? amount(post.get(index)) : BigInteger.ZERO;
            if (!before.equals(after)) return false;
        }
        return true;
    }

    private static Map<Integer, Balance> balances(JSONArray entries, String expectedMint)
            throws JSONException {
        HashMap<Integer, Balance> result = new HashMap<>();
        if (entries == null) return result;
        for (int index = 0; index < entries.length(); index++) {
            JSONObject entry = entries.getJSONObject(index);
            int accountIndex = entry.getInt("accountIndex");
            if (accountIndex < 0 || !expectedMint.equals(entry.getString("mint"))) continue;
            JSONObject tokenAmount = entry.getJSONObject("uiTokenAmount");
            BigInteger amount = integer(tokenAmount.opt("amount"));
            if (amount == null || amount.signum() < 0 || !"0".equals(String.valueOf(
                    tokenAmount.get("decimals")))) return null;
            String owner = entry.optString("owner");
            if (owner.isEmpty() || result.put(accountIndex, new Balance(owner, amount)) != null) return null;
        }
        return result;
    }

    private static int uniqueAccountIndex(JSONArray accounts, String wanted) throws JSONException {
        int found = -1;
        for (int index = 0; index < accounts.length(); index++) {
            Object value = accounts.get(index);
            String address = value instanceof JSONObject
                    ? ((JSONObject) value).optString("pubkey") : String.valueOf(value);
            if (wanted.equals(address)) {
                if (found >= 0) return -1;
                found = index;
            }
        }
        return found;
    }

    private static boolean validEndpoint(Balance balance, String owner) {
        return balance != null && owner.equals(balance.owner);
    }

    private static BigInteger amount(Balance balance) {
        return balance.amount;
    }

    private static BigInteger integer(Object value) {
        try {
            return value == null || value == JSONObject.NULL ? null : new BigInteger(String.valueOf(value));
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static boolean validSignature(String signature) {
        if (signature == null || signature.length() < 64 || signature.length() > 88) return false;
        try {
            return Base58.decode(signature).length == 64;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private static final class Balance {
        final String owner;
        final BigInteger amount;

        Balance(String owner, BigInteger amount) {
            this.owner = owner;
            this.amount = amount;
        }
    }
}
