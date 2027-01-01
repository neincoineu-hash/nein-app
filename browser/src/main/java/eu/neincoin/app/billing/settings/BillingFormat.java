package eu.neincoin.app.billing.settings;

import android.content.Context;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

import eu.neincoin.app.billing.ui.BillingText;

public final class BillingFormat {
    public static final String[] CURRENCIES = eu.neincoin.app.FiatCurrencies.values();

    private BillingFormat() {}

    public static BigDecimal parseDecimal(String value, BigDecimal fallback) {
        if (value == null) return fallback;
        String normalized = value.trim().replace(" ", "").replace(" ", "")
                .replace(',', '.');
        if (normalized.isEmpty()) return fallback;
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException error) {
            return fallback;
        }
    }

    public static String plain(BigDecimal value) {
        return value.stripTrailingZeros().signum() == 0
                ? "0" : value.stripTrailingZeros().toPlainString();
    }

    public static String currency(SQLiteDatabase db) {
        try (Cursor cursor = db.query("settings", new String[]{"value"}, "key=?",
                new String[]{"cur"}, null, null, null)) {
            return cursor.moveToFirst() ? currencyCode(cursor.getString(0)) : "EUR";
        }
    }

    public static String currencyCode(String value) {
        if (value != null) {
            for (String code : CURRENCIES) if (code.equalsIgnoreCase(value.trim())) return code;
            switch (value.trim()) {
                case "€": return "EUR";
                case "$": return "USD";
                case "₽": return "RUB";
                case "zł": return "PLN";
                case "Kč": return "CZK";
                case "£": return "GBP";
                case "₴": return "UAH";
                case "₺": return "TRY";
                default: break;
            }
        }
        return "EUR";
    }

    public static String symbol(String code) {
        return eu.neincoin.app.FiatCurrencies.symbol(currencyCode(code));
    }

    public static String money(Context context, BigDecimal value, String currency) {
        NumberFormat format = NumberFormat.getNumberInstance(locale(context));
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(value == null ? BigDecimal.ZERO : value) + " " + symbol(currency);
    }

    public static String hours(Context context, BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(locale(context));
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(2);
        return format.format(value == null ? BigDecimal.ZERO : value);
    }

    public static String percent(Context context, BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(locale(context));
        format.setMinimumFractionDigits(1);
        format.setMaximumFractionDigits(1);
        return format.format(value == null ? BigDecimal.ZERO : value);
    }

    public static Locale locale(Context context) {
        switch (BillingText.language(context)) {
            case "sk": return new Locale("sk", "SK");
            case "de": return new Locale("de", "DE");
            case "pl": return new Locale("pl", "PL");
            case "ru": return new Locale("ru", "RU");
            default: return Locale.US;
        }
    }
}
