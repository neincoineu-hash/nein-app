package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import net.zetetic.database.sqlcipher.SQLiteDatabase;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import eu.neincoin.app.billing.backup.BackupCipher;
import eu.neincoin.app.billing.backup.BillingBackup;
import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

public final class AppBackupInstrumentedTest extends Instrumentation {
    private static final char[] PASSWORD = "full-app-test-8f4a2c".toCharArray();
    private static final char[] WRONG_PASSWORD = "wrong-full-test-8f4a".toCharArray();
    private static final String AUTH_SECRET = "secret-auth-token-must-not-export";
    private static final String URI_SECRET = "phantom://secret-wallet-uri-must-not-export";
    private static final String SEED_SECRET = "seed-private-key-must-not-export";
    private static final String CACHE_SECRET = "private-cache-must-not-export";
    private static final String[] PREFERENCES = {
            SecureWalletPreferences.PREFS, "nein-wallet", "nein-theme", "nein-language", "nein-network",
            "nein-nft-preferences", "nein-collection-watch", "nein-display-currency", "nein-billing",
            "nein-nft-local-history", "comic-reading", "nein-balance-privacy", "nein-biometric-lock",
            "nein-app-backup", "nein-settings-backup", "nein-billing-backup", "nein-billing-secure"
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
            result.putString("result", "Unified full-app backup roundtrip, isolation, dispatch and recovery tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        FixtureContext fixture = new FixtureContext(context.getApplicationContext());
        ArrayList<File> exports = new ArrayList<>();
        try {
            verifyActivityContract(fixture);
            File full = roundtrip(fixture, exports);
            readOnlyValidationIsByteIdentical(fixture, full);
            cleanInstall(fixture, full);
            rejectInvalidBackups(fixture, full);
            legacyDispatch(fixture);
            faultInjectionAndRecovery(fixture, full);
        } finally {
            AppBackup.setRestoreFaultInjectorForTesting(null);
            BillingDb.closeInstance();
            fixture.cleanup();
            for (File export : exports) export.delete();
        }
    }

    private static void verifyActivityContract(FixtureContext context) throws Exception {
        Intent intent = AppBackupActivity.intent(context);
        check(intent.getComponent() != null
                        && AppBackupActivity.class.getName().equals(intent.getComponent().getClassName()),
                "Full-backup intent is not explicit");
        ComponentName component = new ComponentName(context, AppBackupActivity.class);
        check(!context.getPackageManager().getActivityInfo(component, 0).exported,
                "Full-backup activity must not be exported");
        final int[] scope = {-1};
        final int[][] scopes = {null};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            AppBackupActivity activity = new AppBackupActivity();
            scope[0] = activity.lockScope();
            scopes[0] = activity.lockScopes();
            latch.countDown();
        });
        check(latch.await(5, java.util.concurrent.TimeUnit.SECONDS), "Cannot inspect full-backup lock scopes");
        check(scope[0] == BiometricLockStore.WALLET
                        && Arrays.equals(scopes[0], new int[]{BiometricLockStore.WALLET, BiometricLockStore.BILLING}),
                "Full backup does not request wallet and billing lock scopes");
    }

    private static File roundtrip(FixtureContext context, List<File> exports) throws Exception {
        resetBilling(context);
        clearLogicalPreferences(context);
        String phantom = address(11);
        String pump = address(22);
        String extra = address(33);
        String currentPhantom = address(44);
        SharedPreferences wallet = WalletBalances.preferences(context);
        check(wallet.edit()
                .putString(WalletBalances.PHANTOM_ADDRESS, phantom)
                .putString(WalletBalances.PUMP_ADDRESS, pump)
                .putString("extra-addresses", new org.json.JSONArray().put(extra).toString())
                .putString("wallet-name-" + phantom, "Phantom personal")
                .putString("wallet-name-" + pump, "Pump trading")
                .putString("wallet-name-" + extra, "Watch only")
                .putString("auth-token", AUTH_SECRET)
                .putString("wallet-uri", URI_SECRET)
                .putString("seed", SEED_SECRET)
                .putString("balance-sol-" + pump, "123.456789")
                .putString("secure-sentinel", "preserve-secure-sentinel")
                .commit(), "Cannot seed isolated wallet preferences");
        check(preferences(context, "nein-theme").edit().putInt("theme", ThemeStore.LIGHT).commit(),
                "Cannot seed theme");
        check(preferences(context, "nein-language").edit().putString("language", "de").commit(),
                "Cannot seed language");
        check(preferences(context, "nein-network").edit().putBoolean("wifi-only", true).commit(),
                "Cannot seed network");
        check(preferences(context, "nein-nft-preferences").edit()
                .putStringSet("favorite-ids", set("favorite-asset-1"))
                .putStringSet("hidden-ids", set("hidden-asset-1"))
                .putStringSet("favorite-collections", set("trusted-collection"))
                .putString("unrelated-nft", "preserve-nft")
                .commit(), "Cannot seed NFT settings");
        check(preferences(context, "nein-collection-watch").edit()
                .putStringSet("watched-symbols", set("watched-symbol")).commit(), "Cannot seed watch settings");
        check(preferences(context, "nein-display-currency").edit().putString("currency", "USD").commit(),
                "Cannot seed currency");
        check(preferences(context, "nein-billing").edit().putString("language", "ru")
                .putString("lastSettingsBackupAt", "wrong-key-sentinel").commit(), "Cannot seed billing state");
        check(preferences(context, "nein-nft-local-history").edit()
                .putLong("first-seen:asset-small", 100)
                .putLong("first-seen:asset-large", 1700000000000L)
                .putString("cache-entry", CACHE_SECRET).commit(), "Cannot seed NFT history");
        check(preferences(context, "comic-reading").edit()
                .putString("path", "comics/episode-1")
                .putInt("panel", 3).putInt("offset", 417).putInt("panelHeight", 1200)
                .putString("cache", CACHE_SECRET).commit(), "Cannot seed comic state");
        check(preferences(context, "nein-balance-privacy").edit().putBoolean("balances-hidden", true).commit(),
                "Cannot seed balance privacy");
        check(preferences(context, "nein-biometric-lock").edit().putBoolean("scope-0", true).commit(),
                "Cannot seed biometric sentinel");
        File cache = new File(context.getCacheDir(), "private/cache.bin");
        write(cache, CACHE_SECRET);
        seedFiveFolders(context, "1/2026");

        long started = System.currentTimeMillis();
        File backup = AppBackup.exportBackup(context, PASSWORD);
        exports.add(backup);
        check(AppBackup.lastSuccessfulBackupAt(context) >= started, "Unified timestamp was not recorded");
        check(backup.getName().endsWith(".neinbackup"), "Full backup has wrong extension");
        check(AppBackup.isEncryptedBackup(context, Uri.fromFile(backup)), "Full backup is not encrypted");
        String encrypted = new String(Files.readAllBytes(backup.toPath()), StandardCharsets.ISO_8859_1);
        check(!encrypted.contains(AUTH_SECRET) && !encrypted.contains(SEED_SECRET)
                        && !encrypted.contains("invoice-data") && !encrypted.contains("Phantom personal"),
                "Encrypted full backup leaks plaintext");
        File zip = new File(context.getCacheDir(), "roundtrip-decrypted.zip");
        BackupCipher.decrypt(backup, zip, PASSWORD);
        assertFullArchive(zip);
        String plaintext = new String(Files.readAllBytes(zip.toPath()), StandardCharsets.ISO_8859_1);
        for (String forbidden : new String[]{AUTH_SECRET, URI_SECRET, SEED_SECRET, CACHE_SECRET,
                "auth-token", "wallet-uri", "balance-sol-", "secure-sentinel", "nein-biometric-lock",
                "scope-0", "cache-entry", "lastSettingsBackupAt"}) {
            check(!plaintext.contains(forbidden), "Full backup contains forbidden data: " + forbidden);
        }
        String settingsJson = readEntry(zip, "settings.json");
        String appStateJson = readEntry(zip, "app-state.json");
        String exportedMetadata = settingsJson + appStateJson;
        for (String forbidden : new String[]{AUTH_SECRET, URI_SECRET, SEED_SECRET, CACHE_SECRET,
                "auth-token", "wallet-uri", "balance-sol-", "secure-sentinel", "nein-biometric-lock",
                "scope-0", "cache-entry", "lastSettingsBackupAt"}) {
            check(!exportedMetadata.contains(forbidden),
                    "Full-backup metadata contains forbidden data: " + forbidden);
        }
        JSONObject settings = new JSONObject(settingsJson);
        check("nein-settings".equals(settings.getString("format")) && settings.getInt("version") == 1,
                "Full backup does not contain strict settings v1");
        JSONObject appState = new JSONObject(appStateJson);
        check("nein-app-state".equals(appState.getString("format")) && appState.getInt("version") == 1,
                "Full backup does not contain strict app-state v1");
        JSONObject statePreferences = appState.getJSONObject("preferences");
        check(statePreferences.getJSONObject("nein-nft-local-history").has("first-seen:asset-small")
                        && statePreferences.getJSONObject("comic-reading").has("panelHeight")
                        && statePreferences.getJSONObject("nein-balance-privacy").has("balances-hidden")
                        && "comics/episode-1".equals(statePreferences.getJSONObject("comic-reading")
                                .getString("path")),
                "Full backup omitted app state: " + appStateJson);

        check(wallet.edit()
                .putString(WalletBalances.PHANTOM_ADDRESS, currentPhantom)
                .putString(WalletBalances.PUMP_ADDRESS, "")
                .putString("extra-addresses", "[]")
                .putString("wallet-name-" + pump, "Changed")
                .putString("auth-token", "current-auth-token")
                .putString("wallet-uri", "current-wallet-uri")
                .putString("seed", "current-seed")
                .putString("balance-sol-" + pump, "current-balance")
                .commit(), "Cannot mutate isolated wallet preferences");
        preferences(context, "nein-theme").edit().putInt("theme", ThemeStore.NEIN).commit();
        preferences(context, "nein-language").edit().putString("language", "sk").commit();
        preferences(context, "nein-network").edit().putBoolean("wifi-only", false).commit();
        preferences(context, "nein-display-currency").edit().putString("currency", "EUR").commit();
        preferences(context, "nein-billing").edit().putString("language", "en").commit();
        preferences(context, "nein-nft-local-history").edit().putLong("first-seen:new", 999).commit();
        preferences(context, "comic-reading").edit().putInt("panel", 99).commit();
        preferences(context, "nein-balance-privacy").edit().putBoolean("balances-hidden", false).commit();
        writeAttachment(context, "faktury/stale.pdf", "stale");
        SQLiteDatabase db = BillingDb.get(context).db();
        db.execSQL("UPDATE settings SET value='changed' WHERE key='roundtrip'");

        byte[] source = Files.readAllBytes(backup.toPath());
        AppBackup.Result result = AppBackup.restoreBackup(context, Uri.fromFile(backup), PASSWORD);
        check(result.kind == AppBackup.Kind.FULL && result.fileCount == 5 && result.missingReferences == 0,
                "Full restore returned wrong result");
        check(Arrays.equals(source, Files.readAllBytes(backup.toPath())), "Restore modified source backup");
        assertRestored(context, pump, extra, phantom, currentPhantom);
        check("current-auth-token".equals(wallet.getString("auth-token", ""))
                        && "current-wallet-uri".equals(wallet.getString("wallet-uri", ""))
                        && "current-seed".equals(wallet.getString("seed", ""))
                        && "current-balance".equals(wallet.getString("balance-sol-" + pump, ""))
                        && "preserve-secure-sentinel".equals(wallet.getString("secure-sentinel", "")),
                "Restore changed secure or cached wallet values");
        check("wrong-key-sentinel".equals(preferences(context, "nein-billing")
                        .getString("lastSettingsBackupAt", "")),
                "Restore touched unrelated billing preferences");
        check("preserve-nft".equals(preferences(context, "nein-nft-preferences")
                        .getString("unrelated-nft", "")),
                "Restore touched unrelated NFT preferences");
        check(preferences(context, "nein-biometric-lock").getBoolean("scope-0", false),
                "Restore changed biometric settings");
        check(CACHE_SECRET.equals(read(cache)), "Restore changed cache bytes");
        check(!new File(BillingFiles.root(context), "faktury/stale.pdf").exists(),
                "Full restore retained stale attachment");
        return backup;
    }

    private static void readOnlyValidationIsByteIdentical(FixtureContext context, File backup) throws Exception {
        Map<String, byte[]> before = persistentBytes(context, backup);
        Map<String, Map<String, Object>> preferences = capturePreferences(context);
        long timestamp = AppBackup.lastSuccessfulBackupAt(context);
        AppBackup.Result result = AppBackup.validateBackup(context, Uri.fromFile(backup), PASSWORD);
        check(result.kind == AppBackup.Kind.FULL && result.fileCount == 5, "Full validation failed");
        check(preferences.equals(capturePreferences(context)), "Validation changed preferences");
        check(timestamp == AppBackup.lastSuccessfulBackupAt(context), "Validation changed unified timestamp");
        Map<String, byte[]> after = persistentBytes(context, backup);
        check(before.keySet().equals(after.keySet()), "Validation changed persistent file set");
        for (String path : before.keySet()) {
            check(Arrays.equals(before.get(path), after.get(path)), "Validation changed bytes: " + path);
        }
    }

    private static void cleanInstall(FixtureContext context, File backup) throws Exception {
        BillingDb.closeInstance();
        delete(new File(context.getFilesDir(), "billing"));
        deleteDatabase(context);
        for (String name : PREFERENCES) preferences(context, name).edit().clear().commit();
        AppBackup.restoreBackup(context, Uri.fromFile(backup), PASSWORD);
        String phantom = address(11);
        String pump = address(22);
        assertRestored(context, pump, address(33), phantom, "");
        for (String folder : BillingFiles.FOLDERS) {
            check(new File(BillingFiles.root(context), folder).isDirectory(),
                    "Clean restore omitted attachment root " + folder);
        }
        check(!WalletBalances.preferences(context).contains("auth-token")
                        && !WalletBalances.preferences(context).contains("seed"),
                "Clean restore recreated excluded secrets");
    }

    private static void rejectInvalidBackups(FixtureContext context, File valid) throws Exception {
        expectRejected(context, valid, WRONG_PASSWORD, "Wrong full-backup password");
        File tampered = new File(context.getCacheDir(), "full-tampered.neinbackup");
        byte[] bytes = Files.readAllBytes(valid.toPath());
        bytes[bytes.length - 1] ^= 1;
        Files.write(tampered.toPath(), bytes);
        expectRejected(context, tampered, PASSWORD, "Tampered full backup");

        File malformedZip = new File(context.getCacheDir(), "full-malformed.neinbackup");
        File malformedPayload = new File(context.getCacheDir(), "malformed-payload.zip");
        write(malformedPayload, "PK-not-a-valid-zip");
        BackupCipher.encrypt(malformedPayload, malformedZip, PASSWORD);
        expectRejected(context, malformedZip, PASSWORD, "Malformed encrypted ZIP");

        File zip = decryptedCopy(context, valid, "invalid-base.zip");
        File manifestChanged = rewriteZip(context, zip, "full-version.neinbackup", "manifest.json",
                manifestWithVersion(99).getBytes(StandardCharsets.UTF_8), true);
        expectRejected(context, manifestChanged, PASSWORD, "Unsupported full-backup version");
        File appStateChanged = rewriteZip(context, zip, "app-state-version.neinbackup", "app-state.json",
                appStateWithVersion(99).getBytes(StandardCharsets.UTF_8), true);
        expectRejected(context, appStateChanged, PASSWORD, "Unsupported app-state version");
        File settingsChanged = rewriteZip(context, zip, "settings-version.neinbackup", "settings.json",
                settingsWithVersion(99).getBytes(StandardCharsets.UTF_8), true);
        expectRejected(context, settingsChanged, PASSWORD, "Unsupported settings version");
    }

    private static void legacyDispatch(FixtureContext context) throws Exception {
        File settings = WalletSettingsBackup.exportBackup(context, PASSWORD);
        check(AppBackup.validateBackup(context, Uri.fromFile(settings), PASSWORD).kind == AppBackup.Kind.SETTINGS,
                "Encrypted raw JSON was not dispatched as legacy settings");
        preferences(context, "nein-display-currency").edit().putString("currency", "RUB").commit();
        check(AppBackup.restoreBackup(context, Uri.fromFile(settings), PASSWORD).kind == AppBackup.Kind.SETTINGS,
                "Legacy settings restore dispatch failed");

        File billing = BillingBackup.exportBackup(context, PASSWORD);
        check(AppBackup.validateBackup(context, Uri.fromFile(billing), PASSWORD).kind == AppBackup.Kind.BILLING,
                "Encrypted legacy billing ZIP was not dispatched as billing");
        File plaintext = decryptedCopy(context, billing, "legacy-plaintext.zip");
        check(AppBackup.validateBackup(context, Uri.fromFile(plaintext), null).kind == AppBackup.Kind.BILLING,
                "Plaintext legacy billing ZIP was not dispatched as billing");
        check(AppBackup.restoreBackup(context, Uri.fromFile(plaintext), null).kind == AppBackup.Kind.BILLING,
                "Plaintext legacy billing restore dispatch failed");
    }

    private static void faultInjectionAndRecovery(FixtureContext context, File backup) throws Exception {
        int[] phases = {-1, 0, 2, 3, 4, 5, 6, 7, 8};
        for (int phase : phases) {
            resetBilling(context);
            seedFiveFolders(context, "baseline/" + phase);
            clearLogicalPreferences(context);
            preferences(context, "nein-theme").edit().putInt("theme", ThemeStore.NEIN).commit();
            preferences(context, "nein-display-currency").edit().putString("currency", "RUB").commit();
            SharedPreferences wallet = WalletBalances.preferences(context);
            wallet.edit().putString("auth-token", "baseline-secret")
                    .putString("secure-sentinel", "baseline-secure").commit();
            Map<String, Map<String, Object>> baseline = capturePreferences(context);
            java.util.concurrent.atomic.AtomicInteger captureCalls = new java.util.concurrent.atomic.AtomicInteger();
            AppBackup.setRestoreFaultInjectorForTesting(current -> {
                if (phase == -1) {
                    if (current == 0 && captureCalls.incrementAndGet() == 2) {
                        throw new AppBackup.SimulatedProcessDeath(current);
                    }
                } else if (current == phase) throw new AppBackup.SimulatedProcessDeath(current);
            });
            try {
                AppBackup.restoreBackup(context, Uri.fromFile(backup), PASSWORD);
                throw new AssertionError("Fault injection did not interrupt phase " + phase);
            } catch (AppBackup.SimulatedProcessDeath expected) {
                check(new File(context.getNoBackupFilesDir(), "app-backup-restore-journal.properties").isFile(),
                        "Interrupted restore has no durable journal at phase " + phase);
            } finally {
                AppBackup.setRestoreFaultInjectorForTesting(null);
            }
            AppBackup.recoverRestore(context);
            if (phase < 8) {
                check(baseline.equals(capturePreferences(context)),
                        "Recovery did not restore old preferences at phase " + phase);
                check("baseline-secret".equals(wallet.getString("auth-token", ""))
                                && "baseline-secure".equals(wallet.getString("secure-sentinel", "")),
                        "Recovery changed secrets at phase " + phase);
                check(("baseline/" + phase).equals(value(BillingDb.get(context).db(),
                                "invoices", "number", "number", "baseline/" + phase)),
                        "Recovery did not restore old DB at phase " + phase);
                check("invoice-data".equals(readAttachment(context, "faktury/2026/invoice.pdf")),
                        "Recovery did not restore old files at phase " + phase);
            } else {
                assertRestored(context, address(22), address(33), address(11), "");
                check("baseline-secret".equals(wallet.getString("auth-token", ""))
                                && "baseline-secure".equals(wallet.getString("secure-sentinel", "")),
                        "Committed recovery must preserve current secure values");
            }
            check(!new File(context.getNoBackupFilesDir(), "app-backup-restore-journal.properties").exists(),
                    "Recovery did not clear journal at phase " + phase);
        }
    }

    private static void expectRejected(FixtureContext context, File backup, char[] password, String message)
            throws Exception {
        Map<String, Map<String, Object>> before = capturePreferences(context);
        byte[] source = Files.readAllBytes(backup.toPath());
        String invoice = value(BillingDb.get(context).db(), "invoices", "number", "number", "1/2026");
        try {
            AppBackup.validateBackup(context, Uri.fromFile(backup), password);
            throw new AssertionError("Validation accepted invalid backup: " + message);
        } catch (IOException expected) {
            check(before.equals(capturePreferences(context)), message + " changed preferences during validation");
        }
        try {
            AppBackup.restoreBackup(context, Uri.fromFile(backup), password);
            throw new AssertionError(message + " was accepted");
        } catch (IOException expected) {
            check(before.equals(capturePreferences(context)), message + " changed preferences during restore");
            check(invoice.equals(value(BillingDb.get(context).db(), "invoices", "number", "number", "1/2026")),
                    message + " changed billing DB");
            check("invoice-data".equals(readAttachment(context, "faktury/2026/invoice.pdf")),
                    message + " changed attachments");
        }
        check(Arrays.equals(source, Files.readAllBytes(backup.toPath())), message + " modified source bytes");
    }

    private static void assertFullArchive(File zip) throws Exception {
        Set<String> names = new HashSet<>();
        try (ZipFile archive = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) names.add(entries.nextElement().getName());
        }
        Set<String> expected = new HashSet<>(Arrays.asList("manifest.json", "settings.json", "app-state.json",
                "faktury.db", "faktury/", "vydaje/", "dokumenty/", "expenses/", "documents/",
                "faktury/2026/invoice.pdf", "vydaje/receipt.jpg", "dokumenty/registration.png",
                "expenses/current.jpg", "documents/current.png"));
        check(expected.equals(names), "Unexpected full archive entries: " + names);
        JSONObject manifest = new JSONObject(readEntry(zip, "manifest.json"));
        check("nein-full-app".equals(manifest.getString("format")) && manifest.getInt("version") == 1,
                "Full manifest is not nein-full-app v1");
    }

    private static void assertRestored(FixtureContext context, String pump, String extra, String phantom,
                                       String connectedPhantom) throws Exception {
        SharedPreferences wallet = WalletBalances.preferences(context);
        check(pump.equals(wallet.getString(WalletBalances.PUMP_ADDRESS, "")), "Pump address did not roundtrip");
        check(WalletBalances.extraAddresses(wallet).contains(extra)
                        && WalletBalances.extraAddresses(wallet).contains(phantom),
                "Watch-only public wallet metadata did not roundtrip");
        check(connectedPhantom.equals(wallet.getString(WalletBalances.PHANTOM_ADDRESS, "")),
                "Connected wallet was not preserved as watch-only restore");
        check("Phantom personal".equals(wallet.getString("wallet-name-" + phantom, ""))
                        && "Pump trading".equals(wallet.getString("wallet-name-" + pump, "")),
                "Wallet names did not roundtrip");
        check(ThemeStore.get(context) == ThemeStore.LIGHT && "de".equals(LanguageStore.get(context))
                        && NetworkRules.isWifiOnly(context), "Settings did not roundtrip");
        check("USD".equals(preferences(context, "nein-display-currency").getString("currency", "")),
                "Display currency did not roundtrip");
        check("ru".equals(preferences(context, "nein-billing").getString("language", "")),
                "Billing language did not roundtrip");
        SharedPreferences history = preferences(context, "nein-nft-local-history");
        check(history.getLong("first-seen:asset-small", 0) == 100
                        && history.getLong("first-seen:asset-large", 0) == 1700000000000L
                        && !history.contains("first-seen:new"), "NFT local history did not roundtrip");
        SharedPreferences comic = preferences(context, "comic-reading");
        check("comics/episode-1".equals(comic.getString("path", "")) && comic.getInt("panel", 0) == 3
                        && comic.getInt("offset", 0) == 417 && comic.getInt("panelHeight", 0) == 1200,
                "Comic reading state did not roundtrip");
        check(preferences(context, "nein-balance-privacy").getBoolean("balances-hidden", false),
                "Balance privacy did not roundtrip");
        assertFiveFolderContent(context);
    }

    private static void seedFiveFolders(FixtureContext context, String invoiceNumber) throws Exception {
        writeAttachment(context, "faktury/2026/invoice.pdf", "invoice-data");
        writeAttachment(context, "vydaje/receipt.jpg", "receipt-data");
        writeAttachment(context, "dokumenty/registration.png", "document-data");
        writeAttachment(context, "expenses/current.jpg", "current-expense");
        writeAttachment(context, "documents/current.png", "current-document");
        SQLiteDatabase db = BillingDb.get(context).db();
        ContentValues invoice = new ContentValues();
        invoice.put("number", invoiceNumber);
        invoice.put("vatRate", 0);
        invoice.put("vatCategory", "E");
        invoice.put("pdfPath", "faktury/2026/invoice.pdf");
        check(db.insertOrThrow("invoices", null, invoice) > 0, "Cannot insert isolated invoice");
        insert(db, "employers", "name", "UBL roundtrip", "country", "DE");
        db.execSQL("UPDATE employers SET archived=1");
        insert(db, "expenses", "title", "Paper", "imagePath", "vydaje/receipt.jpg");
        insert(db, "expenses", "title", "Current", "imagePath", "expenses/current.jpg");
        insert(db, "documents", "title", "Registration", "imagePath", "dokumenty/registration.png");
        insert(db, "documents", "title", "Current", "imagePath", "documents/current.png");
        insert(db, "settings", "key", "roundtrip", "value", "preserved");
        insert(db, "settings", "key", "sup_country", "value", "DE");
    }

    private static void assertFiveFolderContent(FixtureContext context) throws Exception {
        check("invoice-data".equals(readAttachment(context, "faktury/2026/invoice.pdf")), "faktury changed");
        check("receipt-data".equals(readAttachment(context, "vydaje/receipt.jpg")), "vydaje changed");
        check("document-data".equals(readAttachment(context, "dokumenty/registration.png")), "dokumenty changed");
        check("current-expense".equals(readAttachment(context, "expenses/current.jpg")), "expenses changed");
        check("current-document".equals(readAttachment(context, "documents/current.png")), "documents changed");
        SQLiteDatabase db = BillingDb.get(context).db();
        check("preserved".equals(value(db, "settings", "value", "key", "roundtrip")),
                "Billing settings did not roundtrip");
        check("DE".equals(value(db, "employers", "country", "name", "UBL roundtrip"))
                        && Double.parseDouble(value(db, "invoices", "vatRate", "number", "1/2026")) == 0.0
                        && "E".equals(value(db, "invoices", "vatCategory", "number", "1/2026"))
                        && "DE".equals(value(db, "settings", "value", "key", "sup_country"))
                        && "1".equals(value(db, "employers", "archived", "name", "UBL roundtrip")),
                "Country, VAT rate, VAT category or archive state did not roundtrip in the full backup");
    }

    private static File decryptedCopy(FixtureContext context, File encrypted, String name) throws Exception {
        File output = new File(context.getCacheDir(), name);
        BackupCipher.decrypt(encrypted, output, PASSWORD);
        return output;
    }

    private static File rewriteZip(FixtureContext context, File source, String name, String replaced,
                                   byte[] content, boolean encrypt) throws Exception {
        File zip = new File(context.getCacheDir(), name + ".zip");
        try (ZipFile input = new ZipFile(source); ZipOutputStream output = new ZipOutputStream(new FileOutputStream(zip))) {
            Enumeration<? extends ZipEntry> entries = input.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                output.putNextEntry(new ZipEntry(entry.getName()));
                if (!entry.isDirectory()) {
                    if (replaced.equals(entry.getName())) output.write(content);
                    else copy(input.getInputStream(entry), output);
                }
                output.closeEntry();
            }
        }
        if (!encrypt) return zip;
        File encrypted = new File(context.getCacheDir(), name);
        BackupCipher.encrypt(zip, encrypted, PASSWORD);
        return encrypted;
    }

    private static String manifestWithVersion(int version) throws Exception {
        JSONObject value = new JSONObject();
        value.put("format", "nein-full-app").put("version", version).put("createdAt", 1)
                .put("settings", "settings.json").put("appState", "app-state.json").put("database", "faktury.db")
                .put("attachments", new org.json.JSONArray(Arrays.asList(BillingFiles.FOLDERS)));
        return value.toString();
    }

    private static String appStateWithVersion(int version) throws Exception {
        JSONObject preferences = new JSONObject();
        for (String name : new String[]{"nein-display-currency", "nein-billing", "nein-nft-local-history",
                "comic-reading", "nein-balance-privacy"}) preferences.put(name, new JSONObject());
        return new JSONObject().put("format", "nein-app-state").put("version", version)
                .put("preferences", preferences).toString();
    }

    private static String settingsWithVersion(int version) throws Exception {
        JSONObject wallet = new JSONObject().put("pumpAddress", "").put("extraAddresses", new org.json.JSONArray())
                .put("names", new JSONObject());
        JSONObject appearance = new JSONObject().put("theme", ThemeStore.DARK).put("language", "en");
        JSONObject network = new JSONObject().put("wifiOnly", false);
        JSONObject nfts = new JSONObject().put("favoriteIds", new org.json.JSONArray())
                .put("hiddenIds", new org.json.JSONArray()).put("favoriteCollections", new org.json.JSONArray())
                .put("watchedSymbols", new org.json.JSONArray());
        return new JSONObject().put("format", "nein-settings").put("version", version).put("wallet", wallet)
                .put("appearance", appearance).put("network", network).put("nfts", nfts).toString();
    }

    private static Map<String, byte[]> persistentBytes(FixtureContext context, File source) throws Exception {
        Map<String, byte[]> result = new LinkedHashMap<>();
        collectBytes(new File(context.getFilesDir(), "billing"), "billing", result);
        collectBytes(context.getCacheDir(), "cache", result);
        File database = BillingDb.databaseFile(context);
        if (database.isFile()) result.put("database", Files.readAllBytes(database.toPath()));
        result.put("source", Files.readAllBytes(source.toPath()));
        File shared = new File(context.base.getFilesDir().getParentFile(), "shared_prefs");
        for (String name : PREFERENCES) {
            File file = new File(shared, context.preferenceName(name) + ".xml");
            if (file.isFile()) result.put("pref:" + name, Files.readAllBytes(file.toPath()));
        }
        return result;
    }

    private static void collectBytes(File file, String path, Map<String, byte[]> output) throws Exception {
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                Arrays.sort(children, (left, right) -> left.getName().compareTo(right.getName()));
                for (File child : children) collectBytes(child, path + "/" + child.getName(), output);
            }
        } else output.put(path, Files.readAllBytes(file.toPath()));
    }

    private static Map<String, Map<String, Object>> capturePreferences(FixtureContext context) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (String name : PREFERENCES) result.put(name, copyMap(preferences(context, name).getAll()));
        return result;
    }

    private static Map<String, Object> copyMap(Map<String, ?> source) {
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, ?> entry : source.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Set) value = new HashSet<>((Set<?>) value);
            result.put(entry.getKey(), value);
        }
        return result;
    }

    private static void clearLogicalPreferences(FixtureContext context) {
        for (String name : PREFERENCES) {
            if ("nein-billing-secure".equals(name) || "nein-app-backup".equals(name)
                    || "nein-settings-backup".equals(name) || "nein-billing-backup".equals(name)) continue;
            preferences(context, name).edit().clear().commit();
        }
    }

    private static void resetBilling(FixtureContext context) throws Exception {
        BillingDb.closeInstance();
        delete(new File(context.getFilesDir(), "billing"));
        deleteDatabase(context);
        BillingDb.get(context).db();
    }

    private static void deleteDatabase(FixtureContext context) throws Exception {
        File database = BillingDb.databaseFile(context);
        delete(database);
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            delete(new File(database.getAbsolutePath() + suffix));
        }
    }

    private static void writeAttachment(FixtureContext context, String path, String content) throws Exception {
        File file = new File(BillingFiles.root(context), path);
        BillingFiles.writeEncrypted(context, new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), file);
    }

    private static String readAttachment(FixtureContext context, String path) throws Exception {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, path);
             InputStream input = new FileInputStream(plaintext.file());
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            copy(input, output);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String value(SQLiteDatabase db, String table, String column, String key, String wanted) {
        try (Cursor cursor = db.query(table, new String[]{column}, key + "=?", new String[]{wanted},
                null, null, null)) {
            check(cursor.moveToFirst(), "Expected isolated row is missing: " + wanted);
            return cursor.getString(0);
        }
    }

    private static void insert(SQLiteDatabase db, String table, String firstKey, String firstValue,
                               String secondKey, String secondValue) {
        ContentValues values = new ContentValues();
        values.put(firstKey, firstValue);
        values.put(secondKey, secondValue);
        check(db.insertOrThrow(table, null, values) > 0, "Cannot insert isolated test row");
    }

    private static SharedPreferences preferences(FixtureContext context, String name) {
        return SecureWalletPreferences.PREFS.equals(name)
                ? WalletBalances.preferences(context) : context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private static String readEntry(File archive, String wanted) throws Exception {
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry entry = zip.getEntry(wanted);
            check(entry != null, "Missing ZIP entry " + wanted);
            try (InputStream input = zip.getInputStream(entry); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                copy(input, output);
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void write(File file, String content) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create isolated fixture folder");
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    private static void copy(InputStream input, java.io.OutputStream output) throws Exception {
        byte[] buffer = new byte[16384];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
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

    private static final class FixtureContext extends ContextWrapper {
        final String id = UUID.randomUUID().toString();
        final File root;
        final File files;
        final File cache;
        final File noBackup;
        final File databases;
        final Context base;
        final Set<String> preferenceNames = new HashSet<>();

        FixtureContext(Context base) {
            super(base);
            this.base = base;
            root = new File(base.getNoBackupFilesDir(), "app-backup-instrumented-" + id);
            files = new File(root, "files");
            cache = new File(root, "cache");
            noBackup = new File(root, "no-backup");
            databases = new File(root, "databases");
            for (File directory : new File[]{files, cache, noBackup, databases}) {
                if (!directory.isDirectory() && !directory.mkdirs()) {
                    throw new IllegalStateException("Cannot create isolated backup fixture");
                }
            }
        }

        @Override public Context getApplicationContext() {
            return this;
        }

        @Override public File getFilesDir() {
            return files;
        }

        @Override public File getCacheDir() {
            return cache;
        }

        @Override public File getNoBackupFilesDir() {
            return noBackup;
        }

        @Override public File getDatabasePath(String name) {
            return new File(databases, name);
        }

        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            String isolated = preferenceName(name);
            preferenceNames.add(isolated);
            return base.getSharedPreferences(isolated, mode);
        }

        String preferenceName(String name) {
            return "app-backup-fixture-" + id + "-" + name;
        }

        void cleanup() throws Exception {
            for (String name : preferenceNames) base.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit();
            for (String name : PREFERENCES) {
                base.getSharedPreferences(preferenceName(name), Context.MODE_PRIVATE).edit().clear().commit();
            }
            delete(root);
        }
    }
}
