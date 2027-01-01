package eu.neincoin.app;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public final class InvoiceRateServiceTest {
    @Test public void parsesCoinGeckoJupiterAndFrankfurterWithoutDoubleArithmetic() throws Exception {
        assertEquals(new BigDecimal("123.4567890123456789"), InvoiceRateService.parseSolUsd(
                "{\"solana\":{\"usd\":123.4567890123456789}}"));
        JSONObject jupiter = new JSONObject("{\"" + InvoiceRateService.NEIN_MINT + "\":{"
                + "\"usdPrice\":\"0.00000123456789\",\"liquidity\":765432.125}}");
        assertEquals(new BigDecimal("0.00000123456789"), InvoiceRateService.parseNeinUsd(jupiter));
        assertEquals(new BigDecimal("765432.125"), InvoiceRateService.parseNeinLiquidity(jupiter));
        assertEquals(new BigDecimal("0.90123456789"), InvoiceRateService.parseFiatPerUsd(
                "{\"base\":\"USD\",\"rates\":{\"EUR\":0.90123456789}}", "EUR"));
    }

    @Test public void buildsExactCrossRateAndUsesOnlyNeededRequests() throws Exception {
        FakeFetcher fetcher = new FakeFetcher()
                .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}")
                .respond(InvoiceRateService.FIAT_URL + "EUR",
                        "{\"base\":\"USD\",\"rates\":{\"EUR\":0.8}}")
                .respond(InvoiceRateService.NEIN_URL, "{\"" + InvoiceRateService.NEIN_MINT
                        + "\":{\"usdPrice\":\"0.25\",\"liquidity\":1000}}");
        InvoiceRateService service = new InvoiceRateService(fetcher, () -> 0);

        InvoiceRateService.Quote sol = service.quote("sol", "eur");
        assertEquals(new BigDecimal("160.0"), sol.rate);
        assertEquals("CoinGecko + Frankfurter", sol.source);
        InvoiceRateService.Quote nein = service.quote("NEIN", "USD");
        assertEquals(new BigDecimal("0.25"), nein.rate);
        assertEquals(new BigDecimal("1000"), nein.liquidity);
        assertEquals("Jupiter", nein.source);
        assertEquals(0, fetcher.count(InvoiceRateService.FIAT_URL + "USD"));
        assertEquals(1, fetcher.count(InvoiceRateService.SOL_URL));
    }

    @Test public void supportsTryThroughFrankfurter() throws Exception {
        FakeFetcher fetcher = new FakeFetcher()
                .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}")
                .respond(InvoiceRateService.FIAT_URL + "TRY",
                        "{\"base\":\"USD\",\"rates\":{\"TRY\":51.853303}}");
        InvoiceRateService service = new InvoiceRateService(fetcher, () -> 0);
        InvoiceRateService.Quote quote = service.quote("SOL", "TRY");
        assertEquals(new BigDecimal("10370.660600"), quote.rate);
        assertEquals("CoinGecko + Frankfurter", quote.source);
    }

    @Test public void rubUsesNoKeyFallbackWhenFrankfurterDoesNotProvideIt() throws Exception {
        FakeFetcher fetcher = new FakeFetcher()
                .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}")
                .respond(InvoiceRateService.FALLBACK_FIAT_URL,
                        "{\"result\":\"success\",\"rates\":{\"RUB\":83.589797}}");
        InvoiceRateService service = new InvoiceRateService(fetcher, () -> 0);
        InvoiceRateService.Quote quote = service.quote("SOL", "RUB");
        assertEquals(new BigDecimal("16717.959400"), quote.rate);
        assertEquals("CoinGecko + ExchangeRate-API", quote.source);
        assertEquals(1, fetcher.count(InvoiceRateService.FALLBACK_FIAT_URL));
    }

    @Test public void cachesEachAssetCurrencyPairForSixtySeconds() throws Exception {
        FakeFetcher fetcher = new FakeFetcher()
                .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}")
                .respond(InvoiceRateService.FIAT_URL + "EUR",
                        "{\"base\":\"USD\",\"rates\":{\"EUR\":0.8}}");
        MutableClock clock = new MutableClock();
        InvoiceRateService service = new InvoiceRateService(fetcher, clock);

        InvoiceRateService.Quote initial = service.quote("SOL", "EUR");
        clock.now = 59_999;
        assertEquals(initial, service.quote("SOL", "EUR"));
        assertEquals(1, fetcher.count(InvoiceRateService.SOL_URL));
        assertEquals(1, fetcher.count(InvoiceRateService.FIAT_URL + "EUR"));

        clock.now = 60_000;
        InvoiceRateService.Quote refreshed = service.quote("SOL", "EUR");
        assertEquals(initial.rate, refreshed.rate);
        assertEquals(2, fetcher.count(InvoiceRateService.SOL_URL));
        assertEquals(2, fetcher.count(InvoiceRateService.FIAT_URL + "EUR"));
    }

    @Test public void fallbackKeepsOriginalTimestampAndSourceWhileStrictQuoteFails() throws Exception {
        FakeFetcher fetcher = new FakeFetcher()
                .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}");
        MutableClock clock = new MutableClock();
        clock.now = 5_000;
        FakeStore store = new FakeStore();
        InvoiceRateService service = new InvoiceRateService(fetcher, clock, store);

        InvoiceRateService.Quote fresh = service.quoteWithFallback("SOL", "USD");
        assertFalse(fresh.stale);
        assertEquals(5_000, fresh.timestamp);
        assertEquals("CoinGecko", fresh.source);

        clock.now = 65_000;
        fetcher.failure = new IOException("offline");
        InvoiceRateService.Quote stale = service.quoteWithFallback("SOL", "USD");
        assertTrue(stale.stale);
        assertEquals(fresh.timestamp, stale.timestamp);
        assertEquals(fresh.source, stale.source);
        assertEquals(fresh.rate, stale.rate);
        assertEquals(fresh.timestamp, store.load("SOL", "USD").timestamp);
        assertThrows(IOException.class, () -> service.quote("SOL", "USD"));
    }

    @Test public void persistedFallbackSurvivesColdStartAndIsolatesPairs() throws Exception {
        FakeFetcher fetcher = new FakeFetcher()
                .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}")
                .respond(InvoiceRateService.FIAT_URL + "EUR",
                        "{\"base\":\"USD\",\"rates\":{\"EUR\":0.8}}");
        MutableClock clock = new MutableClock();
        clock.now = 12_345;
        FakeStore store = new FakeStore();
        InvoiceRateService online = new InvoiceRateService(fetcher, clock, store);
        InvoiceRateService.Quote saved = online.quoteWithFallback("SOL", "EUR");
        assertEquals(saved.rate, store.load("SOL", "EUR").rate);
        assertNull(store.load("SOL", "USD"));
        assertNull(store.load("NEIN", "EUR"));

        fetcher.failure = new IOException("offline");
        InvoiceRateService coldStart = new InvoiceRateService(fetcher, clock, store);
        InvoiceRateService.Quote fallback = coldStart.quoteWithFallback("SOL", "EUR");
        assertTrue(fallback.stale);
        assertEquals(12_345, fallback.timestamp);
        assertEquals("CoinGecko + Frankfurter", fallback.source);
        assertThrows(IOException.class, () -> coldStart.quoteWithFallback("SOL", "USD"));
        assertThrows(IOException.class, () -> coldStart.quoteWithFallback("NEIN", "EUR"));
        assertThrows(IOException.class, () -> coldStart.quote("SOL", "EUR"));
    }

    @Test public void convertsWithExactDecimalDivisionAndRoundsDown() {
        InvoiceRateService.Quote sol = new InvoiceRateService.Quote(
                "SOL", "EUR", new BigDecimal("3"), BigDecimal.ZERO, "test");
        InvoiceRateService.Quote nein = new InvoiceRateService.Quote(
                "NEIN", "EUR", new BigDecimal("3"), BigDecimal.ZERO, "test");
        assertEquals("0.333333333", InvoiceRateService.convert(sol, BigDecimal.ONE));
        assertEquals("0.333333", InvoiceRateService.convert(nein, BigDecimal.ONE));
        assertEquals("0.666666666", InvoiceRateService.convert(sol, new BigDecimal("2")));
        assertEquals("0.666666", InvoiceRateService.convert(nein, new BigDecimal("2")));
        assertEquals("1.23456789", InvoiceRateService.convert(
                new InvoiceRateService.Quote("SOL", "USD", BigDecimal.ONE, BigDecimal.ZERO, "test"),
                new BigDecimal("1.2345678900")));
        assertEquals("0", InvoiceRateService.convert(nein, new BigDecimal("0.0000001")));
    }

    @Test public void rejectsMalformedMissingAndNonPositiveResponses() throws Exception {
        assertThrows(IOException.class, () -> InvoiceRateService.parseSolUsd("not-json"));
        assertThrows(IOException.class, () -> InvoiceRateService.parseSolUsd("{}"));
        assertThrows(IOException.class, () -> InvoiceRateService.parseSolUsd("{\"solana\":{\"usd\":0}}"));
        assertThrows(IOException.class, () -> InvoiceRateService.parseSolUsd(
                "{\"solana\":{\"usd\":\"NaN\"}}"));
        assertThrows(IOException.class, () -> InvoiceRateService.parseFiatPerUsd(
                "{\"rates\":{}}", "EUR"));
        assertThrows(IOException.class, () -> InvoiceRateService.parseFiatPerUsd(
                "{\"rates\":{\"EUR\":-1}}", "EUR"));

        JSONObject missingPrice = new JSONObject();
        assertThrows(IOException.class, () -> InvoiceRateService.parseNeinUsd(missingPrice));
        JSONObject negativeLiquidity = new JSONObject().put(InvoiceRateService.NEIN_MINT,
                new JSONObject().put("usdPrice", "0.1").put("liquidity", -1));
        assertThrows(IOException.class, () -> InvoiceRateService.parseNeinLiquidity(negativeLiquidity));
    }

    @Test public void rejectsUnsupportedInputsAndInvalidConversionAmounts() throws Exception {
        FakeFetcher fetcher = new FakeFetcher();
        InvoiceRateService service = new InvoiceRateService(fetcher, () -> 0);
        assertThrows(IllegalArgumentException.class, () -> service.quote("BTC", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> service.quote("SOL", "XXX"));
        InvoiceRateService.Quote quote = new InvoiceRateService.Quote(
                "SOL", "EUR", BigDecimal.ONE, BigDecimal.ZERO, "test");
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceRateService.convert(quote, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceRateService.convert(quote, new BigDecimal("-1")));
        InvoiceRateService.Quote invalidRate = new InvoiceRateService.Quote(
                "SOL", "EUR", BigDecimal.ZERO, BigDecimal.ZERO, "test");
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceRateService.convert(invalidRate, BigDecimal.ONE));
    }

    @Test public void propagatesNetworkFailureWithoutPopulatingCache() throws Exception {
        FakeFetcher fetcher = new FakeFetcher();
        fetcher.failure = new IOException("offline");
        InvoiceRateService service = new InvoiceRateService(fetcher, () -> 0);
        assertThrows(IOException.class, () -> service.quote("SOL", "USD"));
        fetcher.failure = null;
        fetcher.respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}");
        assertEquals(new BigDecimal("200"), service.quote("SOL", "USD").rate);
        assertEquals(2, fetcher.count(InvoiceRateService.SOL_URL));
    }

    private static final class MutableClock implements InvoiceRateService.Clock {
        long now;

        @Override public long millis() {
            return now;
        }
    }

    private static final class FakeStore implements InvoiceRateService.Store {
        private final Map<String, InvoiceRateService.Quote> quotes = new HashMap<>();

        @Override public InvoiceRateService.Quote load(String asset, String currency) {
            return quotes.get(asset + "/" + currency);
        }

        @Override public void save(InvoiceRateService.Quote quote) {
            quotes.put(quote.asset + "/" + quote.currency, quote);
        }
    }

    private static final class FakeFetcher implements InvoiceRateService.Fetcher {
        private final Map<String, String> responses = new HashMap<>();
        private final Map<String, Integer> requests = new HashMap<>();
        IOException failure;

        FakeFetcher respond(String url, String response) {
            responses.put(url, response);
            return this;
        }

        int count(String url) {
            return requests.getOrDefault(url, 0);
        }

        @Override public String get(String url, int maximumBytes) throws IOException {
            requests.put(url, count(url) + 1);
            if (failure != null) throw failure;
            String response = responses.get(url);
            if (response == null) throw new IOException("Unexpected URL: " + url);
            return response;
        }
    }
}
