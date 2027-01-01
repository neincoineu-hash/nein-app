package eu.neincoin.app;

public final class FiatCurrencies {
    private static final String[] VALUES = {
            "EUR", "USD", "RUB", "PLN", "CZK", "GBP", "UAH", "TRY", "CHF", "JPY", "CNY",
            "HUF", "RON", "BGN", "SEK", "NOK", "DKK", "CAD", "AUD", "NZD", "BRL", "HKD",
            "IDR", "ILS", "INR", "ISK", "KRW", "MXN", "MYR", "PHP", "SGD", "THB", "ZAR"
    };

    private FiatCurrencies() {}

    public static String[] values() {
        return VALUES.clone();
    }

    public static boolean isSupported(String currency) {
        for (String value : VALUES) if (value.equals(currency)) return true;
        return false;
    }

    public static String symbol(String currency) {
        switch (currency) {
            case "EUR": return "€";
            case "USD": return "$";
            case "RUB": return "₽";
            case "PLN": return "zł";
            case "CZK": return "Kč";
            case "GBP": return "£";
            case "UAH": return "₴";
            case "TRY": return "₺";
            case "JPY":
            case "CNY": return "¥";
            case "HUF": return "Ft";
            case "RON": return "lei";
            case "SEK":
            case "NOK":
            case "DKK":
            case "ISK": return "kr";
            case "KRW": return "₩";
            case "PHP": return "₱";
            case "THB": return "฿";
            default: return currency;
        }
    }

    public static String label(String currency) {
        String symbol = symbol(currency);
        return currency.equals(symbol) ? currency : currency + " (" + symbol + ")";
    }
}
