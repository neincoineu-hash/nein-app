package eu.neincoin.app.billing.expense;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.File;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;

final class ExpenseTextReader {
    private static final int MAX_PAGES = 3;
    private static boolean pdfBoxInitialized;

    private ExpenseTextReader() {}

    static String read(Context context, String stored) throws Exception {
        BillingDb.get(context).db();
        try (ExpenseOcr ocr = new ExpenseOcr()) {
            return read(context, stored, ocr::recognize);
        }
    }

    static String read(Context context, String stored, ExpenseOcr.Recognizer recognizer) throws Exception {
        BillingDb.get(context).db();
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, stored)) {
            File file = plaintext.file();
            if (ExpenseImport.isPdf(stored)) return readPdf(context, file, recognizer);
            Bitmap bitmap = ExpenseBitmaps.image(context, stored, 2600);
            if (bitmap == null) return "";
            try {
                return recognizer.recognize(bitmap);
            } finally {
                bitmap.recycle();
            }
        }
    }

    private static String readPdf(Context context, File file, ExpenseOcr.Recognizer recognizer) throws Exception {
        initializePdfBox(context);
        try (PDDocument document = PDDocument.load(file)) {
            if (document.getNumberOfPages() > 0) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setStartPage(1);
                stripper.setEndPage(Math.min(MAX_PAGES, document.getNumberOfPages()));
                String text = stripper.getText(document);
                if (usableText(text)) return text;
            }
        }
        StringBuilder result = new StringBuilder();
        try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(descriptor)) {
            int pages = Math.min(MAX_PAGES, renderer.getPageCount());
            for (int index = 0; index < pages; index++) {
                try (PdfRenderer.Page page = renderer.openPage(index)) {
                    int width = Math.max(1, page.getWidth() * 3);
                    int height = Math.max(1, page.getHeight() * 3);
                    long pixels = (long) width * height;
                    if (pixels > 8_000_000) {
                        float reduction = (float) Math.sqrt(8_000_000d / pixels);
                        width = Math.max(1, Math.round(width * reduction));
                        height = Math.max(1, Math.round(height * reduction));
                    }
                    Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    try {
                        bitmap.eraseColor(Color.WHITE);
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        String text = recognizer.recognize(bitmap);
                        if (text != null && !text.trim().isEmpty()) {
                            if (result.length() > 0) result.append('\n');
                            result.append(text);
                        }
                    } finally {
                        bitmap.recycle();
                    }
                }
            }
        }
        return result.toString();
    }

    static boolean usableText(String text) {
        if (text == null || text.trim().length() < 20 || text.indexOf('\ufffd') >= 0) return false;
        int letters = 0;
        for (int index = 0; index < text.length(); index++) {
            if (Character.isLetter(text.charAt(index))) letters++;
        }
        return letters >= 10;
    }

    private static synchronized void initializePdfBox(Context context) {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.getApplicationContext());
            pdfBoxInitialized = true;
        }
    }
}
