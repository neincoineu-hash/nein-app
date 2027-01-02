package eu.neincoin.app.billing.backup;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;

import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

public final class AppBackupBilling {
    private static final String DATABASE_NAME = "faktury.db";
    private static final int DATABASE_VERSION = 18;
    private static final long MAX_DATABASE_BYTES = 256L * 1024L * 1024L;
    private static final Map<String, String[]> SCHEMA = schema();

    static {
        System.loadLibrary("sqlcipher");
    }

    private AppBackupBilling() {}

    public static final class PortableResult {
        public final int remappedPaths;
        public final int missingReferences;

        private PortableResult(int remappedPaths, int missingReferences) {
            this.remappedPaths = remappedPaths;
            this.missingReferences = missingReferences;
        }
    }

    public static void exportPortable(Context context, File database, File files) throws IOException {
        try {
            BillingDb.checkpoint(context);
            BillingDb.exportPlaintext(context, database);
            BillingFiles.migrateAll(context);
            if (!files.isDirectory() && !files.mkdirs()) throw new IOException("Cannot create attachment staging");
            for (String folder : BillingFiles.FOLDERS) {
                File source = new File(BillingFiles.root(context), folder);
                File destination = new File(files, folder);
                if (!destination.isDirectory() && !destination.mkdirs()) {
                    throw new IOException("Cannot create attachment staging folder");
                }
                if (source.exists()) BillingFiles.decryptTree(context, source, destination);
            }
        } catch (RuntimeException error) {
            throw new IOException("Cannot prepare portable full-app billing data", error);
        }
        validatePortable(database, files);
    }

    public static PortableResult validatePortable(File database, File files) throws IOException {
        migrateDatabase(database);
        validateDatabase(database);
        PathRemap remap = remapPaths(database, files);
        validateDatabase(database);
        return new PortableResult(remap.remapped, remap.missing);
    }

    public static void prepareEncrypted(Context context, File database, File files,
                                        File encryptedDatabase, File encryptedFiles) throws IOException {
        try {
            BillingDb.get(context).db();
            BillingDb.encryptPlaintext(context, database, encryptedDatabase);
            for (String folder : BillingFiles.FOLDERS) {
                File source = new File(files, folder);
                File destination = new File(encryptedFiles, folder);
                if (!destination.isDirectory() && !destination.mkdirs()) {
                    throw new IOException("Cannot create encrypted attachment staging");
                }
                if (source.isDirectory()) BillingFiles.encryptTree(context, source, destination);
            }
            BillingDb.validateEncryptedDatabase(context, encryptedDatabase);
        } catch (RuntimeException error) {
            throw new IOException("Cannot encrypt staged full-app billing data", error);
        }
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
                        throw new IOException("Billing database column is missing: "
                                + table.getKey() + "." + column);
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
        for (String folder : BillingFiles.FOLDERS) {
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

    static void checkBillingPath(String path) throws IOException {
        String[] parts = path.split("/", -1);
        if (parts.length < 2 || !asSet(BillingFiles.FOLDERS).contains(parts[0])) {
            throw new IOException("Unexpected billing backup entry");
        }
    }

    private static Set<String> asSet(String[] values) {
        Set<String> result = new HashSet<>();
        for (String value : values) result.add(value);
        return result;
    }

    private static void deleteDatabaseAuxiliaries(File database) throws IOException {
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            Files.deleteIfExists(new File(database.getAbsolutePath() + suffix).toPath());
        }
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
