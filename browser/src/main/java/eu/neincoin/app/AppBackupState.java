package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AppBackupState {
    static final String FORMAT = "nein-app-state";
    static final int VERSION = 1;

    private static final String DISPLAY = "nein-display-currency";
    private static final String BILLING = "nein-billing";
    private static final String HISTORY = "nein-nft-local-history";
    private static final String COMIC = "comic-reading";
    private static final String PRIVACY = "nein-balance-privacy";
    private static final String FIRST_SEEN = "first-seen:";
    private static final String[] PREFERENCE_NAMES = {DISPLAY, BILLING, HISTORY, COMIC, PRIVACY};
    private static final int MAX_HISTORY = 8192;
    private static final int MAX_KEY_CHARS = 320;
    private static final int MAX_PATH_CHARS = 4096;

    private AppBackupState() {}

    static JSONObject createSnapshot(Context context) throws IOException {
        try {
            JSONObject preferences = new JSONObject();
            for (String name : PREFERENCE_NAMES) preferences.put(name, exportPreferences(context, name));
            JSONObject root = new JSONObject();
            root.put("format", FORMAT);
            root.put("version", VERSION);
            root.put("preferences", preferences);
            return root;
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Cannot create app-state snapshot", error);
        }
    }

    static JSONObject parseSnapshot(String json) throws IOException {
        try {
            JSONObject root = new JSONObject(json);
            exactFields(root, "format", "version", "preferences");
            if (!FORMAT.equals(root.getString("format"))) throw invalid("Unknown app-state format");
            if (!(root.get("version") instanceof Integer) || root.getInt("version") != VERSION) {
                throw invalid("Unsupported app-state version");
            }
            JSONObject preferences = requiredObject(root, "preferences");
            exactFields(preferences, PREFERENCE_NAMES);
            for (String name : PREFERENCE_NAMES) validatePreferences(name, requiredObject(preferences, name));
            return root;
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Malformed app-state snapshot", error);
        } catch (IOException error) {
            throw error;
        }
    }

    static void applySnapshot(Context context, JSONObject root) throws IOException {
        try {
            JSONObject incoming = root.getJSONObject("preferences");
            for (String name : PREFERENCE_NAMES) {
                SharedPreferences preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE);
                SharedPreferences.Editor editor = preferences.edit();
                for (String key : logicalKeys(preferences, name)) editor.remove(key);
                JSONObject values = incoming.getJSONObject(name);
                Iterator<String> keys = values.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    put(editor, key, values.get(key));
                }
                if (!editor.commit()) throw new IOException("Cannot save restored app state");
            }
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Cannot apply app-state snapshot", error);
        }
    }

    static void writeRollback(Context context, File destination) throws IOException {
        try {
            JSONObject root = new JSONObject();
            JSONObject preferences = new JSONObject();
            for (String name : rollbackPreferenceNames()) {
                JSONObject values = new JSONObject();
                SharedPreferences stored = preferences(context, name);
                for (String key : logicalKeys(stored, name)) {
                    Map<String, ?> all = stored.getAll();
                    if (all.containsKey(key)) values.put(key, encodeValue(all.get(key)));
                }
                preferences.put(name, values);
            }
            root.put("preferences", preferences);
            write(destination, root.toString());
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Cannot capture restore rollback preferences", error);
        }
    }

    static void restoreRollback(Context context, File source) throws IOException {
        try {
            String json = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
            JSONObject preferences = new JSONObject(json).getJSONObject("preferences");
            IOException failure = null;
            for (String name : rollbackPreferenceNames()) {
                SharedPreferences stored = preferences(context, name);
                SharedPreferences.Editor editor = stored.edit();
                for (String key : logicalKeys(stored, name)) editor.remove(key);
                JSONObject values = preferences.getJSONObject(name);
                Iterator<String> keys = values.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    put(editor, key, decodeValue(values.getJSONObject(key)));
                }
                if (!editor.commit() && failure == null) {
                    failure = new IOException("Cannot roll back preferences " + name);
                }
            }
            if (failure != null) throw failure;
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Cannot read restore rollback preferences", error);
        }
    }

    private static JSONObject exportPreferences(Context context, String name) throws IOException, JSONException {
        JSONObject result = new JSONObject();
        SharedPreferences preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE);
        Map<String, ?> stored = preferences.getAll();
        for (String key : logicalKeys(preferences, name)) {
            if (!stored.containsKey(key)) continue;
            Object value = stored.get(key);
            validateValue(name, key, value);
            result.put(key, value);
        }
        return result;
    }

    private static void validatePreferences(String name, JSONObject values) throws IOException, JSONException {
        Iterator<String> keys = values.keys();
        int count = 0;
        while (keys.hasNext()) {
            String key = keys.next();
            if (!isLogicalKey(name, key)) throw invalid("Unexpected app-state preference key");
            if (HISTORY.equals(name) && values.get(key) instanceof Integer) {
                values.put(key, ((Integer) values.get(key)).longValue());
            }
            validateValue(name, key, values.get(key));
            if (++count > MAX_HISTORY) throw invalid("Too many app-state values");
        }
    }

    private static void validateValue(String name, String key, Object value) throws IOException {
        if (DISPLAY.equals(name)) {
            if (!"currency".equals(key) || !(value instanceof String)
                    || !FiatCurrencies.isSupported((String) value)) {
                throw invalid("Invalid display currency");
            }
        } else if (BILLING.equals(name)) {
            if (!"language".equals(key) || !(value instanceof String)
                    || !Arrays.asList("", "sk", "en", "de", "pl", "ru", "cs").contains(value)) {
                throw invalid("Invalid billing language");
            }
        } else if (HISTORY.equals(name)) {
            if (!key.startsWith(FIRST_SEEN) || key.length() <= FIRST_SEEN.length()
                    || key.length() > MAX_KEY_CHARS || !(value instanceof Long) || (Long) value < 0) {
                throw invalid("Invalid NFT local history");
            }
        } else if (COMIC.equals(name)) {
            if ("path".equals(key)) {
                if (!(value instanceof String) || ((String) value).length() > MAX_PATH_CHARS
                        || ((String) value).indexOf('\0') >= 0) throw invalid("Invalid comic path");
            } else if (Arrays.asList("panel", "offset", "panelHeight").contains(key)) {
                if (!(value instanceof Integer) || (Integer) value < 0) throw invalid("Invalid comic position");
            } else throw invalid("Unexpected comic preference");
        } else if (PRIVACY.equals(name)) {
            if (!"balances-hidden".equals(key) || !(value instanceof Boolean)) {
                throw invalid("Invalid balance privacy setting");
            }
        }
    }

    private static List<String> logicalKeys(SharedPreferences preferences, String name) {
        ArrayList<String> keys = new ArrayList<>();
        if (DISPLAY.equals(name)) keys.add("currency");
        else if (BILLING.equals(name)) keys.add("language");
        else if (COMIC.equals(name)) keys.addAll(Arrays.asList("path", "panel", "offset", "panelHeight"));
        else if (PRIVACY.equals(name)) keys.add("balances-hidden");
        else if (HISTORY.equals(name)) {
            for (String key : preferences.getAll().keySet()) if (key.startsWith(FIRST_SEEN)) keys.add(key);
        } else if (SecureWalletPreferences.PREFS.equals(name)) {
            keys.addAll(Arrays.asList("pump-address", "extra-addresses"));
            for (String key : preferences.getAll().keySet()) if (key.startsWith("wallet-name-")) keys.add(key);
        } else if ("nein-theme".equals(name)) keys.add("theme");
        else if ("nein-language".equals(name)) keys.add("language");
        else if ("nein-network".equals(name)) keys.add("wifi-only");
        else if ("nein-nft-preferences".equals(name)) {
            keys.addAll(Arrays.asList("favorite-ids", "hidden-ids", "favorite-collections"));
        } else if ("nein-collection-watch".equals(name)) keys.add("watched-symbols");
        return keys;
    }

    private static boolean isLogicalKey(String name, String key) {
        if (HISTORY.equals(name)) return key.startsWith(FIRST_SEEN);
        if (DISPLAY.equals(name)) return "currency".equals(key);
        if (BILLING.equals(name)) return "language".equals(key);
        if (COMIC.equals(name)) return Arrays.asList("path", "panel", "offset", "panelHeight").contains(key);
        return PRIVACY.equals(name) && "balances-hidden".equals(key);
    }

    private static String[] rollbackPreferenceNames() {
        return new String[]{SecureWalletPreferences.PREFS, "nein-theme", "nein-language", "nein-network",
                "nein-nft-preferences", "nein-collection-watch", DISPLAY, BILLING, HISTORY, COMIC, PRIVACY};
    }

    private static SharedPreferences preferences(Context context, String name) {
        return SecureWalletPreferences.PREFS.equals(name)
                ? WalletBalances.preferences(context)
                : context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private static JSONObject encodeValue(Object value) throws JSONException, IOException {
        JSONObject encoded = new JSONObject();
        if (value instanceof String) encoded.put("type", "string").put("value", value);
        else if (value instanceof Integer) encoded.put("type", "int").put("value", value);
        else if (value instanceof Long) encoded.put("type", "long").put("value", value);
        else if (value instanceof Float) {
            if (!Float.isFinite((Float) value)) throw invalid("Non-finite preference value");
            encoded.put("type", "float").put("value", value.toString());
        } else if (value instanceof Boolean) encoded.put("type", "boolean").put("value", value);
        else if (value instanceof Set) {
            JSONArray items = new JSONArray();
            for (Object item : (Set<?>) value) {
                if (!(item instanceof String)) throw invalid("Invalid preference set");
                items.put(item);
            }
            encoded.put("type", "set").put("value", items);
        } else throw invalid("Unsupported preference value");
        return encoded;
    }

    private static Object decodeValue(JSONObject encoded) throws JSONException, IOException {
        String type = encoded.getString("type");
        Object value = encoded.get("value");
        switch (type) {
            case "string": return encoded.getString("value");
            case "int": return encoded.getInt("value");
            case "long": return encoded.getLong("value");
            case "float": return Float.parseFloat(encoded.getString("value"));
            case "boolean": return encoded.getBoolean("value");
            case "set":
                if (!(value instanceof JSONArray)) throw invalid("Invalid rollback set");
                Set<String> result = new HashSet<>();
                JSONArray array = (JSONArray) value;
                for (int index = 0; index < array.length(); index++) result.add(array.getString(index));
                return result;
            default: throw invalid("Unknown rollback preference type");
        }
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) throws IOException {
        if (value instanceof String) editor.putString(key, (String) value);
        else if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Long) editor.putLong(key, (Long) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        else throw invalid("Unsupported restored preference value");
    }

    private static JSONObject requiredObject(JSONObject object, String key) throws JSONException, IOException {
        Object value = object.get(key);
        if (!(value instanceof JSONObject)) throw invalid("Invalid app-state object");
        return (JSONObject) value;
    }

    private static void exactFields(JSONObject object, String... expected) throws IOException {
        Set<String> wanted = new HashSet<>(Arrays.asList(expected));
        Set<String> actual = new HashSet<>();
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) actual.add(keys.next());
        if (!wanted.equals(actual)) throw invalid("Unexpected app-state schema");
    }

    private static void write(File file, String value) throws IOException {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create rollback folder");
        try (FileOutputStream output = new FileOutputStream(file, false)) {
            output.write(value.getBytes(StandardCharsets.UTF_8));
            output.flush();
            output.getFD().sync();
        }
    }

    private static IOException invalid(String message) {
        return new IOException(message);
    }
}
