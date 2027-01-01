package eu.neincoin.app.billing.expense;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

public final class ExpenseOcrInstrumentedTest {
    private ExpenseOcrInstrumentedTest() {}

    public static void runAll(Context context) throws Exception {
        BillingDb.get(context).db();
        PDFBoxResourceLoader.init(context.getApplicationContext());
        String id = "expense-ocr-" + System.nanoTime();
        File folder = new File(BillingFiles.root(context), "expenses");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new AssertionError("Expense folder unavailable");
        File image = new File(folder, id + ".png");
        File o2Image = new File(folder, id + "-o2.png");
        File textPdf = new File(folder, id + "-text.pdf");
        File scannedPdf = new File(folder, id + "-scan.pdf");
        try {
            writeReceipt(image);
            File encrypted = new File(folder, id + "-encrypted.png");
            try (InputStream input = new FileInputStream(image)) {
                BillingFiles.writeEncrypted(context, input, encrypted);
            }
            String stored = BillingFiles.relative(context, encrypted);
            String recognized = ExpenseTextReader.read(context, stored);
            check(recognized.contains("NEIN") && recognized.contains("123.45"),
                    "Bundled offline OCR did not read the synthetic receipt: " + recognized);
            ExpenseSuggestion suggestion = ExpenseParser.parse(recognized);
            check(suggestion.amount != null && suggestion.amount == 123.45, "OCR amount was not parsed");

            writeO2Receipt(o2Image);
            File o2Encrypted = new File(folder, id + "-o2-encrypted.png");
            try (InputStream input = new FileInputStream(o2Image)) {
                BillingFiles.writeEncrypted(context, input, o2Encrypted);
            }
            String o2Text = ExpenseTextReader.read(context, BillingFiles.relative(context, o2Encrypted));
            ExpenseSuggestion o2 = ExpenseParser.parse(o2Text);
            check(o2.supplier.startsWith("O2") && o2.amount != null && o2.amount == 475.26,
                    "Offline O2 OCR returned the wrong supplier or amount: " + o2Text);

            check(ExpenseTextReader.usableText("Valid invoice text with enough letters"),
                    "Valid PDF text was rejected");
            check(!ExpenseTextReader.usableText("Corrupted \ufffd\ufffd\ufffd text"),
                    "Corrupted PDF text must fall back to OCR");

            writePdf(context, textPdf, true);
            AtomicInteger digitalCalls = new AtomicInteger();
            String digital = ExpenseTextReader.read(context, BillingFiles.relative(context, textPdf), bitmap -> {
                digitalCalls.incrementAndGet();
                return "unexpected";
            });
            check(digital.contains("Total 123.45") && digitalCalls.get() == 0,
                    "Digital PDF was unnecessarily sent through OCR");

            writePdf(context, scannedPdf, false);
            AtomicInteger scannedCalls = new AtomicInteger();
            String scanned = ExpenseTextReader.read(context, BillingFiles.relative(context, scannedPdf), bitmap -> {
                scannedCalls.incrementAndGet();
                return "Scanned page";
            });
            check(scanned.equals("Scanned page") && scannedCalls.get() == 1,
                    "Scanned PDF did not use page OCR");
        } finally {
            image.delete();
            o2Image.delete();
            textPdf.delete();
            scannedPdf.delete();
            new File(folder, id + "-encrypted.png").delete();
            new File(folder, id + "-o2-encrypted.png").delete();
            BillingFiles.cleanupPlaintextCache(context);
        }
    }

    private static void writeReceipt(File file) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(1400, 600, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.WHITE);
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.BLACK);
            paint.setTextSize(58);
            canvas.drawText("NEIN DEMO s.r.o.", 60, 130, paint);
            canvas.drawText("Total 123.45 EUR", 60, 340, paint);
            try (FileOutputStream output = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static void writeO2Receipt(File file) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(1400, 600, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.WHITE);
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.BLACK);
            paint.setTextSize(52);
            canvas.drawText("O2 Slovakia, s.r.o.", 60, 120, paint);
            canvas.drawText("Celkova suma 475,26 EUR", 60, 300, paint);
            canvas.drawText("Zaklad DPH 396,05 EUR", 60, 450, paint);
            try (FileOutputStream output = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static void writePdf(Context context, File file, boolean text) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            if (text) {
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(PDType1Font.HELVETICA, 18);
                    stream.newLineAtOffset(50, 700);
                    stream.showText("NEIN DEMO");
                    stream.newLineAtOffset(0, -40);
                    stream.showText("Total 123.45 EUR");
                    stream.endText();
                }
            }
            document.save(file);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
