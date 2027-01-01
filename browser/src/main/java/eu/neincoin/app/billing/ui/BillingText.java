package eu.neincoin.app.billing.ui;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public final class BillingText {
    private static final String[] LANGUAGES = {"sk", "en", "de", "pl", "ru", "cs"};
    private static final Map<String, Map<String, String>> TEXT = new HashMap<>();
    private static boolean loaded;

    private BillingText() {}

    public static synchronized void register(JSONObject values) {
        for (String language : LANGUAGES) {
            JSONObject translations = values.optJSONObject(language);
            if (translations == null) continue;
            Map<String, String> target = TEXT.computeIfAbsent(language, key -> new HashMap<>());
            Iterator<String> keys = translations.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                target.put(key, translations.optString(key));
            }
        }
    }

    public static String t(Context context, String key) {
        load(context);
        String language = language(context);
        String value = TEXT.getOrDefault(language, java.util.Collections.emptyMap()).get(key);
        if (value == null || value.isEmpty()) value = TEXT.getOrDefault("en", java.util.Collections.emptyMap()).get(key);
        return value == null || value.isEmpty() ? key : value;
    }

    public static String language(Context context) {
        String app = context.getSharedPreferences("nein-language", Context.MODE_PRIVATE).getString("language", "");
        if (index(app) >= 0) return app;
        String system = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return index(system) >= 0 ? system : "en";
    }

    private static int index(String language) {
        for (int i = 0; i < LANGUAGES.length; i++) if (LANGUAGES[i].equals(language)) return i;
        return -1;
    }

    private static synchronized void load(Context context) {
        if (loaded) return;
        loaded = true;
        try {
            String[] files = context.getAssets().list("billing");
            if (files == null) return;
            for (String file : files) {
                if (!file.endsWith(".json")) continue;
                try (InputStream input = context.getAssets().open("billing/" + file);
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                    register(new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8)));
                }
            }
        } catch (Exception error) {
            throw new IllegalStateException("Cannot load billing translations", error);
        }
    }
}
