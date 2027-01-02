package eu.neincoin.app.billing.data;

import android.content.Context;
import android.database.Cursor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import net.zetetic.database.sqlcipher.SQLiteDatabase;
import net.zetetic.database.sqlcipher.SQLiteOpenHelper;

import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class BillingDb extends SQLiteOpenHelper {
    private static final String NAME = "faktury.db";
    private static final int VERSION = 18;
    private static final byte[] PLAINTEXT_HEADER = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
    private static final String[] AUXILIARY_SUFFIXES = {"-wal", "-shm", "-journal"};
    private static final String[] REQUIRED_TABLES = {"employers", "invoices", "expenses", "insurance",
            "settings", "custom_items", "documents", "work_days"};
    private static final net.zetetic.database.DatabaseErrorHandler PRESERVE_DATA = (database, error) -> {};
    private static BillingDb instance;

    private final Context application;
    private final String passphrase;

    private BillingDb(Context context, String passphrase) {
        super(context.getApplicationContext(), NAME, passphrase, null, VERSION,
                0, PRESERVE_DATA, null, false);
        application = context.getApplicationContext();
        this.passphrase = passphrase;
    }

    public static synchronized BillingDb get(Context context) {
        if (instance == null) {
            Context application = context.getApplicationContext();
            System.loadLibrary("sqlcipher");
            File database = databaseFile(application);
            boolean encryptedData = hasEncryptedData(application, database);
            BillingKeys.Secrets secrets = BillingKeys.load(application, !encryptedData);
            String passphrase = secrets.databasePassphrase();
            secrets.clear();
            try {
                migratePlaintext(application, database, passphrase);
                instance = new BillingDb(application, passphrase);
            } catch (RuntimeException error) {
                throw error;
            } catch (Exception error) {
                throw new IllegalStateException("Cannot open encrypted billing database", error);
            }
        }
        return instance;
    }

    public static synchronized void closeInstance() {
        if (instance != null) {
            instance.close();
            instance = null;
        }
    }

    public SQLiteDatabase db() {
        SQLiteDatabase database = getWritableDatabase();
        cleanupMigrationArtifacts();
        return database;
    }

    public static File databaseFile(Context context) {
        return context.getDatabasePath(NAME);
    }

    public static void checkpoint(Context context) {
        SQLiteDatabase db = get(context).db();
        db.rawQuery("PRAGMA wal_checkpoint(FULL)", null).close();
    }

    public static synchronized void exportPlaintext(Context context, File destination) throws IOException {
        prepareExportFile(destination);
        SQLiteDatabase db = get(context).db();
        try {
            db.execSQL("ATTACH DATABASE '" + sqlString(destination.getAbsolutePath())
                    + "' AS portable KEY ''");
            try {
                try (Cursor cursor = db.rawQuery("SELECT sqlcipher_export('portable')", null)) {
                    if (!cursor.moveToFirst()) throw new IOException("Plaintext database export failed");
                }
                db.execSQL("PRAGMA portable.user_version = " + VERSION);
            } finally {
                db.execSQL("DETACH DATABASE portable");
            }
            fsync(destination);
        } catch (IOException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IOException("Cannot export plaintext billing database", error);
        }
    }

    public static void migratePlaintextBackup(File file) throws IOException {
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(file.getAbsolutePath(), "", null,
                    SQLiteDatabase.OPEN_READWRITE, null);
            int oldVersion = userVersion(db);
            if (oldVersion < 1 || oldVersion > VERSION) {
                throw new IOException("Unsupported portable database version: " + oldVersion);
            }
            if (oldVersion == VERSION) return;
            db.beginTransaction();
            try {
                upgrade(db, oldVersion, VERSION);
                setUserVersion(db, VERSION);
                checkIntegrity(db);
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Cannot migrate portable billing database", error);
        } finally {
            if (db != null) db.close();
        }
    }

    public static synchronized void encryptPlaintext(Context context, File source, File destination)
            throws IOException {
        prepareExportFile(destination);
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(source.getAbsolutePath(), "", null,
                    SQLiteDatabase.OPEN_READWRITE, null);
            if (userVersion(db) != VERSION) throw new IOException("Unsupported portable database version");
            checkIntegrity(db);
            SQLiteDatabase.openOrCreateDatabase(destination, get(context).passphrase, null, null).close();
            db.execSQL("ATTACH DATABASE '" + sqlString(destination.getAbsolutePath())
                    + "' AS restored KEY '" + get(context).passphrase + "'");
            try {
                try (Cursor cursor = db.rawQuery("SELECT sqlcipher_export('restored')", null)) {
                    if (!cursor.moveToFirst()) throw new IOException("Database encryption failed");
                }
                db.execSQL("PRAGMA restored.user_version = " + VERSION);
            } finally {
                db.execSQL("DETACH DATABASE restored");
            }
            db.close();
            db = null;
            fsync(destination);
            validateEncryptedDatabase(context, destination);
        } catch (IOException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IOException("Cannot encrypt restored billing database", error);
        } finally {
            if (db != null) db.close();
        }
    }

    public static void validateEncryptedDatabase(Context context, File file) throws IOException {
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(file.getAbsolutePath(), get(context).passphrase, null,
                    SQLiteDatabase.OPEN_READONLY, null);
            if (userVersion(db) != VERSION) throw new IOException("Encrypted database has the wrong version");
            checkIntegrity(db);
        } catch (IOException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IOException("Cannot authenticate encrypted billing database", error);
        } finally {
            if (db != null) db.close();
        }
    }

    private static void prepareExportFile(File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Cannot create portable database folder");
        }
        deleteDatabase(destination);
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(false);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        create(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        upgrade(db, oldVersion, newVersion);
    }

    private static boolean hasEncryptedData(Context context, File database) {
        try {
            if (hasContent(database)) return !hasPlaintextHeader(database);
            for (String suffix : AUXILIARY_SUFFIXES) {
                if (hasContent(new File(database.getAbsolutePath() + suffix))) return true;
            }
            File migration = migrationDirectory(context);
            return hasContent(new File(migration, "rollback.db"))
                    && !hasContent(database);
        } catch (IOException error) {
            throw new IllegalStateException("Cannot inspect billing database", error);
        }
    }

    private static boolean hasContent(File file) {
        return file.isFile() && file.length() > 0;
    }

    private static boolean hasPlaintextHeader(File file) throws IOException {
        if (!file.isFile() || file.length() == 0) return false;
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            byte[] header = new byte[PLAINTEXT_HEADER.length];
            input.readFully(header);
            return Arrays.equals(PLAINTEXT_HEADER, header);
        }
    }

    private static File migrationDirectory(Context context) {
        File directory = new File(context.getNoBackupFilesDir(), "billing-db-migration");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("Cannot create billing migration storage");
        }
        return directory;
    }

    private static void migratePlaintext(Context context, File database, String passphrase) throws Exception {
        if (!hasContent(database) || !hasPlaintextHeader(database)) return;
        closeInstance();
        checkpointPlaintext(database);

        File directory = migrationDirectory(context);
        File working = new File(directory, "working-plaintext.db");
        File staging = new File(directory, "staging-encrypted.db");
        File rollback = new File(directory, "rollback.db");
        deleteDatabase(working);
        deleteDatabase(staging);
        copyFile(database, working);
        fsync(working);

        Snapshot expected;
        SQLiteDatabase source = null;
        SQLiteDatabase target = null;
        File[] auxiliaryBackups = new File[AUXILIARY_SUFFIXES.length];
        boolean replaced = false;
        boolean retainRollback = false;
        try {
            source = SQLiteDatabase.openDatabase(working.getAbsolutePath(), "", null,
                    SQLiteDatabase.OPEN_READWRITE, null);
            int oldVersion = userVersion(source);
            if (oldVersion < 0 || oldVersion > VERSION) {
                throw new IOException("Unsupported plaintext billing database version: " + oldVersion);
            }
            source.beginTransaction();
            try {
                if (oldVersion == 0) create(source);
                else if (oldVersion < VERSION) upgrade(source, oldVersion, VERSION);
                setUserVersion(source, VERSION);
                source.setTransactionSuccessful();
            } finally {
                source.endTransaction();
            }
            checkIntegrity(source);
            expected = Snapshot.capture(source);

            SQLiteDatabase.openOrCreateDatabase(staging, passphrase, null, null).close();
            source.execSQL("ATTACH DATABASE '" + sqlString(staging.getAbsolutePath())
                    + "' AS encrypted KEY '" + passphrase + "'");
            try {
                try (Cursor ignored = source.rawQuery("SELECT sqlcipher_export('encrypted')", null)) {
                    if (!ignored.moveToFirst()) throw new IOException("SQLCipher export returned no result");
                }
                source.execSQL("PRAGMA encrypted.user_version = " + VERSION);
            } finally {
                source.execSQL("DETACH DATABASE encrypted");
            }
            source.close();
            source = null;

            target = SQLiteDatabase.openDatabase(staging.getAbsolutePath(), passphrase, null,
                    SQLiteDatabase.OPEN_READONLY, null);
            validateMigrated(target, expected);
            target.close();
            target = null;
            fsync(staging);

            copyFile(database, rollback);
            fsync(rollback);
            fsyncDirectory(database.getParentFile());
            moveAuxiliariesAside(database, directory, auxiliaryBackups);
            try {
                Os.rename(staging.getAbsolutePath(), database.getAbsolutePath());
                replaced = true;
                fsync(database);
                fsyncDirectory(database.getParentFile());
                target = SQLiteDatabase.openDatabase(database.getAbsolutePath(), passphrase, null,
                        SQLiteDatabase.OPEN_READONLY, null);
                validateMigrated(target, expected);
                target.close();
                target = null;
            } catch (Exception failure) {
                if (replaced) {
                    try {
                        Os.rename(rollback.getAbsolutePath(), database.getAbsolutePath());
                        fsync(database);
                        fsyncDirectory(database.getParentFile());
                    } catch (Exception rollbackFailure) {
                        retainRollback = true;
                        failure.addSuppressed(rollbackFailure);
                    }
                }
                throw failure;
            }
            deleteDatabase(rollback);
            for (File backup : auxiliaryBackups) deleteQuietly(backup);
        } catch (Exception failure) {
            try {
                restoreAuxiliaries(database, auxiliaryBackups);
            } catch (Exception auxiliaryFailure) {
                retainRollback = true;
                failure.addSuppressed(auxiliaryFailure);
            }
            throw failure;
        } finally {
            if (source != null) source.close();
            if (target != null) target.close();
            deleteDatabase(working);
            deleteDatabase(staging);
            if (!retainRollback) deleteQuietly(rollback);
        }
    }

    private static void checkpointPlaintext(File database) throws IOException {
        android.database.sqlite.SQLiteDatabase db = null;
        try {
            db = android.database.sqlite.SQLiteDatabase.openDatabase(database.getAbsolutePath(), null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READWRITE);
            try (Cursor cursor = db.rawQuery("PRAGMA wal_checkpoint(FULL)", null)) {
                if (!cursor.moveToFirst() || cursor.getInt(0) != 0) {
                    throw new IOException("Cannot checkpoint plaintext billing database");
                }
            }
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Cannot read plaintext billing database", error);
        } finally {
            if (db != null) db.close();
        }
    }

    private static void validateMigrated(SQLiteDatabase db, Snapshot expected) throws IOException {
        if (userVersion(db) != VERSION) throw new IOException("Migrated billing database has the wrong version");
        checkIntegrity(db);
        Snapshot actual = Snapshot.capture(db);
        if (!expected.objects.equals(actual.objects)) {
            throw new IOException("Migrated billing database schema differs");
        }
        if (!expected.counts.equals(actual.counts)) {
            throw new IOException("Migrated billing database row counts differ");
        }
        for (String table : REQUIRED_TABLES) {
            if (!actual.counts.containsKey(table)) throw new IOException("Missing billing table: " + table);
        }
    }

    private static int userVersion(SQLiteDatabase db) throws IOException {
        try (Cursor cursor = db.rawQuery("PRAGMA user_version", null)) {
            if (!cursor.moveToFirst()) throw new IOException("Cannot read billing database version");
            return cursor.getInt(0);
        }
    }

    private static void setUserVersion(SQLiteDatabase db, int version) {
        db.execSQL("PRAGMA user_version = " + version);
    }

    private static void checkIntegrity(SQLiteDatabase db) throws IOException {
        boolean result = false;
        try (Cursor cursor = db.rawQuery("PRAGMA integrity_check", null)) {
            while (cursor.moveToNext()) {
                result = true;
                if (!"ok".equalsIgnoreCase(cursor.getString(0))) {
                    throw new IOException("Billing database integrity check failed");
                }
            }
        }
        if (!result) throw new IOException("Billing database integrity check returned no result");
    }

    private static void moveAuxiliariesAside(File database, File directory, File[] backups) throws Exception {
        for (int index = 0; index < AUXILIARY_SUFFIXES.length; index++) {
            String suffix = AUXILIARY_SUFFIXES[index];
            File source = new File(database.getAbsolutePath() + suffix);
            File backup = new File(directory, "rollback.db" + suffix);
            deleteQuietly(backup);
            if (source.exists()) {
                Os.rename(source.getAbsolutePath(), backup.getAbsolutePath());
                backups[index] = backup;
            }
        }
        fsyncDirectory(directory);
        fsyncDirectory(database.getParentFile());
    }

    private static void restoreAuxiliaries(File database, File[] backups) throws Exception {
        for (int index = 0; index < backups.length; index++) {
            File backup = backups[index];
            if (backup == null || !backup.exists()) continue;
            File destination = new File(database.getAbsolutePath() + AUXILIARY_SUFFIXES[index]);
            if (destination.exists() && !destination.delete()) {
                throw new IOException("Cannot replace billing database auxiliary file");
            }
            Os.rename(backup.getAbsolutePath(), destination.getAbsolutePath());
        }
        fsyncDirectory(database.getParentFile());
    }

    private static void copyFile(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create migration directory");
        try (InputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(destination, false)) {
            byte[] buffer = new byte[32768];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            output.flush();
            output.getFD().sync();
        }
    }

    private static void fsync(File file) throws IOException {
        try (FileOutputStream output = new FileOutputStream(file, true)) {
            output.getFD().sync();
        }
    }

    private static void fsyncDirectory(File directory) throws IOException {
        FileDescriptor descriptor;
        try {
            descriptor = Os.open(directory.getAbsolutePath(), OsConstants.O_RDONLY, 0);
        } catch (ErrnoException error) {
            throw new IOException("Cannot open billing database directory", error);
        }
        try {
            Os.fsync(descriptor);
        } catch (ErrnoException error) {
            throw new IOException("Cannot sync billing database directory", error);
        } finally {
            try {
                Os.close(descriptor);
            } catch (ErrnoException ignored) {
            }
        }
    }

    private static String sqlString(String value) {
        return value.replace("'", "''");
    }

    private static String identifier(String value) {
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private static void deleteDatabase(File file) {
        deleteQuietly(file);
        for (String suffix : AUXILIARY_SUFFIXES) deleteQuietly(new File(file.getAbsolutePath() + suffix));
    }

    private void cleanupMigrationArtifacts() {
        File directory = new File(application.getNoBackupFilesDir(), "billing-db-migration");
        deleteDatabase(new File(directory, "working-plaintext.db"));
        deleteDatabase(new File(directory, "staging-encrypted.db"));
        deleteDatabase(new File(directory, "rollback.db"));
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) file.delete();
    }

    private static final class Snapshot {
        final List<String> objects = new ArrayList<>();
        final Map<String, Long> counts = new HashMap<>();

        static Snapshot capture(SQLiteDatabase db) throws IOException {
            Snapshot result = new Snapshot();
            try (Cursor cursor = db.rawQuery("SELECT type,name,tbl_name,COALESCE(sql,'') FROM sqlite_master "
                    + "WHERE name NOT LIKE 'sqlite_%' ORDER BY type,name", null)) {
                while (cursor.moveToNext()) {
                    String object = cursor.getString(0) + "\n" + cursor.getString(1) + "\n"
                            + cursor.getString(2) + "\n" + cursor.getString(3);
                    result.objects.add(object);
                    if ("table".equals(cursor.getString(0))) result.counts.put(cursor.getString(1), 0L);
                }
            }
            for (String table : result.counts.keySet()) {
                try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + identifier(table), null)) {
                    if (!cursor.moveToFirst()) throw new IOException("Cannot count billing rows");
                    result.counts.put(table, cursor.getLong(0));
                }
            }
            return result;
        }
    }

    private static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE employers(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT, street TEXT, city TEXT, country TEXT DEFAULT 'SK'," +
                "ico TEXT, dic TEXT, icDph TEXT, stNrDe TEXT, email TEXT," +
                "reverseCharge INTEGER DEFAULT 0, archived INTEGER DEFAULT 0, dueDays INTEGER DEFAULT 14," +
                "defProject TEXT DEFAULT '', defDescription TEXT DEFAULT '', defPlace TEXT DEFAULT '')");
        db.execSQL("CREATE TABLE invoices(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "number TEXT, year INTEGER, issueDate TEXT, dueDate TEXT," +
                "employerId INTEGER, project TEXT, description TEXT, place TEXT," +
                "dateFrom TEXT, dateTo TEXT, amount REAL, currency TEXT DEFAULT 'EUR', vatRate REAL DEFAULT 0," +
                "vatCategory TEXT DEFAULT 'S', pdfPath TEXT," +
                "cryptoRecipient TEXT DEFAULT '', cryptoAsset TEXT DEFAULT 'SOL'," +
                "cryptoAmount TEXT DEFAULT '', cryptoRate TEXT DEFAULT ''," +
                "cryptoRateCurrency TEXT DEFAULT '', cryptoRateSource TEXT DEFAULT ''," +
                "cryptoRateAt INTEGER DEFAULT 0, paymentReference TEXT DEFAULT ''," +
                "paid INTEGER DEFAULT 0, paymentSignature TEXT DEFAULT '', paidAt INTEGER DEFAULT 0)");
        paymentIndexes(db);
        db.execSQL("CREATE TABLE expenses(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT, date TEXT, amount REAL, currency TEXT DEFAULT 'EUR', excluded REAL DEFAULT 0," +
                "category TEXT DEFAULT '', imagePath TEXT)");
        db.execSQL("CREATE TABLE insurance(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "type TEXT, year INTEGER, month INTEGER, amount REAL)");
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT)");
        customItems(db);
        documents(db);
        workDays(db);
    }

    private static void upgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) column(db, "employers", "reverseCharge", "INTEGER DEFAULT 0");
        if (oldVersion < 3) column(db, "employers", "email", "TEXT DEFAULT ''");
        if (oldVersion < 4) customItems(db);
        if (oldVersion < 5) documents(db);
        if (oldVersion < 6) workDays(db);
        if (oldVersion < 7) {
            column(db, "employers", "defProject", "TEXT DEFAULT ''");
            column(db, "employers", "defDescription", "TEXT DEFAULT ''");
            column(db, "employers", "defPlace", "TEXT DEFAULT ''");
        }
        if (oldVersion < 8) {
            column(db, "employers", "reverseCharge", "INTEGER DEFAULT 0");
            column(db, "employers", "defProject", "TEXT DEFAULT ''");
            column(db, "employers", "defDescription", "TEXT DEFAULT ''");
            column(db, "employers", "defPlace", "TEXT DEFAULT ''");
        }
        if (oldVersion < 9) column(db, "expenses", "excluded", "REAL DEFAULT 0");
        if (oldVersion < 10) column(db, "expenses", "category", "TEXT DEFAULT ''");
        if (oldVersion < 11) column(db, "employers", "dueDays", "INTEGER DEFAULT 14");
        if (oldVersion < 12) {
            column(db, "invoices", "cryptoRecipient", "TEXT DEFAULT ''");
            column(db, "invoices", "cryptoAsset", "TEXT DEFAULT 'SOL'");
            column(db, "invoices", "cryptoAmount", "TEXT DEFAULT ''");
            column(db, "invoices", "paymentReference", "TEXT DEFAULT ''");
            column(db, "invoices", "paid", "INTEGER DEFAULT 0");
            column(db, "invoices", "paymentSignature", "TEXT DEFAULT ''");
            column(db, "invoices", "paidAt", "INTEGER DEFAULT 0");
            paymentIndexes(db);
        }
        if (oldVersion < 13) {
            column(db, "invoices", "cryptoRate", "TEXT DEFAULT ''");
            column(db, "invoices", "cryptoRateCurrency", "TEXT DEFAULT ''");
            column(db, "invoices", "cryptoRateSource", "TEXT DEFAULT ''");
            column(db, "invoices", "cryptoRateAt", "INTEGER DEFAULT 0");
        }
        if (oldVersion < 14) {
            column(db, "employers", "country", "TEXT DEFAULT 'SK'");
            column(db, "invoices", "vatRate", "REAL DEFAULT 0");
        }
        if (oldVersion < 15) column(db, "invoices", "vatCategory", "TEXT DEFAULT 'S'");
        if (oldVersion < 16) column(db, "employers", "archived", "INTEGER DEFAULT 0");
        if (oldVersion < 17) {
            column(db, "invoices", "currency", "TEXT DEFAULT 'EUR'");
            String currency = eu.neincoin.app.billing.settings.BillingFormat.currency(db);
            db.execSQL("UPDATE invoices SET currency='" + sqlString(currency) + "'");
        }
        if (oldVersion < 18) column(db, "expenses", "currency", "TEXT DEFAULT 'EUR'");
    }

    private static void paymentIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS invoice_payment_reference_unique " +
                "ON invoices(paymentReference) WHERE paymentReference IS NOT NULL AND paymentReference <> ''");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS invoice_payment_signature_unique " +
                "ON invoices(paymentSignature) WHERE paymentSignature IS NOT NULL AND paymentSignature <> ''");
    }

    private static void customItems(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, amount REAL)");
    }

    private static void documents(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS documents(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, date TEXT, imagePath TEXT)");
    }

    private static void workDays(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS work_days(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT UNIQUE, hours REAL)");
    }

    private static void column(SQLiteDatabase db, String table, String name, String definition) {
        try {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + name + " " + definition);
        } catch (android.database.SQLException error) {
            String message = String.valueOf(error.getMessage()).toLowerCase(Locale.ROOT);
            if (!message.contains("duplicate column")) throw error;
        }
    }
}
