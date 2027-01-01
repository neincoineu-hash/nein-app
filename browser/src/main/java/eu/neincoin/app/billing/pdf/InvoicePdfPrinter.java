package eu.neincoin.app.billing.pdf;

import android.content.Context;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.pdf.PrintedPdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import eu.neincoin.app.billing.data.BillingFiles;

public final class InvoicePdfPrinter {
    private InvoicePdfPrinter() {}

    public static void print(Context context, File file, String jobName) {
        Adapter adapter = new Adapter(context.getApplicationContext(), file, jobName);
        try {
            PrintManager manager = (PrintManager) context.getSystemService(Context.PRINT_SERVICE);
            PrintAttributes attributes = new PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build();
            manager.print(jobName, adapter, attributes);
        } catch (RuntimeException error) {
            adapter.onFinish();
            throw error;
        }
    }

    private static final class Adapter extends PrintDocumentAdapter {
        private final Context context;
        private final File file;
        private final String jobName;
        private BillingFiles.Plaintext plaintext;
        private ParcelFileDescriptor descriptor;
        private PdfRenderer renderer;

        Adapter(Context context, File file, String jobName) {
            this.context = context;
            this.file = file;
            this.jobName = jobName;
        }

        @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                       CancellationSignal cancellationSignal, LayoutResultCallback callback,
                                       Bundle extras) {
            closeRenderer();
            if (cancellationSignal.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            try {
                if (plaintext == null) plaintext = BillingFiles.materializePlaintext(context, file);
                descriptor = ParcelFileDescriptor.open(plaintext.file(), ParcelFileDescriptor.MODE_READ_ONLY);
                renderer = new PdfRenderer(descriptor);
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(jobName)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(renderer.getPageCount())
                        .build();
                callback.onLayoutFinished(info, true);
            } catch (IOException | RuntimeException error) {
                closeRenderer();
                callback.onLayoutFailed(error.getMessage());
            }
        }

        @Override public void onWrite(PageRange[] ranges, ParcelFileDescriptor destination,
                                      CancellationSignal cancellationSignal, WriteResultCallback callback) {
            if (renderer == null) {
                callback.onWriteFailed("PDF is not open");
                return;
            }
            PrintedPdfDocument output = new PrintedPdfDocument(context,
                    new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                            .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build());
            boolean success = false;
            try {
                int outputPage = 1;
                int writtenPages = 0;
                for (int index = 0; index < renderer.getPageCount(); index++) {
                    if (!selected(ranges, index)) continue;
                    if (cancellationSignal.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    PdfRenderer.Page source = renderer.openPage(index);
                    android.graphics.Bitmap bitmap = null;
                    try {
                        android.graphics.pdf.PdfDocument.Page target = output.startPage(outputPage++);
                        target.getCanvas().drawColor(Color.WHITE);
                        float scale = Math.min(target.getCanvas().getWidth() / (float) source.getWidth(),
                                target.getCanvas().getHeight() / (float) source.getHeight());
                        int bitmapWidth = Math.max(1, Math.round(source.getWidth() * scale));
                        int bitmapHeight = Math.max(1, Math.round(source.getHeight() * scale));
                        float left = (target.getCanvas().getWidth() - bitmapWidth) / 2f;
                        float top = (target.getCanvas().getHeight() - bitmapHeight) / 2f;
                        bitmap = android.graphics.Bitmap.createBitmap(bitmapWidth, bitmapHeight,
                                android.graphics.Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);
                        source.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        target.getCanvas().drawBitmap(bitmap, left, top, null);
                        output.finishPage(target);
                        writtenPages++;
                    } finally {
                        if (bitmap != null) bitmap.recycle();
                        source.close();
                    }
                }
                if (writtenPages == 0) throw new IOException("No pages selected");
                try (FileOutputStream stream = new FileOutputStream(destination.getFileDescriptor())) {
                    output.writeTo(stream);
                }
                success = true;
            } catch (IOException | RuntimeException error) {
                callback.onWriteFailed(error.getMessage());
            } finally {
                output.close();
            }
            if (success) callback.onWriteFinished(ranges);
        }

        @Override public void onFinish() {
            closeRenderer();
            if (plaintext != null) {
                plaintext.close();
                plaintext = null;
            }
            super.onFinish();
        }

        private boolean selected(PageRange[] ranges, int pageIndex) {
            for (PageRange range : ranges) {
                if (range.getStart() <= pageIndex && pageIndex <= range.getEnd()) return true;
            }
            return false;
        }

        private void closeRenderer() {
            if (renderer != null) {
                try { renderer.close(); } catch (RuntimeException ignored) {}
                renderer = null;
            }
            if (descriptor != null) {
                try { descriptor.close(); } catch (IOException ignored) {}
                descriptor = null;
            }
        }
    }
}
