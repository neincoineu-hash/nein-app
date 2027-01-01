package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import eu.neincoin.app.billing.backup.BackupCipher;

public final class WalletSettingsBackup {
    static final int MAX_PLAINTEXT_BYTES = 512 * 1024;
    static final long MAX_BACKUP_BYTES = MAX_PLAINTEXT_BYTES + 64L;

    private static final String FORMAT = "nein-settings";
    private static final int VERSION = 1;
    private static final int MIN_PASSWORD_CHARS = 12;
    private static final int MAX_PASSWORD_CHARS = 256;
    private static final int MAX_ADDRESSES = 64;
    private static final int MAX_NAMES = 64;
    private static final int MAX_NAME_CHARS = 40;
    private static final int MAX_NFT_IDS = 2048;
    private static final int MAX_COLLECTIONS = 1024;
    private static final int MAX_ID_CHARS = 256;
    private static final int MAX_COLLECTION_CHARS = 128;
    private static final int MAX_JSON_DEPTH = 16;

    private static final String PHANTOM_ADDRESS = "address";
    private static final String PUMP_ADDRESS = "pump-address";
    private static final String EXTRA_ADDRESSES = "extra-addresses";
    private static final String NAME_PREFIX = "wallet-name-";
    private static final String THEME_PREFERENCES = "nein-theme";
    private static final String THEME = "theme";
    private static final String LANGUAGE_PREFERENCES = "nein-language";
    private static final String LANGUAGE = "language";
    private static final String NETWORK_PREFERENCES = "nein-network";
    private static final String WIFI_ONLY = "wifi-only";
    private static final String NFT_PREFERENCES = "nein-nft-preferences";
    private static final String FAVORITE_IDS = "favorite-ids";
    private static final String HIDDEN_IDS = "hidden-ids";
    private static final String FAVORITE_COLLECTIONS = "favorite-collections";
    private static final String WATCH_PREFERENCES = "nein-collection-watch";
    private static final String WATCHED_SYMBOLS = "watched-symbols";

    private WalletSettingsBackup() {}

    public static synchronized File exportBackup(Context context, char[] password) throws IOException {
        validateNewPassword(password);
        Context app = context.getApplicationContext();
        File staging = new File(app.getNoBackupFilesDir(), "settings-export-" + UUID.randomUUID());
        File plaintext = new File(staging, "settings.json");
        File outputDirectory = new File(app.getCacheDir(), "settings-backup");
        File temporary = new File(outputDirectory, UUID.randomUUID() + ".tmp");
        File output = new File(outputDirectory, "nein_settings_"
                + new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date())
                + "-" + UUID.randomUUID().toString().substring(0, 8) + ".neinbackup");
        try {
            if (!staging.isDirectory() && !staging.mkdirs()) throw new IOException("Cannot create backup staging");
            if (!outputDirectory.isDirectory() && !outputDirectory.mkdirs()) {
                throw new IOException("Cannot create backup storage");
            }
            byte[] json;
            try {
                json = createSnapshot(app).toString().getBytes(StandardCharsets.UTF_8);
            } catch (JSONException error) {
                throw new IOException("Cannot create settings snapshot", error);
            } catch (RuntimeException error) {
                throw new IOException("Cannot read settings", error);
            }
            if (json.length > MAX_PLAINTEXT_BYTES) throw new IOException("Settings snapshot is too large");
            write(plaintext, json);
            BackupCipher.encrypt(plaintext, temporary, password);
            Files.move(temporary.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE);
            return output;
        } finally {
            deleteQuietly(staging);
            temporary.delete();
        }
    }

    public static synchronized void validateBackup(Context context, Uri source, char[] password) throws IOException {
        if (source == null) throw new IOException("Missing settings backup");
        Context app = context.getApplicationContext();
        File staging = new File(app.getNoBackupFilesDir(), "settings-validation-" + UUID.randomUUID());
        File encrypted = new File(staging, "backup.neinbackup");
        File plaintext = new File(staging, "settings.json");
        try {
            if (!staging.isDirectory() && !staging.mkdirs()) {
                throw new IOException("Cannot create validation staging");
            }
            copyUri(app, source, encrypted);
            try (InputStream input = new FileInputStream(encrypted)) {
                if (!BackupCipher.isEncrypted(input)) throw new IOException("Settings backup is not encrypted");
            }
            if (password == null) throw new IOException("Backup password is required");
            BackupCipher.decrypt(encrypted, plaintext, password);
            if (!plaintext.isFile() || plaintext.length() == 0 || plaintext.length() > MAX_PLAINTEXT_BYTES) {
                throw new IOException("Invalid settings snapshot size");
            }
            parseSnapshot(readUtf8(plaintext));
        } finally {
            deleteQuietly(staging);
        }
    }

    public static synchronized void importBackup(Context context, Uri source, char[] password) throws IOException {
        if (source == null) throw new IOException("Missing settings backup");
        Context app = context.getApplicationContext();
        File staging = new File(app.getNoBackupFilesDir(), "settings-restore-" + UUID.randomUUID());
        File encrypted = new File(staging, "backup.neinbackup");
        File plaintext = new File(staging, "settings.json");
        try {
            if (!staging.isDirectory() && !staging.mkdirs()) throw new IOException("Cannot create restore staging");
            copyUri(app, source, encrypted);
            try (InputStream input = new FileInputStream(encrypted)) {
                if (!BackupCipher.isEncrypted(input)) throw new IOException("Settings backup is not encrypted");
            }
            if (password == null) throw new IOException("Backup password is required");
            BackupCipher.decrypt(encrypted, plaintext, password);
            if (!plaintext.isFile() || plaintext.length() == 0 || plaintext.length() > MAX_PLAINTEXT_BYTES) {
                throw new IOException("Invalid settings snapshot size");
            }
            Snapshot snapshot = parseSnapshot(readUtf8(plaintext));
            applySnapshot(app, snapshot);
        } finally {
            deleteQuietly(staging);
        }
    }

    static JSONObject createSnapshot(Context context) throws IOException, JSONException {
        SharedPreferences wallet = WalletBalances.preferences(context);
        Map<String, ?> storedWallet = wallet.getAll();
        String pump = validStoredAddress(storedWallet.get(PUMP_ADDRESS));
        LinkedHashSet<String> extras = new LinkedHashSet<>();
        for (String address : WalletBalances.extraAddresses(wallet)) {
            if (!address.equals(pump)) extras.add(address);
        }
        String phantom = validStoredAddress(storedWallet.get(PHANTOM_ADDRESS));
        if (phantom != null && !phantom.equals(pump)) extras.add(phantom);
        if (extras.size() > MAX_ADDRESSES) throw new IOException("Too many wallet addresses");

        TreeMap<String, String> names = new TreeMap<>();
        for (Map.Entry<String, ?> entry : storedWallet.entrySet()) {
            if (!entry.getKey().startsWith(NAME_PREFIX) || !(entry.getValue() instanceof String)) continue;
            String address = entry.getKey().substring(NAME_PREFIX.length());
            String name = ((String) entry.getValue()).trim();
            if (!Base58.isSolanaAddress(address) || name.isEmpty()) continue;
            if (name.length() > MAX_NAME_CHARS) throw new IOException("Wallet name is too long");
            names.put(address, name);
            if (names.size() > MAX_NAMES) throw new IOException("Too many wallet names");
        }

        JSONObject walletJson = new JSONObject();
        walletJson.put("pumpAddress", pump == null ? "" : pump);
        walletJson.put("extraAddresses", stringArray(extras));
        JSONObject namesJson = new JSONObject();
        for (Map.Entry<String, String> entry : names.entrySet()) {
            namesJson.put(entry.getKey(), entry.getValue());
        }
        walletJson.put("names", namesJson);

        JSONObject appearance = new JSONObject();
        appearance.put("theme", ThemeStore.get(context));
        appearance.put("language", LanguageStore.get(context));
        JSONObject network = new JSONObject();
        network.put("wifiOnly", NetworkRules.isWifiOnly(context));

        SharedPreferences nft = context.getSharedPreferences(NFT_PREFERENCES, Context.MODE_PRIVATE);
        SharedPreferences watch = context.getSharedPreferences(WATCH_PREFERENCES, Context.MODE_PRIVATE);
        JSONObject nftJson = new JSONObject();
        nftJson.put("favoriteIds", stringArray(exportSet(nft, FAVORITE_IDS, MAX_NFT_IDS, MAX_ID_CHARS, false)));
        nftJson.put("hiddenIds", stringArray(exportSet(nft, HIDDEN_IDS, MAX_NFT_IDS, MAX_ID_CHARS, false)));
        nftJson.put("favoriteCollections", stringArray(exportSet(
                nft, FAVORITE_COLLECTIONS, MAX_COLLECTIONS, MAX_COLLECTION_CHARS, true)));
        nftJson.put("watchedSymbols", stringArray(exportSet(
                watch, WATCHED_SYMBOLS, MAX_COLLECTIONS, MAX_COLLECTION_CHARS, true)));

        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("version", VERSION);
        root.put("wallet", walletJson);
        root.put("appearance", appearance);
        root.put("network", network);
        root.put("nfts", nftJson);
        return root;
    }

    private static Set<String> exportSet(SharedPreferences preferences, String key, int maximumCount,
                                         int maximumLength, boolean normalize) throws IOException {
        Object stored = preferences.getAll().get(key);
        if (stored == null) return new LinkedHashSet<>();
        if (!(stored instanceof Set)) throw new IOException("Invalid stored settings collection");
        TreeSet<String> values = new TreeSet<>();
        for (Object item : (Set<?>) stored) {
            if (!(item instanceof String)) throw new IOException("Invalid stored settings value");
            String value = (String) item;
            if (normalize) value = normalizeCollection(value);
            if (value.isEmpty()) continue;
            if (value.length() > maximumLength) throw new IOException("Stored settings value is too long");
            values.add(value);
            if (values.size() > maximumCount) throw new IOException("Too many stored settings values");
        }
        return new LinkedHashSet<>(values);
    }

    private static String validStoredAddress(Object value) {
        if (!(value instanceof String)) return null;
        String address = ((String) value).trim();
        return Base58.isSolanaAddress(address) ? address : null;
    }

    static Snapshot parseSnapshot(String json) throws IOException {
        checkJsonDepth(json);
        try {
            JSONObject root = new JSONObject(json);
            exactFields(root, "format", "version", "wallet", "appearance", "network", "nfts");
            if (!FORMAT.equals(requiredString(root, "format"))) throw invalid("Unknown settings format");
            Object version = root.get("version");
            if (!(version instanceof Integer) || (Integer) version != VERSION) {
                throw invalid("Unsupported settings version");
            }

            JSONObject wallet = requiredObject(root, "wallet");
            exactFields(wallet, "pumpAddress", "extraAddresses", "names");
            String pump = requiredString(wallet, "pumpAddress");
            if (!pump.isEmpty() && !Base58.isSolanaAddress(pump)) throw invalid("Invalid pump address");
            ArrayList<String> extras = parseAddresses(requiredArray(wallet, "extraAddresses"));
            if (!pump.isEmpty() && extras.contains(pump)) throw invalid("Duplicate wallet address");

            Snapshot snapshot = new Snapshot();
            snapshot.pumpAddress = pump;
            snapshot.extraAddresses = extras;
            snapshot.names = parseNames(requiredObject(wallet, "names"));

            JSONObject appearance = requiredObject(root, "appearance");
            exactFields(appearance, "theme", "language");
            Object theme = appearance.get("theme");
            if (!(theme instanceof Integer)) throw invalid("Invalid theme");
            snapshot.theme = (Integer) theme;
            if (snapshot.theme != ThemeStore.DARK && snapshot.theme != ThemeStore.LIGHT
                    && snapshot.theme != ThemeStore.NEIN) throw invalid("Unknown theme");
            snapshot.language = requiredString(appearance, "language");
            if (LanguageStore.index(snapshot.language) < 0) throw invalid("Unknown language");

            JSONObject network = requiredObject(root, "network");
            exactFields(network, "wifiOnly");
            Object wifiOnly = network.get("wifiOnly");
            if (!(wifiOnly instanceof Boolean)) throw invalid("Invalid Wi-Fi setting");
            snapshot.wifiOnly = (Boolean) wifiOnly;

            JSONObject nft = requiredObject(root, "nfts");
            exactFields(nft, "favoriteIds", "hiddenIds", "favoriteCollections", "watchedSymbols");
            snapshot.favoriteIds = parseSet(requiredArray(nft, "favoriteIds"),
                    MAX_NFT_IDS, MAX_ID_CHARS, false);
            snapshot.hiddenIds = parseSet(requiredArray(nft, "hiddenIds"),
                    MAX_NFT_IDS, MAX_ID_CHARS, false);
            snapshot.favoriteCollections = parseSet(requiredArray(nft, "favoriteCollections"),
                    MAX_COLLECTIONS, MAX_COLLECTION_CHARS, true);
            snapshot.watchedSymbols = parseSet(requiredArray(nft, "watchedSymbols"),
                    MAX_COLLECTIONS, MAX_COLLECTION_CHARS, true);
            return snapshot;
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Malformed settings snapshot", error);
        }
    }

    private static ArrayList<String> parseAddresses(JSONArray array) throws IOException, JSONException {
        if (array.length() > MAX_ADDRESSES) throw invalid("Too many wallet addresses");
        ArrayList<String> addresses = new ArrayList<>();
        for (int index = 0; index < array.length(); index++) {
            Object value = array.get(index);
            if (!(value instanceof String) || !Base58.isSolanaAddress((String) value)) {
                throw invalid("Invalid watch-only address");
            }
            if (addresses.contains(value)) throw invalid("Duplicate watch-only address");
            addresses.add((String) value);
        }
        return addresses;
    }

    private static Map<String, String> parseNames(JSONObject object) throws IOException, JSONException {
        if (object.length() > MAX_NAMES) throw invalid("Too many wallet names");
        Map<String, String> names = new LinkedHashMap<>();
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) {
            String address = keys.next();
            if (!Base58.isSolanaAddress(address)) throw invalid("Invalid named wallet address");
            Object value = object.get(address);
            if (!(value instanceof String)) throw invalid("Invalid wallet name");
            String name = (String) value;
            if (name.isEmpty() || name.length() > MAX_NAME_CHARS || !name.equals(name.trim())) {
                throw invalid("Invalid wallet name");
            }
            names.put(address, name);
        }
        return names;
    }

    private static Set<String> parseSet(JSONArray array, int maximumCount, int maximumLength,
                                        boolean normalize) throws IOException, JSONException {
        if (array.length() > maximumCount) throw invalid("Too many settings values");
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (int index = 0; index < array.length(); index++) {
            Object item = array.get(index);
            if (!(item instanceof String)) throw invalid("Invalid settings value");
            String value = (String) item;
            String normalized = normalize ? normalizeCollection(value) : value;
            if (normalized.isEmpty() || normalized.length() > maximumLength
                    || !value.equals(value.trim()) || !normalized.equals(value)) {
                throw invalid("Invalid settings value");
            }
            if (!values.add(value)) throw invalid("Duplicate settings value");
        }
        return values;
    }

    static void applySnapshot(Context context, Snapshot snapshot) throws IOException {
        SharedPreferences wallet = WalletBalances.preferences(context);
        Map<String, Object> walletValues = new HashMap<>();
        if (snapshot.pumpAddress.isEmpty()) walletValues.put(PUMP_ADDRESS, null);
        else walletValues.put(PUMP_ADDRESS, snapshot.pumpAddress);
        walletValues.put(EXTRA_ADDRESSES, new JSONArray(snapshot.extraAddresses).toString());
        Set<String> currentNameKeys = new HashSet<>();
        for (String key : wallet.getAll().keySet()) {
            if (key.startsWith(NAME_PREFIX)) {
                currentNameKeys.add(key);
                walletValues.put(key, null);
            }
        }
        for (Map.Entry<String, String> entry : snapshot.names.entrySet()) {
            walletValues.put(NAME_PREFIX + entry.getKey(), entry.getValue());
        }

        Map<String, Object> themeValues = new HashMap<>();
        themeValues.put(THEME, snapshot.theme);
        Map<String, Object> languageValues = new HashMap<>();
        languageValues.put(LANGUAGE, snapshot.language);
        Map<String, Object> networkValues = new HashMap<>();
        networkValues.put(WIFI_ONLY, snapshot.wifiOnly);
        Map<String, Object> nftValues = new HashMap<>();
        nftValues.put(FAVORITE_IDS, new HashSet<>(snapshot.favoriteIds));
        nftValues.put(HIDDEN_IDS, new HashSet<>(snapshot.hiddenIds));
        nftValues.put(FAVORITE_COLLECTIONS, new HashSet<>(snapshot.favoriteCollections));
        Map<String, Object> watchValues = new HashMap<>();
        watchValues.put(WATCHED_SYMBOLS, new HashSet<>(snapshot.watchedSymbols));

        List<PreferenceState> states = Arrays.asList(
                new PreferenceState(wallet, walletValues, currentNameKeys),
                new PreferenceState(context.getSharedPreferences(THEME_PREFERENCES, Context.MODE_PRIVATE),
                        themeValues, null),
                new PreferenceState(context.getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE),
                        languageValues, null),
                new PreferenceState(context.getSharedPreferences(NETWORK_PREFERENCES, Context.MODE_PRIVATE),
                        networkValues, null),
                new PreferenceState(context.getSharedPreferences(NFT_PREFERENCES, Context.MODE_PRIVATE),
                        nftValues, null),
                new PreferenceState(context.getSharedPreferences(WATCH_PREFERENCES, Context.MODE_PRIVATE),
                        watchValues, null));
        try {
            for (PreferenceState state : states) {
                if (!state.commit(state.desired)) throw new IOException("Cannot save restored settings");
            }
        } catch (IOException | RuntimeException error) {
            IOException failure = error instanceof IOException
                    ? (IOException) error : new IOException("Cannot apply restored settings", error);
            for (int index = states.size() - 1; index >= 0; index--) {
                try {
                    states.get(index).rollback();
                } catch (RuntimeException rollbackError) {
                    failure.addSuppressed(rollbackError);
                }
            }
            throw failure;
        }
    }

    private static void validateNewPassword(char[] password) {
        if (password == null || password.length < MIN_PASSWORD_CHARS) {
            throw new IllegalArgumentException("Password is too short");
        }
        if (password.length > MAX_PASSWORD_CHARS) throw new IllegalArgumentException("Password is too long");
    }

    private static void copyUri(Context context, Uri source, File destination) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(source);
             FileOutputStream output = new FileOutputStream(destination, false)) {
            if (input == null) throw new IOException("Cannot open selected backup");
            byte[] buffer = new byte[16384];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BACKUP_BYTES) throw new IOException("Settings backup is too large");
                if (read > 0) output.write(buffer, 0, read);
            }
            output.flush();
            output.getFD().sync();
        } catch (SecurityException error) {
            destination.delete();
            throw new IOException("Cannot read selected backup", error);
        }
    }

    private static String readUtf8(File file) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException error) {
            throw new IOException("Settings snapshot is not valid UTF-8", error);
        }
    }

    private static void checkJsonDepth(String json) throws IOException {
        int depth = 0;
        boolean string = false;
        boolean escaped = false;
        for (int index = 0; index < json.length(); index++) {
            char value = json.charAt(index);
            if (string) {
                if (escaped) escaped = false;
                else if (value == '\\') escaped = true;
                else if (value == '"') string = false;
                continue;
            }
            if (value == '"') string = true;
            else if (value == '{' || value == '[') {
                if (++depth > MAX_JSON_DEPTH) throw invalid("Settings snapshot is nested too deeply");
            } else if (value == '}' || value == ']') {
                if (--depth < 0) throw invalid("Malformed settings snapshot");
            }
        }
        if (depth != 0) throw invalid("Malformed settings snapshot");
    }

    private static void exactFields(JSONObject object, String... expected) throws IOException {
        Set<String> wanted = new HashSet<>(Arrays.asList(expected));
        Set<String> actual = new HashSet<>();
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) actual.add(keys.next());
        if (!wanted.equals(actual)) throw invalid("Unexpected settings schema");
    }

    private static JSONObject requiredObject(JSONObject object, String key) throws JSONException, IOException {
        Object value = object.get(key);
        if (!(value instanceof JSONObject)) throw invalid("Invalid settings object");
        return (JSONObject) value;
    }

    private static JSONArray requiredArray(JSONObject object, String key) throws JSONException, IOException {
        Object value = object.get(key);
        if (!(value instanceof JSONArray)) throw invalid("Invalid settings array");
        return (JSONArray) value;
    }

    private static String requiredString(JSONObject object, String key) throws JSONException, IOException {
        Object value = object.get(key);
        if (!(value instanceof String)) throw invalid("Invalid settings string");
        return (String) value;
    }

    private static JSONArray stringArray(Iterable<String> values) {
        JSONArray array = new JSONArray();
        for (String value : values) array.put(value);
        return array;
    }

    private static String normalizeCollection(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static IOException invalid(String message) {
        return new IOException(message);
    }

    private static void write(File file, byte[] bytes) throws IOException {
        try (FileOutputStream output = new FileOutputStream(file, false)) {
            output.write(bytes);
            output.flush();
            output.getFD().sync();
        }
    }

    private static void deleteQuietly(File file) {
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteQuietly(child);
        }
        file.delete();
    }

    static final class Snapshot {
        String pumpAddress;
        ArrayList<String> extraAddresses;
        Map<String, String> names;
        int theme;
        String language;
        boolean wifiOnly;
        Set<String> favoriteIds;
        Set<String> hiddenIds;
        Set<String> favoriteCollections;
        Set<String> watchedSymbols;
    }

    private static final class PreferenceState {
        final SharedPreferences preferences;
        final Map<String, Object> desired;
        final Set<String> keys;
        final Map<String, Object> original = new HashMap<>();

        PreferenceState(SharedPreferences preferences, Map<String, Object> desired, Set<String> extraKeys) {
            this.preferences = preferences;
            this.desired = desired;
            keys = new HashSet<>(desired.keySet());
            if (extraKeys != null) keys.addAll(extraKeys);
            Map<String, ?> stored = preferences.getAll();
            for (String key : keys) {
                Object value = stored.get(key);
                if (value instanceof Set) value = new HashSet<>((Set<?>) value);
                if (stored.containsKey(key)) original.put(key, value);
            }
        }

        boolean commit(Map<String, Object> values) {
            SharedPreferences.Editor editor = preferences.edit();
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                put(editor, entry.getKey(), entry.getValue());
            }
            return editor.commit();
        }

        void rollback() {
            SharedPreferences.Editor editor = preferences.edit();
            for (String key : keys) editor.remove(key);
            for (Map.Entry<String, Object> entry : original.entrySet()) {
                put(editor, entry.getKey(), entry.getValue());
            }
            if (!editor.commit()) throw new IllegalStateException("Cannot roll back settings restore");
        }

        private static void put(SharedPreferences.Editor editor, String key, Object value) {
            if (value == null) editor.remove(key);
            else if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked") Set<String> strings = (Set<String>) value;
                editor.putStringSet(key, new HashSet<>(strings));
            } else throw new IllegalArgumentException("Unsupported settings value");
        }
    }
}
