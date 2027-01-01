package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

final class NftTransfer {
    interface Rpc {
        JSONObject request(String method, JSONArray params) throws IOException, JSONException;
    }

    enum Rejection {
        GENESIS,
        CORE,
        COMPRESSED,
        PROGRAMMABLE,
        TOKEN_2022,
        WATCH_ONLY,
        BURNT,
        FROZEN,
        OWNER_CHANGED,
        SUPPLY,
        DECIMALS,
        NO_SOURCE,
        AMBIGUOUS,
        INCOMPATIBLE_ATA,
        SELF_TRANSFER,
        UNSUPPORTED,
        RPC
    }

    static final class TransferRejection extends Exception {
        final Rejection reason;

        TransferRejection(Rejection reason, String message) {
            super(message);
            this.reason = reason;
        }

        TransferRejection(Rejection reason, String message, Throwable cause) {
            super(message, cause);
            this.reason = reason;
        }
    }

    static final class Preflight {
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

        Preflight(String name, String assetId, String source, String recipient, String sourceToken,
                String destinationToken, String blockhash, long lastValidBlockHeight, int minContextSlot,
                boolean createAta, boolean suspicious) {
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
        }

        boolean samePlan(Preflight other) {
            return other != null && assetId.equals(other.assetId) && source.equals(other.source)
                    && recipient.equals(other.recipient) && sourceToken.equals(other.sourceToken)
                    && destinationToken.equals(other.destinationToken) && createAta == other.createAta;
        }
    }

    private NftTransfer() {}

    static Rejection galleryRejection(SolanaNfts.NftAsset asset, List<String> authorizedSources) {
        if (asset == null) return Rejection.UNSUPPORTED;
        if (SolanaNfts.GENESIS_ID.equals(asset.id)) return Rejection.GENESIS;
        if ("MplCoreAsset".equals(asset.interfaceName)) return Rejection.CORE;
        if (asset.compressed) return Rejection.COMPRESSED;
        if (isProgrammable(asset.interfaceName, asset.tokenStandard)) return Rejection.PROGRAMMABLE;
        if (NftTransferTransaction.TOKEN_2022_PROGRAM.equals(asset.tokenProgram)) {
            return Rejection.TOKEN_2022;
        }
        if (!"V1_NFT".equals(asset.interfaceName)) return Rejection.UNSUPPORTED;
        if (asset.burnt) return Rejection.BURNT;
        if (asset.frozen) return Rejection.FROZEN;
        if (asset.owner.isEmpty()) return Rejection.OWNER_CHANGED;
        if (authorizedSources == null || !authorizedSources.contains(asset.owner)) {
            return Rejection.WATCH_ONLY;
        }
        return null;
    }

    static Preflight preflight(Rpc rpc, String assetId, String source, String recipient,
            boolean authorizedSource) throws IOException, TransferRejection {
        if (!authorizedSource) throw new TransferRejection(Rejection.WATCH_ONLY, "Watch-only NFT source");
        if (!Base58.isSolanaAddress(assetId) || !Base58.isSolanaAddress(source)
                || !Base58.isSolanaAddress(recipient) || rpc == null) {
            throw new TransferRejection(Rejection.UNSUPPORTED, "Invalid NFT transfer addresses");
        }
        if (source.equals(recipient)) {
            throw new TransferRejection(Rejection.SELF_TRANSFER, "NFT source and recipient are identical");
        }
        if (SolanaNfts.GENESIS_ID.equals(assetId)) {
            throw new TransferRejection(Rejection.GENESIS, "Genesis assets cannot be transferred");
        }
        try {
            JSONObject asset = resultObject(rpc.request("getAsset", new JSONArray().put(assetId)), "result");
            validateDasAsset(asset, assetId, source);

            JSONObject mintResponse = rpc.request("getAccountInfo", new JSONArray()
                    .put(assetId).put(jsonParsedOptions()));
            JSONObject mint = requiredAccount(mintResponse, Rejection.BURNT);
            ParsedAccount parsedMint = parsedAccount(mint, NftTransferTransaction.TOKEN_PROGRAM);
            if (!"mint".equals(parsedMint.parsed.optString("type"))
                    || !parsedMint.info.optBoolean("isInitialized", false)) {
                throw new TransferRejection(Rejection.BURNT, "NFT mint is not initialized");
            }
            if (!exactInteger(parsedMint.info.opt("supply"), "1")) {
                throw new TransferRejection(Rejection.SUPPLY, "NFT mint supply is not exactly one");
            }
            if (!exactInteger(parsedMint.info.opt("decimals"), "0")) {
                throw new TransferRejection(Rejection.DECIMALS, "NFT mint decimals are not zero");
            }

            JSONObject accountsResponse = rpc.request("getTokenAccountsByOwner", new JSONArray()
                    .put(source).put(new JSONObject().put("mint", assetId)).put(jsonParsedOptions()));
            String sourceToken = uniqueSourceToken(accountsResponse, assetId, source);

            JSONObject blockhashResponse = rpc.request("getLatestBlockhash", new JSONArray()
                    .put(new JSONObject().put("commitment", "confirmed")));
            JSONObject blockhashResult = blockhashResponse.getJSONObject("result");
            long contextSlot = blockhashResult.getJSONObject("context").getLong("slot");
            if (contextSlot < 0 || contextSlot > Integer.MAX_VALUE) {
                throw new TransferRejection(Rejection.RPC, "Blockhash context slot is unsupported");
            }
            JSONObject blockhashValue = blockhashResult.getJSONObject("value");
            String blockhash = blockhashValue.getString("blockhash");
            long lastValidBlockHeight = blockhashValue.getLong("lastValidBlockHeight");
            if (!Base58.isSolanaAddress(blockhash) || lastValidBlockHeight <= 0) {
                throw new TransferRejection(Rejection.RPC, "Invalid latest blockhash");
            }

            String destinationToken = NftTransferTransaction.associatedTokenAddress(recipient, assetId).address;
            if (destinationToken.equals(sourceToken)) {
                throw new TransferRejection(Rejection.AMBIGUOUS, "Source and destination token accounts match");
            }
            JSONObject destinationResponse = rpc.request("getAccountInfo", new JSONArray()
                    .put(destinationToken).put(jsonParsedOptions()));
            boolean createAta = validateDestination(destinationResponse, assetId, recipient);

            JSONObject content = asset.optJSONObject("content");
            JSONObject metadata = content == null ? null : content.optJSONObject("metadata");
            String name = string(metadata, "name");
            String description = string(metadata, "description");
            String jsonUri = NftMedia.normalizeUri(string(content, "json_uri"));
            SolanaNfts.NftAsset displayAsset = new SolanaNfts.NftAsset(assetId, name, description,
                    "", "", "", "V1_NFT", false, new ArrayList<>(), source, jsonUri,
                    NftTransferTransaction.TOKEN_PROGRAM, string(metadata, "token_standard"),
                    false, false);
            return new Preflight(name, assetId, source, recipient, sourceToken, destinationToken,
                    blockhash, lastValidBlockHeight, (int) contextSlot, createAta,
                    NftSafety.isSuspicious(displayAsset));
        } catch (JSONException | RuntimeException error) {
            throw new TransferRejection(Rejection.RPC, "Malformed NFT preflight response", error);
        }
    }

    private static void validateDasAsset(JSONObject asset, String assetId, String source)
            throws TransferRejection {
        if (!assetId.equals(asset.optString("id"))) {
            throw new TransferRejection(Rejection.AMBIGUOUS, "DAS returned a different asset");
        }
        String interfaceName = asset.optString("interface");
        if ("MplCoreAsset".equals(interfaceName)) {
            throw new TransferRejection(Rejection.CORE, "MPL Core is unsupported");
        }
        JSONObject compression = asset.optJSONObject("compression");
        if (compression != null && compression.optBoolean("compressed", false)) {
            throw new TransferRejection(Rejection.COMPRESSED, "Compressed NFTs are unsupported");
        }
        JSONObject content = asset.optJSONObject("content");
        JSONObject metadata = content == null ? null : content.optJSONObject("metadata");
        if (isProgrammable(interfaceName, string(metadata, "token_standard"))) {
            throw new TransferRejection(Rejection.PROGRAMMABLE, "Programmable NFTs are unsupported");
        }
        if (!"V1_NFT".equals(interfaceName)) {
            throw new TransferRejection(Rejection.UNSUPPORTED, "Only classic V1_NFT is supported");
        }
        JSONObject tokenInfo = asset.optJSONObject("token_info");
        String tokenProgram = string(tokenInfo, "token_program");
        if (NftTransferTransaction.TOKEN_2022_PROGRAM.equals(tokenProgram)) {
            throw new TransferRejection(Rejection.TOKEN_2022, "Token-2022 NFTs are unsupported");
        }
        if (!tokenProgram.isEmpty() && !NftTransferTransaction.TOKEN_PROGRAM.equals(tokenProgram)) {
            throw new TransferRejection(Rejection.UNSUPPORTED, "Unknown token program");
        }
        if (asset.optBoolean("burnt", false)) {
            throw new TransferRejection(Rejection.BURNT, "NFT is burnt");
        }
        JSONObject ownership = asset.optJSONObject("ownership");
        if (ownership == null || !source.equals(ownership.optString("owner"))) {
            throw new TransferRejection(Rejection.OWNER_CHANGED, "NFT source owner changed");
        }
        if (ownership.optBoolean("frozen", false)) {
            throw new TransferRejection(Rejection.FROZEN, "NFT is frozen");
        }
        if (ownership.optBoolean("delegated", false)) {
            throw new TransferRejection(Rejection.UNSUPPORTED, "Delegated NFTs are unsupported");
        }
        if (tokenInfo != null) {
            if (tokenInfo.has("supply") && !exactInteger(tokenInfo.opt("supply"), "1")) {
                throw new TransferRejection(Rejection.SUPPLY, "DAS supply is not one");
            }
            if (tokenInfo.has("decimals") && !exactInteger(tokenInfo.opt("decimals"), "0")) {
                throw new TransferRejection(Rejection.DECIMALS, "DAS decimals are not zero");
            }
        }
    }

    private static String uniqueSourceToken(JSONObject response, String assetId, String source)
            throws JSONException, TransferRejection {
        JSONArray accounts = response.getJSONObject("result").getJSONArray("value");
        String selected = null;
        for (int index = 0; index < accounts.length(); index++) {
            JSONObject entry = accounts.getJSONObject(index);
            String address = entry.getString("pubkey");
            if (!Base58.isSolanaAddress(address)) {
                throw new TransferRejection(Rejection.AMBIGUOUS, "Invalid source token account");
            }
            ParsedAccount parsed = parsedAccount(entry.getJSONObject("account"),
                    NftTransferTransaction.TOKEN_PROGRAM);
            if (!"account".equals(parsed.parsed.optString("type"))
                    || !assetId.equals(parsed.info.optString("mint"))
                    || !source.equals(parsed.info.optString("owner"))) {
                throw new TransferRejection(Rejection.OWNER_CHANGED, "Unexpected source token account");
            }
            JSONObject amount = parsed.info.getJSONObject("tokenAmount");
            if (!exactInteger(amount.opt("decimals"), "0")) {
                throw new TransferRejection(Rejection.DECIMALS, "Source token decimals are not zero");
            }
            if (parsed.info.opt("isNative") != null && parsed.info.opt("isNative") != JSONObject.NULL
                    && parsed.info.optBoolean("isNative", false)) {
                throw new TransferRejection(Rejection.UNSUPPORTED, "Native token accounts are unsupported");
            }
            String state = parsed.info.optString("state");
            if (exactInteger(amount.opt("amount"), "1")) {
                if ("frozen".equals(state)) {
                    throw new TransferRejection(Rejection.FROZEN, "Source token account is frozen");
                }
                if (!"initialized".equals(state)) {
                    throw new TransferRejection(Rejection.AMBIGUOUS, "Source token account is not initialized");
                }
                if (parsed.info.has("delegate") && !parsed.info.isNull("delegate")) {
                    throw new TransferRejection(Rejection.UNSUPPORTED, "Delegated token account is unsupported");
                }
                if (selected != null) {
                    throw new TransferRejection(Rejection.AMBIGUOUS, "Multiple source accounts contain the NFT");
                }
                selected = address;
            } else if (!exactInteger(amount.opt("amount"), "0")) {
                throw new TransferRejection(Rejection.SUPPLY, "Unexpected raw source token amount");
            }
        }
        if (selected == null) throw new TransferRejection(Rejection.NO_SOURCE, "No unique NFT source account");
        return selected;
    }

    private static boolean validateDestination(JSONObject response, String assetId, String recipient)
            throws TransferRejection, JSONException {
        JSONObject result = response.getJSONObject("result");
        if (result.isNull("value")) return true;
        ParsedAccount parsed = parsedAccount(result.getJSONObject("value"),
                NftTransferTransaction.TOKEN_PROGRAM);
        if (!"account".equals(parsed.parsed.optString("type"))
                || !assetId.equals(parsed.info.optString("mint"))
                || !recipient.equals(parsed.info.optString("owner"))
                || !"initialized".equals(parsed.info.optString("state"))) {
            throw new TransferRejection(Rejection.INCOMPATIBLE_ATA, "Recipient ATA is incompatible");
        }
        JSONObject amount = parsed.info.getJSONObject("tokenAmount");
        if (!exactInteger(amount.opt("decimals"), "0") || !exactInteger(amount.opt("amount"), "0")) {
            throw new TransferRejection(Rejection.INCOMPATIBLE_ATA, "Recipient ATA balance is incompatible");
        }
        return false;
    }

    private static JSONObject requiredAccount(JSONObject response, Rejection missingReason)
            throws JSONException, TransferRejection {
        JSONObject result = response.getJSONObject("result");
        if (result.isNull("value")) throw new TransferRejection(missingReason, "NFT mint account is missing");
        return result.getJSONObject("value");
    }

    private static ParsedAccount parsedAccount(JSONObject account, String expectedProgram)
            throws TransferRejection {
        try {
            if (!expectedProgram.equals(account.getString("owner"))) {
                if (NftTransferTransaction.TOKEN_2022_PROGRAM.equals(account.optString("owner"))) {
                    throw new TransferRejection(Rejection.TOKEN_2022, "Token-2022 account is unsupported");
                }
                throw new TransferRejection(Rejection.UNSUPPORTED, "Wrong token program account owner");
            }
            JSONObject data = account.getJSONObject("data");
            if (!"spl-token".equals(data.optString("program"))) {
                throw new TransferRejection(Rejection.UNSUPPORTED, "Account is not classic SPL Token jsonParsed data");
            }
            JSONObject parsed = data.getJSONObject("parsed");
            return new ParsedAccount(parsed, parsed.getJSONObject("info"));
        } catch (JSONException error) {
            throw new TransferRejection(Rejection.AMBIGUOUS, "Malformed parsed token account", error);
        }
    }

    private static JSONObject resultObject(JSONObject response, String key) throws JSONException,
            TransferRejection {
        JSONObject result = response.getJSONObject(key);
        if (result.length() == 0) throw new TransferRejection(Rejection.BURNT, "DAS asset is missing");
        return result;
    }

    private static JSONObject jsonParsedOptions() throws JSONException {
        return new JSONObject().put("encoding", "jsonParsed").put("commitment", "confirmed");
    }

    private static boolean isProgrammable(String interfaceName, String tokenStandard) {
        return "ProgrammableNFT".equals(interfaceName) || "ProgrammableNonFungible".equals(tokenStandard)
                || "ProgrammableNonFungibleEdition".equals(tokenStandard);
    }

    private static boolean exactInteger(Object raw, String expected) {
        if (raw == null || raw == JSONObject.NULL) return false;
        try {
            return new BigInteger(String.valueOf(raw)).equals(new BigInteger(expected));
        } catch (NumberFormatException error) {
            return false;
        }
    }

    private static String string(JSONObject object, String key) {
        if (object == null || !object.has(key) || object.isNull(key)) return "";
        Object value = object.opt(key);
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        return "";
    }

    private static final class ParsedAccount {
        final JSONObject parsed;
        final JSONObject info;

        ParsedAccount(JSONObject parsed, JSONObject info) {
            this.parsed = parsed;
            this.info = info;
        }
    }

}
