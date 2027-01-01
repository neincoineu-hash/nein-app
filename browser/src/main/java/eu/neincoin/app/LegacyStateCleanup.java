package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

final class LegacyStateCleanup {
    private static final String STATE = "nein-legacy-cleanup";
    private static final String VERSION = "version";
    private static final int CURRENT_VERSION = 1;
    private static final String[] CANCELLED_CLOUD_PREFERENCES = {
            "nein-google-drive-token",
            "nein-mobile-link",
            "nein-mobile-link-server"
    };

    private LegacyStateCleanup() {}

    static void run(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences state = app.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        if (state.getInt(VERSION, 0) >= CURRENT_VERSION) return;
        for (String name : CANCELLED_CLOUD_PREFERENCES) {
            if (!app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()) {
                return;
            }
        }
        state.edit().putInt(VERSION, CURRENT_VERSION).apply();
    }
}
