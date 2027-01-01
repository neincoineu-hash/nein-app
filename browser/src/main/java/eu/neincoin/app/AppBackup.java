package eu.neincoin.app;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

import eu.neincoin.app.billing.backup.AppBackupBilling;
import eu.neincoin.app.billing.backup.BackupCipher;
import eu.neincoin.app.billing.backup.BillingBackup;
import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

public final class AppBackup {
    public static final String FORMAT = "nein-full-app";
    public static final int VERSION = 1;

    private static final String BACKUP_PREFERENCES = "nein-app-backup";
    private static final String LAST_SUCCESSFUL_BACKUP = "last-successful-backup-at";
    private static final String JOURNAL_NAME = "app-backup-restore-journal.properties";
    private static final long MAX_ARCHIVE_BYTES = 513L * 1024L * 1024L;
    private static final int MIN_PASSWORD_CHARS = 12;
    private static final int MAX_PASSWORD_CHARS = 256;

    private static final int PHASE_JOURNAL = 0;
    private static final int PHASE_ROLLBACK_READY = 1;
    private static final int PHASE_PREPARED = 2;
    private static final int PHASE_PREFERENCES = 3;
    private static final int PHASE_OLD_FILES = 4;
    private static final int PHASE_NEW_FILES = 5;
    private static final int PHASE_OLD_DATABASE = 6;
    private static final int PHASE_NEW_DATABASE = 7;
    private static final int PHASE_COMMITTED = 8;

    private static boolean stagingCleaned;
    private static RestoreFaultInjector faultInjector;

    private AppBackup() {}

    public enum Kind {
        FULL,
        SETTINGS,
        BILLING
    }

    public static final class Result {
        public final Kind kind;
        public final int fileCount;
        public final int remappedPaths;
        public final int missingReferences;

        private Result(Kind kind, int fileCount, int remappedPaths, int missingReferences) {
            this.kind = kind;
            this.fileCount = fileCount;
            this.remappedPaths = remappedPaths;
            this.missingReferences = missingReferences;
        }
    }

    interface RestoreFaultInjector {
        void onPhase(int phase) throws IOException;
    }

    static final class SimulatedProcessDeath extends IOException {
        SimulatedProcessDeath(int phase) {
            super("Simulated process death at full-backup phase " + phase);
        }
    }

    public static synchronized File exportBackup(Context context, char[] password) throws IOException {
        validateNewPassword(password);
        Context app = context.getApplicationContext();
        recoverRestore(app);
        String id = UUID.randomUUID().toString();
        File staging = new File(app.getNoBackupFilesDir(), "app-backup-export-" + id);
        File plaintext = new File(staging, "plaintext");
        File manifest = new File(plaintext, AppBackupArchive.MANIFEST);
        File settings = new File(plaintext, AppBackupArchive.SETTINGS);
        File appState = new File(plaintext, AppBackupArchive.APP_STATE);
        File database = new File(plaintext, AppBackupArchive.DATABASE);
        File files = new File(plaintext, "files");
        File archive = new File(staging, "backup.zip");
        File outputDirectory = new File(app.getCacheDir(), "app-backup");
        File temporary = new File(outputDirectory, id + ".tmp");
        File output = new File(outputDirectory, "nein_full_app_"
                + new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date())
                + "-" + id.substring(0, 8) + ".neinbackup");
        try {
            if (!files.isDirectory() && !files.mkdirs()) throw new IOException("Cannot create full-backup staging");
            if (!outputDirectory.isDirectory() && !outputDirectory.mkdirs()) {
                throw new IOException("Cannot create full-backup storage");
            }
            long createdAt = System.currentTimeMillis();
            try {
                writeJson(settings, WalletSettingsBackup.createSnapshot(app));
                writeJson(appState, AppBackupState.createSnapshot(app));
                writeJson(manifest, createManifest(createdAt));
            } catch (JSONException error) {
                throw new IOException("Cannot create full-backup metadata", error);
            }
            AppBackupBilling.exportPortable(app, database, files);
            AppBackupArchive.writeZip(manifest, settings, appState, database, files, archive);
            BackupCipher.encrypt(archive, temporary, password);
            atomicMove(temporary, output);
            if (!app.getSharedPreferences(BACKUP_PREFERENCES, Context.MODE_PRIVATE).edit()
                    .putLong(LAST_SUCCESSFUL_BACKUP, createdAt).commit()) {
                throw new IOException("Cannot record full-backup timestamp");
            }
            return output;
        } finally {
            deleteQuietly(staging);
            deleteQuietly(temporary);
        }
    }

    public static long lastSuccessfulBackupAt(Context context) {
        return context.getSharedPreferences(BACKUP_PREFERENCES, Context.MODE_PRIVATE)
                .getLong(LAST_SUCCESSFUL_BACKUP, 0);
    }

    public static boolean isEncryptedBackup(Context context, Uri source) throws IOException {
        if (source == null) throw new IOException("Missing backup");
        try (InputStream input = context.getContentResolver().openInputStream(source)) {
            if (input == null) throw new IOException("Cannot open selected backup");
            return BackupCipher.isEncrypted(input);
        } catch (SecurityException error) {
            throw new IOException("Cannot read selected backup", error);
        }
    }

    public static synchronized Result validateBackup(Context context, Uri source, char[] password) throws IOException {
        if (source == null) throw new IOException("Missing backup");
        Context app = context.getApplicationContext();
        recoverRestore(app);
        File staging = newStaging(app, "validation");
        try {
            Decoded decoded = decode(app, source, staging, password);
            if (decoded.rawJson) {
                if (!decoded.encrypted) throw new IOException("Settings backup is not encrypted");
                WalletSettingsBackup.validateBackup(app, source, password);
                return new Result(Kind.SETTINGS, 0, 0, 0);
            }
            if (!AppBackupArchive.hasFullManifest(decoded.payload)) {
                BillingBackup.Result result = BillingBackup.validateBackup(app, source, password);
                return new Result(Kind.BILLING, result.fileCount, result.remappedPaths, result.missingReferences);
            }
            if (!decoded.encrypted) throw new IOException("Full-app backup is not encrypted");
            File incoming = new File(staging, "incoming");
            AppBackupArchive.Payload payload = AppBackupArchive.extractFull(decoded.payload, incoming);
            parseManifest(AppBackupArchive.readUtf8(payload.manifest, 16 * 1024));
            WalletSettingsBackup.parseSnapshot(AppBackupArchive.readUtf8(
                    payload.settings, WalletSettingsBackup.MAX_PLAINTEXT_BYTES));
            AppBackupState.parseSnapshot(AppBackupArchive.readUtf8(payload.appState, 1024 * 1024));
            AppBackupBilling.PortableResult billing = AppBackupBilling.validatePortable(payload.database, payload.files);
            return new Result(Kind.FULL, payload.fileCount, billing.remappedPaths, billing.missingReferences);
        } finally {
            deleteQuietly(staging);
        }
    }

    public static synchronized Result restoreBackup(Context context, Uri source, char[] password) throws IOException {
        if (source == null) throw new IOException("Missing backup");
        Context app = context.getApplicationContext();
        recoverRestore(app);
        File staging = newStaging(app, "restore");
        File journal = journal(app);
        boolean retainForRecovery = false;
        try {
            Decoded decoded = decode(app, source, staging, password);
            if (decoded.rawJson) {
                if (!decoded.encrypted) throw new IOException("Settings backup is not encrypted");
                WalletSettingsBackup.importBackup(app, source, password);
                return new Result(Kind.SETTINGS, 0, 0, 0);
            }
            if (!AppBackupArchive.hasFullManifest(decoded.payload)) {
                BillingBackup.Result result = BillingBackup.importBackup(app, source, password);
                return new Result(Kind.BILLING, result.fileCount, result.remappedPaths, result.missingReferences);
            }
            if (!decoded.encrypted) throw new IOException("Full-app backup is not encrypted");
            File incoming = new File(staging, "incoming");
            AppBackupArchive.Payload payload = AppBackupArchive.extractFull(decoded.payload, incoming);
            parseManifest(AppBackupArchive.readUtf8(payload.manifest, 16 * 1024));
            WalletSettingsBackup.Snapshot settings = WalletSettingsBackup.parseSnapshot(
                    AppBackupArchive.readUtf8(payload.settings, WalletSettingsBackup.MAX_PLAINTEXT_BYTES));
            JSONObject appState = AppBackupState.parseSnapshot(
                    AppBackupArchive.readUtf8(payload.appState, 1024 * 1024));
            AppBackupBilling.PortableResult billing = AppBackupBilling.validatePortable(payload.database, payload.files);
            Result result = new Result(Kind.FULL, payload.fileCount,
                    billing.remappedPaths, billing.missingReferences);
            restoreFull(app, staging, payload, settings, appState);
            return result;
        } catch (SimulatedProcessDeath error) {
            retainForRecovery = journal.isFile();
            throw error;
        } finally {
            retainForRecovery |= journal.isFile();
            if (!retainForRecovery) deleteQuietly(staging);
        }
    }

    public static synchronized void recoverRestore(Context context) throws IOException {
        Context app = context.getApplicationContext();
        recoverFullRestore(app);
        BillingBackup.recoverRestore(app);
    }

    private static void recoverFullRestore(Context app) throws IOException {
        cleanupStagingOnProcessStart(app);
        File journal = journal(app);
        if (!journal.isFile()) return;
        JournalState state = readJournal(app, journal);
        if (state.phase == PHASE_COMMITTED) {
            try {
                BillingDb.closeInstance();
                BillingDb.validateEncryptedDatabase(app, BillingDb.databaseFile(app));
                clearJournal(journal);
                deleteQuietly(state.directory);
                return;
            } catch (Exception error) {
                try {
                    rollback(app, state);
                    return;
                } catch (Exception rollbackError) {
                    IOException failure = new IOException("Cannot recover committed full-app restore", error);
                    failure.addSuppressed(rollbackError);
                    throw failure;
                }
            }
        }
        rollback(app, state);
    }

    private static void restoreFull(Context app, File staging, AppBackupArchive.Payload payload,
                                    WalletSettingsBackup.Snapshot settings, JSONObject appState) throws IOException {
        File database = BillingDb.databaseFile(app);
        File root = new File(app.getFilesDir(), "billing");
        boolean oldDatabaseExisted = database.exists();
        boolean oldFilesExisted = root.exists();
        if (oldDatabaseExisted && !database.isFile()) throw new IOException("Invalid current billing database");
        if (oldFilesExisted && !root.isDirectory()) throw new IOException("Invalid current billing attachment root");

        File rollbackPreferences = new File(staging, "rollback-preferences.json");
        File oldDatabase = new File(staging, "old-faktury.db");
        File oldFiles = new File(staging, "old-files");
        File newDatabase = new File(staging, "new-faktury.db");
        File newFiles = new File(staging, "new-files");
        File replacedDatabase = new File(staging, "replaced-faktury.db");
        File replacedFiles = new File(staging, "replaced-files");
        JournalState state = new JournalState(staging, oldDatabaseExisted, oldFilesExisted);
        AppBackupState.writeRollback(app, rollbackPreferences);
        writeJournal(app, PHASE_JOURNAL, state);
        try {
            injectFault(PHASE_JOURNAL);
            if (oldDatabaseExisted) {
                BillingDb.checkpoint(app);
                BillingDb.closeInstance();
                copyFile(database, oldDatabase);
                deleteDatabaseAuxiliariesQuietly(oldDatabase);
                injectFault(PHASE_JOURNAL);
            }
            if (oldFilesExisted) copyDirectory(root, oldFiles);
            injectFault(PHASE_JOURNAL);
            writeJournal(app, PHASE_ROLLBACK_READY, state);
            injectFault(PHASE_ROLLBACK_READY);

            AppBackupBilling.prepareEncrypted(app, payload.database, payload.files, newDatabase, newFiles);
            writeJournal(app, PHASE_PREPARED, state);
            injectFault(PHASE_PREPARED);

            WalletSettingsBackup.applySnapshot(app, settings);
            AppBackupState.applySnapshot(app, appState);
            writeJournal(app, PHASE_PREFERENCES, state);
            injectFault(PHASE_PREFERENCES);

            BillingDb.closeInstance();
            deleteDatabaseAuxiliaries(database);
            if (root.exists()) atomicMove(root, replacedFiles);
            writeJournal(app, PHASE_OLD_FILES, state);
            injectFault(PHASE_OLD_FILES);
            atomicMove(newFiles, root);
            writeJournal(app, PHASE_NEW_FILES, state);
            injectFault(PHASE_NEW_FILES);
            if (database.exists()) atomicMove(database, replacedDatabase);
            writeJournal(app, PHASE_OLD_DATABASE, state);
            injectFault(PHASE_OLD_DATABASE);
            atomicMove(newDatabase, database);
            writeJournal(app, PHASE_NEW_DATABASE, state);
            injectFault(PHASE_NEW_DATABASE);
            deleteDatabaseAuxiliaries(database);
            BillingDb.validateEncryptedDatabase(app, database);
            BillingDb.get(app).db();
            writeJournal(app, PHASE_COMMITTED, state);
            injectFault(PHASE_COMMITTED);
            recoverRestore(app);
        } catch (SimulatedProcessDeath error) {
            BillingDb.closeInstance();
            throw error;
        } catch (Exception error) {
            BillingDb.closeInstance();
            IOException failure = error instanceof IOException
                    ? (IOException) error : new IOException("Cannot restore full-app backup", error);
            try {
                recoverRestore(app);
            } catch (Exception recoveryError) {
                failure.addSuppressed(recoveryError);
            }
            throw failure;
        } finally {
            deleteDatabaseAuxiliariesQuietly(newDatabase);
            deleteDatabaseAuxiliariesQuietly(oldDatabase);
            deleteDatabaseAuxiliariesQuietly(replacedDatabase);
        }
    }

    private static void rollback(Context app, JournalState state) throws IOException {
        BillingDb.closeInstance();
        IOException failure = null;
        File database = BillingDb.databaseFile(app);
        File root = new File(app.getFilesDir(), "billing");
        File oldDatabase = new File(state.directory, "old-faktury.db");
        File oldFiles = new File(state.directory, "old-files");
        try {
            if (state.oldDatabaseExisted) {
                if (state.phase >= PHASE_ROLLBACK_READY && oldDatabase.isFile()) {
                    deleteDatabase(database);
                    atomicMove(oldDatabase, database);
                }
            } else {
                deleteDatabase(database);
            }
            if (state.oldFilesExisted) {
                if (state.phase >= PHASE_ROLLBACK_READY && oldFiles.isDirectory()) {
                    deleteRecursively(root);
                    atomicMove(oldFiles, root);
                }
            } else {
                deleteRecursively(root);
            }
            AppBackupState.restoreRollback(app, new File(state.directory, "rollback-preferences.json"));
            deleteDatabaseAuxiliaries(database);
            if (database.isFile()) BillingDb.validateEncryptedDatabase(app, database);
        } catch (Exception error) {
            failure = error instanceof IOException
                    ? (IOException) error : new IOException("Cannot roll back full-app restore", error);
        }
        if (failure == null) {
            clearJournal(journal(app));
            deleteQuietly(state.directory);
        } else {
            throw failure;
        }
    }

    private static JSONObject createManifest(long createdAt) throws JSONException {
        JSONObject manifest = new JSONObject();
        manifest.put("format", FORMAT);
        manifest.put("version", VERSION);
        manifest.put("createdAt", createdAt);
        manifest.put("settings", AppBackupArchive.SETTINGS);
        manifest.put("appState", AppBackupArchive.APP_STATE);
        manifest.put("database", AppBackupArchive.DATABASE);
        manifest.put("attachments", new JSONArray(Arrays.asList(BillingFiles.FOLDERS)));
        return manifest;
    }

    private static void parseManifest(String json) throws IOException {
        try {
            JSONObject manifest = new JSONObject(json);
            exactFields(manifest, "format", "version", "createdAt", "settings", "appState", "database", "attachments");
            if (!FORMAT.equals(manifest.getString("format"))) throw new IOException("Unknown full-backup format");
            if (!(manifest.get("version") instanceof Integer) || manifest.getInt("version") != VERSION) {
                throw new IOException("Unsupported full-backup version");
            }
            Object createdAt = manifest.get("createdAt");
            if (!(createdAt instanceof Integer) && !(createdAt instanceof Long)) {
                throw new IOException("Invalid full-backup timestamp");
            }
            if (((Number) createdAt).longValue() < 0) {
                throw new IOException("Invalid full-backup timestamp");
            }
            if (!AppBackupArchive.SETTINGS.equals(manifest.getString("settings"))
                    || !AppBackupArchive.APP_STATE.equals(manifest.getString("appState"))
                    || !AppBackupArchive.DATABASE.equals(manifest.getString("database"))) {
                throw new IOException("Invalid full-backup manifest paths");
            }
            JSONArray attachments = manifest.getJSONArray("attachments");
            if (attachments.length() != BillingFiles.FOLDERS.length) {
                throw new IOException("Invalid full-backup attachment manifest");
            }
            for (int index = 0; index < attachments.length(); index++) {
                if (!BillingFiles.FOLDERS[index].equals(attachments.getString(index))) {
                    throw new IOException("Invalid full-backup attachment manifest");
                }
            }
        } catch (JSONException | RuntimeException error) {
            throw new IOException("Malformed full-backup manifest", error);
        }
    }

    private static Decoded decode(Context app, Uri source, File staging, char[] password) throws IOException {
        File original = new File(staging, "original.archive");
        File decrypted = new File(staging, "decrypted.payload");
        copyUri(app, source, original);
        boolean encrypted;
        try (InputStream input = new FileInputStream(original)) {
            encrypted = BackupCipher.isEncrypted(input);
        }
        File payload = original;
        if (encrypted) {
            if (password == null) throw new IOException("Backup password is required");
            BackupCipher.decrypt(original, decrypted, password);
            payload = decrypted;
        }
        return new Decoded(payload, encrypted, isRawJson(payload));
    }

    private static boolean isRawJson(File file) throws IOException {
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            int value;
            do {
                value = input.read();
            } while (value == ' ' || value == '\t' || value == '\r' || value == '\n');
            return value == '{';
        }
    }

    private static File newStaging(Context app, String operation) throws IOException {
        File staging = new File(app.getNoBackupFilesDir(),
                "app-backup-" + operation + "-" + UUID.randomUUID());
        if (!staging.isDirectory() && !staging.mkdirs()) throw new IOException("Cannot create backup staging");
        return staging;
    }

    private static File journal(Context app) {
        return new File(app.getNoBackupFilesDir(), JOURNAL_NAME);
    }

    private static void writeJournal(Context app, int phase, JournalState state) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("version", "1");
        properties.setProperty("phase", String.valueOf(phase));
        properties.setProperty("id", state.directory.getName());
        properties.setProperty("oldDatabaseExisted", String.valueOf(state.oldDatabaseExisted));
        properties.setProperty("oldFilesExisted", String.valueOf(state.oldFilesExisted));
        File journal = journal(app);
        File temporary = new File(journal.getAbsolutePath() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary, false)) {
            properties.store(output, "NEIN unified full-app restore");
            output.flush();
            output.getFD().sync();
        }
        Files.move(temporary.toPath(), journal.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
    }

    private static JournalState readJournal(Context app, File journal) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = new FileInputStream(journal)) {
            properties.load(input);
        }
        if (!"1".equals(properties.getProperty("version"))) throw new IOException("Unsupported restore journal");
        String id = properties.getProperty("id", "");
        if (!id.matches("app-backup-restore-[0-9a-fA-F-]{36}")) throw new IOException("Unsafe restore journal");
        int phase;
        try {
            phase = Integer.parseInt(properties.getProperty("phase", "-1"));
        } catch (NumberFormatException error) {
            throw new IOException("Malformed restore journal", error);
        }
        if (phase < PHASE_JOURNAL || phase > PHASE_COMMITTED) throw new IOException("Invalid restore journal phase");
        File directory = new File(app.getNoBackupFilesDir(), id);
        return new JournalState(directory,
                Boolean.parseBoolean(properties.getProperty("oldDatabaseExisted")),
                Boolean.parseBoolean(properties.getProperty("oldFilesExisted")), phase);
    }

    private static void clearJournal(File journal) throws IOException {
        Files.deleteIfExists(journal.toPath());
        Files.deleteIfExists(new File(journal.getAbsolutePath() + ".tmp").toPath());
    }

    private static void cleanupStagingOnProcessStart(Context app) {
        if (stagingCleaned) return;
        stagingCleaned = true;
        String active = null;
        File journal = journal(app);
        if (journal.isFile()) {
            Properties properties = new Properties();
            try (InputStream input = new FileInputStream(journal)) {
                properties.load(input);
                active = properties.getProperty("id");
            } catch (IOException ignored) {
            }
        }
        File[] children = app.getNoBackupFilesDir().listFiles();
        if (children == null) return;
        for (File child : children) {
            if (!child.isDirectory() || child.getName().equals(active)) continue;
            if (child.getName().startsWith("app-backup-export-")
                    || child.getName().startsWith("app-backup-validation-")
                    || child.getName().startsWith("app-backup-restore-")) {
                deleteQuietly(child);
            }
        }
    }

    static void setRestoreFaultInjectorForTesting(RestoreFaultInjector injector) {
        faultInjector = injector;
    }

    private static void injectFault(int phase) throws IOException {
        RestoreFaultInjector injector = faultInjector;
        if (injector != null) injector.onPhase(phase);
    }

    private static void validateNewPassword(char[] password) {
        if (password == null || password.length < MIN_PASSWORD_CHARS) {
            throw new IllegalArgumentException("Password is too short");
        }
        if (password.length > MAX_PASSWORD_CHARS) throw new IllegalArgumentException("Password is too long");
    }

    private static void writeJson(File file, JSONObject value) throws IOException {
        write(file, value.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void write(File file, byte[] bytes) throws IOException {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create backup staging");
        try (FileOutputStream output = new FileOutputStream(file, false)) {
            output.write(bytes);
            output.flush();
            output.getFD().sync();
        }
    }

    private static void copyUri(Context context, Uri source, File destination) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(source);
             FileOutputStream output = new FileOutputStream(destination, false)) {
            if (input == null) throw new IOException("Cannot open selected backup");
            copy(input, output, MAX_ARCHIVE_BYTES);
            output.flush();
            output.getFD().sync();
        } catch (SecurityException error) {
            deleteQuietly(destination);
            throw new IOException("Cannot read selected backup", error);
        }
    }

    private static void copyFile(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create rollback folder");
        try (InputStream input = new BufferedInputStream(new FileInputStream(source));
             FileOutputStream output = new FileOutputStream(destination, false)) {
            copy(input, output, MAX_ARCHIVE_BYTES);
            output.flush();
            output.getFD().sync();
        }
    }

    private static void copyDirectory(File source, File destination) throws IOException {
        if (Files.isSymbolicLink(source.toPath())) throw new IOException("Symbolic links are not supported");
        if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot create rollback folder");
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Cannot read current billing attachments");
        Arrays.sort(children, (left, right) -> left.getName().compareTo(right.getName()));
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (Files.isSymbolicLink(child.toPath())) throw new IOException("Symbolic links are not supported");
            if (child.isDirectory()) copyDirectory(child, target);
            else if (child.isFile()) copyFile(child, target);
        }
    }

    private static long copy(InputStream input, OutputStream output, long maximum) throws IOException {
        byte[] buffer = new byte[16384];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maximum) throw new IOException("File exceeds the allowed size");
            output.write(buffer, 0, read);
        }
        return total;
    }

    private static void atomicMove(File source, File destination) throws IOException {
        Files.move(source.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE);
    }

    private static void deleteDatabase(File database) throws IOException {
        Files.deleteIfExists(database.toPath());
        deleteDatabaseAuxiliaries(database);
    }

    private static void deleteDatabaseAuxiliaries(File database) throws IOException {
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            Files.deleteIfExists(new File(database.getAbsolutePath() + suffix).toPath());
        }
    }

    private static void deleteDatabaseAuxiliariesQuietly(File database) {
        try {
            deleteDatabaseAuxiliaries(database);
        } catch (IOException ignored) {
        }
    }

    private static void deleteRecursively(File file) throws IOException {
        if (!file.exists()) return;
        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath())) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        Files.deleteIfExists(file.toPath());
    }

    private static void deleteQuietly(File file) {
        try {
            deleteRecursively(file);
        } catch (IOException ignored) {
        }
    }

    private static void exactFields(JSONObject object, String... expected) throws IOException {
        java.util.Set<String> wanted = new java.util.HashSet<>(Arrays.asList(expected));
        java.util.Set<String> actual = new java.util.HashSet<>();
        Iterator<String> keys = object.keys();
        while (keys.hasNext()) actual.add(keys.next());
        if (!wanted.equals(actual)) throw new IOException("Unexpected full-backup manifest schema");
    }

    private static final class Decoded {
        final File payload;
        final boolean encrypted;
        final boolean rawJson;

        Decoded(File payload, boolean encrypted, boolean rawJson) {
            this.payload = payload;
            this.encrypted = encrypted;
            this.rawJson = rawJson;
        }
    }

    private static final class JournalState {
        final File directory;
        final boolean oldDatabaseExisted;
        final boolean oldFilesExisted;
        final int phase;

        JournalState(File directory, boolean oldDatabaseExisted, boolean oldFilesExisted) {
            this(directory, oldDatabaseExisted, oldFilesExisted, PHASE_JOURNAL);
        }

        JournalState(File directory, boolean oldDatabaseExisted, boolean oldFilesExisted, int phase) {
            this.directory = directory;
            this.oldDatabaseExisted = oldDatabaseExisted;
            this.oldFilesExisted = oldFilesExisted;
            this.phase = phase;
        }
    }
}
