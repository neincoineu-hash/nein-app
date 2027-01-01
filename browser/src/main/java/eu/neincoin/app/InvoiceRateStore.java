package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.math.BigDecimal;

final class InvoiceRateStore implements InvoiceRateService.Store {
    static final String PREFERENCES = "nein-invoice-rates";
    private static final String KEY_PREFIX = "quote:";

    private final SharedPreferences preferences;

    InvoiceRateStore(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    @Override public InvoiceRateService.Quote load(String asset, String currency) {
        try {
            String saved = preferences.getString(key(asset, currency), "");
            if (saved.isEmpty()) return null;
            JSONObject value = new JSONObject(saved);
            if (!asset.equals(value.optString("asset")) || !currency.equals(value.optString("currency"))) {
                return null;
            }
            BigDecimal usdPrice = decimal(value, "usdPrice");
            BigDecimal fiatPerUsd = decimal(value, "fiatPerUsd");
            BigDecimal rate = decimal(value, "rate");
            BigDecimal liquidity = decimal(value, "liquidity");
            long timestamp = value.optLong("timestamp", -1L);
            if (usdPrice.signum() <= 0 || fiatPerUsd.signum() <= 0 || rate.signum() <= 0
                    || liquidity.signum() < 0 || timestamp < 0
                    || usdPrice.multiply(fiatPerUsd).compareTo(rate) != 0) return null;
            return new InvoiceRateService.Quote(asset, currency, usdPrice, fiatPerUsd, rate,
                    liquidity, value.optString("source", ""), timestamp, false);
        } catch (JSONException | RuntimeException error) {
            return null;
        }
    }

    @Override public void save(InvoiceRateService.Quote quote) {
        if (quote == null || quote.timestamp < 0) return;
        try {
            JSONObject value = new JSONObject()
                    .put("asset", quote.asset)
                    .put("currency", quote.currency)
                    .put("usdPrice", quote.usdPrice.toPlainString())
                    .put("fiatPerUsd", quote.fiatPerUsd.toPlainString())
                    .put("rate", quote.rate.toPlainString())
                    .put("liquidity", quote.liquidity.toPlainString())
                    .put("source", quote.source)
                    .put("timestamp", quote.timestamp);
            preferences.edit().putString(key(quote.asset, quote.currency), value.toString()).commit();
        } catch (JSONException | RuntimeException ignored) {
        }
    }

    void clear() {
        preferences.edit().clear().commit();
    }

    private static BigDecimal decimal(JSONObject value, String key) throws JSONException {
        return new BigDecimal(value.getString(key));
    }

    private static String key(String asset, String currency) {
        return KEY_PREFIX + asset + ":" + currency;
    }
}
