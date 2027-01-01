package eu.neincoin.app.billing.invoice;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;

import eu.neincoin.app.billing.pdf.InvoicePdfPrinter;

public final class InvoicePrintPipelineInstrumentedTest extends Instrumentation {
    private boolean systemPrint;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        systemPrint = "true".equals(arguments.getString("systemPrint"));
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            if (systemPrint) {
                File source = new File(new File(getTargetContext().getCacheDir(), "invoice-print-pipeline"),
                        "source.pdf");
                Activity printActivity = startActivitySync(new android.content.Intent(
                        getTargetContext(), eu.neincoin.app.MainActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                InvoicePdfPrinter.print(printActivity, source, "Invoice system print test");
                android.os.SystemClock.sleep(120000);
            }
            result.putString("result", systemPrint ? "System print UI launched after adapter checks"
                    : "Real print adapter output opened and rendered with PdfRenderer");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        File directory = new File(context.getCacheDir(), "invoice-print-pipeline");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new AssertionError("Cannot create test folder");
        File source = new File(directory, "source.pdf");
        writeSource(source);
        checkRenderer(source, 0, Color.rgb(20, 110, 210));
        checkRenderer(source, 1, Color.rgb(220, 90, 30));
        verifyAdapter(context, source, new File(directory, "all-pages.pdf"),
                new PageRange[]{PageRange.ALL_PAGES}, 2, 0, Color.rgb(20, 110, 210));
        verifyAdapter(context, source, new File(directory, "first-page.pdf"),
                new PageRange[]{new PageRange(0, 0)}, 1, 0, Color.rgb(20, 110, 210));
        verifyAdapter(context, source, new File(directory, "second-page.pdf"),
                new PageRange[]{new PageRange(1, 1)}, 1, 0, Color.rgb(220, 90, 30));
        File encrypted = new File(eu.neincoin.app.billing.data.BillingFiles.root(context),
                "faktury/print-adapter-test.pdf");
        try {
            try (java.io.FileInputStream input = new java.io.FileInputStream(source)) {
                eu.neincoin.app.billing.data.BillingFiles.writeEncrypted(context, input, encrypted);
            }
            verifyAdapter(context, encrypted, new File(directory, "encrypted-source.pdf"),
                    new PageRange[]{PageRange.ALL_PAGES}, 2, 0, Color.rgb(20, 110, 210));
            File[] cache = new File(context.getCacheDir(), "billing-plaintext").listFiles();
            if (cache != null && cache.length != 0) {
                throw new AssertionError("Print adapter retained plaintext cache");
            }
        } finally {
            encrypted.delete();
        }
    }

    private static void verifyAdapter(Context context, File source, File output, PageRange[] ranges,
                                      int expectedPages, int renderedPage, int expectedColor) throws Exception {
        Class<?> type = Class.forName("eu.neincoin.app.billing.pdf.InvoicePdfPrinter$Adapter");
        Constructor<?> constructor = type.getDeclaredConstructor(Context.class, File.class, String.class);
        constructor.setAccessible(true);
        PrintDocumentAdapter adapter = (PrintDocumentAdapter) constructor.newInstance(
                context.getApplicationContext(), source, output.getName());
        PrintAttributes attributes = new PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build();
        try {
            adapter.onLayout(null, attributes, new CancellationSignal(),
                    android.print.PrintCallbackAccess.layout(), new Bundle());
            ParcelFileDescriptor destination = ParcelFileDescriptor.open(output,
                    ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_WRITE_ONLY
                            | ParcelFileDescriptor.MODE_TRUNCATE);
            try {
                adapter.onWrite(ranges, destination, new CancellationSignal(),
                        android.print.PrintCallbackAccess.write());
            } finally {
                try { destination.close(); } catch (Exception ignored) {}
            }
            if (!output.isFile() || output.length() == 0) {
                throw new AssertionError("Print output is empty: " + output + ", length=" + output.length());
            }
            checkRenderer(output, renderedPage, expectedColor);
            if (rendererPageCount(output) != expectedPages) {
                throw new AssertionError("Unexpected print output page count for " + output.getName());
            }
        } finally {
            adapter.onFinish();
        }
    }

    private static void writeSource(File file) throws Exception {
        PdfDocument document = new PdfDocument();
        try {
            writeSourcePage(document, 1, Color.rgb(20, 110, 210));
            writeSourcePage(document, 2, Color.rgb(220, 90, 30));
            try (FileOutputStream output = new FileOutputStream(file)) {
                document.writeTo(output);
            }
        } finally {
            document.close();
        }
        if (file.length() == 0) throw new AssertionError("Source PDF is empty");
    }

    private static void writeSourcePage(PdfDocument document, int number, int color) {
        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(595, 842, number).create();
        PdfDocument.Page page = document.startPage(info);
        Canvas canvas = page.getCanvas();
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint();
        paint.setColor(color);
        canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
        document.finishPage(page);
    }

    private static int rendererPageCount(File file) throws Exception {
        ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
            return renderer.getPageCount();
        } finally {
            descriptor.close();
        }
    }

    private static void checkRenderer(File file, int pageIndex, int expectedColor) throws Exception {
        ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
            PdfRenderer.Page page = renderer.openPage(pageIndex);
            Bitmap bitmap = null;
            try {
                bitmap = Bitmap.createBitmap(page.getWidth(), page.getHeight(), Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                int actual = bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2);
                if (Color.red(actual) != Color.red(expectedColor)
                        || Color.green(actual) != Color.green(expectedColor)
                        || Color.blue(actual) != Color.blue(expectedColor)) {
                    throw new AssertionError("Rendered print content differs for " + file.getName()
                            + ": expected=" + Integer.toHexString(expectedColor)
                            + ", actual=" + Integer.toHexString(actual));
                }
            } finally {
                if (bitmap != null) bitmap.recycle();
                page.close();
            }
        } finally {
            descriptor.close();
        }
    }
}
