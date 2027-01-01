package eu.neincoin.app;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class WalletRatesInstrumentedTest {
    private WalletRatesInstrumentedTest() {}

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        verifyPersistentColdStart(context);
        verifyTwoSharedRequestsAndKnownBalances();
    }

    private static void verifyPersistentColdStart(Context context) throws Exception {
        SharedPreferences preferences = context.getSharedPreferences(
                InvoiceRateStore.PREFERENCES, Context.MODE_PRIVATE);
        Map<String, ?> backup = new HashMap<>(preferences.getAll());
        try {
            preferences.edit().clear().commit();
            FakeFetcher fetcher = new FakeFetcher()
                    .respond(InvoiceRateService.SOL_URL, "{\"solana\":{\"usd\":200}}")
                    .respond(InvoiceRateService.FIAT_URL + "EUR",
                            "{\"base\":\"USD\",\"rates\":{\"EUR\":0.8}}");
            InvoiceRateService online = new InvoiceRateService(fetcher, () -> 123_456L,
                    new InvoiceRateStore(context));
            InvoiceRateService.Quote saved = online.quoteWithFallback("SOL", "EUR");
            check(!saved.stale && saved.timestamp == 123_456L,
                    "Fresh wallet quote did not retain its fetch timestamp");

            fetcher.failure = new IOException("offline");
            InvoiceRateService coldStart = new InvoiceRateService(fetcher, () -> 999_999L,
                    new InvoiceRateStore(context));
            InvoiceRateService.Quote fallback = coldStart.quoteWithFallback("SOL", "EUR");
            check(fallback.stale && fallback.timestamp == saved.timestamp,
                    "Cold-start fallback did not preserve the original timestamp");
            check(saved.source.equals(fallback.source) && saved.rate.equals(fallback.rate),
                    "Cold-start fallback changed the source or rate");
            expectIOException(() -> coldStart.quoteWithFallback("SOL", "USD"),
                    "Fallback crossed currency pairs");
            expectIOException(() -> coldStart.quoteWithFallback("NEIN", "EUR"),
                    "Fallback crossed asset pairs");
            expectIOException(() -> coldStart.quote("SOL", "EUR"),
                    "Strict invoice quote silently used persistent fallback");
        } finally {
            SharedPreferences.Editor editor = preferences.edit().clear();
            for (Map.Entry<String, ?> entry : backup.entrySet()) {
                if (entry.getValue() instanceof String) {
                    editor.putString(entry.getKey(), (String) entry.getValue());
                }
            }
            editor.commit();
        }
    }

    private static void verifyTwoSharedRequestsAndKnownBalances() throws Exception {
        ArrayList<String> requests = new ArrayList<>();
        InvoiceRateService.Provider provider = (asset, currency) -> {
            requests.add(asset + "/" + currency);
            BigDecimal rate = "SOL".equals(asset) ? new BigDecimal("200") : new BigDecimal("0.5");
            return new InvoiceRateService.Quote(asset, currency, rate, BigDecimal.ONE,
                    rate, BigDecimal.ZERO, "Test " + asset, 777L, false);
        };
        WalletActivity.RateQuotes quotes = WalletActivity.sharedRateQuotes(provider, "USD");
        check(requests.size() == 2 && "SOL/USD".equals(requests.get(0))
                        && "NEIN/USD".equals(requests.get(1)),
                "Wallet cards did not share exactly one SOL and one NEIN quote request");

        String[] solBalances = {"2.5", "0", "", "not-a-number"};
        String[] neinBalances = {"3", "4", "", ""};
        for (int index = 0; index < solBalances.length; index++) {
            String sol = WalletActivity.formatFiatValue(solBalances[index], quotes.sol, Locale.US);
            String nein = WalletActivity.formatFiatValue(neinBalances[index], quotes.nein, Locale.US);
            if (index == 0) {
                check(sol != null && sol.contains("500") && sol.endsWith("USD"),
                        "SOL card fiat value is incorrect");
                check(nein != null && nein.contains("1.5") && nein.endsWith("USD"),
                        "NEIN card fiat value is incorrect");
            } else if (index == 1) {
                check(sol != null && sol.contains("0") && nein != null && nein.contains("2"),
                        "A known zero balance was treated as unknown");
            } else {
                check(sol == null && nein == null, "An unknown balance was converted as zero");
            }
        }
        check(requests.size() == 2, "Rendering additional cards requested more quotes");

        requests.clear();
        InvoiceRateService.Provider partialFailure = (asset, currency) -> {
            requests.add(asset);
            if ("SOL".equals(asset)) throw new IOException("SOL unavailable");
            return new InvoiceRateService.Quote(asset, currency, BigDecimal.ONE,
                    BigDecimal.ZERO, "Test NEIN");
        };
        WalletActivity.RateQuotes partial = WalletActivity.sharedRateQuotes(partialFailure, "USD");
        check(requests.size() == 2 && partial.sol == null && partial.nein != null,
                "One asset failure prevented the other shared quote request");
        check(WalletActivity.formatFiatValue("2", partial.sol, Locale.US) == null
                        && WalletActivity.formatFiatValue("2", partial.nein, Locale.US) != null,
                "Partial quote failure did not preserve the available card value");
    }

    private static void expectIOException(IoAction action, String message) throws Exception {
        try {
            action.run();
            throw new AssertionError(message);
        } catch (IOException expected) {
        }
    }

    private interface IoAction {
        void run() throws IOException;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class FakeFetcher implements InvoiceRateService.Fetcher {
        private final Map<String, String> responses = new HashMap<>();
        IOException failure;

        FakeFetcher respond(String url, String response) {
            responses.put(url, response);
            return this;
        }

        @Override public String get(String url, int maximumBytes) throws IOException {
            if (failure != null) throw failure;
            String response = responses.get(url);
            if (response == null) throw new IOException("Unexpected URL: " + url);
            return response;
        }
    }
}
