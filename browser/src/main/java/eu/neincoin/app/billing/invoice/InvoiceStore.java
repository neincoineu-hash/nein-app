package eu.neincoin.app.billing.invoice;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import eu.neincoin.app.InvoicePaymentSupport;
import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;

public final class InvoiceStore {
    public static final class ValidationException extends Exception {
        public final String translationKey;

        public ValidationException(String translationKey) {
            super(translationKey);
            this.translationKey = translationKey;
        }
    }

    public static final class PaymentException extends Exception {
        public final String translationKey;

        public PaymentException(String translationKey) {
            super(translationKey);
            this.translationKey = translationKey;
        }

        public PaymentException(String translationKey, Throwable cause) {
            super(translationKey, cause);
            this.translationKey = translationKey;
        }
    }

    public static final class EmployerInUseException extends Exception {
        public final int invoiceCount;

        public EmployerInUseException(int invoiceCount) {
            super("Client has invoices");
            this.invoiceCount = invoiceCount;
        }
    }

    private static final DateTimeFormatter DATES = DateTimeFormatter
            .ofPattern("d.M.uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final String[] SUPPLIER_KEYS = {
            "name", "ico", "dic", "tel", "email", "street", "psc", "city", "country", "ucet", "stNr"
    };

    private InvoiceStore() {}

    public static String formatDate(LocalDate date) {
        return DATES.format(date);
    }

    public static LocalDate parseDate(String value) {
        return LocalDate.parse(value == null ? "" : value.trim(), DATES);
    }

    public static BigDecimal parseAmount(String value) {
        String normalized = value == null ? "" : value.trim().replace(',', '.');
        if (normalized.isEmpty()) throw new NumberFormatException("Empty amount");
        return new BigDecimal(normalized).setScale(2, RoundingMode.HALF_UP);
    }

    public static int numericPart(String number) {
        if (number == null) return 0;
        String prefix = number.trim();
        int slash = prefix.indexOf('/');
        if (slash >= 0) prefix = prefix.substring(0, slash);
        try {
            return Integer.parseInt(prefix.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public static String nextInvoiceNumber(Context context, int year) {
        int maximum = 0;
        for (Invoice invoice : invoices(context, year)) {
            maximum = Math.max(maximum, numericPart(invoice.number));
        }
        return (maximum + 1) + "/" + year;
    }

    public static boolean duplicateNumber(Context context, String number, int year, long excludedId) {
        try (Cursor cursor = BillingDb.get(context).db().rawQuery(
                "SELECT COUNT(*) FROM invoices WHERE number=? AND year=? AND id<>?",
                new String[]{number.trim(), String.valueOf(year), String.valueOf(excludedId)})) {
            return cursor.moveToFirst() && cursor.getInt(0) > 0;
        }
    }

    public static List<Invoice> invoices(Context context, int year) {
        return invoices(BillingDb.get(context).db(), year);
    }

    public static List<Invoice> invoices(SQLiteDatabase db, int year) {
        List<Invoice> result = new ArrayList<>();
        try (Cursor cursor = db.query("invoices", null,
                "year=?", new String[]{String.valueOf(year)}, null, null, "id ASC")) {
            while (cursor.moveToNext()) result.add(invoice(cursor));
        }
        Collections.sort(result, Comparator.comparingInt((Invoice invoice) -> numericPart(invoice.number))
                .thenComparing(invoice -> invoice.number)
                .thenComparingLong(invoice -> invoice.id));
        return result;
    }

    public static Invoice invoice(Context context, long id) {
        try (Cursor cursor = BillingDb.get(context).db().query("invoices", null,
                "id=?", new String[]{String.valueOf(id)}, null, null, null)) {
            return cursor.moveToFirst() ? invoice(cursor) : null;
        }
    }

    public static BigDecimal yearlyTotal(List<Invoice> invoices) {
        String currency = null;
        BigDecimal total = BigDecimal.ZERO;
        for (Invoice invoice : invoices) {
            String invoiceCurrency = normalizeCurrency(invoice.currency);
            if (currency != null && !currency.equals(invoiceCurrency)) {
                throw new IllegalArgumentException("Cannot total different invoice currencies");
            }
            currency = invoiceCurrency;
            total = total.add(invoice.amount);
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal yearlyTotal(List<Invoice> invoices, String currency) {
        return yearlyTotal(invoicesForCurrency(invoices, currency));
    }

    public static Map<String, BigDecimal> yearlyTotals(List<Invoice> invoices) {
        Map<String, BigDecimal> totals = new java.util.LinkedHashMap<>();
        for (Invoice invoice : invoices) {
            String currency = normalizeCurrency(invoice.currency);
            BigDecimal current = totals.get(currency);
            totals.put(currency, (current == null ? BigDecimal.ZERO : current).add(invoice.amount));
        }
        for (Map.Entry<String, BigDecimal> entry : totals.entrySet()) {
            entry.setValue(entry.getValue().setScale(2, RoundingMode.HALF_UP));
        }
        return totals;
    }

    public static List<Invoice> invoicesForCurrency(List<Invoice> invoices, String currency) {
        String selected = normalizeCurrency(currency);
        List<Invoice> result = new ArrayList<>();
        for (Invoice invoice : invoices) {
            if (selected.equals(normalizeCurrency(invoice.currency))) result.add(invoice);
        }
        return result;
    }

    public static String normalizeCurrency(String currency) {
        return eu.neincoin.app.billing.settings.BillingFormat.currencyCode(currency);
    }

    public static List<Employer> employers(Context context) {
        return employerList(context, false);
    }

    public static List<Employer> archivedEmployers(Context context) {
        return employerList(context, true);
    }

    private static List<Employer> employerList(Context context, boolean archived) {
        List<Employer> result = new ArrayList<>();
        try (Cursor cursor = BillingDb.get(context).db().query("employers", null,
                "archived=?", new String[]{archived ? "1" : "0"}, null, null,
                "name COLLATE NOCASE ASC, id ASC")) {
            while (cursor.moveToNext()) result.add(employer(cursor));
        }
        return result;
    }

    public static Employer employer(Context context, long id) {
        try (Cursor cursor = BillingDb.get(context).db().query("employers", null,
                "id=?", new String[]{String.valueOf(id)}, null, null, null)) {
            return cursor.moveToFirst() ? employer(cursor) : null;
        }
    }

    public static Map<Long, String> employerNames(Context context) {
        Map<Long, String> result = new HashMap<>();
        try (Cursor cursor = BillingDb.get(context).db().query("employers",
                new String[]{"id", "name"}, null, null, null, null, null)) {
            while (cursor.moveToNext()) result.put(cursor.getLong(0), stringValue(cursor, "name"));
        }
        return result;
    }

    public static long saveEmployer(Context context, Employer employer) {
        ContentValues values = employerValues(employer);
        SQLiteDatabase db = BillingDb.get(context).db();
        if (employer.id == 0) {
            employer.id = db.insertOrThrow("employers", null, values);
        } else {
            db.update("employers", values, "id=?", new String[]{String.valueOf(employer.id)});
        }
        return employer.id;
    }

    public static int invoiceCount(Context context, long employerId) {
        try (Cursor cursor = BillingDb.get(context).db().rawQuery(
                "SELECT COUNT(*) FROM invoices WHERE employerId=?",
                new String[]{String.valueOf(employerId)})) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    public static void archiveEmployer(Context context, long employerId) {
        setEmployerArchived(context, employerId, true);
    }

    public static void restoreEmployer(Context context, long employerId) {
        setEmployerArchived(context, employerId, false);
    }

    private static void setEmployerArchived(Context context, long employerId, boolean archived) {
        ContentValues values = new ContentValues();
        values.put("archived", archived ? 1 : 0);
        BillingDb.get(context).db().update("employers", values, "id=?",
                new String[]{String.valueOf(employerId)});
    }

    public static void deleteEmployer(Context context, long employerId) throws EmployerInUseException {
        int count = invoiceCount(context, employerId);
        if (count > 0) throw new EmployerInUseException(count);
        BillingDb.get(context).db().delete("employers", "id=?", new String[]{String.valueOf(employerId)});
    }

    public static void saveInvoice(Context context, Invoice invoice, boolean updateDefaults)
            throws ValidationException {
        Invoice stored = invoice.id == 0 ? null : invoice(context, invoice.id);
        if (stored != null && stored.paid) throw new ValidationException("if_paid_locked");
        LocalDate issue;
        try {
            issue = parseDate(invoice.issueDate);
        } catch (RuntimeException error) {
            throw new ValidationException("if_invalid_issue");
        }
        invoice.year = issue.getYear();
        invoice.number = invoice.number == null ? "" : invoice.number.trim();
        if (invoice.number.isEmpty()) invoice.number = nextInvoiceNumber(context, invoice.year);
        if (duplicateNumber(context, invoice.number, invoice.year, invoice.id)) {
            throw new ValidationException("if_duplicate");
        }
        if (invoice.amount == null) throw new ValidationException("if_invalid_amount");
        invoice.amount = invoice.amount.setScale(2, RoundingMode.HALF_UP);
        invoice.currency = normalizeCurrency(invoice.currency);
        if (invoice.vatRate == null || invoice.vatRate.signum() < 0
                || invoice.vatRate.compareTo(new BigDecimal("100")) > 0) {
            throw new ValidationException("if_invalid_vat_rate");
        }
        invoice.vatRate = invoice.vatRate.setScale(2, RoundingMode.HALF_UP);
        if (invoice.vatCategory == null || !invoice.vatCategory.matches("S|Z|E|O")) {
            throw new ValidationException("if_invalid_vat_category");
        }
        invoice.paid = false;
        invoice.paymentSignature = stored == null ? "" : stored.paymentSignature;
        invoice.paidAt = stored == null ? 0 : stored.paidAt;
        normalizePayment(context, invoice);
        normalizeRateProvenance(invoice, stored);
        ContentValues values = invoiceValues(invoice);
        SQLiteDatabase db = BillingDb.get(context).db();
        db.beginTransaction();
        try {
            if (invoice.id == 0) {
                invoice.id = db.insertOrThrow("invoices", null, values);
            } else {
                db.update("invoices", values, "id=?", new String[]{String.valueOf(invoice.id)});
            }
            if (updateDefaults) {
                ContentValues defaults = new ContentValues();
                defaults.put("defProject", invoice.project);
                defaults.put("defDescription", invoice.description);
                defaults.put("defPlace", invoice.place);
                db.update("employers", defaults, "id=?", new String[]{String.valueOf(invoice.employerId)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void normalizePayment(Context context, Invoice invoice) throws ValidationException {
        invoice.cryptoRecipient = nullToEmpty(invoice.cryptoRecipient).trim();
        invoice.cryptoAmount = nullToEmpty(invoice.cryptoAmount).trim();
        invoice.paymentReference = nullToEmpty(invoice.paymentReference).trim();
        invoice.cryptoAsset = nullToEmpty(invoice.cryptoAsset).trim().toUpperCase(Locale.ROOT);
        if (invoice.cryptoAsset.isEmpty()) invoice.cryptoAsset = "SOL";
        if (invoice.cryptoRecipient.isEmpty() && invoice.cryptoAmount.isEmpty()) {
            invoice.cryptoAsset = "SOL";
            invoice.paymentReference = "";
            return;
        }
        if (!InvoicePaymentSupport.isValidAddress(invoice.cryptoRecipient)) {
            throw new ValidationException("if_invalid_recipient");
        }
        if (!"SOL".equals(invoice.cryptoAsset) && !"NEIN".equals(invoice.cryptoAsset)) {
            throw new ValidationException("if_invalid_asset");
        }
        try {
            invoice.cryptoAmount = InvoicePaymentSupport.normalizeAmount(
                    invoice.cryptoAsset, invoice.cryptoAmount);
        } catch (RuntimeException error) {
            throw new ValidationException("if_invalid_crypto_amount");
        }
        if (invoice.paymentReference.isEmpty()) {
            do {
                invoice.paymentReference = InvoicePaymentSupport.newPaymentReference();
            } while (paymentValueInUse(context, "paymentReference", invoice.paymentReference, invoice.id));
        }
        if (!InvoicePaymentSupport.isValidAddress(invoice.paymentReference)) {
            throw new ValidationException("if_invalid_reference");
        }
        if (paymentValueInUse(context, "paymentReference", invoice.paymentReference, invoice.id)) {
            throw new ValidationException("if_reference_used");
        }
    }

    private static void normalizeRateProvenance(Invoice invoice, Invoice stored) {
        invoice.cryptoRate = nullToEmpty(invoice.cryptoRate).trim();
        invoice.cryptoRateCurrency = nullToEmpty(invoice.cryptoRateCurrency).trim();
        invoice.cryptoRateSource = nullToEmpty(invoice.cryptoRateSource).trim();
        boolean complete = invoice.hasCryptoRateProvenance();
        if (!complete && stored != null && stored.hasCryptoRateProvenance()
                && invoice.currency.equals(stored.currency)
                && invoice.cryptoAsset.equals(stored.cryptoAsset)
                && invoice.cryptoAmount.equals(stored.cryptoAmount)) {
            invoice.cryptoRate = stored.cryptoRate;
            invoice.cryptoRateCurrency = stored.cryptoRateCurrency;
            invoice.cryptoRateSource = stored.cryptoRateSource;
            invoice.cryptoRateAt = stored.cryptoRateAt;
            complete = true;
        }
        if (!complete || invoice.cryptoAmount.isEmpty()) {
            invoice.cryptoRate = "";
            invoice.cryptoRateCurrency = "";
            invoice.cryptoRateSource = "";
            invoice.cryptoRateAt = 0;
        }
    }

    public static String paymentUri(Invoice invoice, String label, String message) {
        if (!invoice.hasCryptoPayment()) return "";
        return InvoicePaymentSupport.paymentUri(invoice.cryptoRecipient, invoice.cryptoAsset,
                invoice.cryptoAmount, label, message, invoice.paymentReference);
    }

    public static Invoice verifyPayment(Context context, long invoiceId) throws PaymentException {
        Invoice invoice = invoice(context, invoiceId);
        if (invoice == null) throw new PaymentException("if_payment_missing");
        if (invoice.isCryptoPaid()) return invoice;
        if (invoice.paid) throw new PaymentException("if_paid_locked");
        if (!invoice.hasCryptoPayment()) throw new PaymentException("if_payment_missing");
        InvoicePaymentSupport.VerifiedPayment verified;
        try {
            verified = InvoicePaymentSupport.verifyPayment(invoice.cryptoRecipient, invoice.cryptoAsset,
                    invoice.cryptoAmount, invoice.paymentReference);
        } catch (Exception error) {
            throw new PaymentException("if_verify_failed", error);
        }
        completeVerifiedPayment(context, invoiceId, invoice.paymentReference, verified.signature, verified.paidAt);
        return invoice(context, invoiceId);
    }

    static void completeVerifiedPayment(Context context, long invoiceId, String reference,
                                        String signature, long paidAt) throws PaymentException {
        if (signature == null || signature.trim().isEmpty() || !signature.equals(signature.trim())) {
            throw new PaymentException("if_verify_failed");
        }
        if (paymentValueInUse(context, "paymentSignature", signature, invoiceId)) {
            throw new PaymentException("if_signature_used");
        }
        ContentValues values = paidValues(signature, paidAt > 0 ? paidAt : System.currentTimeMillis());
        try {
            int updated = BillingDb.get(context).db().update("invoices", values,
                    "id=? AND paid=0 AND paymentReference=?",
                    new String[]{String.valueOf(invoiceId), reference});
            if (updated == 1) return;
        } catch (android.database.SQLException error) {
            throw new PaymentException("if_signature_used", error);
        }
        Invoice current = invoice(context, invoiceId);
        if (current != null && current.paid && signature.equals(current.paymentSignature)) return;
        throw new PaymentException(current != null && current.paid ? "if_paid_locked" : "if_verify_failed");
    }

    public static Invoice markManualPaid(Context context, long invoiceId) throws PaymentException {
        Invoice invoice = invoice(context, invoiceId);
        if (invoice == null) throw new PaymentException("if_payment_missing");
        if (invoice.paid) return invoice;
        ContentValues values = paidValues("", System.currentTimeMillis());
        int updated = BillingDb.get(context).db().update("invoices", values, "id=? AND paid=0",
                new String[]{String.valueOf(invoiceId)});
        if (updated != 1) throw new PaymentException("if_paid_locked");
        return invoice(context, invoiceId);
    }

    public static Invoice resetPaid(Context context, long invoiceId) {
        ContentValues values = new ContentValues();
        values.put("paid", 0);
        values.put("paymentSignature", "");
        values.put("paidAt", 0);
        BillingDb.get(context).db().update("invoices", values, "id=?",
                new String[]{String.valueOf(invoiceId)});
        return invoice(context, invoiceId);
    }

    private static ContentValues paidValues(String signature, long paidAt) {
        ContentValues values = new ContentValues();
        values.put("paid", 1);
        values.put("paymentSignature", nullToEmpty(signature));
        values.put("paidAt", paidAt);
        return values;
    }

    private static boolean paymentValueInUse(Context context, String column, String value, long excludedId) {
        try (Cursor cursor = BillingDb.get(context).db().rawQuery("SELECT COUNT(*) FROM invoices WHERE "
                        + column + "=? AND id<>?", new String[]{value, String.valueOf(excludedId)})) {
            return cursor.moveToFirst() && cursor.getInt(0) > 0;
        }
    }

    public static void updatePdfPath(Context context, long invoiceId, String path) {
        ContentValues values = new ContentValues();
        values.put("pdfPath", path);
        BillingDb.get(context).db().update("invoices", values, "id=?",
                new String[]{String.valueOf(invoiceId)});
    }

    public static void deleteInvoice(Context context, Invoice invoice) {
        BillingDb.get(context).db().delete("invoices", "id=?", new String[]{String.valueOf(invoice.id)});
        BillingFiles.delete(context, invoice.pdfPath);
    }

    public static Map<String, String> supplier(Context context) {
        Map<String, String> result = new HashMap<>();
        SQLiteDatabase db = BillingDb.get(context).db();
        for (String key : SUPPLIER_KEYS) {
            String value = "";
            try (Cursor cursor = db.query("settings", new String[]{"value"}, "key=?",
                    new String[]{"sup_" + key}, null, null, null)) {
                if (cursor.moveToFirst() && !cursor.isNull(0)) value = cursor.getString(0);
            }
            result.put(key, value);
        }
        return result;
    }

    public static String currency(Context context) {
        try (Cursor cursor = BillingDb.get(context).db().query("settings", new String[]{"value"},
                "key=?", new String[]{"cur"}, null, null, null)) {
            if (cursor.moveToFirst() && !cursor.isNull(0) && !cursor.getString(0).isEmpty()) {
                return cursor.getString(0);
            }
        }
        return "€";
    }

    private static ContentValues invoiceValues(Invoice invoice) {
        ContentValues values = new ContentValues();
        values.put("number", invoice.number);
        values.put("year", invoice.year);
        values.put("issueDate", invoice.issueDate.trim());
        values.put("dueDate", invoice.dueDate.trim());
        values.put("employerId", invoice.employerId);
        values.put("project", nullToEmpty(invoice.project));
        values.put("description", nullToEmpty(invoice.description));
        values.put("place", nullToEmpty(invoice.place));
        values.put("dateFrom", nullToEmpty(invoice.dateFrom));
        values.put("dateTo", nullToEmpty(invoice.dateTo));
        values.put("amount", invoice.amount.toPlainString());
        values.put("currency", normalizeCurrency(invoice.currency));
        values.put("vatRate", invoice.vatRate == null ? "0" : invoice.vatRate.toPlainString());
        values.put("vatCategory", invoice.vatCategory == null ? "S" : invoice.vatCategory);
        values.put("pdfPath", nullToEmpty(invoice.pdfPath));
        values.put("cryptoRecipient", nullToEmpty(invoice.cryptoRecipient));
        values.put("cryptoAsset", nullToEmpty(invoice.cryptoAsset));
        values.put("cryptoAmount", nullToEmpty(invoice.cryptoAmount));
        values.put("cryptoRate", nullToEmpty(invoice.cryptoRate));
        values.put("cryptoRateCurrency", nullToEmpty(invoice.cryptoRateCurrency));
        values.put("cryptoRateSource", nullToEmpty(invoice.cryptoRateSource));
        values.put("cryptoRateAt", invoice.cryptoRateAt);
        values.put("paymentReference", nullToEmpty(invoice.paymentReference));
        values.put("paid", invoice.paid ? 1 : 0);
        values.put("paymentSignature", nullToEmpty(invoice.paymentSignature));
        values.put("paidAt", invoice.paidAt);
        return values;
    }

    private static ContentValues employerValues(Employer employer) {
        ContentValues values = new ContentValues();
        values.put("name", employer.name.trim());
        values.put("street", nullToEmpty(employer.street));
        values.put("city", nullToEmpty(employer.city));
        values.put("country", nullToEmpty(employer.country).trim().toUpperCase(Locale.ROOT));
        values.put("ico", nullToEmpty(employer.ico));
        values.put("dic", nullToEmpty(employer.dic));
        values.put("icDph", nullToEmpty(employer.icDph));
        values.put("stNrDe", nullToEmpty(employer.stNrDe));
        values.put("email", nullToEmpty(employer.email));
        values.put("reverseCharge", employer.reverseCharge ? 1 : 0);
        values.put("archived", employer.archived ? 1 : 0);
        values.put("dueDays", employer.dueDays);
        values.put("defProject", nullToEmpty(employer.defProject));
        values.put("defDescription", nullToEmpty(employer.defDescription));
        values.put("defPlace", nullToEmpty(employer.defPlace));
        return values;
    }

    private static Invoice invoice(Cursor cursor) {
        Invoice invoice = new Invoice();
        invoice.id = longValue(cursor, "id");
        invoice.number = stringValue(cursor, "number");
        invoice.year = intValue(cursor, "year");
        invoice.issueDate = stringValue(cursor, "issueDate");
        invoice.dueDate = stringValue(cursor, "dueDate");
        invoice.employerId = longValue(cursor, "employerId");
        invoice.project = stringValue(cursor, "project");
        invoice.description = stringValue(cursor, "description");
        invoice.place = stringValue(cursor, "place");
        invoice.dateFrom = stringValue(cursor, "dateFrom");
        invoice.dateTo = stringValue(cursor, "dateTo");
        String amount = stringValue(cursor, "amount");
        try {
            invoice.amount = new BigDecimal(amount.isEmpty() ? "0" : amount);
        } catch (NumberFormatException ignored) {
            invoice.amount = BigDecimal.ZERO;
        }
        invoice.currency = normalizeCurrency(stringValue(cursor, "currency"));
        String vatRate = stringValue(cursor, "vatRate");
        try {
            invoice.vatRate = new BigDecimal(vatRate.isEmpty() ? "0" : vatRate);
        } catch (NumberFormatException ignored) {
            invoice.vatRate = BigDecimal.ZERO;
        }
        invoice.vatCategory = stringValue(cursor, "vatCategory");
        if (!invoice.vatCategory.matches("S|Z|E|O")) invoice.vatCategory = "S";
        invoice.pdfPath = stringValue(cursor, "pdfPath");
        invoice.cryptoRecipient = stringValue(cursor, "cryptoRecipient");
        invoice.cryptoAsset = stringValue(cursor, "cryptoAsset");
        if (invoice.cryptoAsset.isEmpty()) invoice.cryptoAsset = "SOL";
        invoice.cryptoAmount = stringValue(cursor, "cryptoAmount");
        invoice.cryptoRate = stringValue(cursor, "cryptoRate");
        invoice.cryptoRateCurrency = stringValue(cursor, "cryptoRateCurrency");
        invoice.cryptoRateSource = stringValue(cursor, "cryptoRateSource");
        invoice.cryptoRateAt = longValue(cursor, "cryptoRateAt");
        invoice.paymentReference = stringValue(cursor, "paymentReference");
        invoice.paid = intValue(cursor, "paid") != 0;
        invoice.paymentSignature = stringValue(cursor, "paymentSignature");
        invoice.paidAt = longValue(cursor, "paidAt");
        return invoice;
    }

    private static Employer employer(Cursor cursor) {
        Employer employer = new Employer();
        employer.id = longValue(cursor, "id");
        employer.name = stringValue(cursor, "name");
        employer.street = stringValue(cursor, "street");
        employer.city = stringValue(cursor, "city");
        employer.country = stringValue(cursor, "country");
        if (employer.country.isEmpty()) employer.country = "SK";
        employer.ico = stringValue(cursor, "ico");
        employer.dic = stringValue(cursor, "dic");
        employer.icDph = stringValue(cursor, "icDph");
        employer.stNrDe = stringValue(cursor, "stNrDe");
        employer.email = stringValue(cursor, "email");
        employer.reverseCharge = intValue(cursor, "reverseCharge") != 0;
        employer.archived = intValue(cursor, "archived") != 0;
        employer.dueDays = intValue(cursor, "dueDays", 14);
        employer.defProject = stringValue(cursor, "defProject");
        employer.defDescription = stringValue(cursor, "defDescription");
        employer.defPlace = stringValue(cursor, "defPlace");
        return employer;
    }

    private static String stringValue(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? "" : cursor.getString(index);
    }

    private static int intValue(Cursor cursor, String column) {
        return intValue(cursor, column, 0);
    }

    private static int intValue(Cursor cursor, String column, int fallback) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? fallback : cursor.getInt(index);
    }

    private static long longValue(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? 0 : cursor.getLong(index);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
