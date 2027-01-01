package eu.neincoin.app.billing.expense;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.IOException;

import eu.neincoin.app.billing.data.BillingFiles;

final class ExpenseBitmaps {
    private static final int MAX_PDF_PIXELS = 4_000_000;

    private ExpenseBitmaps() {}

    static Bitmap image(Context context, String stored, int maximumDimension) {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, stored)) {
            File file = plaintext.file();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (bounds.outWidth / options.inSampleSize > maximumDimension * 2
                    || bounds.outHeight / options.inSampleSize > maximumDimension * 2) {
                options.inSampleSize *= 2;
            }
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (bitmap == null) return null;
            float scale = Math.min(1f, maximumDimension / (float) Math.max(bitmap.getWidth(), bitmap.getHeight()));
            if (scale < 1f) {
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                        Math.max(1, Math.round(bitmap.getWidth() * scale)),
                        Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
                bitmap.recycle();
                bitmap = scaled;
            }
            return rotate(file, bitmap);
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            return null;
        }
    }

    static RenderedPdf firstPdfPage(Context context, String stored) {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, stored)) {
            File file = plaintext.file();
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(descriptor)) {
                if (renderer.getPageCount() < 1) return null;
                try (PdfRenderer.Page page = renderer.openPage(0)) {
                    int width = Math.max(1, page.getWidth() * 2);
                    int height = Math.max(1, page.getHeight() * 2);
                    long pixels = (long) width * height;
                    if (pixels > MAX_PDF_PIXELS) {
                        float reduction = (float) Math.sqrt((double) MAX_PDF_PIXELS / pixels);
                        width = Math.max(1, Math.round(width * reduction));
                        height = Math.max(1, Math.round(height * reduction));
                    }
                    Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                    return new RenderedPdf(bitmap, page.getWidth() / (float) page.getHeight());
                }
            }
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            return null;
        }
    }

    static boolean narrowPdf(Context context, String stored) {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, stored)) {
            File file = plaintext.file();
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(descriptor)) {
                if (renderer.getPageCount() < 1) return false;
                try (PdfRenderer.Page page = renderer.openPage(0)) {
                    return page.getWidth() / (float) page.getHeight() < 0.65f;
                }
            }
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    private static Bitmap rotate(File file, Bitmap bitmap) {
        try {
            int orientation = new ExifInterface(file.getAbsolutePath()).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) matrix.postRotate(90);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) matrix.postRotate(180);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) matrix.postRotate(270);
            else if (orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL) matrix.postScale(-1, 1);
            else if (orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL) matrix.postScale(1, -1);
            else if (orientation == ExifInterface.ORIENTATION_TRANSPOSE) {
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
            } else if (orientation == ExifInterface.ORIENTATION_TRANSVERSE) {
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
            } else return bitmap;
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (IOException | RuntimeException error) {
            return bitmap;
        }
    }

    static final class RenderedPdf {
        final Bitmap bitmap;
        final float aspect;

        RenderedPdf(Bitmap bitmap, float aspect) {
            this.bitmap = bitmap;
            this.aspect = aspect;
        }
    }
}
