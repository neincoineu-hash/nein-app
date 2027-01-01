package eu.neincoin.app.billing.invoice;

import android.content.Context;
import android.graphics.Color;

import eu.neincoin.app.ThemeStore;

public final class PaymentStatusStyle {
    private PaymentStatusStyle() {}

    public static int color(Context context, PaymentStatus status) {
        switch (status.colorRole()) {
            case SUCCESS: return Color.rgb(0, 125, 75);
            case WARNING: return Color.rgb(190, 100, 0);
            case ERROR: return Color.rgb(218, 74, 74);
            case ACCENT: return ThemeStore.accent(context);
            default: return ThemeStore.muted(context);
        }
    }
}
