package eu.neincoin.app.billing.overview;

import android.content.ContentValues;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import eu.neincoin.app.billing.settings.BillingFormat;

final class OverviewStore {
    private OverviewStore() {}

    static Snapshot load(SQLiteDatabase db, int year, LocalDate today) {
        return load(db, year, today, BillingFormat.currency(db));
    }

    static Snapshot load(SQLiteDatabase db, int year, LocalDate today, String currency) {
        String baseCurrency = BillingFormat.currency(db);
        List<eu.neincoin.app.billing.invoice.Invoice> allInvoices =
                eu.neincoin.app.billing.invoice.InvoiceStore.invoices(db, year);
        Map<String, BigDecimal> invoicedByCurrency = invoicedTotals(allInvoices, baseCurrency);
        Map<String, PaymentSummary> paymentsByCurrency = paymentSummaries(allInvoices, today, baseCurrency);
        List<String> currencies = new ArrayList<>(invoicedByCurrency.keySet());
        String selected = currency == null || currency.trim().isEmpty()
                ? baseCurrency : BillingFormat.currencyCode(currency);
        if (!currencies.contains(selected)) selected = baseCurrency;
        boolean base = baseCurrency.equals(selected);
        BigDecimal socialDefault = decimalSetting(db, "soc_monthly", BigDecimal.ZERO);
        BigDecimal healthDefault = decimalSetting(db, "zdrav_monthly", BigDecimal.ZERO);
        Map<Integer, BigDecimal> social = insurance(db, "soc", year);
        Map<Integer, BigDecimal> health = insurance(db, "zdrav", year);
        List<CustomItem> items = customItems(db);
        List<BigDecimal> monthly = new ArrayList<>();
        if (base) for (CustomItem item : items) monthly.add(item.amount);
        List<eu.neincoin.app.billing.invoice.Invoice> invoices =
                eu.neincoin.app.billing.invoice.InvoiceStore.invoicesForCurrency(allInvoices, selected);
        PaymentSummary payments = PaymentSummary.from(invoices, today, selected);
        YearSummary summary = YearSummary.calculate(year, today.getYear(), today.getMonthValue(),
                eu.neincoin.app.billing.invoice.InvoiceStore.yearlyTotal(invoices, selected),
                base ? receipts(db, year) : BigDecimal.ZERO,
                base ? socialDefault : BigDecimal.ZERO, base ? healthDefault : BigDecimal.ZERO,
                base ? social : java.util.Collections.emptyMap(),
                base ? health : java.util.Collections.emptyMap(), monthly);
        return new Snapshot(summary, socialDefault, healthDefault, social, health, items,
                selected, currencies, payments, base, invoicedByCurrency, paymentsByCurrency);
    }

    static Map<String, BigDecimal> invoicedTotals(
            Iterable<eu.neincoin.app.billing.invoice.Invoice> invoices, String baseCurrency) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        if (invoices == null) return result;
        for (eu.neincoin.app.billing.invoice.Invoice invoice : invoices) {
            String currency = eu.neincoin.app.billing.invoice.InvoiceStore.normalizeCurrency(invoice.currency);
            BigDecimal amount = invoice.amount == null ? BigDecimal.ZERO : invoice.amount;
            result.put(currency, result.getOrDefault(currency, BigDecimal.ZERO).add(amount));
        }
        return result;
    }

    static Map<String, PaymentSummary> paymentSummaries(
            Iterable<eu.neincoin.app.billing.invoice.Invoice> invoices, LocalDate today,
            String baseCurrency) {
        Map<String, List<eu.neincoin.app.billing.invoice.Invoice>> grouped = new LinkedHashMap<>();
        if (invoices != null) {
            for (eu.neincoin.app.billing.invoice.Invoice invoice : invoices) {
                String currency = eu.neincoin.app.billing.invoice.InvoiceStore.normalizeCurrency(invoice.currency);
                grouped.computeIfAbsent(currency, key -> new ArrayList<>()).add(invoice);
            }
        }
        Map<String, PaymentSummary> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<eu.neincoin.app.billing.invoice.Invoice>> entry : grouped.entrySet()) {
            result.put(entry.getKey(), PaymentSummary.from(entry.getValue(), today, entry.getKey()));
        }
        return result;
    }

    static List<String> currencies(SQLiteDatabase db, String baseCurrency) {
        List<eu.neincoin.app.billing.invoice.Invoice> invoices = new ArrayList<>();
        try (Cursor cursor = db.query("invoices", new String[]{"currency"}, null, null,
                null, null, null)) {
            while (cursor.moveToNext()) {
                eu.neincoin.app.billing.invoice.Invoice invoice =
                        new eu.neincoin.app.billing.invoice.Invoice();
                invoice.currency = cursor.isNull(0) ? "" : cursor.getString(0);
                invoices.add(invoice);
            }
        }
        return currencies(invoices, baseCurrency);
    }

    static List<String> currencies(Iterable<eu.neincoin.app.billing.invoice.Invoice> invoices,
                                   String baseCurrency) {
        String base = BillingFormat.currencyCode(baseCurrency);
        java.util.LinkedHashSet<String> present = new java.util.LinkedHashSet<>();
        for (eu.neincoin.app.billing.invoice.Invoice invoice : invoices) {
            present.add(eu.neincoin.app.billing.invoice.InvoiceStore.normalizeCurrency(invoice.currency));
        }
        present.remove(base);
        List<String> result = new ArrayList<>();
        result.add(base);
        result.addAll(present);
        return result;
    }

    static BigDecimal decimalSetting(SQLiteDatabase db, String key, BigDecimal fallback) {
        try (Cursor cursor = db.query("settings", new String[]{"value"}, "key=?",
                new String[]{key}, null, null, null)) {
            return cursor.moveToFirst() ? BillingFormat.parseDecimal(cursor.getString(0), fallback) : fallback;
        }
    }

    static void setSetting(SQLiteDatabase db, String key, BigDecimal value) {
        ContentValues values = new ContentValues();
        values.put("key", key);
        values.put("value", value.toPlainString());
        db.insertWithOnConflict("settings", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    static void setInsurance(SQLiteDatabase db, String type, int year, int month, BigDecimal amount) {
        db.beginTransaction();
        try {
            deleteInsurance(db, type, year, month);
            ContentValues values = new ContentValues();
            values.put("type", type);
            values.put("year", year);
            values.put("month", month);
            values.put("amount", amount.toPlainString());
            db.insertOrThrow("insurance", null, values);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    static void deleteInsurance(SQLiteDatabase db, String type, int year, int month) {
        db.delete("insurance", "type=? AND year=? AND month=?",
                new String[]{type, String.valueOf(year), String.valueOf(month)});
    }

    static void saveCustom(SQLiteDatabase db, Long id, String name, BigDecimal amount) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("amount", amount.toPlainString());
        if (id == null) db.insertOrThrow("custom_items", null, values);
        else db.update("custom_items", values, "id=?", new String[]{String.valueOf(id)});
    }

    static void deleteCustom(SQLiteDatabase db, long id) {
        db.delete("custom_items", "id=?", new String[]{String.valueOf(id)});
    }

    private static Map<Integer, BigDecimal> insurance(SQLiteDatabase db, String type, int year) {
        Map<Integer, BigDecimal> result = new LinkedHashMap<>();
        try (Cursor cursor = db.query("insurance", new String[]{"month", "amount"},
                "type=? AND year=?", new String[]{type, String.valueOf(year)},
                null, null, "id DESC")) {
            while (cursor.moveToNext()) {
                int month = cursor.getInt(0);
                if (!result.containsKey(month)) {
                    result.put(month, BillingFormat.parseDecimal(cursor.getString(1), BigDecimal.ZERO));
                }
            }
        }
        return result;
    }

    private static List<CustomItem> customItems(SQLiteDatabase db) {
        List<CustomItem> result = new ArrayList<>();
        try (Cursor cursor = db.query("custom_items", new String[]{"id", "name", "amount"},
                null, null, null, null, "name COLLATE NOCASE ASC, id ASC")) {
            while (cursor.moveToNext()) {
                result.add(new CustomItem(cursor.getLong(0), cursor.getString(1),
                        BillingFormat.parseDecimal(cursor.getString(2), BigDecimal.ZERO)));
            }
        }
        return result;
    }

    private static BigDecimal receipts(SQLiteDatabase db, int year) {
        BigDecimal total = BigDecimal.ZERO;
        try (Cursor cursor = db.rawQuery("SELECT amount, excluded FROM expenses WHERE date LIKE ?",
                new String[]{year + "-%"})) {
            while (cursor.moveToNext()) {
                BigDecimal amount = BillingFormat.parseDecimal(cursor.getString(0), BigDecimal.ZERO);
                BigDecimal excluded = BillingFormat.parseDecimal(cursor.getString(1), BigDecimal.ZERO);
                total = total.add(amount.subtract(excluded));
            }
        }
        return total;
    }

    static final class CustomItem {
        final long id;
        final String name;
        final BigDecimal amount;

        CustomItem(long id, String name, BigDecimal amount) {
            this.id = id;
            this.name = name;
            this.amount = amount;
        }
    }

    static final class Snapshot {
        final YearSummary summary;
        final BigDecimal socialDefault;
        final BigDecimal healthDefault;
        final Map<Integer, BigDecimal> social;
        final Map<Integer, BigDecimal> health;
        final List<CustomItem> custom;
        final String currency;
        final List<String> currencies;
        final PaymentSummary payments;
        final boolean baseCurrency;
        final Map<String, BigDecimal> invoicedByCurrency;
        final Map<String, PaymentSummary> paymentsByCurrency;

        Snapshot(YearSummary summary, BigDecimal socialDefault, BigDecimal healthDefault,
                 Map<Integer, BigDecimal> social, Map<Integer, BigDecimal> health,
                 List<CustomItem> custom, String currency, List<String> currencies,
                 PaymentSummary payments, boolean baseCurrency,
                 Map<String, BigDecimal> invoicedByCurrency,
                 Map<String, PaymentSummary> paymentsByCurrency) {
            this.summary = summary;
            this.socialDefault = socialDefault;
            this.healthDefault = healthDefault;
            this.social = social;
            this.health = health;
            this.custom = custom;
            this.currency = currency;
            this.currencies = currencies;
            this.payments = payments;
            this.baseCurrency = baseCurrency;
            this.invoicedByCurrency = invoicedByCurrency;
            this.paymentsByCurrency = paymentsByCurrency;
        }
    }
}
