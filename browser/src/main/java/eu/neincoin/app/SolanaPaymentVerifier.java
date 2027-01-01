package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;

final class SolanaPaymentVerifier {
    private static final int SIGNATURE_LIMIT = 100;
    private static final String NO_MATCH = "No finalized transaction matches this invoice";

    interface Rpc {
        JSONObject request(String method, JSONArray params) throws IOException, JSONException;
    }

    enum InspectStatus {
        CHECKING,
        NOT_FOUND_YET,
        RPC_ERROR,
        FINALIZED
    }

    static final class Verification {
        final String signature;
        final long paidAt;

        Verification(String signature, long paidAt) {
            this.signature = signature;
            this.paidAt = paidAt;
        }
    }

    static final class Inspection {
        final InspectStatus status;
        final String signature;
        final long paidAt;

        private Inspection(InspectStatus status, String signature, long paidAt) {
            this.status = status;
            this.signature = signature;
            this.paidAt = paidAt;
        }

        static Inspection checking() {
            return new Inspection(InspectStatus.CHECKING, "", 0);
        }

        static Inspection rpcError() {
            return new Inspection(InspectStatus.RPC_ERROR, "", 0);
        }

        static Inspection finalized(String signature, long paidAt) {
            return new Inspection(InspectStatus.FINALIZED, signature, paidAt);
        }
    }

    private static final class NoMatchException extends IOException {
        NoMatchException() {
            super(NO_MATCH);
        }
    }

    private SolanaPaymentVerifier() {}

    static Inspection inspect(String recipient, String asset, String amount, String reference) {
        return inspect(recipient, asset, amount, reference, SolanaRpc::request);
    }

    static Inspection inspect(String recipient, String asset, String amount, String reference, Rpc rpc) {
        try {
            Verification verification = verify(recipient, asset, amount, reference, rpc);
            return Inspection.finalized(verification.signature, verification.paidAt);
        } catch (NoMatchException error) {
            return new Inspection(InspectStatus.NOT_FOUND_YET, "", 0);
        } catch (IOException error) {
            return Inspection.rpcError();
        }
    }

    static Verification verify(String recipient, String asset, String amount, String reference)
            throws IOException {
        return verify(recipient, asset, amount, reference, SolanaRpc::request);
    }

    static Verification verify(String recipient, String asset, String amount, String reference, Rpc rpc)
            throws IOException {
        if (!Base58.isSolanaAddress(recipient) || !Base58.isSolanaAddress(reference)) {
            throw new IOException("Invalid invoice payment address");
        }
        final boolean nein;
        if ("SOL".equals(asset)) nein = false;
        else if ("NEIN".equals(asset)) nein = true;
        else throw new IOException("Unsupported invoice payment asset");
        final String expectedUnits = baseUnits(amount, nein ? 6 : 9);
        try {
            JSONObject signatures = rpc.request("getSignaturesForAddress", new JSONArray()
                    .put(reference)
                    .put(new JSONObject().put("limit", SIGNATURE_LIMIT).put("commitment", "finalized")));
            JSONArray entries = signatures.getJSONArray("result");
            for (int index = 0; index < entries.length(); index++) {
                JSONObject entry = entries.getJSONObject(index);
                if (!"finalized".equals(entry.optString("confirmationStatus"))
                        || (entry.has("err") && !entry.isNull("err"))) continue;
                String signature = entry.getString("signature");
                if (signature.isEmpty() || !signature.equals(signature.trim())) continue;
                JSONObject response = rpc.request("getTransaction", new JSONArray()
                        .put(signature)
                        .put(new JSONObject().put("encoding", "jsonParsed")
                                .put("maxSupportedTransactionVersion", 0)
                                .put("commitment", "finalized")));
                if (response.isNull("result")) continue;
                JSONObject transaction = response.getJSONObject("result");
                if (matches(transaction, recipient, reference, expectedUnits, nein)) {
                    long blockTime = transaction.optLong("blockTime", entry.optLong("blockTime", 0));
                    return new Verification(signature, blockTime > 0 ? blockTime * 1000L : 0);
                }
            }
            throw new NoMatchException();
        } catch (JSONException | NumberFormatException | ArithmeticException error) {
            throw new IOException("Malformed Solana payment response", error);
        }
    }

    private static boolean matches(JSONObject transaction, String recipient, String reference,
                                   String expectedUnits, boolean nein) throws JSONException {
        JSONObject meta = transaction.getJSONObject("meta");
        if (!meta.isNull("err")) return false;
        JSONObject message = transaction.getJSONObject("transaction").getJSONObject("message");
        if (!containsAccount(message.getJSONArray("accountKeys"), reference)) return false;
        JSONArray instructions = message.getJSONArray("instructions");
        for (int index = 0; index < instructions.length(); index++) {
            JSONObject instruction = instructions.getJSONObject(index);
            JSONObject parsed = instruction.optJSONObject("parsed");
            if (parsed == null || !"transfer".equals(parsed.optString("type"))
                    && !"transferChecked".equals(parsed.optString("type"))) continue;
            JSONObject info = parsed.optJSONObject("info");
            if (info == null) continue;
            if (nein ? matchesNein(instruction, info, expectedUnits, recipient, meta, message)
                    : matchesSol(instruction, parsed, info, expectedUnits, recipient)) return true;
        }
        return false;
    }

    private static boolean matchesSol(JSONObject instruction, JSONObject parsed, JSONObject info,
                                      String expectedUnits, String recipient) {
        String program = instruction.optString("program");
        String programId = instruction.optString("programId");
        if (!"system".equals(program) && !"11111111111111111111111111111111".equals(programId)) return false;
        if (!"transfer".equals(parsed.optString("type")) || !info.has("lamports")
                || !recipient.equals(info.optString("destination"))) return false;
        return exactInteger(info.opt("lamports"), expectedUnits);
    }

    private static boolean matchesNein(JSONObject instruction, JSONObject info, String expectedUnits,
                                       String recipient, JSONObject meta, JSONObject message) throws JSONException {
        if (!"spl-token".equals(instruction.optString("program"))
                || !SolanaPay.NEIN_MINT.equals(info.optString("mint"))) return false;
        Object raw;
        if (info.optJSONObject("tokenAmount") != null) {
            raw = info.optJSONObject("tokenAmount").opt("amount");
        } else {
            raw = info.opt("amount");
        }
        return exactInteger(raw, expectedUnits)
                && ownsDestination(info.optString("destination"), recipient, meta, message);
    }

    private static boolean ownsDestination(String destination, String recipient,
                                           JSONObject meta, JSONObject message) throws JSONException {
        JSONArray accounts = message.getJSONArray("accountKeys");
        int destinationIndex = -1;
        for (int index = 0; index < accounts.length(); index++) {
            Object account = accounts.get(index);
            String address = account instanceof JSONObject
                    ? ((JSONObject) account).optString("pubkey") : String.valueOf(account);
            if (destination.equals(address)) {
                destinationIndex = index;
                break;
            }
        }
        if (destinationIndex < 0) return false;
        JSONArray balances = meta.optJSONArray("postTokenBalances");
        if (balances == null) return false;
        for (int index = 0; index < balances.length(); index++) {
            JSONObject balance = balances.getJSONObject(index);
            if (balance.optInt("accountIndex", -1) == destinationIndex
                    && recipient.equals(balance.optString("owner"))
                    && SolanaPay.NEIN_MINT.equals(balance.optString("mint"))) return true;
        }
        return false;
    }

    private static boolean exactInteger(Object raw, String expected) {
        if (raw == null || raw == JSONObject.NULL) return false;
        try {
            return new BigInteger(String.valueOf(raw)).equals(new BigInteger(expected));
        } catch (NumberFormatException error) {
            return false;
        }
    }

    private static boolean containsAccount(JSONArray accounts, String wanted) throws JSONException {
        for (int index = 0; index < accounts.length(); index++) {
            Object account = accounts.get(index);
            if (wanted.equals(account)) return true;
            if (account instanceof JSONObject && wanted.equals(((JSONObject) account).optString("pubkey"))) {
                return true;
            }
        }
        return false;
    }

    private static String baseUnits(String amount, int decimals) throws IOException {
        String value = amount == null ? "" : amount.trim();
        if (!value.matches("[0-9]+(?:\\.[0-9]+)?")) throw new IOException("Invalid invoice crypto amount");
        try {
            BigDecimal decimal = new BigDecimal(value);
            if (decimal.signum() <= 0 || decimal.scale() > decimals) {
                throw new IOException("Invalid invoice crypto amount");
            }
            return decimal.movePointRight(decimals).toBigIntegerExact().toString();
        } catch (NumberFormatException | ArithmeticException error) {
            throw new IOException("Invalid invoice crypto amount", error);
        }
    }
}
