package eu.neincoin.app.billing.expense;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import android.os.Bundle;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;

import java.io.File;
import java.util.List;

public final class ExpenseModuleInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            verifyTotals();
            verifyPrintLayout(getTargetContext());
            result.putString("result", "Expense totals and print layout passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        ExpenseModuleInstrumentedTest test = new ExpenseModuleInstrumentedTest();
        test.verifyTotals();
        test.verifyPrintLayout(context);
    }

    private void verifyTotals() {
        System.loadLibrary("sqlcipher");
        SQLiteDatabase db = SQLiteDatabase.create(null);
        try {
            db.execSQL("CREATE TABLE expenses(id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "title TEXT,date TEXT,amount REAL,currency TEXT DEFAULT 'EUR'," +
                    "excluded REAL DEFAULT 0,category TEXT DEFAULT '',imagePath TEXT)");
            ExpenseStore store = new ExpenseStore(db);
            store.insert(new Expense("Other old", "2024-02-01", 100.0, 20.0, "", "old.jpg"));
            store.insert(new Expense("Phone", "2024-03-01", 50.0, 0, "telefon", "phone.pdf"));
            store.insert(new Expense("Other new", "2025-01-01", 200.0, 50.0, "", "new.png"));
            store.insert(new Expense("Unknown", "2025-02-01", null, 5.0, "phm", "fuel.jpg"));
            close(store.netTotal("", 2024), 80.0, "Category/year total");
            close(store.netTotal(null, 2024), 130.0, "All categories for one year");
            close(store.netTotal("", null), 230.0, "Category across all years");
            close(store.netTotal(null, null), 275.0, "All expenses with null amount");
            close(ExpenseStore.netTotal(store.list(null, null)), 275.0, "SQL and list totals");
            List<Expense> filtered = store.list("", 2024);
            check(filtered.size() == 1 && filtered.get(0).title.equals("Other old"), "Filtered list");
            check(store.list(null, null).size() == 4, "All-years list");
            check(store.list("telefon", null).size() == 1, "Category list");
            close(ExpenseMath.parse("1 234,56"), 1234.56, "Decimal comma input");
            close(ExpenseMath.parse("1,234.56"), 1234.56, "Grouped decimal input");
            long usdId = store.insert(new Expense("USD receipt", "2025-03-01", 20.0,
                    "USD", 0, "", "usd.pdf"));
            check("USD".equals(store.find(usdId).currency), "Expense currency was not persisted");
            close(store.netTotal(null, null), 275.0, "EUR total includes another currency");
            java.util.Map<String, Double> totals = store.netTotals(null, null);
            close(totals.get("EUR"), 275.0, "Grouped EUR total");
            close(totals.get("USD"), 20.0, "Grouped USD total");
        } finally {
            db.close();
        }
    }

    private void verifyPrintLayout(Context context) throws Exception {
        File folder = new File(eu.neincoin.app.billing.data.BillingFiles.root(context), "expenses");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new AssertionError("Cannot create print test folder");
        String prefix = "test-print-" + System.currentTimeMillis() + "-";
        List<Expense> items = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                File photo = new File(folder, prefix + i + ".png");
                android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(120, 240,
                        android.graphics.Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(android.graphics.Color.rgb(30 + i * 30, 80, 150));
                try (java.io.FileOutputStream output = new java.io.FileOutputStream(photo)) {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output);
                } finally {
                    bitmap.recycle();
                }
                items.add(new Expense("Photo " + i, "2025-01-01", 10.0, 0, "",
                        eu.neincoin.app.billing.data.BillingFiles.relative(context, photo)));
            }
            File wide = new File(folder, prefix + "wide.pdf");
            writeSizedPdf(wide, com.tom_roush.pdfbox.pdmodel.common.PDRectangle.A4);
            items.add(new Expense("Wide", "2025-01-02", 20.0, 0, "",
                    eu.neincoin.app.billing.data.BillingFiles.relative(context, wide)));
            for (int i = 0; i < 2; i++) {
                File narrow = new File(folder, prefix + "narrow-" + i + ".pdf");
                writeSizedPdf(narrow, new com.tom_roush.pdfbox.pdmodel.common.PDRectangle(200, 600));
                items.add(new Expense("Narrow " + i, "2025-01-03", 30.0, 0, "",
                        eu.neincoin.app.billing.data.BillingFiles.relative(context, narrow)));
            }
            File bundle = ExpensePrinter.generate(context, items);
            check(pageCount(bundle) == 4, "Photos 3/page, wide PDFs 1/page and narrow PDFs 2/page");
            bundle.delete();
            File individual = ExpensePrinter.generate(context, items.subList(4, 5));
            check(pageCount(individual) == 1, "Individual print page count");
            individual.delete();
        } finally {
            for (Expense item : items) eu.neincoin.app.billing.data.BillingFiles.delete(context, item.imagePath);
        }
    }

    private static int pageCount(File file) throws Exception {
        try (android.os.ParcelFileDescriptor descriptor = android.os.ParcelFileDescriptor.open(file,
                android.os.ParcelFileDescriptor.MODE_READ_ONLY);
             android.graphics.pdf.PdfRenderer renderer = new android.graphics.pdf.PdfRenderer(descriptor)) {
            return renderer.getPageCount();
        }
    }

    private static void writeSizedPdf(File file, com.tom_roush.pdfbox.pdmodel.common.PDRectangle size) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(size);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(PDType1Font.HELVETICA, 12);
                content.newLineAtOffset(20, size.getHeight() - 40);
                content.showText("Receipt 10.00");
                content.endText();
            }
            document.save(file);
        }
    }

    private static void close(Double actual, double expected, String label) {
        if (actual == null || Math.abs(actual - expected) > 0.00001) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static void close(double actual, double expected, String label) {
        close(Double.valueOf(actual), expected, label);
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
