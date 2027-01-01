package eu.neincoin.app.billing.invoice;

import android.content.Context;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

import eu.neincoin.app.billing.ui.BillingText;

public final class InvoiceText {
    private InvoiceText() {}

    public static String t(Context context, String key) {
        return BillingText.t(context, key);
    }

    public static String f(Context context, String key, Object... arguments) {
        String value = t(context, key);
        for (int index = 0; index < arguments.length; index++) {
            value = value.replace("{" + index + "}", String.valueOf(arguments[index]));
        }
        return value;
    }

    public static String money(Context context, BigDecimal amount, String currency) {
        Locale locale;
        switch (BillingText.language(context)) {
            case "sk": locale = new Locale("sk", "SK"); break;
            case "de": locale = Locale.GERMANY; break;
            case "pl": locale = new Locale("pl", "PL"); break;
            case "ru": locale = new Locale("ru", "RU"); break;
            default: locale = Locale.US;
        }
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount) + " " + currency;
    }
}
