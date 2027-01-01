package eu.neincoin.app;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class InvoiceRateService {
    public static final long CACHE_TTL_MILLIS = 60_000L;
    public static final String NEIN_MINT = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
    static final String SOL_URL = "https://api.coingecko.com/api/v3/simple/price?ids=solana&vs_currencies=usd";
    static final String NEIN_URL = "https://lite-api.jup.ag/price/v3?ids=" + NEIN_MINT;
    static final String FIAT_URL = "https://api.frankfurter.dev/v1/latest?base=USD&symbols=";
    static final String FALLBACK_FIAT_URL = "https://open.er-api.com/v6/latest/USD";
    private static final int MAXIMUM_RESPONSE_BYTES = 65_536;

    public interface Provider {
        Quote quote(String asset, String currency) throws IOException;
    }

    public interface Fetcher {
        String get(String url, int maximumBytes) throws IOException;
    }

    public interface Clock {
        long millis();
    }

    public interface Store {
        Quote load(String asset, String currency);
        void save(Quote quote);
    }

    public static final class Quote {
        public final String asset;
        public final String currency;
        public final BigDecimal usdPrice;
        public final BigDecimal fiatPerUsd;
        public final BigDecimal rate;
        public final BigDecimal liquidity;
        public final String source;
        public final long timestamp;
        public final boolean stale;

        public Quote(String asset, String currency, BigDecimal rate, BigDecimal liquidity, String source) {
            this(asset, currency, rate, BigDecimal.ONE, rate, liquidity, source);
        }

        public Quote(String asset, String currency, BigDecimal usdPrice, BigDecimal fiatPerUsd,
                     BigDecimal rate, BigDecimal liquidity, String source) {
            this(asset, currency, usdPrice, fiatPerUsd, rate, liquidity, source, 0L, false);
        }

        public Quote(String asset, String currency, BigDecimal usdPrice, BigDecimal fiatPerUsd,
                     BigDecimal rate, BigDecimal liquidity, String source, long timestamp, boolean stale) {
            this.asset = asset;
            this.currency = currency;
            this.usdPrice = usdPrice;
            this.fiatPerUsd = fiatPerUsd;
            this.rate = rate;
            this.liquidity = liquidity;
            this.source = source;
            this.timestamp = timestamp;
            this.stale = stale;
        }

        Quote asStale() {
            if (stale) return this;
            return new Quote(asset, currency, usdPrice, fiatPerUsd, rate, liquidity, source, timestamp, true);
        }
    }

    private static final class CachedQuote {
        final Quote quote;
        final long fetchedAt;

        CachedQuote(Quote quote, long fetchedAt) {
            this.quote = quote;
            this.fetchedAt = fetchedAt;
        }
    }

    private final Fetcher fetcher;
    private final Clock clock;
    private final Store store;
    private final Map<String, CachedQuote> cache = new HashMap<>();

    public InvoiceRateService() {
        this(Http::text, System::currentTimeMillis);
    }

    public InvoiceRateService(Context context) {
        this(Http::text, System::currentTimeMillis, new InvoiceRateStore(context));
    }

    public InvoiceRateService(Fetcher fetcher, Clock clock) {
        this(fetcher, clock, null);
    }

    public InvoiceRateService(Fetcher fetcher, Clock clock, Store store) {
        if (fetcher == null || clock == null) throw new NullPointerException("Fetcher and clock are required");
        this.fetcher = fetcher;
        this.clock = clock;
        this.store = store;
    }

    public Quote quote(String asset, String currency) throws IOException {
        String normalizedAsset = normalizeAsset(asset);
        String normalizedCurrency = normalizeCurrency(currency);
        String key = normalizedAsset + "/" + normalizedCurrency;
        long now = clock.millis();
        synchronized (cache) {
            CachedQuote cached = cache.get(key);
            if (cached != null) {
                long age = now - cached.fetchedAt;
                if (age >= 0 && age < CACHE_TTL_MILLIS) return cached.quote;
            }
        }

        BigDecimal usdPrice;
        BigDecimal liquidity = BigDecimal.ZERO;
        String source;
        if ("SOL".equals(normalizedAsset)) {
            usdPrice = parseSolUsd(fetch(SOL_URL));
            source = "CoinGecko";
        } else {
            JSONObject token;
            try {
                token = new JSONObject(fetch(NEIN_URL));
            } catch (JSONException error) {
                throw invalidResponse(error);
            }
            usdPrice = parseNeinUsd(token);
            liquidity = parseNeinLiquidity(token);
            source = "Jupiter";
        }
        BigDecimal fiatPerUsd = BigDecimal.ONE;
        if (!"USD".equals(normalizedCurrency)) {
            try {
                fiatPerUsd = parseFiatPerUsd(fetch(FIAT_URL + normalizedCurrency), normalizedCurrency);
                source += " + Frankfurter";
            } catch (IOException primaryFailure) {
                fiatPerUsd = parseFiatPerUsd(fetch(FALLBACK_FIAT_URL), normalizedCurrency);
                source += " + ExchangeRate-API";
            }
        }
        long fetchedAt = clock.millis();
        Quote quote = new Quote(normalizedAsset, normalizedCurrency, usdPrice, fiatPerUsd,
                usdPrice.multiply(fiatPerUsd), liquidity, source, fetchedAt, false);
        synchronized (cache) {
            cache.put(key, new CachedQuote(quote, fetchedAt));
        }
        if (store != null) store.save(quote);
        return quote;
    }

    public Quote quoteWithFallback(String asset, String currency) throws IOException {
        try {
            return quote(asset, currency);
        } catch (IOException failure) {
            String normalizedAsset = normalizeAsset(asset);
            String normalizedCurrency = normalizeCurrency(currency);
            String key = normalizedAsset + "/" + normalizedCurrency;
            Quote fallback = null;
            synchronized (cache) {
                CachedQuote cached = cache.get(key);
                if (cached != null) fallback = cached.quote;
            }
            if (store != null) {
                Quote persisted = store.load(normalizedAsset, normalizedCurrency);
                if (persisted != null && (fallback == null || persisted.timestamp > fallback.timestamp)) {
                    fallback = persisted;
                }
            }
            if (fallback == null) throw failure;
            return fallback.asStale();
        }
    }

    public static String convert(Quote quote, BigDecimal fiatAmount) {
        if (quote == null || fiatAmount == null) throw new NullPointerException("Quote and amount are required");
        if (fiatAmount.signum() <= 0) throw new IllegalArgumentException("Fiat amount must be positive");
        if (quote.rate == null || quote.rate.signum() <= 0) {
            throw new IllegalArgumentException("Rate must be positive");
        }
        int decimals = "SOL".equals(quote.asset) ? 9 : 6;
        BigDecimal converted = fiatAmount.divide(quote.rate, decimals, RoundingMode.DOWN).stripTrailingZeros();
        return converted.signum() == 0 ? "0" : converted.toPlainString();
    }

    static BigDecimal parseSolUsd(String response) throws IOException {
        try {
            JSONObject solana = new JSONObject(response).optJSONObject("solana");
            if (solana == null) throw new IOException("Missing SOL price");
            return positiveDecimal(solana, "usd");
        } catch (JSONException error) {
            throw invalidResponse(error);
        }
    }

    static BigDecimal parseNeinUsd(JSONObject response) throws IOException {
        try {
            JSONObject token = response.optJSONObject(NEIN_MINT);
            if (token == null) throw new IOException("Missing NEIN price");
            return positiveDecimal(token, "usdPrice");
        } catch (JSONException error) {
            throw invalidResponse(error);
        }
    }

    static BigDecimal parseNeinLiquidity(JSONObject response) throws IOException {
        try {
            JSONObject token = response.optJSONObject(NEIN_MINT);
            if (token == null) throw new IOException("Missing NEIN liquidity");
            BigDecimal liquidity = decimal(token, "liquidity");
            if (liquidity.signum() < 0) throw new IOException("Invalid NEIN liquidity");
            return liquidity;
        } catch (JSONException error) {
            throw invalidResponse(error);
        }
    }

    static BigDecimal parseFiatPerUsd(String response, String currency) throws IOException {
        String normalizedCurrency = normalizeCurrency(currency);
        try {
            JSONObject rates = new JSONObject(response).optJSONObject("rates");
            if (rates == null) throw new IOException("Missing fiat rates");
            return positiveDecimal(rates, normalizedCurrency);
        } catch (JSONException error) {
            throw invalidResponse(error);
        }
    }

    private String fetch(String url) throws IOException {
        return fetcher.get(url, MAXIMUM_RESPONSE_BYTES);
    }

    private static BigDecimal positiveDecimal(JSONObject object, String key) throws IOException, JSONException {
        BigDecimal value = decimal(object, key);
        if (value.signum() <= 0) throw new IOException("Invalid rate");
        return value;
    }

    private static BigDecimal decimal(JSONObject object, String key) throws IOException, JSONException {
        if (!object.has(key) || object.isNull(key)) throw new IOException("Missing decimal value");
        Object value = object.get(key);
        if (value instanceof Boolean || value instanceof JSONObject) throw new IOException("Invalid decimal value");
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException error) {
            throw invalidResponse(error);
        }
    }

    private static String normalizeAsset(String asset) {
        String normalized = asset == null ? "" : asset.trim().toUpperCase(Locale.US);
        if (!"SOL".equals(normalized) && !"NEIN".equals(normalized)) {
            throw new IllegalArgumentException("Unsupported crypto asset");
        }
        return normalized;
    }

    private static String normalizeCurrency(String currency) {
        String normalized = currency == null ? "" : currency.trim().toUpperCase(Locale.US);
        if (!FiatCurrencies.isSupported(normalized)) {
            throw new IllegalArgumentException("Unsupported fiat currency");
        }
        return normalized;
    }

    private static IOException invalidResponse(Exception error) {
        return new IOException("Invalid rate response", error);
    }
}
