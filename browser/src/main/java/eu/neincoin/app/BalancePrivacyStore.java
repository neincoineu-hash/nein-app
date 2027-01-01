package eu.neincoin.app;

import android.content.Context;

final class BalancePrivacyStore {
    static final String PREFERENCES = "nein-balance-privacy";
    static final String KEY_BALANCES_HIDDEN = "balances-hidden";

    private BalancePrivacyStore() {}

    static boolean isHidden(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(KEY_BALANCES_HIDDEN, false);
    }

    static void setHidden(Context context, boolean hidden) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_BALANCES_HIDDEN, hidden).apply();
    }

    static boolean toggle(Context context) {
        boolean hidden = !isHidden(context);
        setHidden(context, hidden);
        return hidden;
    }
}
