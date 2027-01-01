package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

final class DisplayCurrencyStore {
    private static final String PREFERENCES = "nein-display-currency";
    private static final String KEY = "currency";
    private static final String[] VALUES = FiatCurrencies.values();

    private DisplayCurrencyStore() {}

    static String get(Context context) {
        String saved = preferences(context).getString(KEY, "EUR");
        return isSupported(saved) ? saved : "EUR";
    }

    static void set(Context context, String currency) {
        if (!isSupported(currency)) throw new IllegalArgumentException("Unsupported display currency");
        preferences(context).edit().putString(KEY, currency).apply();
    }

    static String[] values() {
        return VALUES.clone();
    }

    private static boolean isSupported(String currency) {
        for (String value : VALUES) if (value.equals(currency)) return true;
        return false;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
