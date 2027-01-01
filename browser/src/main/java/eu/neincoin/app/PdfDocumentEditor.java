package eu.neincoin.app;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.renderscript.Allocation;
import android.renderscript.Element;
import android.renderscript.RenderScript;
import android.renderscript.ScriptIntrinsicConvolve3x3;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.PDXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class PdfDocumentEditor {
    private static boolean initialized;
    private final Object rendererLock = new Object();
    private final File workingFile;
    private PDDocument document;
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;

    private PdfDocumentEditor(PDDocument document, File workingFile) throws IOException {
        this.document = document;
        this.workingFile = workingFile;
        refresh();
    }

    static PdfDocumentEditor open(Context context, Uri source, File workingFile) throws IOException {
        initialize(context);
        try (InputStream input = context.getContentResolver().openInputStream(source);
             OutputStream output = new java.io.FileOutputStream(workingFile)) {
            if (input == null) throw new IOException("Cannot open PDF");
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        return new PdfDocumentEditor(PDDocument.load(workingFile), workingFile);
    }

    static PdfDocumentEditor create(PDDocument document, File workingFile) throws IOException {
        return new PdfDocumentEditor(document, workingFile);
    }

    private static synchronized void initialize(Context context) {
        if (!initialized) {
            PDFBoxResourceLoader.init(context.getApplicationContext());
            initialized = true;
        }
    }

    int pageCount() {
        return document.getNumberOfPages();
    }

    void append(Context context, Uri source) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(source)) {
            if (input == null) throw new IOException("Cannot open PDF");
            PDDocument added = PDDocument.load(input);
            try {
                for (PDPage page : added.getPages()) document.importPage(page);
                refresh();
            } finally {
                added.close();
            }
        }
    }

    void movePage(int index, int target) throws IOException {
        if (index < 0 || index >= pageCount() || target < 0 || target >= pageCount() || index == target) return;
        List<PDPage> pages = new ArrayList<>();
        for (PDPage page : document.getPages()) pages.add(page);
        PDPage moved = pages.remove(index);
        pages.add(target, moved);
        for (PDPage page : pages) document.getPages().remove(page);
        for (PDPage page : pages) document.getPages().add(page);
        refresh();
    }

    void deletePage(int index) throws IOException {
        if (pageCount() <= 1) throw new IOException("Document must contain a page");
        if (index < 0 || index >= pageCount()) return;
        document.getPages().remove(document.getPages().get(index));
        refresh();
    }

    void rotatePage(int index) throws IOException {
        if (index < 0 || index >= pageCount()) return;
        PDPage page = document.getPages().get(index);
        page.setRotation((page.getRotation() + 90) % 360);
        refresh();
    }

    void save(Context context, Uri destination) throws IOException {
        try (OutputStream output = context.getContentResolver().openOutputStream(destination, "w")) {
            if (output == null) throw new IOException("Cannot create PDF");
            document.save(output);
        }
    }

    void saveSelection(Context context, Uri destination, Set<Integer> selected) throws IOException {
        if (selected.isEmpty()) throw new IOException("No pages selected");
        try (PDDocument selection = new PDDocument()) {
            for (int index = 0; index < pageCount(); index++) {
                if (selected.contains(index)) selection.importPage(document.getPages().get(index));
            }
            try (OutputStream output = context.getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IOException("Cannot create PDF");
                selection.save(output);
            }
        }
    }

    void compress(Context context, Uri destination) throws IOException {
        compress(context, destination, 2400, 92);
    }

    void compress(Context context, Uri destination, int maximumWidth, int quality) throws IOException {
        refresh();
        for (PDPage page : document.getPages()) {
            PDResources resources = page.getResources();
            for (COSName name : resources.getXObjectNames()) {
                PDXObject object = resources.getXObject(name);
                if (!(object instanceof PDImageXObject)) continue;
                PDImageXObject source = (PDImageXObject) object;
                if (source.isStencil() || source.getMask() != null || source.getSoftMask() != null
                        || !(source.getColorSpace() instanceof PDDeviceRGB)) continue;
                Bitmap bitmap = source.getImage();
                if (bitmap == null) continue;
                float scale = Math.min(1f, maximumWidth / (float) Math.max(bitmap.getWidth(), bitmap.getHeight()));
                if (scale >= 1f) {
                    bitmap.recycle();
                    continue;
                }
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                        Math.max(1, Math.round(bitmap.getWidth() * scale)),
                        Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
                if (scaled != bitmap) bitmap.recycle();
                try {
                    ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, jpeg);
                    PDImageXObject replacement = JPEGFactory.createFromStream(document,
                            new ByteArrayInputStream(jpeg.toByteArray()));
                    resources.put(name, replacement);
                } finally {
                    scaled.recycle();
                }
            }
        }
        try (OutputStream output = context.getContentResolver().openOutputStream(destination, "w")) {
            if (output == null) throw new IOException("Cannot create PDF");
            document.save(output);
        }
    }

    void exportImages(Context context, Uri directory) throws IOException {
        refresh();
        ContentResolver resolver = context.getContentResolver();
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(directory,
                DocumentsContract.getTreeDocumentId(directory));
        for (int index = 0; index < pageCount(); index++) {
            Bitmap bitmap = renderPage(index, 1600, Bitmap.Config.ARGB_8888);
            try {
                String name = String.format(Locale.ROOT, "nein-page-%03d.jpg", index + 1);
                Uri destination = DocumentsContract.createDocument(resolver, parent, "image/jpeg", name);
                if (destination == null) throw new IOException("Cannot create image");
                try (OutputStream output = resolver.openOutputStream(destination, "w")) {
                    if (output == null) throw new IOException("Cannot create image");
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output);
                }
            } finally {
                bitmap.recycle();
            }
        }
    }

    static void createFromImages(Context context, List<Uri> images, Uri destination) throws IOException {
        createFromImages(context, images, destination, false);
    }

    static void createFromImages(Context context, List<Uri> images, Uri destination, boolean enhance) throws IOException {
        initialize(context);
        try (PDDocument document = new PDDocument()) {
            for (Uri uri : images) {
                Bitmap bitmap = decodeImage(context, uri, enhance ? 2400 : 1600);
                if (enhance) bitmap = enhanceImage(context, bitmap);
                try {
                    ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
                    bitmap.compress(Bitmap.CompressFormat.JPEG, enhance ? 97 : 90, jpeg);
                    PDImageXObject image = JPEGFactory.createFromStream(document,
                            new ByteArrayInputStream(jpeg.toByteArray()));
                    PDPage page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    float margin = 24;
                    float availableWidth = page.getMediaBox().getWidth() - margin * 2;
                    float availableHeight = page.getMediaBox().getHeight() - margin * 2;
                    float scale = Math.min(availableWidth / bitmap.getWidth(), availableHeight / bitmap.getHeight());
                    float width = bitmap.getWidth() * scale;
                    float height = bitmap.getHeight() * scale;
                    float x = (page.getMediaBox().getWidth() - width) / 2;
                    float y = (page.getMediaBox().getHeight() - height) / 2;
                    try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                        stream.drawImage(image, x, y, width, height);
                    }
                } finally {
                    bitmap.recycle();
                }
            }
            if (document.getNumberOfPages() == 0) throw new IOException("No images selected");
            try (OutputStream output = context.getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IOException("Cannot create PDF");
                document.save(output);
            }
        }
    }

    private static Bitmap enhanceImage(Context context, Bitmap source) {
        Bitmap scaled = Bitmap.createScaledBitmap(source, source.getWidth() * 2, source.getHeight() * 2, true);
        source.recycle();
        RenderScript renderScript = RenderScript.create(context);
        try {
            Allocation input = Allocation.createFromBitmap(renderScript, scaled);
            Allocation output = Allocation.createTyped(renderScript, input.getType());
            ScriptIntrinsicConvolve3x3 sharpen = ScriptIntrinsicConvolve3x3.create(
                    renderScript, Element.U8_4(renderScript));
            sharpen.setCoefficients(new float[]{0f, -0.35f, 0f, -0.35f, 2.4f, -0.35f, 0f, -0.35f, 0f});
            sharpen.setInput(input);
            sharpen.forEach(output);
            output.copyTo(scaled);
            input.destroy();
            output.destroy();
            sharpen.destroy();
        } finally {
            renderScript.destroy();
        }
        return scaled;
    }

    private static Bitmap decodeImage(Context context, Uri uri, int maximumDimension) throws IOException {
        byte[] data;
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Cannot open image");
            byte[] buffer = new byte[16384];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > 25 * 1024 * 1024) throw new IOException("Image too large");
                output.write(buffer, 0, read);
            }
            data = output.toByteArray();
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maximumDimension) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
        if (bitmap == null) throw new IOException("Invalid image");
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            ExifInterface exif = new ExifInterface(input);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) matrix.postRotate(90);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) matrix.postRotate(180);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) matrix.postRotate(270);
            else if (orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL) matrix.postScale(-1, 1);
            else if (orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL) matrix.postScale(1, -1);
            if (matrix.isIdentity()) return bitmap;
            Bitmap oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            bitmap.recycle();
            return oriented;
        }
    }

    Bitmap thumbnail(int index) {
        synchronized (rendererLock) {
            if (renderer == null) return null;
            try (PdfRenderer.Page page = renderer.openPage(index)) {
                int width = 144;
                int height = Math.max(1, Math.round(width * page.getHeight() / (float) page.getWidth()));
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(android.graphics.Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            }
        }
    }

    Bitmap imagePage(int index) {
        return renderPage(index, 1600, Bitmap.Config.ARGB_8888);
    }

    private Bitmap renderPage(int index, int maximumWidth, Bitmap.Config config) {
        synchronized (rendererLock) {
            if (renderer == null) throw new IllegalStateException("Renderer closed");
            try (PdfRenderer.Page page = renderer.openPage(index)) {
                int width = Math.min(maximumWidth, page.getWidth());
                int height = Math.max(1, Math.round(width * page.getHeight() / (float) page.getWidth()));
                long pixels = (long) width * height;
                if (pixels > 2_000_000) {
                    float reduction = (float) Math.sqrt(2_000_000 / (double) pixels);
                    width = Math.max(1, Math.round(width * reduction));
                    height = Math.max(1, Math.round(height * reduction));
                }
                Bitmap bitmap = Bitmap.createBitmap(width, height, config);
                bitmap.eraseColor(android.graphics.Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            }
        }
    }

    void refresh() throws IOException {
        synchronized (rendererLock) {
            closeRenderer();
            document.save(workingFile);
            document.close();
            document = PDDocument.load(workingFile);
            descriptor = ParcelFileDescriptor.open(workingFile, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(descriptor);
        }
    }

    private void closeRenderer() {
        if (renderer != null) {
            renderer.close();
            renderer = null;
        }
        if (descriptor != null) {
            try { descriptor.close(); } catch (IOException ignored) {}
            descriptor = null;
        }
    }

    void close() {
        synchronized (rendererLock) {
            closeRenderer();
            try { document.close(); } catch (IOException ignored) {}
        }
    }
}
