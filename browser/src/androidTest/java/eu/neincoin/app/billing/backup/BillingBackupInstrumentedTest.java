package eu.neincoin.app.billing.backup;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

public final class BillingBackupInstrumentedTest extends Instrumentation {
    private static final char[] PASSWORD = "backup-test-8f4a2c".toCharArray();

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            result.putString("result", "Encrypted, Flutter v11 and legacy billing backup, five folders and tamper tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        long previousBackupAt = BillingBackup.lastSuccessfulBackupAt(context);
        File original = BillingBackup.exportBackup(context, PASSWORD);
        File unrelated = new File(context.getFilesDir(), "wallet-backup-test-sentinel");
        write(unrelated, "do-not-change");
        String preferences = context.getSharedPreferences("nein-language", Context.MODE_PRIVATE)
                .getAll().toString();
        try {
            roundtrip(context, unrelated, preferences);
            legacyAbsolutePaths(context, unrelated, preferences);
            legacyZip(context, unrelated, preferences);
            legacyVersion11Zip(context, unrelated, preferences);
            unsupportedDatabaseVersions(context, unrelated, preferences);
            wrongPasswordAndTamper(context, unrelated, preferences);
            maliciousArchives(context, unrelated, preferences);
            cleanInstallRestore(context, unrelated, preferences);
        } finally {
            try {
                BillingBackup.importBackup(context, Uri.fromFile(original), PASSWORD);
            } finally {
                android.content.SharedPreferences.Editor editor = context.getSharedPreferences(
                        "nein-billing-backup", Context.MODE_PRIVATE).edit();
                if (previousBackupAt == 0) editor.remove("last-successful-backup-at");
                else editor.putLong("last-successful-backup-at", previousBackupAt);
                check(editor.commit(), "Cannot restore billing backup timestamp");
                delete(unrelated);
            }
        }
    }

    private static void roundtrip(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        seedFiveFolders(context, "1/2026");
        long exportStarted = System.currentTimeMillis();
        File backup = BillingBackup.exportBackup(context, PASSWORD);
        check(BillingBackup.lastSuccessfulBackupAt(context) >= exportStarted,
                "Successful billing export did not record its timestamp");
        long lastSuccessful = BillingBackup.lastSuccessfulBackupAt(context);
        try {
            BillingBackup.exportBackup(context, "short".toCharArray());
            throw new AssertionError("Invalid export password was accepted");
        } catch (IllegalArgumentException expected) {
            check(BillingBackup.lastSuccessfulBackupAt(context) == lastSuccessful,
                    "Failed billing export changed the last successful timestamp");
        }
        check(backup.getName().endsWith(".neinbackup"), "Backup has the wrong extension");
        check(BillingBackup.isEncryptedBackup(context, Uri.fromFile(backup)), "Backup is not encrypted");
        String raw = new String(Files.readAllBytes(backup.toPath()), StandardCharsets.ISO_8859_1);
        check(!raw.contains("invoice-data") && !raw.contains("preserved"), "Encrypted backup leaks plaintext");
        assertArchiveEntries(context, backup);
        BillingBackup.Result validation = BillingBackup.validateBackup(context, Uri.fromFile(backup), PASSWORD);
        check(validation.fileCount == 5 && validation.missingReferences == 0,
                "Read-only validation did not accept the exported backup");
        assertFiveFolderContent(context);
        assertUnrelated(context, unrelated, preferences);

        resetBilling(context);
        writeBillingFile(context, "faktury/stale.pdf", "stale");
        byte[] external = Files.readAllBytes(backup.toPath());
        BillingBackup.Result result = BillingBackup.importBackup(context, Uri.fromFile(backup), PASSWORD);
        check(Arrays.equals(external, Files.readAllBytes(backup.toPath())), "Import changed the external archive");
        check(result.fileCount == 5, "Roundtrip did not restore all five folders");
        check(count(BillingDb.get(context).db(), "invoices") == 1, "Roundtrip dropped an invoice");
        check(count(BillingDb.get(context).db(), "expenses") == 2, "Roundtrip dropped an expense alias");
        check(count(BillingDb.get(context).db(), "documents") == 2, "Roundtrip dropped a document alias");
        assertFiveFolderContent(context);
        check(!new File(BillingFiles.root(context), "faktury/stale.pdf").exists(),
                "Restore retained a stale billing file");
        assertUnrelated(context, unrelated, preferences);
    }

    private static void legacyAbsolutePaths(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        writeBillingFile(context, "faktury/2024/old.pdf", "old-invoice");
        writeBillingFile(context, "vydaje/old-receipt.jpg", "old-receipt");
        writeBillingFile(context, "dokumenty/old-document.pdf", "old-document");
        SQLiteDatabase db = BillingDb.get(context).db();
        insert(db, "invoices", "number", "4/2024", "pdfPath",
                "/data/user/0/legacy.billing/files/faktury/2024/old.pdf");
        insert(db, "expenses", "title", "Legacy receipt", "imagePath",
                "/storage/emulated/0/Android/data/legacy.billing/files/vydaje/old-receipt.jpg");
        insert(db, "documents", "title", "Legacy document", "imagePath",
                "C:\\legacy\\documents\\dokumenty\\old-document.pdf");
        File backup = BillingBackup.exportBackup(context, PASSWORD);
        resetBilling(context);
        BillingBackup.Result result = BillingBackup.importBackup(context, Uri.fromFile(backup), PASSWORD);
        check(result.remappedPaths == 3, "Not all legacy absolute paths were remapped");
        db = BillingDb.get(context).db();
        check("faktury/2024/old.pdf".equals(value(db, "invoices", "pdfPath", "number", "4/2024")),
                "Invoice absolute path was not remapped");
        check("vydaje/old-receipt.jpg".equals(value(db, "expenses", "imagePath", "title", "Legacy receipt")),
                "Expense absolute path was not remapped");
        check("dokumenty/old-document.pdf".equals(value(db, "documents", "imagePath", "title", "Legacy document")),
                "Document absolute path was not remapped: "
                        + value(db, "documents", "imagePath", "title", "Legacy document"));
        check(result.missingReferences == 0, "Existing legacy files were reported missing");
        check("old-document".equals(readAttachment(context, "dokumenty/old-document.pdf")),
                "Legacy document bytes changed");
        assertUnrelated(context, unrelated, preferences);
    }

    private static void legacyZip(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        seedFiveFolders(context, "2/2025");
        File encrypted = BillingBackup.exportBackup(context, PASSWORD);
        File legacy = new File(context.getCacheDir(), "legacy-plaintext-backup.zip");
        BackupCipher.decrypt(encrypted, legacy, PASSWORD);
        resetBilling(context);
        BillingBackup.Result result = BillingBackup.importBackup(context, Uri.fromFile(legacy));
        check(result.fileCount == 5, "Legacy ZIP did not restore every folder");
        assertFiveFolderContent(context);
        assertUnrelated(context, unrelated, preferences);
    }

    private static void legacyVersion11Zip(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        File legacy = createLegacyVersion11Archive(context, 11);
        BillingBackup.Result result = BillingBackup.importBackup(context, Uri.fromFile(legacy));
        check(result.fileCount == 1, "Flutter v11 ZIP did not restore its attachment");
        check(result.remappedPaths == 0 && result.missingReferences == 0,
                "Flutter v11 relative attachment path changed");
        SQLiteDatabase db = BillingDb.get(context).db();
        check(userVersion(db) == 18, "Flutter v11 database was not upgraded to version 18");
        check(count(db, "invoices") == 1 && count(db, "employers") == 1,
                "Flutter v11 restore dropped invoice or employer rows");
        check("Flutter employer".equals(value(db, "employers", "name", "name", "Flutter employer"))
                        && "legacy@example.com".equals(value(db, "employers", "email", "name", "Flutter employer"))
                        && "21".equals(value(db, "employers", "dueDays", "name", "Flutter employer"))
                        && "SK".equals(value(db, "employers", "country", "name", "Flutter employer"))
                        && "1".equals(value(db, "employers", "reverseCharge", "name", "Flutter employer"))
                        && "0".equals(value(db, "employers", "archived", "name", "Flutter employer")),
                "Flutter v11 employer data changed");
        check("11/2023".equals(value(db, "invoices", "number", "number", "11/2023"))
                        && "7".equals(value(db, "invoices", "employerId", "number", "11/2023"))
                        && "123.45".equals(value(db, "invoices", "amount", "number", "11/2023"))
                        && Double.parseDouble(value(db, "invoices", "vatRate", "number", "11/2023")) == 0.0
                        && "S".equals(value(db, "invoices", "vatCategory", "number", "11/2023"))
                        && "2023-11-02".equals(value(db, "invoices", "issueDate", "number", "11/2023"))
                        && "faktury/2023/flutter-invoice.pdf".equals(
                        value(db, "invoices", "pdfPath", "number", "11/2023")),
                "Flutter v11 invoice data changed");
        check("flutter-settings".equals(value(db, "settings", "value", "key", "legacy")),
                "Flutter v11 settings were not restored");
        check("".equals(value(db, "invoices", "cryptoRecipient", "number", "11/2023"))
                        && "SOL".equals(value(db, "invoices", "cryptoAsset", "number", "11/2023"))
                        && "".equals(value(db, "invoices", "cryptoAmount", "number", "11/2023"))
                        && "".equals(value(db, "invoices", "cryptoRate", "number", "11/2023"))
                        && "".equals(value(db, "invoices", "cryptoRateCurrency", "number", "11/2023"))
                        && "".equals(value(db, "invoices", "cryptoRateSource", "number", "11/2023"))
                        && "0".equals(value(db, "invoices", "cryptoRateAt", "number", "11/2023"))
                        && "".equals(value(db, "invoices", "paymentReference", "number", "11/2023"))
                        && "0".equals(value(db, "invoices", "paid", "number", "11/2023"))
                        && "".equals(value(db, "invoices", "paymentSignature", "number", "11/2023"))
                        && "0".equals(value(db, "invoices", "paidAt", "number", "11/2023")),
                "Flutter v11 migration did not apply crypto payment and empty provenance defaults");
        check("flutter-invoice-attachment".equals(readAttachment(context, "faktury/2023/flutter-invoice.pdf")),
                "Flutter v11 attachment bytes changed");
        assertUnrelated(context, unrelated, preferences);
    }

    private static void unsupportedDatabaseVersions(Context context, File unrelated, String preferences)
            throws Exception {
        resetBilling(context);
        writeBillingFile(context, "faktury/baseline.pdf", "baseline");
        insert(BillingDb.get(context).db(), "settings", "key", "integrity", "value", "baseline");
        for (int version : new int[]{0, 17}) {
            File archive = createLegacyVersion11Archive(context, version);
            expectRejected(context, archive, null, "Unsupported database version was accepted: " + version);
            assertBaseline(context, unrelated, preferences);
        }
    }

    private static File createLegacyVersion11Archive(Context context, int version) throws Exception {
        File directory = new File(context.getCacheDir(), "flutter-v11-fixture-" + version);
        delete(directory);
        if (!directory.mkdirs()) throw new IOException("Cannot create Flutter v11 fixture folder");
        File database = new File(directory, "faktury.db");
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(database, "", null, null);
        try {
            createLegacyVersion11Schema(db);
            ContentValues employer = new ContentValues();
            employer.put("id", 7);
            employer.put("name", "Flutter employer");
            employer.put("street", "Legacy 1");
            employer.put("city", "Bratislava");
            employer.put("ico", "12345678");
            employer.put("dic", "2023456789");
            employer.put("icDph", "SK2023456789");
            employer.put("stNrDe", "DE123456789");
            employer.put("email", "legacy@example.com");
            employer.put("reverseCharge", 1);
            employer.put("dueDays", 21);
            employer.put("defProject", "Legacy project");
            employer.put("defDescription", "Legacy description");
            employer.put("defPlace", "Legacy place");
            check(db.insertOrThrow("employers", null, employer) == 7, "Cannot insert Flutter employer");

            ContentValues invoice = new ContentValues();
            invoice.put("id", 9);
            invoice.put("number", "11/2023");
            invoice.put("year", 2023);
            invoice.put("issueDate", "2023-11-02");
            invoice.put("dueDate", "2023-11-23");
            invoice.put("employerId", 7);
            invoice.put("project", "Flutter project");
            invoice.put("description", "Original Flutter invoice");
            invoice.put("place", "Remote");
            invoice.put("dateFrom", "2023-10-01");
            invoice.put("dateTo", "2023-10-31");
            invoice.put("amount", 123.45);
            invoice.put("pdfPath", "faktury/2023/flutter-invoice.pdf");
            check(db.insertOrThrow("invoices", null, invoice) == 9, "Cannot insert Flutter invoice");
            insert(db, "settings", "key", "legacy", "value", "flutter-settings");
            db.execSQL("PRAGMA user_version = " + version);
        } finally {
            db.close();
        }
        File attachment = new File(directory, "faktury/2023/flutter-invoice.pdf");
        write(attachment, "flutter-invoice-attachment");
        File archive = new File(context.getCacheDir(), "flutter-v11-backup-" + version + ".zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            addArchiveEntry(zip, database, "faktury.db");
            addArchiveEntry(zip, attachment, "faktury/2023/flutter-invoice.pdf");
        }
        return archive;
    }

    private static void createLegacyVersion11Schema(SQLiteDatabase db) {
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
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "type TEXT, year INTEGER, month INTEGER, amount REAL)");
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT)");
        db.execSQL("CREATE TABLE custom_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, amount REAL)");
        db.execSQL("CREATE TABLE documents(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, date TEXT, imagePath TEXT)");
        db.execSQL("CREATE TABLE work_days(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT UNIQUE, hours REAL)");
    }

    private static void addArchiveEntry(ZipOutputStream zip, File file, String name) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        try (InputStream input = new FileInputStream(file)) {
            copy(input, zip);
        }
        zip.closeEntry();
    }

    private static int userVersion(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("PRAGMA user_version", null)) {
            check(cursor.moveToFirst(), "Cannot read restored database version");
            return cursor.getInt(0);
        }
    }

    private static void wrongPasswordAndTamper(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        writeBillingFile(context, "faktury/baseline.pdf", "baseline");
        insert(BillingDb.get(context).db(), "settings", "key", "integrity", "value", "baseline");
        File valid = BillingBackup.exportBackup(context, PASSWORD);
        expectRejected(context, valid, "wrong-password-8f4a".toCharArray(), "Wrong password was accepted");
        assertBaseline(context, unrelated, preferences);

        File tampered = new File(context.getCacheDir(), "tampered.neinbackup");
        byte[] bytes = Files.readAllBytes(valid.toPath());
        bytes[bytes.length - 1] ^= 1;
        Files.write(tampered.toPath(), bytes);
        byte[] before = Files.readAllBytes(tampered.toPath());
        expectRejected(context, tampered, PASSWORD, "Damaged authentication tag was accepted");
        check(Arrays.equals(before, Files.readAllBytes(tampered.toPath())), "Tampered archive was modified");
        assertBaseline(context, unrelated, preferences);
    }

    private static void maliciousArchives(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        writeBillingFile(context, "faktury/baseline.pdf", "baseline");
        insert(BillingDb.get(context).db(), "settings", "key", "integrity", "value", "baseline");
        File encrypted = BillingBackup.exportBackup(context, PASSWORD);
        File valid = new File(context.getCacheDir(), "malicious-test-base.zip");
        BackupCipher.decrypt(encrypted, valid, PASSWORD);
        String[] maliciousNames = {
                "../outside.txt", "/absolute.txt", "wallet/secret.txt", "faktury/../../outside.txt",
                "faktury\\..\\outside.txt", "share/existing.txt"
        };
        for (String name : maliciousNames) {
            File malicious = archiveWithEntry(context, valid, name, "attack".getBytes(StandardCharsets.UTF_8));
            byte[] before = Files.readAllBytes(malicious.toPath());
            expectRejected(context, malicious, null, "Unsafe ZIP entry accepted: " + name);
            check(Arrays.equals(before, Files.readAllBytes(malicious.toPath())),
                    "Import changed the original external ZIP");
            assertBaseline(context, unrelated, preferences);
        }
        File malformed = new File(context.getCacheDir(), "billing-malformed-database.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(malformed))) {
            zip.putNextEntry(new ZipEntry("faktury.db"));
            zip.write("not a sqlite database".getBytes(StandardCharsets.US_ASCII));
            zip.closeEntry();
        }
        expectRejected(context, malformed, null, "Malformed database was accepted");
        assertBaseline(context, unrelated, preferences);
    }

    private static void cleanInstallRestore(Context context, File unrelated, String preferences) throws Exception {
        resetBilling(context);
        seedFiveFolders(context, "3/2024");
        File backup = BillingBackup.exportBackup(context, PASSWORD);
        BillingDb.closeInstance();
        File root = BillingFiles.root(context);
        delete(root);
        if (!root.mkdirs()) throw new IOException("Cannot reset clean install folder");
        File database = BillingDb.databaseFile(context);
        delete(database);
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            delete(new File(database.getAbsolutePath() + suffix));
        }
        check(context.getSharedPreferences("nein-billing-secure", Context.MODE_PRIVATE)
                .edit().clear().commit(), "Cannot clear test wrapping blob");
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        keyStore.deleteEntry("eu.neincoin.app.billing.aes.v1");
        BillingBackup.importBackup(context, Uri.fromFile(backup), PASSWORD);
        assertFiveFolderContent(context);
        for (String folder : BillingFiles.FOLDERS) {
            File file = new File(BillingFiles.root(context), folder);
            File[] children = file.listFiles();
            check(children != null, "Clean restore removed folder " + folder);
        }
        assertUnrelated(context, unrelated, preferences);
    }

    private static void seedFiveFolders(Context context, String invoiceNumber) throws Exception {
        writeBillingFile(context, "faktury/2026/invoice.pdf", "invoice-data");
        writeBillingFile(context, "vydaje/receipt.jpg", "receipt-data");
        writeBillingFile(context, "dokumenty/registration.png", "document-data");
        writeBillingFile(context, "expenses/current.jpg", "current-expense");
        writeBillingFile(context, "documents/current.png", "current-document");
        SQLiteDatabase db = BillingDb.get(context).db();
        ContentValues invoice = new ContentValues();
        invoice.put("number", invoiceNumber);
        invoice.put("vatRate", 0);
        invoice.put("vatCategory", "E");
        invoice.put("pdfPath", "faktury/2026/invoice.pdf");
        invoice.put("cryptoRecipient", "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188");
        invoice.put("cryptoAsset", "NEIN");
        invoice.put("cryptoAmount", "0.000001");
        invoice.put("cryptoRate", "0.02");
        invoice.put("cryptoRateCurrency", "EUR");
        invoice.put("cryptoRateSource", "Jupiter + Frankfurter");
        invoice.put("cryptoRateAt", 1700000000000L);
        invoice.put("paymentReference", "11111111111111111111111111111111");
        invoice.put("paid", 1);
        invoice.put("paymentSignature", "backup-verified-signature");
        invoice.put("paidAt", 1700000000000L);
        check(db.insertOrThrow("invoices", null, invoice) > 0, "Cannot insert paid invoice fixture");
        insert(db, "employers", "name", "UBL roundtrip", "country", "DE");
        db.execSQL("UPDATE employers SET archived=1");
        insert(db, "expenses", "title", "Paper", "imagePath", "vydaje/receipt.jpg");
        insert(db, "expenses", "title", "Current", "imagePath", "expenses/current.jpg");
        insert(db, "documents", "title", "Registration", "imagePath", "dokumenty/registration.png");
        insert(db, "documents", "title", "Current", "imagePath", "documents/current.png");
        insert(db, "settings", "key", "roundtrip", "value", "preserved");
        insert(db, "settings", "key", "sup_country", "value", "DE");
    }

    private static void assertFiveFolderContent(Context context) throws Exception {
        check("invoice-data".equals(readAttachment(context, "faktury/2026/invoice.pdf")), "faktury changed");
        check("receipt-data".equals(readAttachment(context, "vydaje/receipt.jpg")), "vydaje changed");
        check("document-data".equals(readAttachment(context, "dokumenty/registration.png")), "dokumenty changed");
        check("current-expense".equals(readAttachment(context, "expenses/current.jpg")), "expenses changed");
        check("current-document".equals(readAttachment(context, "documents/current.png")), "documents changed");
        check("preserved".equals(value(BillingDb.get(context).db(), "settings", "value", "key", "roundtrip")),
                "Roundtrip dropped a setting");
        SQLiteDatabase db = BillingDb.get(context).db();
        check("DE".equals(value(db, "employers", "country", "name", "UBL roundtrip"))
                        && Double.parseDouble(singleInvoiceValue(db, "vatRate")) == 0.0
                        && "E".equals(singleInvoiceValue(db, "vatCategory"))
                        && "DE".equals(value(db, "settings", "value", "key", "sup_country"))
                        && "1".equals(value(db, "employers", "archived", "name", "UBL roundtrip")),
                "Roundtrip dropped client country, VAT, supplier country or archive state");
        check("9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188".equals(singleInvoiceValue(db, "cryptoRecipient"))
                        && "NEIN".equals(singleInvoiceValue(db, "cryptoAsset"))
                        && "0.000001".equals(singleInvoiceValue(db, "cryptoAmount"))
                        && "0.02".equals(singleInvoiceValue(db, "cryptoRate"))
                        && "EUR".equals(singleInvoiceValue(db, "cryptoRateCurrency"))
                        && "Jupiter + Frankfurter".equals(singleInvoiceValue(db, "cryptoRateSource"))
                        && "1700000000000".equals(singleInvoiceValue(db, "cryptoRateAt"))
                        && "11111111111111111111111111111111".equals(
                        singleInvoiceValue(db, "paymentReference"))
                        && "1".equals(singleInvoiceValue(db, "paid"))
                        && "backup-verified-signature".equals(singleInvoiceValue(db, "paymentSignature"))
                        && "1700000000000".equals(singleInvoiceValue(db, "paidAt")),
                "Roundtrip dropped invoice crypto payment or paid evidence");
    }

    private static void assertBaseline(Context context, File unrelated, String preferences) throws Exception {
        SQLiteDatabase db = BillingDb.get(context).db();
        check("baseline".equals(value(db, "settings", "value", "key", "integrity")),
                "Rejected import changed the billing database");
        check("baseline".equals(readAttachment(context, "faktury/baseline.pdf")),
                "Rejected import changed billing files");
        assertUnrelated(context, unrelated, preferences);
    }

    private static void assertUnrelated(Context context, File unrelated, String preferences) throws Exception {
        check("do-not-change".equals(read(unrelated)), "Restore changed an unrelated NEIN file");
        String current = context.getSharedPreferences("nein-language", Context.MODE_PRIVATE).getAll().toString();
        check(preferences.equals(current), "Restore changed unrelated NEIN settings");
    }

    private static void expectRejected(Context context, File archive, char[] password, String message) throws Exception {
        try {
            BillingBackup.validateBackup(context, Uri.fromFile(archive), password);
            throw new AssertionError("Validation accepted invalid billing backup: " + message);
        } catch (IOException expected) {
            check(BillingDb.get(context).db().isOpen(), "Rejected validation did not leave the database usable");
        }
        try {
            BillingBackup.importBackup(context, Uri.fromFile(archive), password);
            throw new AssertionError(message);
        } catch (IOException expected) {
            check(BillingDb.get(context).db().isOpen(), "Rejected import did not leave the database usable");
        }
    }

    private static File archiveWithEntry(Context context, File valid, String name, byte[] content) throws Exception {
        File output = new File(context.getCacheDir(), "billing-malicious-" + Math.abs(name.hashCode()) + ".zip");
        try (ZipFile input = new ZipFile(valid);
             ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(output))) {
            Enumeration<? extends ZipEntry> entries = input.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                zip.putNextEntry(new ZipEntry(entry.getName()));
                try (InputStream stream = input.getInputStream(entry)) {
                    copy(stream, zip);
                }
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
            zip.closeEntry();
        }
        return output;
    }

    private static void assertArchiveEntries(Context context, File archive) throws Exception {
        File zipFile = new File(context.getCacheDir(), "backup-entries.zip");
        BackupCipher.decrypt(archive, zipFile, PASSWORD);
        Set<String> names = new HashSet<>();
        try (ZipFile zip = new ZipFile(zipFile)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) names.add(entries.nextElement().getName());
        }
        Set<String> expected = new HashSet<>(Arrays.asList("faktury.db", "faktury/2026/invoice.pdf",
                "vydaje/receipt.jpg", "dokumenty/registration.png", "expenses/current.jpg", "documents/current.png"));
        check(expected.equals(names), "Export contains unexpected or missing entries: " + names);
    }

    private static void resetBilling(Context context) throws Exception {
        BillingDb.closeInstance();
        File root = BillingFiles.root(context);
        delete(root);
        if (!root.mkdirs()) throw new IOException("Cannot reset billing test folder");
        File database = BillingDb.databaseFile(context);
        delete(database);
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            delete(new File(database.getAbsolutePath() + suffix));
        }
        BillingDb.get(context).db();
    }

    private static void insert(SQLiteDatabase db, String table, String firstKey, String firstValue,
                               String secondKey, String secondValue) {
        ContentValues values = new ContentValues();
        values.put(firstKey, firstValue);
        values.put(secondKey, secondValue);
        check(db.insertOrThrow(table, null, values) > 0, "Cannot insert test row");
    }

    private static long count(SQLiteDatabase db, String table) {
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            check(cursor.moveToFirst(), "Cannot count test rows");
            return cursor.getLong(0);
        }
    }

    private static String value(SQLiteDatabase db, String table, String column, String key, String wanted) {
        try (Cursor cursor = db.query(table, new String[]{column}, key + "=?", new String[]{wanted},
                null, null, null)) {
            check(cursor.moveToFirst(), "Expected test row is missing");
            return cursor.getString(0);
        }
    }

    private static String singleInvoiceValue(SQLiteDatabase db, String column) {
        try (Cursor cursor = db.query("invoices", new String[]{column}, null, null,
                null, null, null)) {
            check(cursor.moveToFirst(), "Expected paid invoice is missing");
            return cursor.getString(0);
        }
    }

    private static void writeBillingFile(Context context, String relative, String content) throws Exception {
        File file = new File(BillingFiles.root(context), relative);
        write(file, content);
    }

    private static void write(File file, String content) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create test folder");
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readAttachment(Context context, String stored) throws Exception {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, stored);
             InputStream input = new FileInputStream(plaintext.file());
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            copy(input, output);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void copy(InputStream input, java.io.OutputStream output) throws Exception {
        byte[] buffer = new byte[16384];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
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
