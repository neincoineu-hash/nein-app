package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

final class NftTransferAttemptStore {
    private static final String PREFS = "nein-nft-transfer-attempt-v1";
    private static final String LATEST = "latest";

    static final class Attempt {
        final String id;
        final String name;
        final String assetId;
        final String source;
        final String recipient;
        final String sourceToken;
        final String destinationToken;
        final String blockhash;
        final long lastValidBlockHeight;
        final int minContextSlot;
        final boolean createAta;
        final boolean suspicious;
        NftTransferCoordinator.Status status;
        String signature;
        NftTransfer.Rejection rejection;

        Attempt(String id, String name, String assetId, String source, String recipient,
                String sourceToken, String destinationToken, String blockhash,
                long lastValidBlockHeight, int minContextSlot, boolean createAta, boolean suspicious,
                NftTransferCoordinator.Status status, String signature,
                NftTransfer.Rejection rejection) {
            this.id = id;
            this.name = name;
            this.assetId = assetId;
            this.source = source;
            this.recipient = recipient;
            this.sourceToken = sourceToken;
            this.destinationToken = destinationToken;
            this.blockhash = blockhash;
            this.lastValidBlockHeight = lastValidBlockHeight;
            this.minContextSlot = minContextSlot;
            this.createAta = createAta;
            this.suspicious = suspicious;
            this.status = status;
            this.signature = signature;
            this.rejection = rejection;
        }

        static Attempt review(NftTransfer.Preflight preflight) {
            return new Attempt(UUID.randomUUID().toString(), preflight.name, preflight.assetId,
                    preflight.source, preflight.recipient, preflight.sourceToken,
                    preflight.destinationToken, preflight.blockhash, preflight.lastValidBlockHeight,
                    preflight.minContextSlot, preflight.createAta, preflight.suspicious,
                    NftTransferCoordinator.Status.REVIEW, "", null);
        }

        NftTransfer.Preflight preflight() {
            return new NftTransfer.Preflight(name, assetId, source, recipient, sourceToken,
                    destinationToken, blockhash, lastValidBlockHeight, minContextSlot, createAta,
                    suspicious);
        }
    }

    private NftTransferAttemptStore() {}

    static synchronized void save(Context context, Attempt attempt) {
        if (attempt == null) return;
        try {
            JSONObject json = new JSONObject();
            json.put("id", attempt.id);
            json.put("name", attempt.name);
            json.put("assetId", attempt.assetId);
            json.put("source", attempt.source);
            json.put("recipient", attempt.recipient);
            json.put("sourceToken", attempt.sourceToken);
            json.put("destinationToken", attempt.destinationToken);
            json.put("blockhash", attempt.blockhash);
            json.put("lastValidBlockHeight", attempt.lastValidBlockHeight);
            json.put("minContextSlot", attempt.minContextSlot);
            json.put("createAta", attempt.createAta);
            json.put("suspicious", attempt.suspicious);
            json.put("status", attempt.status.name());
            json.put("signature", attempt.signature);
            if (attempt.rejection != null) json.put("rejection", attempt.rejection.name());
            if (!preferences(context).edit().putString(LATEST, json.toString()).commit()) {
                throw new IllegalStateException("Cannot persist NFT transfer attempt");
            }
        } catch (JSONException error) {
            throw new IllegalStateException("Cannot serialize NFT transfer attempt", error);
        }
    }

    static synchronized Attempt load(Context context) {
        String saved = preferences(context).getString(LATEST, "");
        if (saved.isEmpty()) return null;
        try {
            JSONObject json = new JSONObject(saved);
            Attempt attempt = new Attempt(json.getString("id"), json.optString("name"),
                    json.getString("assetId"), json.getString("source"), json.getString("recipient"),
                    json.getString("sourceToken"), json.getString("destinationToken"),
                    json.getString("blockhash"), json.getLong("lastValidBlockHeight"),
                    json.getInt("minContextSlot"), json.getBoolean("createAta"),
                    json.optBoolean("suspicious"),
                    NftTransferCoordinator.Status.valueOf(json.getString("status")),
                    json.optString("signature"), rejection(json.optString("rejection")));
            if (!valid(attempt)) return null;
            if (attempt.status == NftTransferCoordinator.Status.SUBMITTING) {
                attempt.status = NftTransferCoordinator.Status.UNKNOWN;
                save(context, attempt);
            }
            return attempt;
        } catch (JSONException | RuntimeException error) {
            return null;
        }
    }

    static synchronized void clear(Context context) {
        preferences(context).edit().remove(LATEST).commit();
    }

    private static boolean valid(Attempt attempt) {
        return !attempt.id.isEmpty() && Base58.isSolanaAddress(attempt.assetId)
                && Base58.isSolanaAddress(attempt.source) && Base58.isSolanaAddress(attempt.recipient)
                && Base58.isSolanaAddress(attempt.sourceToken)
                && Base58.isSolanaAddress(attempt.destinationToken)
                && Base58.isSolanaAddress(attempt.blockhash) && attempt.lastValidBlockHeight > 0
                && attempt.minContextSlot >= 0 && (attempt.signature.isEmpty()
                || validSignature(attempt.signature));
    }

    private static boolean validSignature(String signature) {
        try {
            return Base58.decode(signature).length == 64;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static NftTransfer.Rejection rejection(String saved) {
        if (saved.isEmpty()) return null;
        try {
            return NftTransfer.Rejection.valueOf(saved);
        } catch (IllegalArgumentException error) {
            return NftTransfer.Rejection.RPC;
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
