package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import eu.neincoin.app.billing.backup.BackupCipher;

public final class WalletSettingsBackupInstrumentedTest extends Instrumentation {
    private static final char[] PASSWORD = "settings-test-8f4a2c".toCharArray();
    private static final String AUTH_TOKEN = "auth-token";
    private static final String WALLET_URI = "wallet-uri";
    private static final String SECRET_TOKEN = "secret-auth-token-must-not-export";
    private static final String SECRET_URI = "phantom://secret-wallet-uri-must-not-export";
    private static final String[] PREFERENCES = {
            SecureWalletPreferences.PREFS,
            "nein-theme",
            "nein-language",
            "nein-network",
            "nein-nft-preferences",
            "nein-collection-watch",
            "nein-biometric-lock"
    };

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            result.putString("result", "Encrypted settings roundtrip, exclusions, atomic rejection and Phantom tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        Context app = context.getApplicationContext();
        Map<String, Map<String, Object>> original = captureAll(app);
        File directory = new File(app.getCacheDir(), "settings-backup-test-" + UUID.randomUUID());
        check(directory.mkdirs(), "Cannot create settings test folder");
        ArrayList<File> exports = new ArrayList<>();
        try {
            File valid = roundtrip(app, directory);
            exports.add(valid);
            rejectedImportsAreAtomic(app, directory, valid);
        } finally {
            restoreAll(app, original);
            for (File export : exports) export.delete();
            delete(directory);
        }
    }

    private static File roundtrip(Context context, File directory) throws Exception {
        String phantom = address(11);
        String pump = address(22);
        String extra = address(33);
        String currentPhantom = address(44);
        SharedPreferences wallet = WalletBalances.preferences(context);
        check(wallet.edit().clear().commit(), "Cannot reset wallet test settings");
        check(wallet.edit()
                .putString(WalletBalances.PHANTOM_ADDRESS, phantom)
                .putString(WalletBalances.PUMP_ADDRESS, pump)
                .putString("extra-addresses", new org.json.JSONArray().put(extra).toString())
                .putString("wallet-name-" + phantom, "Phantom personal")
                .putString("wallet-name-" + pump, "Pump trading")
                .putString("wallet-name-" + extra, "Watch only")
                .putString(AUTH_TOKEN, SECRET_TOKEN)
                .putString(WALLET_URI, SECRET_URI)
                .putString("balance-sol-" + pump, "123.456789")
                .putString("balance-nein-" + pump, "987654.123")
                .putString("history-" + pump, "private-history-must-not-export")
                .putString("secure-sentinel", "preserve-secure-sentinel")
                .commit(), "Cannot seed wallet test settings");
        check(preferences(context, "nein-theme").edit().clear().putInt("theme", ThemeStore.LIGHT).commit(),
                "Cannot seed theme");
        check(preferences(context, "nein-language").edit().clear().putString("language", "de").commit(),
                "Cannot seed language");
        check(preferences(context, "nein-network").edit().clear().putBoolean("wifi-only", true).commit(),
                "Cannot seed network rule");
        check(preferences(context, "nein-nft-preferences").edit().clear()
                .putStringSet("favorite-ids", set("favorite-asset-1", "favorite-asset-2"))
                .putStringSet("hidden-ids", set("hidden-asset-1"))
                .putStringSet("favorite-collections", set("trusted-collection", "another-trusted-collection"))
                .putString("unrelated-nft-key", "preserve-nft-sentinel")
                .commit(), "Cannot seed NFT preferences");
        check(preferences(context, "nein-collection-watch").edit().clear()
                .putStringSet("watched-symbols", set("watched-symbol", "another-watch"))
                .putString("unrelated-watch-key", "preserve-watch-sentinel")
                .commit(), "Cannot seed collection watch preferences");

        File backup = WalletSettingsBackup.exportBackup(context, PASSWORD);
        try {
            WalletSettingsBackup.exportBackup(context, "short".toCharArray());
            throw new AssertionError("Invalid export password was accepted");
        } catch (IllegalArgumentException expected) {
        }
        Map<String, Map<String, Object>> beforeValidation = captureAll(context);
        WalletSettingsBackup.validateBackup(context, Uri.fromFile(backup), PASSWORD);
        check(beforeValidation.equals(captureAll(context)), "Read-only settings validation changed current settings");
        check(backup.getName().endsWith(".neinbackup"), "Settings backup has the wrong extension");
        check(backup.length() <= WalletSettingsBackup.MAX_BACKUP_BYTES, "Settings backup exceeds its bound");
        check(BackupCipher.ITERATIONS == 600000, "Backup KDF iteration count changed");
        byte[] encryptedBefore = Files.readAllBytes(backup.toPath());
        String encrypted = new String(encryptedBefore, StandardCharsets.ISO_8859_1);
        check(!encrypted.contains("Phantom personal") && !encrypted.contains(SECRET_TOKEN)
                        && !encrypted.contains("favorite-asset-1"),
                "Encrypted settings backup leaks plaintext");
        File plaintext = new File(directory, "roundtrip.json");
        BackupCipher.decrypt(backup, plaintext, PASSWORD);
        String json = new String(Files.readAllBytes(plaintext.toPath()), StandardCharsets.UTF_8);
        check(json.contains("Phantom personal") && json.contains("favorite-asset-1")
                        && json.contains("trusted-collection") && json.contains("watched-symbol"),
                "Settings snapshot omitted expected values");
        for (String forbidden : new String[]{SECRET_TOKEN, SECRET_URI, "private-history-must-not-export",
                "123.456789", "987654.123", AUTH_TOKEN, WALLET_URI, "balance-sol-", "balance-nein-",
                "history-", "secure-sentinel", "nein-biometric-lock", "scope-"}) {
            check(!json.contains(forbidden), "Settings snapshot contains forbidden data: " + forbidden);
        }
        JSONObject root = new JSONObject(json);
        check(root.getString("format").equals("nein-settings") && root.getInt("version") == 1,
                "Settings snapshot is not versioned");
        JSONObject walletJson = root.getJSONObject("wallet");
        check(!walletJson.has("address") && !walletJson.has("phantomAddress"),
                "Snapshot has a connected Phantom field");
        check(walletJson.getJSONArray("extraAddresses").toString().contains(phantom),
                "Phantom public address was not exported as watch-only");

        check(wallet.edit()
                .putString(WalletBalances.PHANTOM_ADDRESS, currentPhantom)
                .putString(WalletBalances.PUMP_ADDRESS, "")
                .putString("extra-addresses", "[]")
                .putString("wallet-name-" + pump, "Changed name")
                .putString(AUTH_TOKEN, "current-auth-token")
                .putString(WALLET_URI, "current-wallet-uri")
                .putString("balance-sol-" + pump, "current-balance")
                .putString("history-" + pump, "current-history")
                .commit(), "Cannot mutate wallet settings");
        check(preferences(context, "nein-theme").edit().putInt("theme", ThemeStore.NEIN).commit(),
                "Cannot mutate theme");
        check(preferences(context, "nein-language").edit().putString("language", "ru").commit(),
                "Cannot mutate language");
        check(preferences(context, "nein-network").edit().putBoolean("wifi-only", false).commit(),
                "Cannot mutate network rule");
        check(preferences(context, "nein-nft-preferences").edit()
                .putStringSet("favorite-ids", set("changed-favorite"))
                .putStringSet("hidden-ids", set("changed-hidden"))
                .putStringSet("favorite-collections", set("changed-collection"))
                .commit(), "Cannot mutate NFT preferences");
        check(preferences(context, "nein-collection-watch").edit()
                .putStringSet("watched-symbols", set("changed-watch")).commit(),
                "Cannot mutate watched collections");

        WalletSettingsBackup.importBackup(context, Uri.fromFile(backup), PASSWORD);
        check(Arrays.equals(encryptedBefore, Files.readAllBytes(backup.toPath())),
                "Settings import modified the source backup");
        check(pump.equals(wallet.getString(WalletBalances.PUMP_ADDRESS, "")),
                "Pump address did not roundtrip");
        ArrayList<String> expectedExtras = new ArrayList<>(Arrays.asList(extra, phantom));
        check(expectedExtras.equals(WalletBalances.extraAddresses(wallet)),
                "Watch-only addresses did not roundtrip");
        check(currentPhantom.equals(wallet.getString(WalletBalances.PHANTOM_ADDRESS, "")),
                "Restore overwrote the connected Phantom address");
        check(WalletBalances.extraAddresses(wallet).contains(phantom),
                "Backed-up Phantom address was not restored as watch-only");
        check("Phantom personal".equals(wallet.getString("wallet-name-" + phantom, ""))
                        && "Pump trading".equals(wallet.getString("wallet-name-" + pump, ""))
                        && "Watch only".equals(wallet.getString("wallet-name-" + extra, "")),
                "Custom wallet names did not roundtrip");
        check("current-auth-token".equals(wallet.getString(AUTH_TOKEN, ""))
                        && "current-wallet-uri".equals(wallet.getString(WALLET_URI, ""))
                        && "current-balance".equals(wallet.getString("balance-sol-" + pump, ""))
                        && "current-history".equals(wallet.getString("history-" + pump, ""))
                        && "preserve-secure-sentinel".equals(wallet.getString("secure-sentinel", "")),
                "Restore changed unrelated secure wallet values");
        check(ThemeStore.get(context) == ThemeStore.LIGHT && "de".equals(LanguageStore.get(context))
                        && NetworkRules.isWifiOnly(context),
                "Appearance, language or Wi-Fi setting did not roundtrip");
        SharedPreferences nft = preferences(context, "nein-nft-preferences");
        check(set("favorite-asset-1", "favorite-asset-2").equals(nft.getStringSet("favorite-ids", null))
                        && set("hidden-asset-1").equals(nft.getStringSet("hidden-ids", null))
                        && set("trusted-collection", "another-trusted-collection").equals(
                                nft.getStringSet("favorite-collections", null)),
                "NFT preferences did not roundtrip");
        check("preserve-nft-sentinel".equals(nft.getString("unrelated-nft-key", "")),
                "Restore changed an unrelated NFT preference");
        SharedPreferences watch = preferences(context, "nein-collection-watch");
        check(set("watched-symbol", "another-watch").equals(watch.getStringSet("watched-symbols", null))
                        && "preserve-watch-sentinel".equals(watch.getString("unrelated-watch-key", "")),
                "Watched collections did not roundtrip safely");
        return backup;
    }

    private static void rejectedImportsAreAtomic(Context context, File directory, File valid) throws Exception {
        expectRejected(context, directory, valid, "wrong-settings-8f4a".toCharArray(),
                "Wrong password was accepted");

        File tampered = new File(directory, "tampered.neinbackup");
        byte[] bytes = Files.readAllBytes(valid.toPath());
        bytes[bytes.length - 1] ^= 1;
        Files.write(tampered.toPath(), bytes);
        expectRejected(context, directory, tampered, PASSWORD, "Tampered backup was accepted");

        File malformed = encryptedJson(directory, "malformed.neinbackup", "{not-valid-json");
        expectRejected(context, directory, malformed, PASSWORD, "Malformed JSON was accepted");

        File decrypted = new File(directory, "invalid-schema-source.json");
        BackupCipher.decrypt(valid, decrypted, PASSWORD);
        JSONObject invalid = new JSONObject(new String(Files.readAllBytes(decrypted.toPath()), StandardCharsets.UTF_8));
        invalid.getJSONObject("appearance").put("theme", 99);
        File invalidSchema = encryptedJson(directory, "invalid-schema.neinbackup", invalid.toString());
        expectRejected(context, directory, invalidSchema, PASSWORD, "Invalid schema was applied");

        File plaintext = new File(directory, "plaintext.neinbackup");
        Files.write(plaintext.toPath(), "{}".getBytes(StandardCharsets.UTF_8));
        expectRejected(context, directory, plaintext, PASSWORD, "Plaintext settings backup was accepted");

        File oversize = new File(directory, "oversize.neinbackup");
        try (FileOutputStream output = new FileOutputStream(oversize)) {
            byte[] chunk = new byte[8192];
            long remaining = WalletSettingsBackup.MAX_BACKUP_BYTES + 1;
            while (remaining > 0) {
                int count = (int) Math.min(chunk.length, remaining);
                output.write(chunk, 0, count);
                remaining -= count;
            }
        }
        expectRejected(context, directory, oversize, PASSWORD, "Oversize settings backup was accepted");
    }

    private static void expectRejected(Context context, File directory, File backup, char[] password,
                                       String message) throws Exception {
        Map<String, Map<String, Object>> before = captureAll(context);
        try {
            WalletSettingsBackup.validateBackup(context, Uri.fromFile(backup), password);
            throw new AssertionError("Validation accepted invalid settings backup: " + message);
        } catch (IOException expected) {
            check(before.equals(captureAll(context)), message + "; validation changed current settings");
        }
        try {
            WalletSettingsBackup.importBackup(context, Uri.fromFile(backup), password);
            throw new AssertionError(message);
        } catch (IOException expected) {
            Map<String, Map<String, Object>> after = captureAll(context);
            check(before.equals(after), message + "; current settings changed");
        }
    }

    private static File encryptedJson(File directory, String name, String json) throws Exception {
        File plaintext = new File(directory, name + ".json");
        Files.write(plaintext.toPath(), json.getBytes(StandardCharsets.UTF_8));
        File encrypted = new File(directory, name);
        BackupCipher.encrypt(plaintext, encrypted, PASSWORD);
        return encrypted;
    }

    private static Map<String, Map<String, Object>> captureAll(Context context) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (String name : PREFERENCES) result.put(name, copyMap(preferences(context, name).getAll()));
        return result;
    }

    private static void restoreAll(Context context, Map<String, Map<String, Object>> states) {
        for (String name : PREFERENCES) {
            SharedPreferences preferences = preferences(context, name);
            Map<String, Object> values = states.get(name);
            SharedPreferences.Editor editor = preferences.edit().clear();
            for (Map.Entry<String, Object> entry : values.entrySet()) put(editor, entry.getKey(), entry.getValue());
            if (!editor.commit()) throw new IllegalStateException("Cannot restore test preferences " + name);
        }
    }

    private static SharedPreferences preferences(Context context, String name) {
        if (SecureWalletPreferences.PREFS.equals(name)) return WalletBalances.preferences(context);
        return context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private static Map<String, Object> copyMap(Map<String, ?> source) {
        Map<String, Object> copy = new HashMap<>();
        for (Map.Entry<String, ?> entry : source.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Set) value = new HashSet<>((Set<?>) value);
            copy.put(entry.getKey(), value);
        }
        return copy;
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof String) editor.putString(key, (String) value);
        else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Long) editor.putLong(key, (Long) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        else throw new IllegalArgumentException("Unsupported test preference value");
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static String address(int lastByte) {
        byte[] bytes = new byte[32];
        bytes[31] = (byte) lastByte;
        return Base58.encode(bytes);
    }

    private static void delete(File file) throws Exception {
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) delete(child);
        }
        Files.deleteIfExists(file.toPath());
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
