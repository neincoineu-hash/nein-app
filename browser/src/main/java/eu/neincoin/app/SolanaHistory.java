package eu.neincoin.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

final class SolanaHistory {
    static final int PAGE_SIZE = 25;
    private static final int MAX_CACHE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_CACHED_ITEMS = 100;
    private static final String BUBBLEGUM_PROGRAM = "BGUMAp9Gq7iTEuizy4pqaxsTyUCBK68MDfK752saRPUY";
    private static final Object CACHE_LOCK = new Object();

    enum Asset {
        SOL,
        NEIN,
        NFT
    }

    static final class Movement {
        final Asset asset;
        final String mint;
        final BigDecimal amount;
        final int decimals;

        Movement(Asset asset, String mint, BigDecimal amount, int decimals) {
            this.asset = asset;
            this.mint = mint == null ? "" : mint;
            this.amount = amount;
            this.decimals = decimals;
        }

        boolean incoming() {
            return amount.signum() > 0;
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                    .put("asset", asset.name())
                    .put("mint", mint)
                    .put("amount", amount.toPlainString())
                    .put("decimals", decimals);
        }

        static Movement fromJson(JSONObject value) throws JSONException {
            Asset asset = Asset.valueOf(value.getString("asset"));
            int decimals = value.getInt("decimals");
            if (decimals < 0 || decimals > 18) throw new JSONException("Invalid decimals");
            return new Movement(asset, value.optString("mint"),
                    new BigDecimal(value.getString("amount")), decimals);
        }
    }

    static final class Entry {
        final String signature;
        final long blockTime;
        final String confirmationStatus;
        final boolean failed;
        final boolean partial;
        final ArrayList<Movement> movements;

        Entry(String signature, long blockTime, String confirmationStatus, boolean failed,
              boolean partial, ArrayList<Movement> movements) {
            this.signature = signature;
            this.blockTime = blockTime;
            this.confirmationStatus = confirmationStatus;
            this.failed = failed;
            this.partial = partial;
            this.movements = movements;
        }

        JSONObject toJson() throws JSONException {
            JSONArray values = new JSONArray();
            for (Movement movement : movements) values.put(movement.toJson());
            return new JSONObject()
                    .put("signature", signature)
                    .put("blockTime", blockTime)
                    .put("confirmationStatus", confirmationStatus)
                    .put("failed", failed)
                    .put("partial", partial)
                    .put("movements", values);
        }

        static Entry fromJson(JSONObject value) throws JSONException {
            ArrayList<Movement> movements = new ArrayList<>();
            JSONArray entries = value.getJSONArray("movements");
            for (int index = 0; index < entries.length(); index++) {
                movements.add(Movement.fromJson(entries.getJSONObject(index)));
            }
            return new Entry(value.getString("signature"), value.optLong("blockTime", 0),
                    value.optString("confirmationStatus", "finalized"),
                    value.optBoolean("failed"), value.optBoolean("partial"), movements);
        }
    }

    static final class Page {
        final ArrayList<Entry> items;
        final String nextBefore;
        final boolean hasMore;
        final boolean partial;
        final long savedAt;

        Page(ArrayList<Entry> items, String nextBefore, boolean hasMore, boolean partial) {
            this(items, nextBefore, hasMore, partial, 0);
        }

        Page(ArrayList<Entry> items, String nextBefore, boolean hasMore, boolean partial, long savedAt) {
            this.items = items;
            this.nextBefore = nextBefore;
            this.hasMore = hasMore;
            this.partial = partial;
            this.savedAt = savedAt;
        }
    }

    private static final class TokenBalance {
        String mint;
        String owner;
        int accountIndex;
        int decimals;
        BigInteger amount = BigInteger.ZERO;
    }

    private SolanaHistory() {}

    static Page load(String address, String before) throws IOException {
        if (!Base58.isSolanaAddress(address)) throw new IllegalArgumentException("Invalid wallet address");
        if (!validCursor(before)) throw new IllegalArgumentException("Invalid history cursor");
        try {
            JSONObject options = new JSONObject().put("limit", PAGE_SIZE).put("commitment", "finalized");
            if (before != null && !before.isEmpty()) options.put("before", before);
            JSONArray params = new JSONArray().put(address).put(options);
            JSONArray signatures = SolanaRpc.request("getSignaturesForAddress", params)
                    .getJSONArray("result");
            LinkedHashSet<String> unique = new LinkedHashSet<>();
            LinkedHashMap<String, JSONObject> signatureInfo = new LinkedHashMap<>();
            int count = Math.min(signatures.length(), PAGE_SIZE);
            for (int index = 0; index < count; index++) {
                JSONObject value = signatures.optJSONObject(index);
                if (value == null) continue;
                String signature = value.optString("signature", "");
                if (signature.isEmpty() || !unique.add(signature)) continue;
                signatureInfo.put(signature, value);
            }
            LinkedHashMap<String, JSONObject> statuses = loadStatuses(unique);
            ArrayList<Entry> items = new ArrayList<>();
            boolean partial = false;
            for (String signature : unique) {
                JSONObject info = signatureInfo.get(signature);
                JSONObject status = statuses.get(signature);
                String confirmation = status == null
                        ? info.optString("confirmationStatus", "finalized")
                        : status.optString("confirmationStatus", "finalized");
                boolean failed = !info.isNull("err") || status != null && !status.isNull("err");
                long blockTime = info.optLong("blockTime", 0);
                try {
                    JSONArray transactionParams = new JSONArray().put(signature)
                            .put(new JSONObject()
                                    .put("encoding", "jsonParsed")
                                    .put("commitment", "finalized")
                                    .put("maxSupportedTransactionVersion", 0));
                    JSONObject result = SolanaRpc.request("getTransaction", transactionParams)
                            .optJSONObject("result");
                    if (result == null) {
                        items.add(new Entry(signature, blockTime, confirmation, failed, true,
                                new ArrayList<>()));
                        partial = true;
                    } else {
                        Entry entry = parseTransaction(address, signature, blockTime, confirmation,
                                failed, result);
                        items.add(entry);
                        partial |= entry.partial;
                    }
                } catch (IOException | JSONException | RuntimeException error) {
                    items.add(new Entry(signature, blockTime, confirmation, failed, true,
                            new ArrayList<>()));
                    partial = true;
                }
            }
            String nextBefore = count == 0 ? "" : signatures.getJSONObject(
                    count - 1).optString("signature", "");
            return new Page(items, nextBefore, signatures.length() >= PAGE_SIZE, partial);
        } catch (JSONException error) {
            throw new IOException("Invalid history response", error);
        }
    }

    private static LinkedHashMap<String, JSONObject> loadStatuses(LinkedHashSet<String> signatures) {
        LinkedHashMap<String, JSONObject> result = new LinkedHashMap<>();
        if (signatures.isEmpty()) return result;
        try {
            JSONArray requested = new JSONArray();
            for (String signature : signatures) requested.put(signature);
            JSONArray params = new JSONArray().put(requested)
                    .put(new JSONObject().put("searchTransactionHistory", true));
            JSONArray values = SolanaRpc.request("getSignatureStatuses", params)
                    .getJSONObject("result").getJSONArray("value");
            int index = 0;
            for (String signature : signatures) {
                if (index >= values.length()) break;
                JSONObject status = values.optJSONObject(index++);
                if (status != null) result.put(signature, status);
            }
        } catch (IOException | JSONException | RuntimeException ignored) {
        }
        return result;
    }

    static Entry parseTransaction(String address, String signature, JSONObject response)
            throws JSONException, IOException {
        JSONObject result = response.optJSONObject("result");
        if (result == null) throw new IOException("Missing transaction");
        return parseTransaction(address, signature, result.optLong("blockTime", 0),
                "finalized", false, result);
    }

    static Entry parseTransaction(String address, String signature, long blockTime,
                                  String confirmationStatus, boolean failed, JSONObject transaction)
            throws JSONException {
        if (!Base58.isSolanaAddress(address)) throw new IllegalArgumentException("Invalid wallet address");
        JSONObject meta = transaction.optJSONObject("meta");
        JSONObject message = transaction.optJSONObject("message");
        if (meta == null || message == null) throw new JSONException("Incomplete transaction");
        blockTime = transaction.optLong("blockTime", blockTime);
        ArrayList<Movement> movements = new ArrayList<>();
        parseSolMovement(address, message, meta, movements);
        boolean partial = parseTokenMovements(address, meta, movements);
        partial |= containsCompressedNft(message.optJSONArray("instructions"));
        JSONObject loaded = meta.optJSONObject("loadedAddresses");
        JSONArray inner = meta.optJSONArray("innerInstructions");
        if (inner != null) {
            for (int index = 0; index < inner.length(); index++) {
                JSONObject value = inner.optJSONObject(index);
                if (value != null) partial |= containsCompressedNft(value.optJSONArray("instructions"));
            }
        }
        if (loaded != null && message.optJSONArray("accountKeys") == null) partial = true;
        return new Entry(signature, blockTime, confirmationStatus, failed, partial, movements);
    }

    private static void parseSolMovement(String address, JSONObject message, JSONObject meta,
                                         ArrayList<Movement> movements) throws JSONException {
        ArrayList<String> keys = accountKeys(message, meta);
        int accountIndex = keys.indexOf(address);
        if (accountIndex < 0) return;
        JSONArray pre = meta.getJSONArray("preBalances");
        JSONArray post = meta.getJSONArray("postBalances");
        if (accountIndex >= pre.length() || accountIndex >= post.length()) {
            throw new JSONException("Missing SOL balance");
        }
        BigInteger delta = integer(post.get(accountIndex)).subtract(integer(pre.get(accountIndex)));
        if (delta.signum() != 0) {
            movements.add(new Movement(Asset.SOL, "", new BigDecimal(delta).movePointLeft(9), 9));
        }
    }

    private static ArrayList<String> accountKeys(JSONObject message, JSONObject meta) {
        ArrayList<String> keys = new ArrayList<>();
        JSONArray staticKeys = message.optJSONArray("accountKeys");
        if (staticKeys != null) {
            for (int index = 0; index < staticKeys.length(); index++) {
                Object value = staticKeys.opt(index);
                if (value instanceof JSONObject) keys.add(((JSONObject) value).optString("pubkey", ""));
                else keys.add(String.valueOf(value));
            }
        }
        JSONObject loaded = meta.optJSONObject("loadedAddresses");
        if (loaded != null) {
            addStrings(keys, loaded.optJSONArray("writable"));
            addStrings(keys, loaded.optJSONArray("readonly"));
        }
        return keys;
    }

    private static void addStrings(ArrayList<String> target, JSONArray values) {
        if (values == null) return;
        for (int index = 0; index < values.length(); index++) target.add(values.optString(index, ""));
    }

    private static boolean parseTokenMovements(String address, JSONObject meta,
                                                ArrayList<Movement> movements) throws JSONException {
        LinkedHashMap<String, TokenBalance> pre = tokenBalances(meta.optJSONArray("preTokenBalances"));
        LinkedHashMap<String, TokenBalance> post = tokenBalances(meta.optJSONArray("postTokenBalances"));
        LinkedHashSet<String> keys = new LinkedHashSet<>(pre.keySet());
        keys.addAll(post.keySet());
        LinkedHashMap<String, BigDecimal> totals = new LinkedHashMap<>();
        LinkedHashMap<String, Integer> decimalValues = new LinkedHashMap<>();
        boolean partial = false;
        for (String key : keys) {
            TokenBalance before = pre.get(key);
            TokenBalance after = post.get(key);
            boolean owned = before != null && address.equals(before.owner)
                    || after != null && address.equals(after.owner);
            if (!owned) {
                if (before != null && before.owner.isEmpty()
                        || after != null && after.owner.isEmpty()) partial = true;
                continue;
            }
            TokenBalance value = before != null ? before : after;
            BigInteger delta = (after == null ? BigInteger.ZERO : after.amount)
                    .subtract(before == null ? BigInteger.ZERO : before.amount);
            if (delta.signum() == 0) continue;
            Asset asset = SolanaPay.NEIN_MINT.equals(value.mint)
                    ? Asset.NEIN : value.decimals == 0 ? Asset.NFT : null;
            if (asset == null) continue;
            String movementKey = asset.name() + ":" + value.mint;
            BigDecimal amount = new BigDecimal(delta, value.decimals);
            BigDecimal previous = totals.get(movementKey);
            totals.put(movementKey, previous == null ? amount : previous.add(amount));
            decimalValues.put(movementKey, value.decimals);
        }
        for (Map.Entry<String, BigDecimal> total : totals.entrySet()) {
            if (total.getValue().signum() == 0) continue;
            String key = total.getKey();
            Asset asset = Asset.valueOf(key.substring(0, key.indexOf(':')));
            String mint = key.substring(key.indexOf(':') + 1);
            movements.add(new Movement(asset, mint, total.getValue(), decimalValues.get(key)));
        }
        return partial;
    }

    private static LinkedHashMap<String, TokenBalance> tokenBalances(JSONArray values) {
        LinkedHashMap<String, TokenBalance> result = new LinkedHashMap<>();
        if (values == null) return result;
        for (int index = 0; index < values.length(); index++) {
            JSONObject entry = values.optJSONObject(index);
            if (entry == null) continue;
            JSONObject amount = entry.optJSONObject("uiTokenAmount");
            if (amount == null) continue;
            TokenBalance value = new TokenBalance();
            value.accountIndex = entry.optInt("accountIndex", -1);
            value.mint = entry.optString("mint", "");
            value.owner = entry.optString("owner", "");
            value.decimals = amount.optInt("decimals", -1);
            if (value.accountIndex < 0 || value.mint.isEmpty() || value.decimals < 0) continue;
            try {
                value.amount = new BigInteger(amount.optString("amount", "0"));
            } catch (NumberFormatException error) {
                continue;
            }
            result.put(value.accountIndex + ":" + value.mint, value);
        }
        return result;
    }

    private static boolean containsCompressedNft(JSONArray instructions) {
        if (instructions == null) return false;
        for (int index = 0; index < instructions.length(); index++) {
            JSONObject instruction = instructions.optJSONObject(index);
            if (instruction == null) continue;
            if (BUBBLEGUM_PROGRAM.equals(instruction.optString("programId"))
                    || "bubblegum".equalsIgnoreCase(instruction.optString("program"))) return true;
            JSONObject parsed = instruction.optJSONObject("parsed");
            if (parsed != null) {
                String type = parsed.optString("type", "").toLowerCase(java.util.Locale.ROOT);
                if (type.contains("compressed") || type.contains("bubblegum")) return true;
            }
        }
        return false;
    }

    private static BigInteger integer(Object value) throws JSONException {
        try {
            return new BigInteger(String.valueOf(value));
        } catch (NumberFormatException error) {
            throw new JSONException("Invalid integer balance");
        }
    }

    private static boolean validCursor(String before) {
        return before == null || before.isEmpty()
                || before.length() <= 128 && before.matches("[1-9A-HJ-NP-Za-km-z]+");
    }

    static Page merge(Page current, Page next) {
        LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
        if (current != null) {
            for (Entry entry : current.items) entries.put(entry.signature, entry);
        }
        for (Entry entry : next.items) entries.put(entry.signature, entry);
        return new Page(new ArrayList<>(entries.values()), next.nextBefore, next.hasMore,
                current != null && current.partial || next.partial);
    }

    static Page loadCache(Context context, String address, String before) {
        synchronized (CACHE_LOCK) {
            try {
                File file = cacheFile(context, address, before);
                if (!file.isFile() || file.length() > MAX_CACHE_BYTES) return null;
                JSONObject root = new JSONObject(new String(read(file), StandardCharsets.UTF_8));
                if (root.getInt("version") != 1 || !address.equals(root.getString("address"))
                        || !cursor(before).equals(root.getString("before"))) return null;
                JSONArray values = root.getJSONArray("items");
                if (values.length() > MAX_CACHED_ITEMS) return null;
                ArrayList<Entry> items = new ArrayList<>();
                for (int index = 0; index < values.length(); index++) {
                    items.add(Entry.fromJson(values.getJSONObject(index)));
                }
                return new Page(items, root.optString("nextBefore"), root.getBoolean("hasMore"),
                        root.optBoolean("partial"), root.optLong("savedAt"));
            } catch (IOException | JSONException | RuntimeException error) {
                return null;
            }
        }
    }

    static void saveCache(Context context, String address, String before, Page page) throws IOException {
        if (page.items.size() > MAX_CACHED_ITEMS) throw new IOException("History cache page too large");
        synchronized (CACHE_LOCK) {
            try {
                JSONArray values = new JSONArray();
                for (Entry entry : page.items) values.put(entry.toJson());
                JSONObject root = new JSONObject()
                        .put("version", 1)
                        .put("address", address)
                        .put("before", cursor(before))
                        .put("nextBefore", page.nextBefore)
                        .put("hasMore", page.hasMore)
                        .put("partial", page.partial)
                        .put("savedAt", System.currentTimeMillis())
                        .put("items", values);
                byte[] data = root.toString().getBytes(StandardCharsets.UTF_8);
                if (data.length > MAX_CACHE_BYTES) throw new IOException("History cache page too large");
                File target = cacheFile(context, address, before);
                File parent = target.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("History cache unavailable");
                File temporary = new File(parent, target.getName() + ".tmp");
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(data);
                    output.getFD().sync();
                }
                if (target.exists() && !target.delete()) throw new IOException("Cannot replace history cache");
                if (!temporary.renameTo(target)) throw new IOException("Cannot store history cache");
            } catch (JSONException error) {
                throw new IOException("Cannot serialize history cache", error);
            }
        }
    }

    static void clearCache(Context context, String address) {
        synchronized (CACHE_LOCK) {
            File directory = new File(context.getCacheDir(), "wallet-history-v1");
            String prefix = key(address) + "-";
            File[] files = directory.listFiles((dir, name) -> name.startsWith(prefix));
            if (files != null) {
                for (File file : files) file.delete();
            }
        }
    }

    private static File cacheFile(Context context, String address, String before) {
        return new File(new File(context.getCacheDir(), "wallet-history-v1"),
                key(address) + "-" + key(cursor(before)) + ".json");
    }

    private static String cursor(String before) {
        return before == null ? "" : before;
    }

    private static String key(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte item : digest) result.append(String.format("%02x", item & 255));
            return result.toString();
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static byte[] read(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }
}
