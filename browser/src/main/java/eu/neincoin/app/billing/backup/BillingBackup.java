package eu.neincoin.app.billing.backup;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import android.net.Uri;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class BillingBackup {
    private static final String DATABASE_NAME = "faktury.db";
    private static final int DATABASE_VERSION = 18;
    private static final String BACKUP_PREFERENCES = "nein-billing-backup";
    private static final String LAST_SUCCESSFUL_BACKUP = "last-successful-backup-at";
    private static final long MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L;
    private static final long MAX_EXTRACTED_BYTES = 1024L * 1024L * 1024L;
    private static final long MAX_FILE_BYTES = 256L * 1024L * 1024L;
    private static final long MAX_DATABASE_BYTES = 256L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_COMPRESSION_RATIO = 200;
    private static final String[] FOLDERS = BillingFiles.FOLDERS;
    private static final Set<String> FOLDER_SET = new HashSet<>(Arrays.asList(FOLDERS));
    private static final Map<String, String[]> SCHEMA = schema();
    private static boolean stagingCleaned;

    static {
        System.loadLibrary("sqlcipher");
    }

    private BillingBackup() {}

    public static final class Result {
        public final int fileCount;
        public final int remappedPaths;
        public final int missingReferences;

        private Result(int fileCount, int remappedPaths, int missingReferences) {
            this.fileCount = fileCount;
            this.remappedPaths = remappedPaths;
            this.missingReferences = missingReferences;
        }
    }

    public static synchronized File exportBackup(Context context, char[] password) throws IOException {
        if (password == null || password.length < 12) throw new IllegalArgumentException("Password is too short");
        Context app = context.getApplicationContext();
        recoverRestore(app);
        File staging = new File(app.getNoBackupFilesDir(), "billing-export-" + UUID.randomUUID());
        File snapshot = new File(staging, DATABASE_NAME);
        File files = new File(staging, "files");
        File archive = new File(staging, "backup.zip");
        File outputDirectory = new File(app.getCacheDir(), "billing-backup");
        File temporary = new File(outputDirectory, UUID.randomUUID() + ".tmp");
        File output = new File(outputDirectory, "faktury_zaloha_" +
                new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date()) + ".neinbackup");
        try {
            if (!staging.isDirectory() && !staging.mkdirs()) throw new IOException("Cannot create backup staging");
            if (!outputDirectory.isDirectory() && !outputDirectory.mkdirs()) {
                throw new IOException("Cannot create backup storage");
            }
            try {
                BillingDb.checkpoint(app);
                BillingDb.exportPlaintext(app, snapshot);
                BillingFiles.migrateAll(app);
                copyBillingFiles(app, BillingFiles.root(app), files);
            } catch (RuntimeException error) {
                throw new IOException("Cannot prepare portable billing data", error);
            }
            validateDatabase(snapshot);
            writeZip(snapshot, files, archive);
            BackupCipher.encrypt(archive, temporary, password);
            atomicMove(temporary, output);
            app.getSharedPreferences(BACKUP_PREFERENCES, Context.MODE_PRIVATE)
                    .edit().putLong(LAST_SUCCESSFUL_BACKUP, System.currentTimeMillis()).apply();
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
        try (InputStream input = context.getContentResolver().openInputStream(source)) {
            if (input == null) throw new IOException("Cannot open selected backup");
            return BackupCipher.isEncrypted(input);
        } catch (SecurityException error) {
            throw new IOException("Cannot read selected backup", error);
        }
    }

    public static synchronized Result validateBackup(Context context, Uri source) throws IOException {
        return validateBackup(context, source, null);
    }

    public static synchronized Result validateBackup(Context context, Uri source, char[] password)
            throws IOException {
        if (source == null) throw new IOException("Missing backup");
        Context app = context.getApplicationContext();
        File staging = new File(app.getNoBackupFilesDir(), "billing-validation-" + UUID.randomUUID());
        File original = new File(staging, "original.archive");
        File archive = new File(staging, "backup.zip");
        File incoming = new File(staging, "incoming");
        File incomingDatabase = new File(incoming, DATABASE_NAME);
        File incomingFiles = new File(incoming, "files");
        try {
            if (!incomingFiles.isDirectory() && !incomingFiles.mkdirs()) {
                throw new IOException("Cannot create validation staging");
            }
            copyUri(app, source, original);
            File zip = original;
            try (InputStream input = new FileInputStream(original)) {
                if (BackupCipher.isEncrypted(input)) {
                    if (password == null) throw new IOException("Backup password is required");
                    BackupCipher.decrypt(original, archive, password);
                    zip = archive;
                }
            }
            int fileCount = extractZip(zip, incomingDatabase, incomingFiles);
            migrateDatabase(incomingDatabase);
            validateDatabase(incomingDatabase);
            PathRemap remap = remapPaths(incomingDatabase, incomingFiles);
            validateDatabase(incomingDatabase);
            return new Result(fileCount, remap.remapped, remap.missing);
        } finally {
            deleteQuietly(staging);
        }
    }

    public static synchronized Result importBackup(Context context, Uri source) throws IOException {
        return importBackup(context, source, null);
    }

    public static synchronized Result importBackup(Context context, Uri source, char[] password) throws IOException {
        if (source == null) throw new IOException("Missing backup");
        Context app = context.getApplicationContext();
        recoverRestore(app);
        File staging = new File(app.getNoBackupFilesDir(), "billing-restore-" + UUID.randomUUID());
        File original = new File(staging, "original.archive");
        File archive = new File(staging, "backup.zip");
        File incoming = new File(staging, "incoming");
        File incomingDatabase = new File(incoming, DATABASE_NAME);
        File incomingFiles = new File(incoming, "files");
        File encrypted = new File(staging, "encrypted");
        File encryptedDatabase = new File(encrypted, DATABASE_NAME);
        File encryptedFiles = new File(encrypted, "files");
        try {
            if (!incomingFiles.isDirectory() && !incomingFiles.mkdirs()) {
                throw new IOException("Cannot create restore staging");
            }
            copyUri(app, source, original);
            File zip = original;
            try (InputStream input = new FileInputStream(original)) {
                if (BackupCipher.isEncrypted(input)) {
                    if (password == null) throw new IOException("Backup password is required");
                    BackupCipher.decrypt(original, archive, password);
                    zip = archive;
                }
            }
            int fileCount = extractZip(zip, incomingDatabase, incomingFiles);
            migrateDatabase(incomingDatabase);
            validateDatabase(incomingDatabase);
            PathRemap remap = remapPaths(incomingDatabase, incomingFiles);
            validateDatabase(incomingDatabase);

            BillingDb.get(app).db();
            BillingDb.encryptPlaintext(app, incomingDatabase, encryptedDatabase);
            BillingFiles.encryptTree(app, incomingFiles, encryptedFiles);
            BillingDb.validateEncryptedDatabase(app, encryptedDatabase);
            replaceCurrent(app, encryptedDatabase, encryptedFiles);
            return new Result(fileCount, remap.remapped, remap.missing);
        } finally {
            deleteQuietly(staging);
        }
    }

    private static void replaceCurrent(Context context, File incomingDatabase, File incomingFiles)
            throws IOException {
        recoverRestore(context);
        File database = BillingDb.databaseFile(context);
        File root = BillingFiles.root(context);
        String id = UUID.randomUUID().toString();
        File oldFiles = new File(root.getParentFile(), ".billing-restore-" + id + "-old");
        File newFiles = new File(root.getParentFile(), ".billing-restore-" + id + "-new");
        File oldDatabase = new File(database.getParentFile(), DATABASE_NAME + ".restore-" + id + "-old");
        File newDatabase = new File(database.getParentFile(), DATABASE_NAME + ".restore-" + id + "-new");
        boolean oldFilesMoved = false;
        boolean newFilesMoved = false;
        boolean oldDatabaseMoved = false;
        boolean newDatabaseMoved = false;
        boolean databaseExisted = database.isFile();
        boolean completed = false;
        boolean rollbackCompleted = false;
        try {
            try {
                BillingDb.checkpoint(context);
            } finally {
                BillingDb.closeInstance();
            }
            copyDirectory(incomingFiles, newFiles);
            copyFile(incomingDatabase, newDatabase, MAX_DATABASE_BYTES);
            writeRestoreJournal(context, 0, oldFiles, newFiles, oldDatabase, newDatabase);
            deleteDatabaseAuxiliaries(database);

            atomicMove(root, oldFiles);
            oldFilesMoved = true;
            writeRestoreJournal(context, 1, oldFiles, newFiles, oldDatabase, newDatabase);
            atomicMove(newFiles, root);
            newFilesMoved = true;
            writeRestoreJournal(context, 2, oldFiles, newFiles, oldDatabase, newDatabase);
            if (databaseExisted) {
                atomicMove(database, oldDatabase);
                oldDatabaseMoved = true;
                writeRestoreJournal(context, 3, oldFiles, newFiles, oldDatabase, newDatabase);
            }
            atomicMove(newDatabase, database);
            newDatabaseMoved = true;
            writeRestoreJournal(context, 4, oldFiles, newFiles, oldDatabase, newDatabase);
            BillingDb.validateEncryptedDatabase(context, database);
            BillingDb.get(context).db();
            completed = true;
        } catch (Exception failure) {
            BillingDb.closeInstance();
            IOException rollbackFailure = null;
            try {
                if (newDatabaseMoved) Files.deleteIfExists(database.toPath());
                if (oldDatabaseMoved) atomicMove(oldDatabase, database);
                if (newFilesMoved) deleteRecursively(root);
                if (oldFilesMoved) atomicMove(oldFiles, root);
                deleteDatabaseAuxiliaries(database);
                if (databaseExisted) BillingDb.validateEncryptedDatabase(context, database);
                BillingDb.get(context).db();
                rollbackCompleted = true;
            } catch (Exception rollbackError) {
                rollbackFailure = new IOException("Restore rollback failed", rollbackError);
            }
            IOException error = new IOException(rollbackCompleted
                    ? "Restore failed; previous billing data was retained"
                    : "Restore failed and rollback needs attention", failure);
            if (rollbackFailure != null) error.addSuppressed(rollbackFailure);
            throw error;
        } finally {
            deleteQuietly(newFiles);
            deleteQuietly(newDatabase);
            if (completed || rollbackCompleted) {
                deleteQuietly(oldFiles);
                deleteQuietly(oldDatabase);
                clearRestoreJournal(context);
            }
            deleteDatabaseAuxiliariesQuietly(newDatabase);
            deleteDatabaseAuxiliariesQuietly(oldDatabase);
        }
    }

    private static void cleanupStagingOnProcessStart(Context context) {
        if (stagingCleaned) return;
        stagingCleaned = true;
        File[] children = context.getNoBackupFilesDir().listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory() && (child.getName().startsWith("billing-export-")
                    || child.getName().startsWith("billing-restore-")
                    || child.getName().startsWith("billing-validation-"))) {
                deleteQuietly(child);
            }
        }
    }

    public static synchronized void recoverRestore(Context context) throws IOException {
        cleanupStagingOnProcessStart(context);
        File journal = new File(context.getNoBackupFilesDir(), "billing-restore-journal.properties");
        if (!journal.isFile()) return;
        Properties properties = new Properties();
        try (InputStream input = new FileInputStream(journal)) {
            properties.load(input);
        }
        File oldFiles = new File(properties.getProperty("oldFiles"));
        File newFiles = new File(properties.getProperty("newFiles"));
        File oldDatabase = new File(properties.getProperty("oldDatabase"));
        File newDatabase = new File(properties.getProperty("newDatabase"));
        int phase = Integer.parseInt(properties.getProperty("phase", "0"));
        File root = BillingFiles.root(context);
        File database = BillingDb.databaseFile(context);
        BillingDb.closeInstance();
        try {
            if (oldFiles.exists()) {
                if (root.exists()) deleteRecursively(root);
                atomicMove(oldFiles, root);
            }
            if (oldDatabase.exists()) {
                if (database.exists()) Files.deleteIfExists(database.toPath());
                atomicMove(oldDatabase, database);
            } else if (phase >= 4 && database.exists()) {
                Files.deleteIfExists(database.toPath());
            }
            deleteQuietly(newFiles);
            deleteQuietly(newDatabase);
            deleteDatabaseAuxiliaries(database);
            if (database.isFile()) BillingDb.validateEncryptedDatabase(context, database);
            BillingDb.get(context).db();
            clearRestoreJournal(context);
        } catch (Exception error) {
            BillingDb.closeInstance();
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Cannot recover interrupted billing restore", error);
        }
    }

    private static void writeRestoreJournal(Context context, int phase, File oldFiles, File newFiles,
                                            File oldDatabase, File newDatabase) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("phase", String.valueOf(phase));
        properties.setProperty("oldFiles", oldFiles.getAbsolutePath());
        properties.setProperty("newFiles", newFiles.getAbsolutePath());
        properties.setProperty("oldDatabase", oldDatabase.getAbsolutePath());
        properties.setProperty("newDatabase", newDatabase.getAbsolutePath());
        File journal = new File(context.getNoBackupFilesDir(), "billing-restore-journal.properties");
        File temporary = new File(journal.getAbsolutePath() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary, false)) {
            properties.store(output, "billing restore");
            output.flush();
            output.getFD().sync();
        }
        Files.move(temporary.toPath(), journal.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
    }

    private static void clearRestoreJournal(Context context) {
        File journal = new File(context.getNoBackupFilesDir(), "billing-restore-journal.properties");
        if (journal.exists()) journal.delete();
    }

    private static int extractZip(File archive, File database, File files) throws IOException {
        int fileCount = 0;
        boolean databaseSeen = false;
        Set<String> names = new HashSet<>();
        try (ZipFile zip = new ZipFile(archive)) {
            if (zip.size() > MAX_ENTRIES) throw new IOException("Backup has too many entries");
            long total = 0;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = safeEntryName(entry.getName(), entry.isDirectory());
                if (!names.add(name)) throw new IOException("Duplicate backup entry");
                long size = entry.getSize();
                long compressed = entry.getCompressedSize();
                if (size > MAX_FILE_BYTES || size > MAX_EXTRACTED_BYTES - total) {
                    throw new IOException("Backup entry is too large");
                }
                if (size >= 0) total += size;
                if (size > 1024 && compressed >= 0 && size > compressed * (long) MAX_COMPRESSION_RATIO) {
                    throw new IOException("Backup compression ratio is unsafe");
                }
                if (entry.isDirectory()) continue;
                if (DATABASE_NAME.equals(name)) {
                    if (databaseSeen || size > MAX_DATABASE_BYTES) throw new IOException("Invalid backup database");
                    databaseSeen = true;
                } else {
                    checkBillingPath(name);
                    fileCount++;
                }
            }
            if (!databaseSeen) throw new IOException("Backup database is missing");

            entries = zip.entries();
            long extractedTotal = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = safeEntryName(entry.getName(), false);
                File destination = DATABASE_NAME.equals(name) ? database : new File(files, name);
                File parent = destination.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot extract backup");
                String canonicalParent = parent.getCanonicalPath();
                String allowedParent = destination.equals(database)
                        ? incomingParent(database) : files.getCanonicalPath();
                if (!canonicalParent.startsWith(allowedParent + File.separator)
                        && !canonicalParent.equals(allowedParent)) {
                    throw new IOException("Unsafe backup destination");
                }
                long maximum = Math.min(destination.equals(database) ? MAX_DATABASE_BYTES : MAX_FILE_BYTES,
                        MAX_EXTRACTED_BYTES - extractedTotal);
                try (InputStream input = new BufferedInputStream(zip.getInputStream(entry));
                     FileOutputStream output = new FileOutputStream(destination)) {
                    long written = copy(input, output, maximum);
                    extractedTotal += written;
                    if (entry.getSize() >= 0 && written != entry.getSize()) {
                        throw new IOException("Truncated backup entry");
                    }
                }
            }
        } catch (IllegalArgumentException error) {
            throw new IOException("Malformed backup ZIP", error);
        }
        return fileCount;
    }

    private static String incomingParent(File database) throws IOException {
        return database.getParentFile().getCanonicalPath();
    }

    private static String safeEntryName(String name, boolean directory) throws IOException {
        if (name == null || name.isEmpty() || name.length() > 512 || name.indexOf('\0') >= 0
                || name.indexOf('\\') >= 0 || name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
            throw new IOException("Unsafe backup entry name");
        }
        String normalized = directory && name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        if (normalized.isEmpty()) throw new IOException("Unexpected backup entry");
        String[] parts = normalized.split("/", -1);
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new IOException("Unsafe backup entry path");
            }
        }
        if (directory) {
            if (!FOLDER_SET.contains(parts[0])) throw new IOException("Unexpected backup directory");
        } else if (!DATABASE_NAME.equals(normalized)) {
            checkBillingPath(normalized);
        }
        return normalized;
    }

    private static void checkBillingPath(String path) throws IOException {
        String[] parts = path.split("/", -1);
        if (parts.length < 2 || !FOLDER_SET.contains(parts[0])) {
            throw new IOException("Unexpected billing backup entry");
        }
    }

    private static PathRemap remapPaths(File database, File files) throws IOException {
        PathRemap result = new PathRemap();
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(database.getAbsolutePath(), "", null,
                    SQLiteDatabase.OPEN_READWRITE, null);
            db.beginTransaction();
            remapTable(db, files, "invoices", "pdfPath", result);
            remapTable(db, files, "expenses", "imagePath", result);
            remapTable(db, files, "documents", "imagePath", result);
            db.setTransactionSuccessful();
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Cannot migrate billing file paths", error);
        } finally {
            if (db != null) {
                try {
                    if (db.inTransaction()) db.endTransaction();
                } finally {
                    db.close();
                }
            }
            deleteDatabaseAuxiliaries(database);
        }
        return result;
    }

    private static void remapTable(SQLiteDatabase db, File files, String table, String column,
                                   PathRemap result) throws IOException {
        List<PathUpdate> updates = new ArrayList<>();
        try (Cursor cursor = db.rawQuery("SELECT id, " + column + " FROM " + table, null)) {
            while (cursor.moveToNext()) {
                if (cursor.isNull(1)) continue;
                String stored = cursor.getString(1);
                if (stored == null || stored.isEmpty()) continue;
                String mapped = remapPath(stored);
                File referenced = new File(files, mapped);
                String root = files.getCanonicalPath() + File.separator;
                if (!referenced.getCanonicalPath().startsWith(root)) {
                    throw new IOException("Unsafe billing file reference");
                }
                if (!referenced.isFile()) result.missing++;
                if (!stored.equals(mapped)) {
                    updates.add(new PathUpdate(cursor.getLong(0), mapped));
                    result.remapped++;
                }
            }
        }
        for (PathUpdate update : updates) {
            ContentValues values = new ContentValues();
            values.put(column, update.path);
            db.update(table, values, "id=?", new String[]{String.valueOf(update.id)});
        }
    }

    private static String remapPath(String stored) throws IOException {
        if (stored.indexOf('\0') >= 0) throw new IOException("Invalid billing file reference");
        String normalized = stored.replace('\\', '/');
        String candidate = null;
        for (String folder : FOLDERS) {
            String marker = "/" + folder + "/";
            int index = normalized.lastIndexOf(marker);
            if (index < 0) continue;
            String mapped = normalized.substring(index + 1);
            if (candidate == null || mapped.length() < candidate.length()) candidate = mapped;
        }
        if (candidate == null) {
            candidate = normalized;
            while (candidate.startsWith("./")) candidate = candidate.substring(2);
        }
        if (candidate.startsWith("/") || candidate.matches("^[A-Za-z]:.*")) {
            throw new IOException("Cannot migrate absolute billing file reference");
        }
        String[] parts = candidate.split("/", -1);
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new IOException("Unsafe billing file reference");
            }
        }
        checkBillingPath(candidate);
        return candidate;
    }

    private static void migrateDatabase(File file) throws IOException {
        if (!file.isFile() || file.length() > MAX_DATABASE_BYTES) throw new IOException("Invalid database size");
        validateDatabaseHeader(file);
        try {
            BillingDb.migratePlaintextBackup(file);
        } finally {
            deleteDatabaseAuxiliaries(file);
        }
    }

    private static void validateDatabase(File file) throws IOException {
        if (!file.isFile() || file.length() > MAX_DATABASE_BYTES) throw new IOException("Invalid database size");
        validateDatabaseHeader(file);
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(file.getAbsolutePath(), "", null,
                    SQLiteDatabase.OPEN_READONLY, null);
            try (Cursor cursor = db.rawQuery("PRAGMA user_version", null)) {
                if (!cursor.moveToFirst() || cursor.getInt(0) != DATABASE_VERSION) {
                    throw new IOException("Unsupported billing database version");
                }
            }
            boolean integrityChecked = false;
            try (Cursor cursor = db.rawQuery("PRAGMA integrity_check", null)) {
                while (cursor.moveToNext()) {
                    integrityChecked = true;
                    if (!"ok".equalsIgnoreCase(cursor.getString(0))) {
                        throw new IOException("Billing database integrity check failed");
                    }
                }
            }
            if (!integrityChecked) throw new IOException("Billing database integrity check returned no result");
            for (Map.Entry<String, String[]> table : SCHEMA.entrySet()) {
                try (Cursor cursor = db.rawQuery("SELECT type FROM sqlite_master WHERE name=?", 
                        new String[]{table.getKey()})) {
                    if (!cursor.moveToFirst() || !"table".equals(cursor.getString(0))) {
                        throw new IOException("Billing database table is missing: " + table.getKey());
                    }
                }
                Set<String> columns = new HashSet<>();
                try (Cursor cursor = db.rawQuery("PRAGMA table_info(" + table.getKey() + ")", null)) {
                    int name = cursor.getColumnIndexOrThrow("name");
                    while (cursor.moveToNext()) columns.add(cursor.getString(name));
                }
                for (String column : table.getValue()) {
                    if (!columns.contains(column)) {
                        throw new IOException("Billing database column is missing: " + table.getKey() + "." + column);
                    }
                }
            }
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Malformed billing database", error);
        } finally {
            if (db != null) db.close();
        }
    }

    private static void validateDatabaseHeader(File file) throws IOException {
        if (file.length() < 100) throw new IOException("Billing database is too small");
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            byte[] header = new byte[18];
            input.readFully(header);
            byte[] signature = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
            for (int index = 0; index < signature.length; index++) {
                if (header[index] != signature[index]) throw new IOException("Invalid SQLite database header");
            }
            int encodedPageSize = ((header[16] & 0xff) << 8) | (header[17] & 0xff);
            int pageSize = encodedPageSize == 1 ? 65536 : encodedPageSize;
            if (pageSize < 512 || pageSize > 65536 || (pageSize & (pageSize - 1)) != 0
                    || file.length() % pageSize != 0) {
                throw new IOException("Invalid SQLite database layout");
            }
        }
    }

    private static void writeZip(File database, File files, File output) throws IOException {
        try (FileOutputStream fileOutput = new FileOutputStream(output);
             BufferedOutputStream buffered = new BufferedOutputStream(fileOutput);
             ZipOutputStream zip = new ZipOutputStream(buffered)) {
            addZipEntry(zip, database, DATABASE_NAME);
            List<File> entries = new ArrayList<>();
            collectFiles(files, entries);
            Collections.sort(entries, (left, right) -> left.getAbsolutePath().compareTo(right.getAbsolutePath()));
            for (File file : entries) {
                String name = relative(files, file);
                checkBillingPath(name);
                addZipEntry(zip, file, name);
            }
        }
    }

    private static void addZipEntry(ZipOutputStream zip, File file, String name) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(file.lastModified());
        zip.putNextEntry(entry);
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            copy(input, zip, Long.MAX_VALUE);
        }
        zip.closeEntry();
    }

    private static void copyBillingFiles(Context context, File source, File destination) throws IOException {
        if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot stage billing files");
        for (String folder : FOLDERS) {
            File directory = new File(source, folder);
            if (directory.exists()) BillingFiles.decryptTree(context, directory, new File(destination, folder));
        }
    }

    private static void copyDirectory(File source, File destination) throws IOException {
        if (Files.isSymbolicLink(source.toPath())) throw new IOException("Symbolic links are not supported");
        if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot create staging folder");
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Cannot read billing folder");
        Arrays.sort(children, (left, right) -> left.getName().compareTo(right.getName()));
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (Files.isSymbolicLink(child.toPath())) throw new IOException("Symbolic links are not supported");
            if (child.isDirectory()) copyDirectory(child, target);
            else if (child.isFile()) copyFile(child, target, Long.MAX_VALUE);
        }
    }

    private static void collectFiles(File directory, List<File> output) {
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) collectFiles(child, output);
            else if (child.isFile()) output.add(child);
        }
    }

    private static void copyUri(Context context, Uri source, File destination) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(source)) {
            if (input == null) throw new IOException("Cannot open selected backup");
            try (FileOutputStream output = new FileOutputStream(destination)) {
                copy(input, output, MAX_ARCHIVE_BYTES);
            }
        } catch (SecurityException error) {
            throw new IOException("Cannot read selected backup", error);
        }
    }

    private static void copyFile(File source, File destination, long maximum) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create destination folder");
        try (InputStream input = new BufferedInputStream(new FileInputStream(source));
             FileOutputStream output = new FileOutputStream(destination)) {
            copy(input, output, maximum);
            output.getFD().sync();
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

    private static String relative(File root, File file) throws IOException {
        String base = root.getCanonicalPath() + File.separator;
        String path = file.getCanonicalPath();
        if (!path.startsWith(base)) throw new IOException("File is outside backup staging");
        return path.substring(base.length()).replace(File.separatorChar, '/');
    }

    private static Map<String, String[]> schema() {
        Map<String, String[]> schema = new LinkedHashMap<>();
        schema.put("employers", new String[]{"id", "name", "street", "city", "country", "ico", "dic", "icDph",
                "stNrDe", "email", "reverseCharge", "archived", "dueDays", "defProject", "defDescription", "defPlace"});
        schema.put("invoices", new String[]{"id", "number", "year", "issueDate", "dueDate", "employerId",
                "project", "description", "place", "dateFrom", "dateTo", "amount", "currency", "vatRate", "vatCategory", "pdfPath",
                "cryptoRecipient", "cryptoAsset", "cryptoAmount", "cryptoRate", "cryptoRateCurrency",
                "cryptoRateSource", "cryptoRateAt", "paymentReference", "paid", "paymentSignature", "paidAt"});
        schema.put("expenses", new String[]{"id", "title", "date", "amount", "currency", "excluded", "category", "imagePath"});
        schema.put("insurance", new String[]{"id", "type", "year", "month", "amount"});
        schema.put("settings", new String[]{"key", "value"});
        schema.put("custom_items", new String[]{"id", "name", "amount"});
        schema.put("documents", new String[]{"id", "title", "date", "imagePath"});
        schema.put("work_days", new String[]{"id", "date", "hours"});
        return schema;
    }

    private static final class PathUpdate {
        final long id;
        final String path;

        PathUpdate(long id, String path) {
            this.id = id;
            this.path = path;
        }
    }

    private static final class PathRemap {
        int remapped;
        int missing;
    }
}
