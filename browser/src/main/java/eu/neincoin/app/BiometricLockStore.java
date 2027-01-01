package eu.neincoin.app;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;

public final class BiometricLockStore {
    static final int NONE = -1;
    static final int APP = 0;
    public static final int BILLING = 1;
    static final int PDF = 2;
    static final int WALLET = 3;

    private static final String PREFS = "nein-biometric-lock";
    private static final String KEY_PREFIX = "scope-";
    private static final boolean[] UNLOCKED = new boolean[4];

    private BiometricLockStore() {}

    static boolean isEnabled(Context context, int scope) {
        checkScope(scope);
        return preferences(context).getBoolean(KEY_PREFIX + scope, false);
    }

    static void setEnabled(Context context, int scope, boolean enabled) {
        checkScope(scope);
        preferences(context).edit().putBoolean(KEY_PREFIX + scope, enabled).apply();
    }

    static boolean isUnlocked(int scope) {
        checkScope(scope);
        return UNLOCKED[scope];
    }

    static void unlock(int scope) {
        checkScope(scope);
        UNLOCKED[scope] = true;
    }

    static void lockAll() {
        Arrays.fill(UNLOCKED, false);
    }

    static boolean canAuthenticate(Context context) {
        KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return manager != null && manager.isDeviceSecure();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void checkScope(int scope) {
        if (scope < APP || scope > WALLET) throw new IllegalArgumentException("Unknown lock scope");
    }
}
