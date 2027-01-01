package eu.neincoin.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

final class MagicEdenApi {
    private static final String API = "https://api-mainnet.magiceden.dev/v2/";
    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_RETRIES = 2;
    private static final long REQUEST_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(1000);
    private static final BigDecimal LAMPORTS_PER_SOL = BigDecimal.valueOf(1_000_000_000L);
    private static final Object RATE_LOCK = new Object();
    private static long nextRequestNanos;

    private MagicEdenApi() {}

    static final class Collection {
        final String symbol;
        final String name;
        final String description;
        final String imageUrl;
        final long floorLamports;
        final long listedCount;
        final long volumeLamports;
        final boolean hasCnft;

        Collection(String symbol, String name, String description, String imageUrl,
                long floorLamports, long listedCount, long volumeLamports, boolean hasCnft) {
            this.symbol = symbol;
            this.name = name;
            this.description = description;
            this.imageUrl = imageUrl;
            this.floorLamports = floorLamports;
            this.listedCount = listedCount;
            this.volumeLamports = volumeLamports;
            this.hasCnft = hasCnft;
        }
    }

    static final class Token {
        final String id;
        final String name;
        final String description;
        final String imageUrl;
        final String animationUrl;
        final String collectionSymbol;
        final String collectionName;
        final String owner;
        final boolean compressed;
        final boolean listed;
        final BigDecimal priceSol;
        final ArrayList<String> attributes;

        Token(String id, String name, String description, String imageUrl, String animationUrl,
                String collectionSymbol, String collectionName, String owner, boolean compressed,
                boolean listed, BigDecimal priceSol, ArrayList<String> attributes) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.imageUrl = imageUrl;
            this.animationUrl = animationUrl;
            this.collectionSymbol = collectionSymbol;
            this.collectionName = collectionName;
            this.owner = owner;
            this.compressed = compressed;
            this.listed = listed;
            this.priceSol = priceSol;
            this.attributes = attributes;
        }
    }

    static final class Activity {
        final String type;
        final long time;
        final String source;
        final String signature;
        final String buyer;
        final String seller;
        final String from;
        final String to;
        final BigDecimal priceSol;

        Activity(String type, long time, String source, String signature, String buyer,
                String seller, String from, String to, BigDecimal priceSol) {
            this.type = type;
            this.time = time;
            this.source = source;
            this.signature = signature;
            this.buyer = buyer;
            this.seller = seller;
            this.from = from;
            this.to = to;
            this.priceSol = priceSol;
        }
    }

    static ArrayList<Collection> popular(String timeRange) throws IOException {
        requireOption(timeRange, "1h", "1d", "7d", "30d");
        return parsePopular(getArray(API + "marketplace/popular_collections?timeRange="
                + encode(timeRange)));
    }

    static Collection collectionStats(String symbol, String timeWindow) throws IOException {
        requireSymbol(symbol);
        requireOption(timeWindow, "24h", "7d", "30d", "all");
        return parseStats(symbol, getObject(API + "collections/" + encode(symbol)
                + "/stats?timeWindow=" + encode(timeWindow) + "&listingAggMode=true"));
    }

    static ArrayList<Token> listings(String symbol, int offset, int limit) throws IOException {
        requireSymbol(symbol);
        if (offset < 0) throw new IllegalArgumentException("Invalid offset");
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("Invalid limit");
        return parseListings(getArray(API + "collections/" + encode(symbol) + "/listings?offset="
                + offset + "&limit=" + limit + "&listingAggMode=true"));
    }

    static Token token(String id) throws IOException {
        if (!Base58.isSolanaAddress(id)) throw new IllegalArgumentException("Invalid token id");
        Token parsed = parseToken(getObject(API + "tokens/" + encode(id)));
        if (!parsed.id.isEmpty()) return parsed;
        return new Token(id, parsed.name, parsed.description, parsed.imageUrl, parsed.animationUrl,
                parsed.collectionSymbol, parsed.collectionName, parsed.owner, parsed.compressed,
                parsed.listed, parsed.priceSol, parsed.attributes);
    }

    static final class ActivityPage {
        final ArrayList<Activity> items;
        final int offset;
        final int nextOffset;
        final boolean hasMore;

        ActivityPage(ArrayList<Activity> items, int offset, int limit) {
            this(items, offset, limit, items.size());
        }

        ActivityPage(ArrayList<Activity> items, int offset, int limit, int responseCount) {
            this.items = items;
            this.offset = offset;
            this.nextOffset = offset + responseCount;
            this.hasMore = responseCount >= limit;
        }
    }

    static ArrayList<Activity> activities(String assetId) throws IOException {
        return activitiesPage(assetId, 0, 100).items;
    }

    static ActivityPage activitiesPage(String assetId, int offset, int limit) throws IOException {
        JSONArray response = getArray(activitiesUrl(assetId, offset, limit));
        ArrayList<Activity> items = parseActivities(response);
        return new ActivityPage(items, offset, limit, response.length());
    }

    static String activitiesUrl(String assetId, int offset, int limit) {
        if (!Base58.isSolanaAddress(assetId)) {
            throw new IllegalArgumentException("Invalid asset id");
        }
        if (offset < 0) throw new IllegalArgumentException("Invalid offset");
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("Invalid limit");
        return API + "tokens/" + encode(assetId) + "/activities?offset=" + offset + "&limit=" + limit;
    }

    static ArrayList<Activity> mergeActivities(Iterable<Activity> current, Iterable<Activity> older) {
        ArrayList<Activity> result = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        addNewActivities(result, seen, current);
        addNewActivities(result, seen, older);
        return result;
    }

    private static void addNewActivities(ArrayList<Activity> target, java.util.Set<String> seen,
            Iterable<Activity> source) {
        if (source == null) return;
        for (Activity activity : source) {
            if (activity == null) continue;
            String key = activity.signature + '\u0000' + activity.type + '\u0000' + activity.time
                    + '\u0000' + activity.source + '\u0000' + activity.buyer + '\u0000' + activity.seller
                    + '\u0000' + activity.from + '\u0000' + activity.to + '\u0000'
                    + activity.priceSol.toPlainString();
            if (seen.add(key)) target.add(activity);
        }
    }

    static String itemUrl(String id) {
        return "https://magiceden.io/item-details/" + id;
    }

    static String collectionUrl(String symbol) {
        return "https://magiceden.io/marketplace/" + symbol;
    }

    static ArrayList<Collection> parsePopular(JSONArray response) {
        ArrayList<Collection> result = new ArrayList<>();
        if (response == null) return result;
        for (int index = 0; index < response.length(); index++) {
            JSONObject item = response.optJSONObject(index);
            if (item != null) result.add(parseCollection("", item));
        }
        return result;
    }

    static Collection parseStats(String symbol, JSONObject response) {
        return parseCollection(symbol, response);
    }

    static ArrayList<Token> parseListings(JSONArray response) {
        ArrayList<Token> result = new ArrayList<>();
        if (response == null) return result;
        for (int index = 0; index < response.length(); index++) {
            JSONObject item = response.optJSONObject(index);
            if (item != null) result.add(parseToken(item));
        }
        return result;
    }

    static ArrayList<Activity> parseActivities(JSONArray response) {
        ArrayList<Activity> result = new ArrayList<>();
        if (response == null) return result;
        for (int index = 0; index < response.length(); index++) {
            JSONObject item = response.optJSONObject(index);
            if (item != null) result.add(parseActivity(item));
        }
        return result;
    }

    private static Activity parseActivity(JSONObject response) {
        JSONObject object = response == null ? new JSONObject() : response;
        BigDecimal price = price(object);
        return new Activity(
                string(object, "type"),
                activityTime(object),
                string(object, "source"),
                string(object, "signature"),
                string(object, "buyer"),
                string(object, "seller"),
                string(object, "from"),
                string(object, "to"),
                price == null ? BigDecimal.ZERO : price);
    }

    private static long activityTime(JSONObject object) {
        String[] keys = {"blockTime", "time", "timestamp"};
        for (String key : keys) {
            BigDecimal value = decimal(object, key);
            if (value != null) return nonnegativeLong(value);
        }
        return 0L;
    }

    static Token parseToken(JSONObject response) {
        JSONObject object = response == null ? new JSONObject() : response;
        String owner = tokenString(object, "owner");
        if (owner.isEmpty()) owner = string(object, "seller");
        BigDecimal price = tokenPrice(object);
        return new Token(
                tokenString(object, "id", "mintAddress", "tokenMint", "tokenAddress"),
                tokenString(object, "name", "title"),
                tokenString(object, "description", "content"),
                tokenMedia(object, "image", "imageUrl", "img"),
                tokenMedia(object, "animationUrl", "animation_url"),
                tokenString(object, "collectionSymbol", "collection"),
                tokenString(object, "collectionName", "collectionTitle"),
                owner,
                tokenCompressed(object),
                tokenListed(object),
                price == null ? BigDecimal.ZERO : price,
                tokenAttributes(object));
    }

    private static Collection parseCollection(String fallbackSymbol, JSONObject response) {
        JSONObject object = response == null ? new JSONObject() : response;
        String symbol = string(object, "symbol");
        if (symbol.isEmpty()) symbol = fallbackSymbol == null ? "" : fallbackSymbol;
        long volume = lamports(object, "volumeAll");
        if (!object.has("volumeAll")) volume = lamports(object, "volume");
        return new Collection(symbol, string(object, "name"), string(object, "description"),
                media(object, "image", "imageUrl"), lamports(object, "floorPrice"),
                nonnegativeLong(decimal(object, "listedCount")), volume,
                object.optBoolean("hasCNFTs", object.optBoolean("hasCnft", false)));
    }

    private static String tokenString(JSONObject object, String... keys) {
        String value = firstString(object, keys);
        if (!value.isEmpty()) return value;
        JSONObject token = object.optJSONObject("token");
        return token == null ? "" : firstString(token, keys);
    }

    private static String tokenMedia(JSONObject object, String... keys) {
        String value = media(object, keys);
        if (!value.isEmpty()) return value;
        JSONObject token = object.optJSONObject("token");
        return token == null ? "" : media(token, keys);
    }

    private static boolean tokenCompressed(JSONObject object) {
        if (object.optBoolean("compressed", object.optBoolean("isCompressed", false))) return true;
        JSONObject compression = object.optJSONObject("compression");
        if (compression != null && compression.optBoolean("compressed", false)) return true;
        JSONObject token = object.optJSONObject("token");
        if (token == null) return false;
        if (token.optBoolean("compressed", token.optBoolean("isCompressed", false))) return true;
        compression = token.optJSONObject("compression");
        return compression != null && compression.optBoolean("compressed", false);
    }

    private static boolean tokenListed(JSONObject object) {
        if ("listed".equalsIgnoreCase(string(object, "listStatus")) || hasCurrentListing(object)) {
            return true;
        }
        JSONObject token = object.optJSONObject("token");
        return token != null && ("listed".equalsIgnoreCase(string(token, "listStatus"))
                || hasCurrentListing(token));
    }

    private static boolean hasCurrentListing(JSONObject object) {
        if (exists(object, "currentListing") || exists(object, "listing")) return true;
        JSONArray listings = object.optJSONArray("listings");
        return listings != null && listings.length() > 0;
    }

    private static boolean exists(JSONObject object, String key) {
        return object.has(key) && !object.isNull(key);
    }

    private static BigDecimal tokenPrice(JSONObject object) {
        BigDecimal value = price(object);
        if (value != null) return value;
        JSONObject listing = object.optJSONObject("currentListing");
        if (listing == null) listing = object.optJSONObject("listing");
        if (listing != null) {
            value = price(listing);
            if (value != null) return value;
        }
        JSONObject token = object.optJSONObject("token");
        return token == null ? null : price(token);
    }

    private static BigDecimal price(JSONObject object) {
        BigDecimal sol = decimal(object, "price");
        JSONObject priceInfo = object.optJSONObject("priceInfo");
        JSONObject solPrice = priceInfo == null ? null : priceInfo.optJSONObject("solPrice");
        BigDecimal rawAmount = decimal(solPrice, "rawAmount");
        if (rawAmount != null) {
            BigDecimal raw = nonnegative(rawAmount);
            BigDecimal lamports = raw.divide(LAMPORTS_PER_SOL);
            if (sol != null) {
                BigDecimal direct = nonnegative(sol);
                BigDecimal highPrecision = raw.divide(BigDecimal.TEN.pow(18));
                if (lamports.compareTo(direct) == 0 || highPrecision.compareTo(direct) == 0) {
                    return direct;
                }
            }
            return lamports;
        }
        return sol == null ? null : nonnegative(sol);
    }

    private static ArrayList<String> tokenAttributes(JSONObject object) {
        ArrayList<String> result = attributes(object.optJSONArray("attributes"));
        if (!result.isEmpty()) return result;
        JSONObject token = object.optJSONObject("token");
        return token == null ? result : attributes(token.optJSONArray("attributes"));
    }

    private static ArrayList<String> attributes(JSONArray values) {
        ArrayList<String> result = new ArrayList<>();
        if (values == null) return result;
        for (int index = 0; index < values.length(); index++) {
            JSONObject attribute = values.optJSONObject(index);
            if (attribute != null) {
                String trait = firstString(attribute, "trait_type", "traitType", "name");
                String value = string(attribute, "value");
                if (!trait.isEmpty() && !value.isEmpty()) result.add(trait + ": " + value);
            } else {
                Object value = values.opt(index);
                if (value instanceof String || value instanceof Number || value instanceof Boolean) {
                    result.add(String.valueOf(value));
                }
            }
        }
        return result;
    }

    private static String media(JSONObject object, String... keys) {
        if (object == null) return "";
        for (String key : keys) {
            String value = NftMedia.normalizeUri(string(object, key));
            if (!value.isEmpty()) return value;
        }
        return "";
    }

    private static String firstString(JSONObject object, String... keys) {
        if (object == null) return "";
        for (String key : keys) {
            String value = string(object, key);
            if (!value.isEmpty()) return value;
        }
        return "";
    }

    private static String string(JSONObject object, String key) {
        if (object == null || !object.has(key) || object.isNull(key)) return "";
        Object value = object.opt(key);
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        return "";
    }

    private static long lamports(JSONObject object, String key) {
        return nonnegativeLong(decimal(object, key));
    }

    private static long nonnegativeLong(BigDecimal value) {
        if (value == null || value.signum() < 0) return 0L;
        if (value.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0) return Long.MAX_VALUE;
        return value.longValue();
    }

    private static BigDecimal nonnegative(BigDecimal value) {
        return value.signum() < 0 ? BigDecimal.ZERO : value;
    }

    private static BigDecimal decimal(JSONObject object, String key) {
        if (object == null || !object.has(key) || object.isNull(key)) return null;
        Object value = object.opt(key);
        if (!(value instanceof String) && !(value instanceof Number)) return null;
        try {
            String text = String.valueOf(value).trim();
            return text.isEmpty() ? null : new BigDecimal(text);
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static JSONArray getArray(String url) throws IOException {
        try {
            return new JSONArray(get(url));
        } catch (JSONException error) {
            throw new IOException("Invalid Magic Eden response", error);
        }
    }

    private static JSONObject getObject(String url) throws IOException {
        try {
            return new JSONObject(get(url));
        } catch (JSONException error) {
            throw new IOException("Invalid Magic Eden response", error);
        }
    }

    private static String get(String url) throws IOException {
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            awaitRequestSlot();
            try {
                return Http.text(url, MAX_RESPONSE_BYTES);
            } catch (IOException error) {
                if (!"HTTP 429".equals(error.getMessage()) || attempt == MAX_RETRIES) throw error;
                sleep(TimeUnit.SECONDS.toMillis(attempt + 1L));
            }
        }
        throw new IOException("Magic Eden request failed");
    }

    private static void awaitRequestSlot() throws IOException {
        long waitNanos;
        synchronized (RATE_LOCK) {
            long now = System.nanoTime();
            long start = Math.max(now, nextRequestNanos);
            nextRequestNanos = start + REQUEST_INTERVAL_NANOS;
            waitNanos = start - now;
        }
        if (waitNanos <= 0) return;
        long millis = TimeUnit.NANOSECONDS.toMillis(waitNanos);
        int nanos = (int) (waitNanos - TimeUnit.MILLISECONDS.toNanos(millis));
        try {
            Thread.sleep(millis, nanos);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while throttling Magic Eden request", error);
        }
    }

    private static void sleep(long millis) throws IOException {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while retrying Magic Eden request", error);
        }
    }

    private static void requireOption(String value, String... options) {
        for (String option : options) {
            if (option.equals(value)) return;
        }
        throw new IllegalArgumentException("Invalid time range");
    }

    private static void requireSymbol(String symbol) {
        if (symbol == null || symbol.trim().isEmpty()) {
            throw new IllegalArgumentException("Invalid collection symbol");
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException error) {
            throw new IllegalStateException(error);
        }
    }
}
