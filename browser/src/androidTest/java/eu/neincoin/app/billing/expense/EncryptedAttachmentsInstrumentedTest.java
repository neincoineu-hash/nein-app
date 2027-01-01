package eu.neincoin.app.billing.expense;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.ExifInterface;
import android.net.Uri;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.io.BillingShare;

public final class EncryptedAttachmentsInstrumentedTest {
    private EncryptedAttachmentsInstrumentedTest() {}

    public static void runAll(Context context) throws Exception {
        BillingDb.get(context).db();
        BillingFiles.cleanupPlaintextCache(context);
        BillingShare.clear(context);
        String id = "encrypted-test-" + System.nanoTime();
        File sourcePdf = new File(context.getCacheDir(), id + ".pdf");
        File sourceJpg = new File(context.getCacheDir(), id + ".jpg");
        File storedPdf = new File(BillingFiles.root(context), "expenses/" + id + ".pdf");
        File storedJpg = new File(BillingFiles.root(context), "documents/" + id + ".jpg");
        File tampered = new File(BillingFiles.root(context), "expenses/" + id + "-tampered.pdf");
        try {
            writePdf(context, sourcePdf);
            writeExifJpeg(sourceJpg);
            try (InputStream input = new FileInputStream(sourcePdf)) {
                BillingFiles.writeEncrypted(context, input, storedPdf);
            }
            write(storedJpg, Files.readAllBytes(sourceJpg.toPath()));
            check(!BillingFiles.isEncrypted(storedJpg), "Legacy fixture is not plaintext");
            BillingFiles.migrateFile(context, storedJpg);
            check(BillingFiles.isEncrypted(storedJpg), "Legacy image was not encrypted");
            check(BillingFiles.isEncrypted(storedPdf), "PDF import was not encrypted");
            byte[] header = Files.readAllBytes(storedPdf.toPath());
            check(header.length > 37 && header[0] == 'N' && header[1] == 'E'
                            && header[2] == 'I' && header[3] == 'N' && header[8] == 1,
                    "Attachment magic/version is invalid");

            String storedPdfPath = BillingFiles.relative(context, storedPdf);
            String storedJpgPath = BillingFiles.relative(context, storedJpg);
            try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, storedPdfPath);
                 PDDocument document = PDDocument.load(plaintext.file())) {
                check(document.getNumberOfPages() == 1, "Materialized PDF changed page count");
            }
            ExpenseBitmaps.RenderedPdf rendered = ExpenseBitmaps.firstPdfPage(context, storedPdfPath);
            check(rendered != null && rendered.bitmap.getWidth() > 0, "PdfRenderer did not decrypt PDF");
            rendered.bitmap.recycle();
            check(!ExpenseBitmaps.narrowPdf(context, storedPdfPath), "PdfRenderer changed PDF dimensions");
            Bitmap image = ExpenseBitmaps.image(context, storedJpgPath, 1000);
            check(image != null && image.getWidth() == 40 && image.getHeight() == 120,
                    "Bitmap/EXIF orientation was not preserved");
            image.recycle();

            Expense pdfExpense = new Expense("PDF", "2026-01-01", 1.0, 0, "", storedPdfPath);
            Expense imageExpense = new Expense("Image", "2026-01-01", 1.0, 0, "", storedJpgPath);
            File printed = ExpensePrinter.generate(context, Arrays.asList(pdfExpense, imageExpense));
            check(pageCount(printed) == 2, "Encrypted attachments did not render in print bundle");
            printed.delete();

            Uri shared = BillingShare.uriForFile(context, storedPdf);
            try (InputStream input = context.getContentResolver().openInputStream(shared)) {
                byte[] magic = new byte[4];
                check(input != null && input.read(magic) == 4
                                && "%PDF".equals(new String(magic, StandardCharsets.US_ASCII)),
                        "Share export did not materialize plaintext PDF");
            }
            check(BillingFiles.isEncrypted(storedPdf), "Share export changed encrypted original");

            try (InputStream input = new FileInputStream(sourcePdf)) {
                BillingFiles.writeEncrypted(context, input, tampered);
            }
            byte[] damaged = Files.readAllBytes(tampered.toPath());
            damaged[damaged.length - 1] ^= 1;
            Files.write(tampered.toPath(), damaged);
            byte[] before = Files.readAllBytes(tampered.toPath());
            boolean rejected = false;
            try (BillingFiles.Plaintext ignored = BillingFiles.materializePlaintext(context,
                    BillingFiles.relative(context, tampered))) {
            } catch (java.io.IOException expected) {
                rejected = true;
            }
            check(rejected, "Attachment tamper was not rejected");
            check(Arrays.equals(before, Files.readAllBytes(tampered.toPath())),
                    "Tampered attachment was replaced");
            assertCacheEmpty(context);
        } finally {
            storedPdf.delete();
            storedJpg.delete();
            tampered.delete();
            sourcePdf.delete();
            sourceJpg.delete();
            BillingFiles.cleanupPlaintextCache(context);
            BillingShare.clear(context);
        }
    }

    private static void writePdf(Context context, File file) throws Exception {
        PDFBoxResourceLoader.init(context.getApplicationContext());
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(PDType1Font.HELVETICA, 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Total 123.45");
                stream.endText();
            }
            document.save(file);
        }
    }

    private static void writeExifJpeg(File file) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new AssertionError("Cannot create image folder");
        Bitmap bitmap = Bitmap.createBitmap(120, 40, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.rgb(30, 90, 160));
        try (FileOutputStream output = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output);
        } finally {
            bitmap.recycle();
        }
        ExifInterface exif = new ExifInterface(file.getAbsolutePath());
        exif.setAttribute(ExifInterface.TAG_ORIENTATION,
                String.valueOf(ExifInterface.ORIENTATION_ROTATE_90));
        exif.saveAttributes();
    }

    private static int pageCount(File file) throws Exception {
        try (android.os.ParcelFileDescriptor descriptor = android.os.ParcelFileDescriptor.open(file,
                android.os.ParcelFileDescriptor.MODE_READ_ONLY);
             android.graphics.pdf.PdfRenderer renderer = new android.graphics.pdf.PdfRenderer(descriptor)) {
            return renderer.getPageCount();
        }
    }

    private static void write(File file, byte[] content) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new AssertionError("Cannot create attachment folder");
        Files.write(file.toPath(), content);
    }

    private static void assertCacheEmpty(Context context) {
        File[] files = new File(context.getCacheDir(), "billing-plaintext").listFiles();
        check(files == null || files.length == 0, "Plaintext attachment cache was not cleaned");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
