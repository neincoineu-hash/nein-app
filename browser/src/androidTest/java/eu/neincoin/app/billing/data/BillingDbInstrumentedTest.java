package eu.neincoin.app.billing.data;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Bundle;

import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BillingDbInstrumentedTest extends Instrumentation {
    private static final String[] SUFFIXES = {"-wal", "-shm", "-journal"};
    private static Instrumentation instrumentation;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        instrumentation = this;
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            result.putString("result", "DB18 migration, encryption and key preservation tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        State original = State.capture(context);
        try {
            verifyPlaintextWalMigration(context);
        } finally {
            original.restore(context);
        }
    }

    private static void verifyPlaintextWalMigration(Context context) throws Exception {
        stage("closeInstance");
        BillingDb.closeInstance();
        File database = BillingDb.databaseFile(context);
        deleteDatabase(database);
        SharedPreferences preferences = context.getSharedPreferences(BillingKeys.PREFS, Context.MODE_PRIVATE);
        check(preferences.edit().clear().commit(), "Cannot prepare billing key test");

        stage("createLegacy");
        android.database.sqlite.SQLiteDatabase legacy = android.database.sqlite.SQLiteDatabase
                .openOrCreateDatabase(database, null);
        List<String> schema;
        Map<String, Long> counts;
        try {
            createCurrentSchema(legacy);
            stage("seedRows");
            seedRows(legacy);
            try (Cursor cursor = legacy.rawQuery("PRAGMA journal_mode=WAL", null)) {
                check(cursor.moveToFirst() && "wal".equalsIgnoreCase(cursor.getString(0)),
                        "Cannot enable plaintext WAL");
            }
            ContentValues walValue = new ContentValues();
            walValue.put("key", "wal-marker");
            walValue.put("value", "rows-from-wal-8f4a2c");
            check(legacy.insertOrThrow("settings", null, walValue) > 0, "Cannot write plaintext WAL row");
            stage("verifyWal");
            File wal = new File(database.getAbsolutePath() + "-wal");
            check(wal.isFile() && wal.length() > 0, "Plaintext test did not create a real WAL");
            check(hasPlaintextHeader(database), "Plaintext fixture has the wrong header");
            schema = schema(legacy);
            counts = counts(legacy);
            legacy.close();

            stage("migrate");
            SQLiteDatabase migrated = BillingDb.get(context).db();
            check(migrated.isOpen(), "Migrated SQLCipher database is not open");
            stage("userVersion");
            check(userVersion(migrated) == 18, "Migration did not upgrade user_version 11 to 18");
            stage("integrity");
            checkIntegrity(migrated);
            stage("schema");
            check(!schema.equals(schema(migrated)),
                    "DB12/DB13/DB14/DB15/DB16/DB17/DB18 invoice or expense columns were not added");
            stage("counts");
            check(counts.equals(counts(migrated)), "Migration changed table row counts");
            stage("paymentDefaults");
            check("".equals(value(migrated, "invoices", "cryptoRecipient"))
                            && "SOL".equals(value(migrated, "invoices", "cryptoAsset"))
                            && "".equals(value(migrated, "invoices", "cryptoAmount"))
                            && "".equals(value(migrated, "invoices", "cryptoRate"))
                            && "".equals(value(migrated, "invoices", "cryptoRateCurrency"))
                            && "".equals(value(migrated, "invoices", "cryptoRateSource"))
                            && "0".equals(value(migrated, "invoices", "cryptoRateAt"))
                            && "".equals(value(migrated, "invoices", "paymentReference"))
                            && "0".equals(value(migrated, "invoices", "paid"))
                            && "".equals(value(migrated, "invoices", "paymentSignature"))
                            && "0".equals(value(migrated, "invoices", "paidAt")),
                    "Migration changed legacy invoice payment or empty provenance defaults");
            check("SK".equals(value(migrated, "employers", "country"))
                            && Double.parseDouble(value(migrated, "invoices", "vatRate")) == 0.0
                            && "S".equals(value(migrated, "invoices", "vatCategory"))
                            && "0".equals(value(migrated, "employers", "archived"))
                            && "USD".equals(value(migrated, "invoices", "currency")),
                    "DB17 country, VAT, archive or currency defaults are incorrect: "
                            + value(migrated, "invoices", "currency"));
            check("EUR".equals(value(migrated, "expenses", "currency", "title", "Paper encrypted")),
                    "DB18 did not preserve legacy expenses as EUR");
            check(hasObject(migrated, "invoice_payment_reference_unique")
                            && hasObject(migrated, "invoice_payment_signature_unique"),
                    "DB12 unique payment indexes are missing");
            check("rows-from-wal-8f4a2c".equals(setting(migrated, "wal-marker")),
                    "Migration dropped a row from WAL");
            check("Acme encrypted".equals(value(migrated, "employers", "name")),
                    "Migration changed employer data");
        } finally {
            legacy.close();
        }

        stage("encryptedHeader");
        byte[] encrypted = Files.readAllBytes(database.toPath());
        check(!hasPlaintextHeader(database), "Raw migrated database still has a plaintext SQLite header");
        String raw = new String(encrypted, StandardCharsets.ISO_8859_1);
        check(!raw.contains("rows-from-wal-8f4a2c") && !raw.contains("Acme encrypted"),
                "Raw migrated database contains plaintext billing values");
        stage("platformRejected");
        assertPlatformSQLiteCannotRead(database);

        stage("wrappedKeys");
        String wrapped = preferences.getString(BillingKeys.BLOB_KEY, null);
        check(wrapped != null && wrapped.startsWith("v1:"), "Wrapped billing secrets are missing");
        check(preferences.getAll().size() == 1, "Billing preferences contain unwrapped key material");
        BillingKeys.Secrets secrets = BillingKeys.load(context, false);
        check(secrets.databasePassphrase().matches("[0-9a-f]{64}"), "DB secret is not a 64-hex passphrase");
        check(secrets.attachmentSecret().length == 32, "Attachment secret is not 32 bytes");
        StringBuilder attachmentHex = new StringBuilder(64);
        for (byte value : secrets.attachmentSecret()) {
            attachmentHex.append(String.format(java.util.Locale.US, "%02x", value & 0xff));
        }
        check(!secrets.databasePassphrase().contentEquals(attachmentHex),
                "Database and attachment secrets are not independent");
        secrets.clear();

        stage("missingKey");
        assertMissingOrDamagedKeyPreservesData(context, preferences, database, encrypted, null);
        stage("damagedKey");
        assertMissingOrDamagedKeyPreservesData(context, preferences, database, encrypted,
                "v1:damaged:damaged");
        stage("restoreKey");
        check(preferences.edit().putString(BillingKeys.BLOB_KEY, wrapped).commit(),
                "Cannot restore wrapped billing key");
        check("rows-from-wal-8f4a2c".equals(setting(BillingDb.get(context).db(), "wal-marker")),
                "Restored key cannot reopen migrated data");
    }

    private static void stage(String message) {
        if (instrumentation == null) return;
        Bundle status = new Bundle();
        status.putString("stage", message);
        instrumentation.sendStatus(1, status);
    }

    private static void assertMissingOrDamagedKeyPreservesData(Context context,
                                                               SharedPreferences preferences,
                                                               File database, byte[] encrypted,
                                                               String replacement) throws Exception {
        check(database.isFile(), "Database vanished before closing the helper: " + replacement);
        BillingDb.closeInstance();
        check(database.isFile(), "Database vanished when closing the helper: " + replacement);
        SharedPreferences.Editor editor = preferences.edit();
        if (replacement == null) editor.remove(BillingKeys.BLOB_KEY);
        else editor.putString(BillingKeys.BLOB_KEY, replacement);
        check(editor.commit(), "Cannot simulate missing billing key");
        boolean directRejected = false;
        try {
            BillingKeys.load(context, false);
        } catch (IllegalStateException expected) {
            directRejected = true;
        }
        check(directRejected, "BillingKeys accepted a missing or damaged key blob");
        java.lang.reflect.Method encryptedData = BillingDb.class.getDeclaredMethod("hasEncryptedData", Context.class, File.class);
        encryptedData.setAccessible(true);
        check((boolean) encryptedData.invoke(null, context, database),
                "BillingDb did not detect encrypted data: length=" + database.length()
                        + ", plaintextHeader=" + hasPlaintextHeader(database));
        boolean rejected = false;
        try {
            BillingDb.get(context).db();
        } catch (IllegalStateException expected) {
            rejected = true;
        }
        check(rejected, "Missing or damaged billing key was silently replaced");
        check(Arrays.equals(encrypted, Files.readAllBytes(database.toPath())),
                "Missing or damaged billing key changed encrypted data");
        check(preferences.getString(BillingKeys.BLOB_KEY, null) == null
                        || replacement.equals(preferences.getString(BillingKeys.BLOB_KEY, null)),
                "Missing or damaged billing key was regenerated");
    }

    private static void assertPlatformSQLiteCannotRead(File database) {
        android.database.sqlite.SQLiteDatabase raw = null;
        try {
            raw = android.database.sqlite.SQLiteDatabase.openDatabase(database.getAbsolutePath(), null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY, error -> {});
            try (android.database.Cursor cursor = raw.rawQuery("PRAGMA user_version", null)) {
                cursor.moveToFirst();
            }
            throw new AssertionError("Platform SQLite accepted the encrypted database as plaintext");
        } catch (android.database.SQLException expected) {
        } finally {
            if (raw != null) raw.close();
        }
    }

    private static void createCurrentSchema(android.database.sqlite.SQLiteDatabase db) {
        db.execSQL("CREATE TABLE employers(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT, street TEXT, city TEXT, ico TEXT, dic TEXT, icDph TEXT, stNrDe TEXT, email TEXT," +
                "reverseCharge INTEGER DEFAULT 0, dueDays INTEGER DEFAULT 14," +
                "defProject TEXT DEFAULT '', defDescription TEXT DEFAULT '', defPlace TEXT DEFAULT '')");
        db.execSQL("CREATE TABLE invoices(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "number TEXT, year INTEGER, issueDate TEXT, dueDate TEXT," +
                "employerId INTEGER, project TEXT, description TEXT, place TEXT," +
                "dateFrom TEXT, dateTo TEXT, amount REAL, pdfPath TEXT)");
        db.execSQL("CREATE TABLE expenses(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT, date TEXT, amount REAL, excluded REAL DEFAULT 0," +
                "category TEXT DEFAULT '', imagePath TEXT)");
        db.execSQL("CREATE TABLE insurance(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT,type TEXT,year INTEGER,month INTEGER,amount REAL)");
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY,value TEXT)");
        db.execSQL("CREATE TABLE custom_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,amount REAL)");
        db.execSQL("CREATE TABLE documents(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT,date TEXT,imagePath TEXT)");
        db.execSQL("CREATE TABLE work_days(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT,date TEXT UNIQUE,hours REAL)");
        db.execSQL("PRAGMA user_version = 11");
    }

    private static void seedRows(android.database.sqlite.SQLiteDatabase db) {
        insert(db, "employers", "name", "Acme encrypted");
        insert(db, "invoices", "number", "1/2026");
        insert(db, "expenses", "title", "Paper encrypted");
        insert(db, "insurance", "type", "social");
        insert(db, "settings", "key", "currency");
        ContentValues globalCurrency = new ContentValues();
        globalCurrency.put("key", "cur");
        globalCurrency.put("value", "USD");
        check(db.insertOrThrow("settings", null, globalCurrency) > 0, "Cannot seed global currency");
        insert(db, "custom_items", "name", "Service");
        insert(db, "documents", "title", "Registration");
        insert(db, "work_days", "date", "2026-01-02");
    }

    private static void insert(android.database.sqlite.SQLiteDatabase db, String table,
                               String column, String value) {
        ContentValues values = new ContentValues();
        values.put(column, value);
        check(db.insertOrThrow(table, null, values) > 0, "Cannot seed " + table);
    }

    private static int userVersion(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("PRAGMA user_version", null)) {
            check(cursor.moveToFirst(), "Cannot read migrated user_version");
            return cursor.getInt(0);
        }
    }

    private static void checkIntegrity(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("PRAGMA integrity_check", null)) {
            check(cursor.moveToFirst() && "ok".equalsIgnoreCase(cursor.getString(0)) && !cursor.moveToNext(),
                    "Migrated database failed integrity_check");
        }
    }

    private static List<String> schema(android.database.sqlite.SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT type,name,tbl_name,COALESCE(sql,'') FROM sqlite_master "
                + "WHERE name NOT LIKE 'sqlite_%' ORDER BY type,name", null)) {
            return schema(cursor);
        }
    }

    private static List<String> schema(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT type,name,tbl_name,COALESCE(sql,'') FROM sqlite_master "
                + "WHERE name NOT LIKE 'sqlite_%' ORDER BY type,name", null)) {
            return schema(cursor);
        }
    }

    private static List<String> schema(Cursor cursor) {
        List<String> result = new ArrayList<>();
        while (cursor.moveToNext()) {
            result.add(cursor.getString(0) + "\n" + cursor.getString(1) + "\n"
                    + cursor.getString(2) + "\n" + cursor.getString(3));
        }
        return result;
    }

    private static Map<String, Long> counts(android.database.sqlite.SQLiteDatabase db) {
        Map<String, Long> result = tableNames(db);
        for (String table : result.keySet()) {
            try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
                check(cursor.moveToFirst(), "Cannot count plaintext rows");
                result.put(table, cursor.getLong(0));
            }
        }
        return result;
    }

    private static Map<String, Long> counts(SQLiteDatabase db) {
        Map<String, Long> result = tableNames(db);
        for (String table : result.keySet()) {
            try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
                check(cursor.moveToFirst(), "Cannot count migrated rows");
                result.put(table, cursor.getLong(0));
            }
        }
        return result;
    }

    private static Map<String, Long> tableNames(android.database.sqlite.SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT name FROM sqlite_master "
                + "WHERE type='table' AND name NOT LIKE 'sqlite_%'", null)) {
            return tableNames(cursor);
        }
    }

    private static Map<String, Long> tableNames(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT name FROM sqlite_master "
                + "WHERE type='table' AND name NOT LIKE 'sqlite_%'", null)) {
            return tableNames(cursor);
        }
    }

    private static Map<String, Long> tableNames(Cursor cursor) {
        Map<String, Long> result = new HashMap<>();
        while (cursor.moveToNext()) result.put(cursor.getString(0), 0L);
        return result;
    }

    private static String setting(SQLiteDatabase db, String key) {
        return value(db, "settings", "value", "key", key);
    }

    private static String value(SQLiteDatabase db, String table, String column) {
        try (Cursor cursor = db.query(table, new String[]{column}, null, null,
                null, null, null)) {
            check(cursor.moveToFirst(), "Missing migrated value");
            return cursor.getString(0);
        }
    }

    private static String value(SQLiteDatabase db, String table, String column,
                                String keyColumn, String key) {
        try (Cursor cursor = db.query(table, new String[]{column}, keyColumn + "=?",
                new String[]{key}, null, null, null)) {
            check(cursor.moveToFirst(), "Missing migrated keyed value");
            return cursor.getString(0);
        }
    }

    private static boolean hasObject(SQLiteDatabase db, String name) {
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE name=?",
                new String[]{name})) {
            return cursor.moveToFirst() && cursor.getInt(0) == 1;
        }
    }

    private static boolean hasPlaintextHeader(File database) throws Exception {
        byte[] expected = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
        byte[] actual = new byte[expected.length];
        try (java.io.FileInputStream input = new java.io.FileInputStream(database)) {
            check(input.read(actual) == actual.length, "Short billing database header");
        }
        return Arrays.equals(expected, actual);
    }

    private static void deleteDatabase(File database) {
        delete(database);
        for (String suffix : SUFFIXES) delete(new File(database.getAbsolutePath() + suffix));
    }

    private static void delete(File file) {
        if (file.exists() && !file.delete()) throw new AssertionError("Cannot delete " + file);
    }

    private static void write(File file, byte[] content) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new AssertionError("Cannot restore directory");
        try (FileOutputStream output = new FileOutputStream(file, false)) {
            output.write(content);
            output.flush();
            output.getFD().sync();
        }
    }

    private static final class State {
        final Map<String, byte[]> files = new HashMap<>();
        final Map<String, ?> preferences;

        static State capture(Context context) throws Exception {
            BillingDb.closeInstance();
            State result = new State(context.getSharedPreferences(BillingKeys.PREFS,
                    Context.MODE_PRIVATE).getAll());
            File database = BillingDb.databaseFile(context);
            result.read(database);
            for (String suffix : SUFFIXES) result.read(new File(database.getAbsolutePath() + suffix));
            File migration = new File(context.getNoBackupFilesDir(), "billing-db-migration");
            String[] names = {"working-plaintext.db", "staging-encrypted.db", "rollback.db",
                    "rollback.db-wal", "rollback.db-shm", "rollback.db-journal"};
            for (String name : names) result.read(new File(migration, name));
            return result;
        }

        private State(Map<String, ?> preferences) {
            this.preferences = new HashMap<>(preferences);
        }

        private void read(File file) throws Exception {
            if (file.isFile()) files.put(file.getAbsolutePath(), Files.readAllBytes(file.toPath()));
        }

        void restore(Context context) throws Exception {
            BillingDb.closeInstance();
            File database = BillingDb.databaseFile(context);
            deleteDatabase(database);
            File migration = new File(context.getNoBackupFilesDir(), "billing-db-migration");
            if (migration.isDirectory()) {
                File[] children = migration.listFiles();
                if (children != null) for (File child : children) delete(child);
            }
            for (Map.Entry<String, byte[]> entry : files.entrySet()) write(new File(entry.getKey()), entry.getValue());
            SharedPreferences current = context.getSharedPreferences(BillingKeys.PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = current.edit().clear();
            for (Map.Entry<String, ?> entry : preferences.entrySet()) put(editor, entry.getKey(), entry.getValue());
            check(editor.commit(), "Cannot restore original billing keys");
        }

        @SuppressWarnings("unchecked")
        private static void put(SharedPreferences.Editor editor, String key, Object value) {
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Set) editor.putStringSet(key, (Set<String>) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
