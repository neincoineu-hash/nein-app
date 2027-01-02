package eu.neincoin.app.billing.expense;

import java.util.Locale;

final class ExpenseMath {
    private ExpenseMath() {}

    static Double parseOptional(String value) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? null : parse(text);
    }

    static double parse(String value) {
        String text = value.trim().replace("\u00a0", "").replace(" ", "");
        if (text.isEmpty()) throw new NumberFormatException("Empty amount");
        int comma = text.lastIndexOf(',');
        int dot = text.lastIndexOf('.');
        if (comma >= 0 && dot >= 0) {
            if (comma > dot) text = text.replace(".", "").replace(',', '.');
            else text = text.replace(",", "");
        } else if (comma >= 0) {
            text = text.replace(',', '.');
        }
        double result = Double.parseDouble(text);
        if (!Double.isFinite(result)) throw new NumberFormatException("Invalid amount");
        return result;
    }

    static String money(double value) {
        return money(value, "EUR");
    }

    static String money(double value, String currency) {
        String code = eu.neincoin.app.FiatCurrencies.isSupported(currency) ? currency : "EUR";
        return String.format(Locale.getDefault(), "%.2f %s", value,
                "EUR".equals(code) ? "€" : code);
    }
}
