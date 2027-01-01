package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

final class LegacyStateCleanupInstrumentedTest {
    private static final String STATE = "nein-legacy-cleanup";
    private static final String[] OBSOLETE = {
            "nein-google-drive-token",
            "nein-mobile-link",
            "nein-mobile-link-server"
    };

    private LegacyStateCleanupInstrumentedTest() {}

    static void runAll(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences state = app.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        SharedPreferences unrelated = app.getSharedPreferences("legacy-cleanup-test-sentinel", Context.MODE_PRIVATE);
        int previousVersion = state.getInt("version", 0);
        String previousSentinel = unrelated.getString("keep", null);
        try {
            check(unrelated.edit().putString("keep", "value").commit(), "Cannot seed sentinel");
            for (String name : OBSOLETE) {
                check(app.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
                        .putString("secret", "remove").commit(), "Cannot seed obsolete state");
            }
            check(state.edit().clear().commit(), "Cannot reset cleanup state");
            LegacyStateCleanup.run(app);
            for (String name : OBSOLETE) {
                check(app.getSharedPreferences(name, Context.MODE_PRIVATE).getAll().isEmpty(),
                        "Obsolete state was not removed: " + name);
            }
            check(state.getInt("version", 0) == 1, "Cleanup version was not recorded");
            check("value".equals(unrelated.getString("keep", "")), "Unrelated state changed");
            LegacyStateCleanup.run(app);
            check("value".equals(unrelated.getString("keep", "")), "Second cleanup changed state");
        } finally {
            if (previousVersion == 0) state.edit().clear().apply();
            else state.edit().putInt("version", previousVersion).apply();
            if (previousSentinel == null) unrelated.edit().remove("keep").apply();
            else unrelated.edit().putString("keep", previousSentinel).apply();
            for (String name : OBSOLETE) app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
