package eu.neincoin.app.billing.document;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.PdfActivity;
import eu.neincoin.app.ZoomImageView;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.ui.BillingActivity;
import eu.neincoin.app.billing.ui.BillingText;

public final class DocumentDetailActivity extends BillingActivity {
    public static final String EXTRA_ID = "document-id";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DocumentStore store;
    private DocumentItem item;
    private boolean destroyed;
    private int generation;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new DocumentStore(this);
        item = store.find(getIntent().getLongExtra(EXTRA_ID, 0));
        if (item == null) {
            finish();
            return;
        }
        setScreen(item.title);
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_delete, t("delete"), this::delete);
    }

    @Override protected void onResume() {
        super.onResume();
        if (item == null) return;
        DocumentItem current = store.find(item.id);
        if (current == null) {
            finish();
            return;
        }
        item = current;
        render();
    }

    private void render() {
        int requestedGeneration = ++generation;
        content.removeAllViews();
        content.addView(muted(String.format(t("added"), item.date)));
        if (DocumentImport.isPdf(item.imagePath)) {
            ImageView preview = new ImageView(this);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setContentDescription(t("open_pdf"));
            preview.setOnClickListener(view -> openPdf());
            content.addView(preview, new LinearLayout.LayoutParams(-1,
                    getResources().getDisplayMetrics().heightPixels * 65 / 100));
            executor.execute(() -> {
                Bitmap bitmap = renderPdf(item.imagePath);
                if (bitmap == null) return;
                runOnUiThread(() -> {
                    if (destroyed || requestedGeneration != generation) {
                        bitmap.recycle();
                        return;
                    }
                    preview.setImageBitmap(bitmap);
                });
            });
        } else {
            ZoomImageView image = new ZoomImageView(this, null);
            image.setContentDescription(item.title);
            content.addView(image, new LinearLayout.LayoutParams(-1,
                    getResources().getDisplayMetrics().heightPixels * 72 / 100));
            executor.execute(() -> {
                Bitmap bitmap = decodeImage(item.imagePath, 2200);
                if (bitmap == null) return;
                runOnUiThread(() -> {
                    if (destroyed || requestedGeneration != generation) {
                        bitmap.recycle();
                        return;
                    }
                    image.setImageBitmap(bitmap);
                });
            });
        }
    }

    private void openPdf() {
        try {
            File file = BillingFiles.resolve(this, item.imagePath);
            Uri uri = eu.neincoin.app.billing.io.BillingShare.uriForFile(this, file);
            startActivity(new Intent(this, PdfActivity.class)
                    .putExtra(PdfActivity.EXTRA_URI, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (IOException | RuntimeException error) {
            Toast.makeText(this, t("cannot_open"), Toast.LENGTH_LONG).show();
        }
    }

    private void delete() {
        confirm(t("delete_title"), String.format(t("delete_message"), item.title), () -> {
            store.delete(item.id);
            BillingFiles.delete(this, item.imagePath);
            finish();
        });
    }

    private Bitmap renderPdf(String stored) {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(this, stored)) {
            File file = plaintext.file();
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(descriptor)) {
                if (renderer.getPageCount() < 1) return null;
                try (PdfRenderer.Page page = renderer.openPage(0)) {
                    int width = Math.max(1, page.getWidth() * 2);
                    int height = Math.max(1, page.getHeight() * 2);
                    long pixels = (long) width * height;
                    if (pixels > 3_000_000) {
                        float reduction = (float) Math.sqrt(3_000_000d / pixels);
                        width = Math.max(1, Math.round(width * reduction));
                        height = Math.max(1, Math.round(height * reduction));
                    }
                    Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return bitmap;
                }
            }
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            return null;
        }
    }

    private Bitmap decodeImage(String stored, int maximumDimension) {
        try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(this, stored)) {
            File file = plaintext.file();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (bounds.outWidth / options.inSampleSize > maximumDimension * 2
                    || bounds.outHeight / options.inSampleSize > maximumDimension * 2) options.inSampleSize *= 2;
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
            int orientation = new ExifInterface(file.getAbsolutePath()).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) matrix.postRotate(90);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) matrix.postRotate(180);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) matrix.postRotate(270);
            else return bitmap;
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            return null;
        }
    }

    private String t(String key) {
        return BillingText.t(this, "doc_" + key);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        super.onDestroy();
    }
}
