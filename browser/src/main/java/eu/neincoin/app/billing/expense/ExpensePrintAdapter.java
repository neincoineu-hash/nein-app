package eu.neincoin.app.billing.expense;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.pdf.PrintedPdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

final class ExpensePrintAdapter extends PrintDocumentAdapter {
    private final Context context;
    private final File file;
    private final Object lock = new Object();
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private PrintAttributes attributes;

    ExpensePrintAdapter(Context context, File file) throws IOException {
        this.context = context.getApplicationContext();
        this.file = file;
        descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        renderer = new PdfRenderer(descriptor);
    }

    @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                   CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
        if (cancellationSignal.isCanceled()) {
            callback.onLayoutCancelled();
            return;
        }
        attributes = newAttributes;
        synchronized (lock) {
            if (renderer == null) {
                callback.onLayoutFailed("PDF is closed");
                return;
            }
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("expenses.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(renderer.getPageCount())
                    .build();
            callback.onLayoutFinished(info, true);
        }
    }

    @Override public void onWrite(PageRange[] ranges, ParcelFileDescriptor destination,
                                  CancellationSignal cancellationSignal, WriteResultCallback callback) {
        synchronized (lock) {
            if (renderer == null || attributes == null) {
                callback.onWriteFailed("PDF is not ready");
                return;
            }
            PrintedPdfDocument output = new PrintedPdfDocument(context, attributes);
            boolean success = false;
            try {
                for (PageRange range : ranges) {
                    for (int index = Math.max(0, range.getStart());
                         index <= range.getEnd() && index < renderer.getPageCount(); index++) {
                        if (cancellationSignal.isCanceled()) {
                            callback.onWriteCancelled();
                            return;
                        }
                        PdfRenderer.Page source = renderer.openPage(index);
                        android.graphics.pdf.PdfDocument.Page target = output.startPage(index);
                        try {
                            int width = target.getCanvas().getWidth();
                            int height = target.getCanvas().getHeight();
                            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                            try {
                                bitmap.eraseColor(Color.WHITE);
                                source.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                                target.getCanvas().drawColor(Color.WHITE);
                                Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
                                target.getCanvas().drawBitmap(bitmap, null, new Rect(0, 0, width, height), paint);
                            } finally {
                                bitmap.recycle();
                            }
                        } finally {
                            source.close();
                            output.finishPage(target);
                        }
                    }
                }
                try (FileOutputStream stream = new FileOutputStream(destination.getFileDescriptor())) {
                    output.writeTo(stream);
                }
                success = true;
            } catch (IOException | RuntimeException error) {
                callback.onWriteFailed(error.getMessage());
            } finally {
                output.close();
            }
            if (success) callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
        }
    }

    @Override public void onFinish() {
        synchronized (lock) {
            if (renderer != null) {
                try { renderer.close(); } catch (RuntimeException ignored) {}
                renderer = null;
            }
            if (descriptor != null) {
                try { descriptor.close(); } catch (IOException ignored) {}
                descriptor = null;
            }
        }
        file.delete();
        super.onFinish();
    }
}
