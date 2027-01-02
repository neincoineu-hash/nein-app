package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;

import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;

public final class PdfContinuousViewInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        stage( "onCreate");
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        stage( "onStart");
        super.onStart();
        Bundle result = new Bundle();
        try {
            stage( "verifyZoomAndScrolling");
            verifyZoomAndScrolling();
            stage( "verifyFitAndSearch");
            verifyFitAndSearch();
            stage( "verifyAnnotations");
            verifyAnnotations();
            stage( "verifyEditorOperations");
            verifyEditorOperations();
            stage( "verifyUiOutputs");
            verifyUiOutputs();
            stage( "verifyLocalReader");
            verifyLocalReader();
            stage( "verifyDragReorder");
            verifyDragReorder();
            stage( "verifyUpdateManifest");
            verifyUpdateManifest();
            stage( "verifyBiometricLockState");
            verifyBiometricLockState();
            stage( "verifyUpdateIndicator");
            verifyUpdateIndicator();
            stage( "verifySolanaPayReceive");
            verifySolanaPayReceive();
            stage( "verifySecureWalletMigration");
            verifySecureWalletMigration();
            stage( "verifyPumpAddressStorage");
            verifyPumpAddressStorage();
            stage( "verifyWalletBalanceCollection");
            verifyWalletBalanceCollection();
            stage( "verifyDrawerGroups");
            verifyDrawerGroups();
            stage( "verifyAdditionalWalletUi");
            verifyAdditionalWalletUi();
            stage( "verifyWalletModernization");
            verifyWalletModernization();
            stage( "verifyWalletRenaming");
            verifyWalletRenaming();
            stage( "WalletRatesInstrumentedTest");
            WalletRatesInstrumentedTest.runAll(this);
            stage( "WalletFeatureInstrumentedTest");
            WalletFeatureInstrumentedTest.runAll(this);
            stage( "verifySolanaPayScanIntent");
            verifySolanaPayScanIntent();
            stage( "verifyNftCache");
            verifyNftCache();
            stage( "verifyMarketplaceCache");
            verifyMarketplaceCache();
            stage( "verifyMarketplace");
            verifyMarketplace();
            stage( "verifyMarketplaceDirectory");
            verifyMarketplaceDirectory();
            stage( "verifyNftSafetyAndCacheMaintenance");
            verifyNftSafetyAndCacheMaintenance();
            stage( "verifyNftGallery");
            verifyNftGallery();
            stage( "NftFeatureInstrumentedTest");
            NftFeatureInstrumentedTest.runAll(getTargetContext());
            stage( "NftTransferInstrumentedTest");
            NftTransferInstrumentedTest.runAll(this);
            stage( "UiStateInstrumentedTest");
            UiStateInstrumentedTest.runAll(this);
            stage( "PrivacyReadingInstrumentedTest");
            PrivacyReadingInstrumentedTest.runAll(this);
            stage( "ComicOfflineInstrumentedTest");
            ComicOfflineInstrumentedTest.runAll(getTargetContext());
            stage( "ComicSourcesInstrumentedTest");
            ComicSourcesInstrumentedTest.runAll(this);
            stage( "verifyComicLoadingAndImageRetry");
            verifyComicLoadingAndImageRetry();
            stage( "verifyLanguageDefaults");
            verifyLanguageDefaults();
            stage( "verifyAppLinks");
            verifyAppLinks();
            stage( "BillingDbInstrumentedTest");
            eu.neincoin.app.billing.data.BillingDbInstrumentedTest.runAll(getTargetContext());
            stage( "InvoiceModuleInstrumentedTest");
            eu.neincoin.app.billing.invoice.InvoiceModuleInstrumentedTest.runAll(getTargetContext());
            stage( "InvoiceRecurrenceInstrumentedTest");
            eu.neincoin.app.billing.invoice.InvoiceRecurrenceInstrumentedTest.runAll(getTargetContext());
            stage( "InvoicePrintPipelineInstrumentedTest");
            eu.neincoin.app.billing.invoice.InvoicePrintPipelineInstrumentedTest.runAll(getTargetContext());
            stage( "InvoiceUblInstrumentedTest");
            eu.neincoin.app.billing.invoice.InvoiceUblInstrumentedTest.runAll(getTargetContext());
            stage( "OverviewInstrumentedTest");
            eu.neincoin.app.billing.overview.OverviewInstrumentedTest.runAll(this);
            stage( "EmployerArchiveInstrumentedTest");
            eu.neincoin.app.billing.employer.EmployerArchiveInstrumentedTest.runAll(this);
            stage( "EncryptedAttachmentsInstrumentedTest");
            eu.neincoin.app.billing.expense.EncryptedAttachmentsInstrumentedTest.runAll(getTargetContext());
            stage( "ExpenseModuleInstrumentedTest");
            eu.neincoin.app.billing.expense.ExpenseModuleInstrumentedTest.runAll(getTargetContext());
            stage( "ExpenseOcrInstrumentedTest");
            eu.neincoin.app.billing.expense.ExpenseOcrInstrumentedTest.runAll(getTargetContext());
            stage( "ExpenseImportReviewInstrumentedTest");
            eu.neincoin.app.billing.expense.ExpenseImportReviewInstrumentedTest.runAll(this);
            stage( "BillingBackupInstrumentedTest");
            eu.neincoin.app.billing.backup.BillingBackupInstrumentedTest.runAll(getTargetContext());
            stage( "WalletSettingsBackupInstrumentedTest");
            WalletSettingsBackupInstrumentedTest.runAll(getTargetContext());
            stage( "LegacyStateCleanupInstrumentedTest");
            LegacyStateCleanupInstrumentedTest.runAll(getTargetContext());
            stage( "AppBackupInstrumentedTest");
            AppBackupInstrumentedTest.runAll(getTargetContext());
            stage( "WebActivityInstrumentedTest");
            WebActivityInstrumentedTest.runAll(this);
            stage( "NewsNavigationInstrumentedTest");
            NewsNavigationInstrumentedTest.runAll(this);
            stage( "verifyUpdateInstaller");
            verifyUpdateInstaller();
            result.putString("result", "PDF, wallet security, Solana Pay, invoices, expenses and billing backup tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void stage(String message) {
        android.util.Log.i("NEIN_TEST", message);
        Bundle status = new Bundle();
        status.putString("stage", message);
        sendStatus(1, status);
    }

    private void verifyZoomAndScrolling() throws Exception {
        Context context = getTargetContext();
        PdfContinuousView[] holder = new PdfContinuousView[1];
        runOnMainSync(() -> {
            PdfContinuousView view = new PdfContinuousView(context, null);
            holder[0] = view;
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(1500, android.view.View.MeasureSpec.EXACTLY));
            view.layout(0, 0, 1000, 1500);
            view.setDocument(10);
            view.zoomBy(1.25f);
        });
        if (holder[0].getZoomPercent() != 125) throw new AssertionError("Zoom control did not set 125 percent");
        runOnMainSync(() -> {
            PdfContinuousView view = holder[0];
            long time = SystemClock.uptimeMillis();
            touch(view, MotionEvent.ACTION_DOWN, time, new float[]{800, 750});
            for (int step = 1; step <= 6; step++) {
                touch(view, MotionEvent.ACTION_MOVE, time + step * 16L,
                        new float[]{800 - step * 50f, 750});
            }
            touch(view, MotionEvent.ACTION_UP, time + 112, new float[]{500, 750});
        });
        if (horizontalOffset(holder[0]) != 250) {
            throw new AssertionError("Horizontal pan did not reach the right edge at 125 percent");
        }
        runOnMainSync(() -> {
            PdfContinuousView view = holder[0];
            long time = SystemClock.uptimeMillis();
            touch(view, MotionEvent.ACTION_DOWN, time, new float[]{500, 750});
            for (int step = 1; step <= 8; step++) {
                touch(view, MotionEvent.ACTION_MOVE, time + step * 16L,
                        new float[]{500 + step * 50f, 750});
            }
            touch(view, MotionEvent.ACTION_UP, time + 144, new float[]{900, 750});
        });
        if (horizontalOffset(holder[0]) != 0) {
            throw new AssertionError("Horizontal pan did not return to the left edge");
        }
        runOnMainSync(() -> {
            PdfContinuousView view = holder[0];
            view.resetZoom();
            long time = SystemClock.uptimeMillis();
            touch(view, MotionEvent.ACTION_DOWN, time, new float[]{500, 1400});
            for (int step = 1; step <= 14; step++) {
                touch(view, MotionEvent.ACTION_MOVE, time + step * 16L,
                        new float[]{500, 1400 - step * 100f});
            }
            touch(view, MotionEvent.ACTION_UP, time + 240, new float[]{500, 0});
        });
        if (holder[0].getCurrentPage() <= 0) throw new AssertionError("Vertical scrolling did not change page");
    }

    private static long horizontalOffset(PdfContinuousView view) throws Exception {
        java.lang.reflect.Field field = PdfContinuousView.class.getDeclaredField("scrollX");
        field.setAccessible(true);
        return field.getLong(view);
    }

    private void verifyFitAndSearch() throws Exception {
        Context context = getTargetContext();
        PdfContinuousView[] holder = new PdfContinuousView[1];
        runOnMainSync(() -> {
            PdfContinuousView view = new PdfContinuousView(context, null);
            holder[0] = view;
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(500, android.view.View.MeasureSpec.EXACTLY));
            view.layout(0, 0, 1000, 500);
            view.setDocument(3);
            view.fitPage();
        });
        check(holder[0].getZoomPercent() == 39, "Fit page did not fit the first page height");
        runOnMainSync(() -> holder[0].fitWidth());
        check(holder[0].getZoomPercent() == 100, "Fit width did not restore 100 percent");
        runOnMainSync(() -> {
            holder[0].fitPage();
            holder[0].zoomBy(1.25f);
        });
        check(holder[0].getZoomPercent() == 48, "Zoom stopped working after fit page");

        File directory = new File(context.getCacheDir(), "pdf-reader-test");
        if (!directory.exists() && !directory.mkdirs()) throw new AssertionError("Cannot create reader test directory");
        File source = new File(directory, "search.pdf");
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context.getApplicationContext());
        writeDocument(source, new int[]{300, 400, 500});
        java.util.List<PdfActivity.SearchResult> results = PdfActivity.searchPdf(context, source, "readable TEXT");
        check(results.size() == 3, "Search did not inspect every PDF page");
        check(results.get(1).pageIndex == 1, "Search returned the wrong page number");
        check(results.get(0).snippet.contains("Readable text 123"), "Search snippet lost the matching text");
        check(PdfActivity.searchPdf(context, source, "not present").isEmpty(),
                "Empty search result was not handled correctly");
    }

    private void verifyAnnotations() throws Exception {
        Context context = getTargetContext();
        PdfContinuousView[] holder = new PdfContinuousView[1];
        runOnMainSync(() -> {
            PdfContinuousView view = new PdfContinuousView(context, null);
            holder[0] = view;
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(1500, android.view.View.MeasureSpec.EXACTLY));
            view.layout(0, 0, 1000, 1500);
            view.setDocument(3);
            view.setPenMode(true);
            long time = SystemClock.uptimeMillis();
            touch(view, MotionEvent.ACTION_DOWN, time, new float[]{100, 100});
            touch(view, MotionEvent.ACTION_MOVE, time + 16, new float[]{200, 200});
            touch(view, MotionEvent.ACTION_UP, time + 32, new float[]{200, 200});
            view.setPenColor(android.graphics.Color.rgb(239, 83, 80));
            view.setPenWidthRatio(0.032f);
            view.setPenOpacity(0.35f);
            touch(view, MotionEvent.ACTION_DOWN, time + 48, new float[]{300, 300});
            touch(view, MotionEvent.ACTION_MOVE, time + 64, new float[]{400, 400});
            touch(view, MotionEvent.ACTION_UP, time + 80, new float[]{400, 400});
        });
        java.util.List<PdfAnnotations.Stroke> strokes = holder[0].getAnnotationStrokes();
        check(strokes.size() == 2, "Pen mode did not record both strokes");
        check(strokes.get(0).color == android.graphics.Color.rgb(255, 220, 0)
                        && Math.abs(strokes.get(0).widthRatio - 0.018f) < 0.0001f
                        && Math.abs(strokes.get(0).alpha - 0.55f) < 0.0001f,
                "Default pen style was not stored in the first stroke");
        check(strokes.get(1).color == android.graphics.Color.rgb(239, 83, 80)
                        && Math.abs(strokes.get(1).widthRatio - 0.032f) < 0.0001f
                        && Math.abs(strokes.get(1).alpha - 0.35f) < 0.0001f,
                "Second stroke did not keep its independent style");
        java.util.List<PdfAnnotations.Stroke> styledStrokes = strokes;
        float xRatio = strokes.get(0).points.get(0).xRatio;
        float yRatio = strokes.get(0).points.get(0).yRatio;
        runOnMainSync(() -> holder[0].zoomBy(1.25f));
        PdfAnnotations.Point zoomed = holder[0].getAnnotationStrokes().get(0).points.get(0);
        check(Math.abs(zoomed.xRatio - xRatio) < 0.001f && Math.abs(zoomed.yRatio - yRatio) < 0.001f,
                "Annotation moved relative to its page after zoom");
        runOnMainSync(() -> {
            PdfContinuousView view = holder[0];
            view.undoLastAnnotation();
            view.goToPage(1);
            long time = SystemClock.uptimeMillis();
            touch(view, MotionEvent.ACTION_DOWN, time, new float[]{150, 150});
            touch(view, MotionEvent.ACTION_MOVE, time + 16, new float[]{250, 250});
            touch(view, MotionEvent.ACTION_UP, time + 32, new float[]{250, 250});
        });
        check(holder[0].getAnnotationStrokes().size() == 2, "Undo did not remove only the last stroke");
        runOnMainSync(() -> holder[0].clearCurrentPageAnnotations());
        strokes = holder[0].getAnnotationStrokes();
        check(strokes.size() == 1 && strokes.get(0).pageIndex == 0,
                "Clear removed annotations from another page");
        runOnMainSync(() -> holder[0].undoLastAnnotation());
        check(holder[0].getAnnotationStrokes().isEmpty(), "Undo did not remove the remaining stroke");

        PdfAnnotations.Stroke compatible = new PdfAnnotations.Stroke(0,
                java.util.Collections.singletonList(new PdfAnnotations.Point(0.1f, 0.1f)));
        check(compatible.color == 0xFFFFDC00 && compatible.widthRatio == 0.018f && compatible.alpha == 0.55f,
                "Backward-compatible stroke constructor changed its defaults");
        File directory = new File(context.getCacheDir(), "pdf-reader-test");
        if (!directory.exists() && !directory.mkdirs()) throw new AssertionError("Cannot create annotation test directory");
        File source = new File(directory, "annotation-source.pdf");
        File output = new File(directory, "annotated.pdf");
        writeDocument(source, new int[]{300, 400, 500});
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
            PdfAnnotations.write(source, stream, styledStrokes);
        }
        try (com.tom_roush.pdfbox.pdmodel.PDDocument document =
                     com.tom_roush.pdfbox.pdmodel.PDDocument.load(output)) {
            check(document.getNumberOfPages() == 3, "Annotation export changed the page count");
            String text = new com.tom_roush.pdfbox.text.PDFTextStripper().getText(document);
            check(text.contains("Readable text 123"), "Annotation export destroyed the text layer");
        }
    }

    private void verifyEditorOperations() throws Exception {
        Context context = getTargetContext();
        File directory = new File(context.getCacheDir(), "pdf-editor-test");
        if (!directory.exists() && !directory.mkdirs()) throw new AssertionError("Cannot create test directory");
        File source = new File(directory, "source.pdf");
        File added = new File(directory, "added.pdf");
        File visualA = new File("/data/local/tmp/nein-visual-a.pdf");
        File visualB = new File("/data/local/tmp/nein-visual-b.pdf");
        boolean visualInputs = visualA.exists() && visualB.exists();
        if (visualInputs) {
            source = visualA;
            added = visualB;
        } else {
            writeDocument(source, new int[]{300, 400, 500});
            writeDocument(added, new int[]{200, 250});
        }
        int mergedPages = visualInputs ? 4 : 5;
        File working = new File(directory, "working.pdf");
        PdfDocumentEditor editor = PdfDocumentEditor.open(context, android.net.Uri.fromFile(source), working);
        try {
            editor.append(context, android.net.Uri.fromFile(added));
            check(editor.pageCount() == mergedPages, "Merge did not produce the expected page count");
            android.graphics.Bitmap thumbnail = editor.thumbnail(0);
            check(thumbnail != null, "PDF thumbnail failed");
            int firstPageColor = thumbnail.getPixel(thumbnail.getWidth() / 2, thumbnail.getHeight() / 2);
            thumbnail.recycle();
            File merged = new File(directory, "merged.pdf");
            editor.save(context, android.net.Uri.fromFile(merged));
            try (com.tom_roush.pdfbox.pdmodel.PDDocument mergedDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(merged)) {
                check(mergedDocument.getNumberOfPages() == mergedPages, "Merged save changed page count");
            }

            editor.movePage(0, mergedPages - 1);
            try (com.tom_roush.pdfbox.pdmodel.PDDocument moved =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(working)) {
                if (visualInputs) {
                    android.graphics.Bitmap movedThumbnail = editor.thumbnail(0);
                    check(movedThumbnail.getPixel(movedThumbnail.getWidth() / 2, movedThumbnail.getHeight() / 2) != firstPageColor,
                            "Visual page reorder did not change the first page");
                    movedThumbnail.recycle();
                } else {
                    check(moved.getPages().get(mergedPages - 1).getMediaBox().getWidth() == 300,
                            "Page reorder did not preserve page order");
                }
            }

            editor.rotatePage(0);
            try (com.tom_roush.pdfbox.pdmodel.PDDocument rotated =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(working)) {
                check(rotated.getPages().get(0).getRotation() == 90, "Page rotation failed");
            }

            editor.deletePage(0);
            int remainingPages = mergedPages - 1;
            check(editor.pageCount() == remainingPages, "Page deletion failed");

            java.util.HashSet<Integer> selected = new java.util.HashSet<>();
            selected.add(1);
            selected.add(remainingPages - 1);
            File selection = new File(directory, "selection.pdf");
            editor.saveSelection(context, android.net.Uri.fromFile(selection), selected);
            try (com.tom_roush.pdfbox.pdmodel.PDDocument selectedDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(selection)) {
                check(selectedDocument.getNumberOfPages() == 2, "Selection did not contain two pages");
            }

            File saved = new File(directory, "saved.pdf");
            editor.save(context, android.net.Uri.fromFile(saved));
            try (com.tom_roush.pdfbox.pdmodel.PDDocument savedDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(saved)) {
                check(savedDocument.getNumberOfPages() == remainingPages, "Save-as changed page count");
            }

            File compressed = new File(directory, "compressed.pdf");
            editor.compress(context, android.net.Uri.fromFile(compressed));
            try (com.tom_roush.pdfbox.pdmodel.PDDocument compressedDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(compressed)) {
                check(compressedDocument.getNumberOfPages() == remainingPages, "Compression changed page count");
            }

            File textSource = new File(directory, "text-source.pdf");
            writeDocument(textSource, new int[]{300});
            File textWorking = new File(directory, "text-working.pdf");
            PdfDocumentEditor textEditor = PdfDocumentEditor.open(context,
                    android.net.Uri.fromFile(textSource), textWorking);
            File textCompressed = new File(directory, "text-compressed.pdf");
            try {
                textEditor.compress(context, android.net.Uri.fromFile(textCompressed));
            } finally {
                textEditor.close();
            }
            try (com.tom_roush.pdfbox.pdmodel.PDDocument textDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(textCompressed)) {
                String extractedText = new com.tom_roush.pdfbox.text.PDFTextStripper().getText(textDocument);
                check(extractedText.contains("Readable text 123"), "Compression destroyed the text layer");
            }

            android.graphics.Bitmap bitmap = editor.imagePage(0);
            File jpeg = new File(directory, "page.jpg");
            try (java.io.FileOutputStream output = new java.io.FileOutputStream(jpeg)) {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output);
            }
            bitmap.recycle();
            check(jpeg.length() > 100, "PDF to image conversion failed");

            File fromImages = new File(directory, "from-images.pdf");
            PdfDocumentEditor.createFromImages(context,
                    java.util.Collections.singletonList(android.net.Uri.fromFile(jpeg)),
                    android.net.Uri.fromFile(fromImages));
            try (com.tom_roush.pdfbox.pdmodel.PDDocument imageDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(fromImages)) {
                check(imageDocument.getNumberOfPages() == 1, "Image to PDF conversion failed");
            }

            File enhanced = new File(directory, "enhanced.pdf");
            PdfDocumentEditor.createFromImages(context,
                    java.util.Collections.singletonList(android.net.Uri.fromFile(jpeg)),
                    android.net.Uri.fromFile(enhanced), true);
            try (com.tom_roush.pdfbox.pdmodel.PDDocument enhancedDocument =
                         com.tom_roush.pdfbox.pdmodel.PDDocument.load(enhanced)) {
                check(enhancedDocument.getNumberOfPages() == 1, "Enhanced image to PDF conversion failed");
            }
        } finally {
            editor.close();
        }
    }

    private void verifyLocalReader() throws Exception {
        Context context = getTargetContext();
        File source = new File("/data/local/tmp/nein-visual-a.pdf");
        check(source.exists(), "Local reader test PDF is missing");
        android.content.Intent intent = new android.content.Intent(context, PdfActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(PdfActivity.EXTRA_URI, android.net.Uri.fromFile(source));
        PdfActivity activity = (PdfActivity) startActivitySync(intent);
        try {
            File copied = new File(context.getCacheDir(), "document.pdf");
            for (int attempt = 0; attempt < 50 && !copied.exists(); attempt++) {
                SystemClock.sleep(100);
            }
            waitForIdleSync();
            check(copied.isFile(), "Local PDF was not copied into the reader");
            android.os.ParcelFileDescriptor descriptor = android.os.ParcelFileDescriptor.open(copied,
                    android.os.ParcelFileDescriptor.MODE_READ_ONLY);
            android.graphics.pdf.PdfRenderer renderer = new android.graphics.pdf.PdfRenderer(descriptor);
            check(renderer.getPageCount() == 3, "Local reader opened the wrong PDF");
            renderer.close();
            descriptor.close();
        } finally {
            runOnMainSync(activity::finish);
        }
    }

    private void verifyDragReorder() throws Exception {
        Context context = getTargetContext();
        File source = new File("/data/local/tmp/nein-visual-a.pdf");
        check(source.exists(), "Drag test PDF is missing");
        Instrumentation.ActivityMonitor monitor = addMonitor(PdfToolsActivity.class.getName(), null, false);
        context.startActivity(new android.content.Intent(context, PdfToolsActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP));
        PdfToolsActivity activity = (PdfToolsActivity) waitForMonitorWithTimeout(monitor, 10000);
        removeMonitor(monitor);
        check(activity != null, "PDF tools activity did not open");
        try {
            runOnMainSync(() -> {
                try {
                    java.lang.reflect.Field selectedTool = PdfToolsActivity.class.getDeclaredField("tool");
                    selectedTool.setAccessible(true);
                    selectedTool.setInt(activity, 6);
                    activity.onActivityResult(70, Activity.RESULT_OK,
                            new android.content.Intent().setData(android.net.Uri.fromFile(source)));
                } catch (Exception error) {
                    throw new AssertionError(error);
                }
            });
            waitForPdfTools(activity);
            int firstColor = thumbnailColor(activity, 0);
            int secondColor = thumbnailColor(activity, 1);
            dragPage(activity, 0, 1);
            waitForPdfTools(activity);
            check(thumbnailColor(activity, 1) == firstColor, "Drag and drop did not move the first page");
            check(thumbnailColor(activity, 0) == secondColor, "Drag and drop did not move the second page");

            File saved = new File(context.getCacheDir(), "drag-reordered.pdf");
            runOnMainSync(() -> activity.onActivityResult(71, Activity.RESULT_OK,
                    new android.content.Intent().setData(android.net.Uri.fromFile(saved))));
            waitForPdfTools(activity);
            PdfDocumentEditor savedEditor = PdfDocumentEditor.open(context, android.net.Uri.fromFile(saved),
                    new File(context.getCacheDir(), "verify-drag-reordered.pdf"));
            try {
                check(savedEditor.pageCount() == 3, "Drag-reordered save changed page count");
                android.graphics.Bitmap savedThumbnail = savedEditor.thumbnail(1);
                check(savedThumbnail.getPixel(savedThumbnail.getWidth() / 2, savedThumbnail.getHeight() / 2) == firstColor,
                        "Saved PDF did not preserve drag-and-drop page order");
                savedThumbnail.recycle();
            } finally {
                savedEditor.close();
            }

            dragPage(activity, 1, 0);
            waitForPdfTools(activity);
            check(thumbnailColor(activity, 0) == firstColor, "Upward drag did not restore the first page");
            check(thumbnailColor(activity, 1) == secondColor, "Upward drag did not restore the second page");

            runOnMainSync(() -> {
                try {
                    java.lang.reflect.Field field = PdfToolsActivity.class.getDeclaredField("grid");
                    field.setAccessible(true);
                    android.widget.GridView grid = (android.widget.GridView) field.get(activity);
                    android.view.ViewGroup controls = (android.view.ViewGroup) ((android.view.ViewGroup) grid.getChildAt(1)).getChildAt(1);
                    check(controls.getChildAt(1).performClick(), "Page-up control did not respond");
                } catch (Exception error) {
                    throw new AssertionError(error);
                }
            });
            waitForPdfTools(activity);
            check(thumbnailColor(activity, 0) == secondColor, "Page-up arrow did not move the second page");
        } finally {
            runOnMainSync(activity::finish);
        }
    }

    private void dragPage(PdfToolsActivity activity, int from, int to) throws Exception {
        int[] centers = new int[4];
        runOnMainSync(() -> {
            try {
                java.lang.reflect.Field field = PdfToolsActivity.class.getDeclaredField("grid");
                field.setAccessible(true);
                android.widget.GridView grid = (android.widget.GridView) field.get(activity);
                int[] positions = {from, to};
                for (int index = 0; index < positions.length; index++) {
                    android.view.View cell = grid.getChildAt(positions[index] - grid.getFirstVisiblePosition());
                    check(cell != null, "Drag target is not visible");
                    int[] location = new int[2];
                    cell.getLocationOnScreen(location);
                    centers[index * 2] = location[0] + cell.getWidth() / 2;
                    centers[index * 2 + 1] = location[1] + cell.getHeight() / 2;
                }
            } catch (Exception error) {
                throw new AssertionError(error);
            }
        });
        android.view.View decor = activity.getWindow().getDecorView();
        long down = SystemClock.uptimeMillis();
        runOnMainSync(() -> {
            MotionEvent event = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, centers[0], centers[1], 0);
            decor.dispatchTouchEvent(event);
            event.recycle();
        });
        SystemClock.sleep(700);
        for (int step = 1; step <= 8; step++) {
            float x = centers[0] + (centers[2] - centers[0]) * step / 8f;
            float y = centers[1] + (centers[3] - centers[1]) * step / 8f;
            runOnMainSync(() -> {
                MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, x, y, 0);
                decor.dispatchTouchEvent(event);
                event.recycle();
            });
            SystemClock.sleep(40);
        }
        runOnMainSync(() -> {
            MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, centers[2], centers[3], 0);
            decor.dispatchTouchEvent(event);
            event.recycle();
        });
    }

    private void waitForPdfTools(PdfToolsActivity activity) throws Exception {
        java.lang.reflect.Field field = PdfToolsActivity.class.getDeclaredField("busy");
        field.setAccessible(true);
        for (int attempt = 0; attempt < 100; attempt++) {
            if (!field.getBoolean(activity)) {
                waitForIdleSync();
                return;
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("PDF operation did not finish");
    }

    private int thumbnailColor(PdfToolsActivity activity, int index) throws Exception {
        java.lang.reflect.Field field = PdfToolsActivity.class.getDeclaredField("thumbnails");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        android.util.SparseArray<android.graphics.Bitmap> cache =
                (android.util.SparseArray<android.graphics.Bitmap>) field.get(activity);
        boolean requested = false;
        for (int attempt = 0; attempt < 100; attempt++) {
            android.graphics.Bitmap bitmap = cache.get(index);
            if (bitmap != null) return bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2);
            if (!requested && attempt == 10) {
                requested = true;
                runOnMainSync(() -> {
                    try {
                        java.lang.reflect.Method method = PdfToolsActivity.class.getDeclaredMethod(
                                "loadThumbnail", android.widget.ImageView.class, int.class);
                        method.setAccessible(true);
                        method.invoke(activity, new android.widget.ImageView(activity), index);
                    } catch (ReflectiveOperationException error) {
                        throw new AssertionError(error);
                    }
                });
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Missing thumbnail " + index + " after PDF operation");
    }

    private void verifyUpdateManifest() throws Exception {
        String valid = "{\"schemaVersion\":1,\"versionCode\":" + BuildConfig.VERSION_CODE
                + ",\"versionName\":\"" + BuildConfig.VERSION_NAME
                + "\",\"apkUrl\":\"https://neincoin.eu/downloads/nein-android.apk\""
                + ",\"sha256\":\"8c1d54bb1dabf00fa0dd566091251bf68e1683d65875023013eeaff68261749f\"}";
        AppUpdate.Release current = AppUpdate.parse(valid);
        check(!current.isNewerThanCurrent(), "Current version was incorrectly marked as an update");
        AppUpdate.Release newer = AppUpdate.parse(valid.replace("\"versionCode\":" + BuildConfig.VERSION_CODE,
                "\"versionCode\":" + (BuildConfig.VERSION_CODE + 1)));
        check(newer.isNewerThanCurrent(), "Newer version was not detected");
        String[] invalid = {
                "{}",
                valid.replace("https://neincoin.eu", "http://neincoin.eu"),
                valid.replace("neincoin.eu", "example.com"),
                valid.replace("\"" + BuildConfig.VERSION_NAME + "\"", "\"latest\"")
        };
        for (String value : invalid) {
            try {
                AppUpdate.parse(value);
                throw new AssertionError("Invalid update manifest was accepted");
            } catch (java.io.IOException expected) {
            }
        }
    }

    private void verifyUpdateInstaller() throws Exception {
        Context context = getTargetContext();
        File apk = new File(new File(context.getCacheDir(), "updates"), "nein-update.apk");
        if (!apk.exists()) return;
        try (java.io.InputStream input = context.getContentResolver().openInputStream(AppUpdate.contentUri())) {
            check(input != null, "Update provider did not open the APK");
            byte[] header = new byte[4];
            check(input.read(header) == 4, "Update provider returned a short APK");
            check(header[0] == 'P' && header[1] == 'K', "Update provider returned invalid content");
        }
        android.content.Intent install = new android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(AppUpdate.contentUri(), "application/vnd.android.package-archive")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        check(!context.getPackageManager().queryIntentActivities(install, 0).isEmpty(),
                "No Android package installer can open the update intent");
    }

    private void verifyUiOutputs() throws Exception {
        File merged = new File("/data/local/tmp/nein-ui-merged.pdf");
        File split = new File("/data/local/tmp/nein-ui-split.pdf");
        File original = new File("/data/local/tmp/nein-visual-a.pdf");
        if (!merged.exists() || !split.exists() || !original.exists()) return;
        Context context = getTargetContext();
        int[] originalColors = pageColors(context, original, "verify-original.pdf");
        int[] mergedColors = pageColors(context, merged, "verify-merged.pdf");
        int[] splitColors = pageColors(context, split, "verify-split.pdf");
        check(mergedColors.length == 4, "UI merge did not save four pages");
        for (int index = 0; index < originalColors.length; index++) {
            check(mergedColors[index] == originalColors[index], "UI merge changed page order or content");
        }
        check(splitColors.length == 2, "UI split did not save two pages");
        check(splitColors[0] == originalColors[0], "UI split first page is not A1");
        check(splitColors[1] == originalColors[2], "UI split second page is not A3");
    }

    private int[] pageColors(Context context, File source, String workingName) throws Exception {
        File working = new File(context.getCacheDir(), workingName);
        PdfDocumentEditor editor = PdfDocumentEditor.open(context, android.net.Uri.fromFile(source), working);
        try {
            int[] colors = new int[editor.pageCount()];
            for (int index = 0; index < colors.length; index++) {
                android.graphics.Bitmap thumbnail = editor.thumbnail(index);
                check(thumbnail != null, "Cannot render saved UI output");
                colors[index] = thumbnail.getPixel(5, 5);
                thumbnail.recycle();
            }
            return colors;
        } finally {
            editor.close();
        }
    }

    private void verifyBiometricLockState() {
        Context context = getTargetContext();
        int[] scopes = {BiometricLockStore.APP, BiometricLockStore.BILLING,
                BiometricLockStore.PDF, BiometricLockStore.WALLET};
        boolean[] previous = new boolean[scopes.length];
        for (int index = 0; index < scopes.length; index++) {
            previous[index] = BiometricLockStore.isEnabled(context, scopes[index]);
            BiometricLockStore.setEnabled(context, scopes[index], false);
        }
        try {
            BiometricLockStore.lockAll();
            for (int scope : scopes) {
                check(!BiometricLockStore.isEnabled(context, scope), "Lock scope was not disabled");
                check(!BiometricLockStore.isUnlocked(scope), "New lock session was not locked");
                BiometricLockStore.setEnabled(context, scope, true);
                check(BiometricLockStore.isEnabled(context, scope), "Lock scope preference was not saved");
                BiometricLockStore.unlock(scope);
                check(BiometricLockStore.isUnlocked(scope), "Successful authentication did not unlock scope");
                BiometricLockStore.lockAll();
                check(!BiometricLockStore.isUnlocked(scope), "Background lock did not clear scope session");
                BiometricLockStore.setEnabled(context, scope, false);
            }
        } finally {
            for (int index = 0; index < scopes.length; index++) {
                BiometricLockStore.setEnabled(context, scopes[index], previous[index]);
            }
            BiometricLockStore.lockAll();
        }
    }

    private void verifyUpdateIndicator() throws Exception {
        Context context = getTargetContext();
        java.lang.reflect.Field timestamp = MainActivity.class.getDeclaredField("lastUpdateCheck");
        timestamp.setAccessible(true);
        timestamp.setLong(null, SystemClock.elapsedRealtime());
        Instrumentation.ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
        context.startActivity(new android.content.Intent(context, MainActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        MainActivity activity = (MainActivity) waitForMonitorWithTimeout(monitor, 10000);
        check(activity != null, "Main activity did not open for update indicator test");
        AppUpdate.Release update = new AppUpdate.Release(BuildConfig.VERSION_CODE + 1,
                "99.0.0", "https://neincoin.eu/downloads/nein-android.apk",
                "8c1d54bb1dabf00fa0dd566091251bf68e1683d65875023013eeaff68261749f");
        runOnMainSync(() -> activity.applyUpdate(update));
        java.lang.reflect.Field bannerField = MainActivity.class.getDeclaredField("updateBanner");
        bannerField.setAccessible(true);
        android.widget.TextView banner = (android.widget.TextView) bannerField.get(activity);
        check(banner.getVisibility() == android.view.View.VISIBLE, "Available update was not shown");
        check(banner.getText().toString().contains("99.0.0"), "Update indicator has the wrong version");
        runOnMainSync(() -> activity.applyUpdate(null));
        check(banner.getVisibility() == android.view.View.GONE, "Update indicator did not hide");
        runOnMainSync(activity::finish);
        removeMonitor(monitor);
        timestamp.setLong(null, 0L);
    }

    private void verifySolanaPayReceive() throws Exception {
        String address = SolanaPay.NEIN_MINT;
        String solUri = SolanaPay.createUri(address, SolanaPay.Asset.SOL, "0001.230000000",
                "Coffee & tea / 50%", "Thank you + friends");
        check(solUri.equals("solana:" + address
                        + "?amount=1.23&label=Coffee%20%26%20tea%20%2F%2050%25&message=Thank%20you%20%2B%20friends"),
                "SOL payment URI was not normalized and encoded correctly");
        String neinUri = SolanaPay.createUri(address, SolanaPay.Asset.NEIN, "0.000001", "", "");
        check(neinUri.equals("solana:" + address + "?amount=0.000001&spl-token=" + SolanaPay.NEIN_MINT),
                "N€IN payment URI has the wrong mint or amount");
        check(SolanaPay.createUri(address, SolanaPay.Asset.SOL, "", "Shop", "")
                        .equals("solana:" + address + "?label=Shop"),
                "Payment URI without an amount was built incorrectly");
        String[] invalidAmounts = {"0", "-1", "1e2", "1.0000000001", "1,2", "NaN"};
        for (String amount : invalidAmounts) {
            try {
                SolanaPay.createUri(address, SolanaPay.Asset.SOL, amount, "", "");
                throw new AssertionError("Invalid SOL amount was accepted: " + amount);
            } catch (IllegalArgumentException expected) {
            }
        }
        try {
            SolanaPay.createUri(address, SolanaPay.Asset.NEIN, "0.0000001", "", "");
            throw new AssertionError("N€IN amount with too many decimal places was accepted");
        } catch (IllegalArgumentException expected) {
        }
        try {
            SolanaPay.createUri("not-an-address", SolanaPay.Asset.SOL, "1", "", "");
            throw new AssertionError("Invalid Solana payment address was accepted");
        } catch (IllegalArgumentException expected) {
        }

        android.graphics.Bitmap bitmap = SolanaPay.qrBitmap(neinUri, 384);
        try {
            int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
            bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
            com.google.zxing.RGBLuminanceSource source = new com.google.zxing.RGBLuminanceSource(
                    bitmap.getWidth(), bitmap.getHeight(), pixels);
            com.google.zxing.BinaryBitmap binary = new com.google.zxing.BinaryBitmap(
                    new com.google.zxing.common.HybridBinarizer(source));
            com.google.zxing.Result decoded = new com.google.zxing.qrcode.QRCodeReader().decode(binary);
            check(decoded.getText().equals(neinUri), "Decoded payment QR did not match its URI");
            com.google.mlkit.vision.barcode.BarcodeScanner scanner =
                    com.google.mlkit.vision.barcode.BarcodeScanning.getClient();
            try {
                java.util.List<com.google.mlkit.vision.barcode.common.Barcode> barcodes =
                        com.google.android.gms.tasks.Tasks.await(scanner.process(
                                com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap, 0)),
                                30, java.util.concurrent.TimeUnit.SECONDS);
                check(!barcodes.isEmpty() && neinUri.equals(barcodes.get(0).getRawValue()),
                        "ML Kit did not decode the Solana Pay qrBitmap");
            } finally {
                scanner.close();
            }
        } finally {
            bitmap.recycle();
        }
    }

    private void verifySecureWalletMigration() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences legacy = context.getSharedPreferences(
                SecureWalletPreferences.LEGACY_PREFS, Context.MODE_PRIVATE);
        android.content.SharedPreferences rawSecure = context.getSharedPreferences(
                SecureWalletPreferences.PREFS, Context.MODE_PRIVATE);
        java.util.Map<String, ?> legacyBackup = new java.util.HashMap<>(legacy.getAll());
        java.util.Map<String, ?> secureBackup = new java.util.HashMap<>(rawSecure.getAll());
        String address = SolanaPay.NEIN_MINT;
        String token = "instrumented-auth-token-8f4a2c";
        try {
            check(legacy.edit().clear().commit() && rawSecure.edit().clear().commit(),
                    "Cannot prepare wallet migration test");
            check(legacy.edit()
                            .putString("address", address)
                            .putString("auth-token", token)
                            .putString("balance-sol-" + address, "2.5")
                            .putString("balance-nein-" + address, "12.5")
                            .commit(),
                    "Cannot seed legacy wallet preferences");

            SecureWalletPreferences secure = new SecureWalletPreferences(context);
            check(secure.getString("address", "").equals(address), "Migrated wallet address is unreadable");
            check(secure.getString("auth-token", "").equals(token), "Migrated auth token is unreadable");
            check(WalletBalances.allAddresses(secure).contains(address), "Migrated address left the wallet list");
            check(WalletBalances.sol(secure, address).equals("2.5")
                            && WalletBalances.nein(secure, address).equals("12.5"),
                    "Migrated wallet balances changed");
            check(WalletBalances.totalNein(secure).equals(new BigDecimal("12.5")),
                    "Migrated N€IN balance total is incorrect");
            check(!legacy.contains("address") && !legacy.contains("auth-token"),
                    "Verified migration left plaintext wallet values behind");

            String storedTokenKey = SecureWalletPreferences.storageKey("auth-token");
            String firstEncrypted = rawSecure.getString(storedTokenKey, "");
            check(firstEncrypted.startsWith("v1:") && !firstEncrypted.contains(token),
                    "Wallet token was not stored in the encrypted format");
            check(secure.edit().putString("auth-token", token).commit(), "Cannot update encrypted auth token");
            String secondEncrypted = rawSecure.getString(storedTokenKey, "");
            check(secondEncrypted.startsWith("v1:") && !secondEncrypted.equals(firstEncrypted),
                    "Repeated wallet writes reused an IV or ciphertext");
            check(secure.getString("auth-token", "").equals(token), "Updated auth token cannot be decrypted");
            check(token.equals(secure.getAll().get("auth-token")), "getAll did not decrypt wallet values");

            String secureXml = readText(new File(context.getApplicationInfo().dataDir,
                    "shared_prefs/" + SecureWalletPreferences.PREFS + ".xml"));
            check(!secureXml.contains(token) && !secureXml.contains(address),
                    "Raw secure wallet XML contains plaintext token or address");
            String legacyXml = readText(new File(context.getApplicationInfo().dataDir,
                    "shared_prefs/" + SecureWalletPreferences.LEGACY_PREFS + ".xml"));
            check(!legacyXml.contains(token) && !legacyXml.contains(address),
                    "Raw legacy wallet XML still contains migrated plaintext");
        } finally {
            restoreRawPreferences(legacy, legacyBackup);
            restoreRawPreferences(rawSecure, secureBackup);
        }
    }

    private void verifyPumpAddressStorage() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        String previousPump = preferences.getString("pump-address", null);
        String previousAddress = preferences.getString("address", null);
        String previousToken = preferences.getString("auth-token", null);
        String previousUri = preferences.getString("wallet-uri", null);
        String pumpAddress = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
        Instrumentation.ActivityMonitor monitor = addMonitor(WalletActivity.class.getName(), null, false);
        WalletActivity activity = null;
        try {
            preferences.edit().putString("pump-address", pumpAddress)
                    .putString("address", "phantom-test")
                    .putString("auth-token", "token-test")
                    .putString("wallet-uri", "https://example.invalid").apply();
            context.startActivity(new android.content.Intent(context, WalletActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            activity = (WalletActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null, "Wallet activity did not open for Pump address test");
            java.lang.reflect.Field inputField = WalletActivity.class.getDeclaredField("pumpInput");
            inputField.setAccessible(true);
            android.widget.EditText input = (android.widget.EditText) inputField.get(activity);
            check(input.getText().toString().equals(pumpAddress), "Pump address was not shown in the wallet");
            java.lang.reflect.Method clear = WalletActivity.class.getDeclaredMethod("clearWallet");
            clear.setAccessible(true);
            WalletActivity current = activity;
            runOnMainSync(() -> {
                try {
                    clear.invoke(current);
                } catch (ReflectiveOperationException error) {
                    throw new RuntimeException(error);
                }
            });
            check(preferences.getString("pump-address", "").equals(pumpAddress),
                    "Phantom disconnect removed the Pump address");
            check(preferences.getString("address", null) == null
                            && preferences.getString("auth-token", null) == null
                            && preferences.getString("wallet-uri", null) == null,
                    "Phantom disconnect did not clear its own authorization");
        } finally {
            if (activity != null) {
                WalletActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
            android.content.SharedPreferences.Editor editor = preferences.edit();
            if (previousPump == null) editor.remove("pump-address"); else editor.putString("pump-address", previousPump);
            if (previousAddress == null) editor.remove("address"); else editor.putString("address", previousAddress);
            if (previousToken == null) editor.remove("auth-token"); else editor.putString("auth-token", previousToken);
            if (previousUri == null) editor.remove("wallet-uri"); else editor.putString("wallet-uri", previousUri);
            editor.apply();
        }
    }

    private void verifyWalletBalanceCollection() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        java.util.Map<String, ?> backup = new java.util.HashMap<>(preferences.getAll());
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        boolean previousAppLock = BiometricLockStore.isEnabled(context, BiometricLockStore.APP);
        boolean previousHidden = BalancePrivacyStore.isHidden(context);
        BalancePrivacyStore.setHidden(context, false);
        Instrumentation.ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
        MainActivity activity = null;
        java.lang.reflect.Field timestamp = MainActivity.class.getDeclaredField("lastUpdateCheck");
        timestamp.setAccessible(true);
        try {
            preferences.edit().clear().apply();
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            BiometricLockStore.lockAll();
            String first = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            String second = Base58.encode(new byte[32]);
            byte[] thirdKey = new byte[32];
            thirdKey[31] = 1;
            String third = Base58.encode(thirdKey);
            WalletBalances.saveExtraAddresses(preferences,
                    new java.util.ArrayList<>(java.util.Arrays.asList(first, second)));
            preferences.edit().putString(WalletBalances.PUMP_ADDRESS, third).apply();
            check(WalletBalances.allAddresses(preferences).size() == 3, "Wallet list did not include every address");
            check(WalletBalances.contains(preferences, first), "Duplicate lookup missed an extra address");
            WalletBalances.save(preferences, first, new SolanaRpc.Balances(
                    new BigDecimal("1.25"), new BigDecimal("100.1")));
            WalletBalances.save(preferences, second, new SolanaRpc.Balances(
                    BigDecimal.ZERO, new BigDecimal("20.2")));
            check(WalletBalances.totalNein(preferences) == null,
                    "Incomplete wallet balances produced a partial total");
            WalletBalances.save(preferences, third, new SolanaRpc.Balances(
                    BigDecimal.ZERO, new BigDecimal("5.3")));
            java.math.BigDecimal collectedTotal = awaitWalletTotal(preferences, new BigDecimal("125.6"));
            check(collectedTotal != null && collectedTotal.equals(new BigDecimal("125.6")),
                    "Wallet total did not include all N€IN balances: total=" + collectedTotal
                            + ", addresses=" + WalletBalances.allAddresses(preferences));
            WalletBalances.removeExtra(preferences, first);
            check(WalletBalances.extraAddresses(preferences).size() == 1, "Extra wallet was not removed");
            check(awaitWalletTotal(preferences, new BigDecimal("25.5")).equals(new BigDecimal("25.5")),
                    "Removed wallet remained in the total");

            timestamp.setLong(null, SystemClock.elapsedRealtime());
            activity = (MainActivity) startActivitySync(new android.content.Intent(context, MainActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(activity != null, "Main activity did not open for wallet total test");
            java.lang.reflect.Field totalField = MainActivity.class.getDeclaredField("walletTotal");
            totalField.setAccessible(true);
            android.widget.TextView totalView = (android.widget.TextView) totalField.get(activity);
            MainActivity current = activity;
            runOnMainSync(current::renderWalletTotal);
            check(totalView.getText().toString().contains("25"), "Wallet total was not shown in the drawer");
            runOnMainSync(() -> {
                BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, true);
                BiometricLockStore.lockAll();
                current.renderWalletTotal();
            });
            check(totalView.getText().toString().contains("•••"), "Locked wallet exposed its total");
            runOnMainSync(() -> {
                BiometricLockStore.unlock(BiometricLockStore.WALLET);
                current.renderWalletTotal();
            });
            check(totalView.getText().toString().contains("25"), "Unlocked wallet total was not restored");

            java.lang.reflect.Field fiatField = MainActivity.class.getDeclaredField("walletFiatTotal");
            fiatField.setAccessible(true);
            android.widget.TextView fiatView = (android.widget.TextView) fiatField.get(activity);
            java.lang.reflect.Field providerField = MainActivity.class.getDeclaredField("rateProvider");
            providerField.setAccessible(true);
            runOnMainSync(() -> {
                try {
                    providerField.set(current, (InvoiceRateService.Provider) (asset, currency) -> {
                        throw new java.io.IOException("Test rate outage");
                    });
                    current.renderWalletTotal();
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            android.widget.Button retryView = field(activity, "walletRateRetry");
            for (int attempt = 0; attempt < 50 && retryView.getVisibility() != android.view.View.VISIBLE; attempt++) {
                SystemClock.sleep(100);
                waitForIdleSync();
            }
            check(fiatView.getVisibility() == android.view.View.VISIBLE
                            && fiatView.getText().toString().equals(
                                    LanguageStore.text(activity, LanguageStore.RATE_ERROR))
                            && retryView.getVisibility() == android.view.View.VISIBLE,
                    "Failed exchange rate did not show an error and retry action");
            runOnMainSync(() -> {
                try {
                    providerField.set(current, (InvoiceRateService.Provider) (asset, currency) ->
                            new InvoiceRateService.Quote(asset, currency, new java.math.BigDecimal("2"),
                                    java.math.BigDecimal.ZERO, "Test"));
                    DisplayCurrencyStore.set(current, "USD");
                    current.renderWalletTotal();
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            for (int attempt = 0; attempt < 50 && !fiatView.getText().toString().contains("51"); attempt++) {
                SystemClock.sleep(100);
                waitForIdleSync();
            }
            check(fiatView.getVisibility() == android.view.View.VISIBLE
                            && fiatView.getText().toString().contains("51")
                            && fiatView.getText().toString().contains("USD")
                            && retryView.getVisibility() == android.view.View.GONE,
                    "Wallet total did not convert N€IN to the selected USD value");

            android.content.SharedPreferences currencyPreferences = context.getSharedPreferences(
                    "nein-display-currency", Context.MODE_PRIVATE);
            String previousCurrency = currencyPreferences.getString("currency", "EUR");
            try {
                DisplayCurrencyStore.set(context, "RUB");
                check("RUB".equals(DisplayCurrencyStore.get(context)),
                        "Display currency selection was not persisted");
                android.widget.LinearLayout selector = AppUi.currencySelector(context, () -> {});
                android.widget.Spinner spinner = (android.widget.Spinner) selector.getChildAt(0);
                StringBuilder labels = new StringBuilder();
                for (int index = 0; index < spinner.getAdapter().getCount(); index++) {
                    labels.append(spinner.getAdapter().getItem(index)).append('\n');
                }
                check(labels.toString().contains("EUR") && labels.toString().contains("USD")
                                && labels.toString().contains("RUB") && labels.toString().contains("TRY"),
                        "Currency selector is missing a supported currency");
            } finally {
                DisplayCurrencyStore.set(context, previousCurrency);
            }
        } finally {
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, previousAppLock);
            BalancePrivacyStore.setHidden(context, previousHidden);
            BiometricLockStore.lockAll();
            if (activity != null) {
                MainActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
            timestamp.setLong(null, 0L);
            preferences.edit().clear().apply();
            android.content.SharedPreferences.Editor editor = preferences.edit();
            for (java.util.Map.Entry<String, ?> entry : backup.entrySet()) {
                if (entry.getValue() instanceof String) editor.putString(entry.getKey(), (String) entry.getValue());
            }
            editor.apply();
        }
    }

    private void verifyDrawerGroups() throws Exception {
        Context context = getTargetContext();
        MainActivity activity = null;
        try {
            activity = (MainActivity) startActivitySync(new android.content.Intent(context, MainActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            MainActivity current = activity;
            runOnMainSync(() -> {
                try {
                    java.lang.reflect.Method toggle = MainActivity.class.getDeclaredMethod("toggleDrawer");
                    toggle.setAccessible(true);
                    toggle.invoke(current);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            android.view.View drawer = field(activity, "drawer");
            String text = visibleText(drawer);
            int content = text.indexOf(LanguageStore.text(activity, LanguageStore.CONTENT));
            int wallet = text.indexOf(LanguageStore.text(activity, LanguageStore.WALLET));
            int nft = text.indexOf(LanguageStore.text(activity, LanguageStore.NFT_GROUP));
            int settings = text.indexOf(LanguageStore.text(activity, LanguageStore.SETTINGS));
            check(content >= 0 && wallet > content && nft > wallet && settings > nft,
                    "Drawer groups are not ordered Content, Wallet, NFT and Settings");
            check(hasScrollView(drawer), "Grouped drawer is not scrollable on short screens");
        } finally {
            if (activity != null) {
                MainActivity current = activity;
                runOnMainSync(current::finish);
            }
        }
    }

    private static boolean hasScrollView(android.view.View view) {
        if (view instanceof android.widget.ScrollView) return true;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                if (hasScrollView(group.getChildAt(index))) return true;
            }
        }
        return false;
    }

    private void verifyAdditionalWalletUi() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        java.util.Map<String, ?> backup = new java.util.HashMap<>(preferences.getAll());
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        Instrumentation.ActivityMonitor monitor = addMonitor(WalletActivity.class.getName(), null, false);
        WalletActivity activity = null;
        try {
            preferences.edit().clear().apply();
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.lockAll();
            context.startActivity(new android.content.Intent(context, WalletActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            activity = (WalletActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null, "Wallet activity did not open for additional wallet UI test");
            String first = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            String second = Base58.encode(new byte[32]);
            addWalletInUi(activity, first);
            addWalletInUi(activity, second);
            check(WalletBalances.extraAddresses(preferences).size() == 2, "Dialog did not add two wallets");
            java.lang.reflect.Field cardsField = WalletActivity.class.getDeclaredField("extraCards");
            cardsField.setAccessible(true);
            check(((java.util.List<?>) cardsField.get(activity)).size() == 2, "Additional wallet cards were not rendered");

            android.app.AlertDialog[] duplicate = new android.app.AlertDialog[1];
            WalletActivity current = activity;
            runOnMainSync(() -> {
                duplicate[0] = current.showAddWalletDialog();
                android.widget.EditText input = findEditText(duplicate[0].getWindow().getDecorView());
                input.setText(first);
            });
            SystemClock.sleep(200);
            runOnMainSync(() -> duplicate[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick());
            check(duplicate[0].isShowing(), "Duplicate wallet dialog closed instead of showing an error");
            check(WalletBalances.extraAddresses(preferences).size() == 2, "Duplicate wallet was added");
            runOnMainSync(duplicate[0]::dismiss);

            android.app.AlertDialog[] removal = new android.app.AlertDialog[1];
            runOnMainSync(() -> removal[0] = current.removeExtraWallet(first));
            android.widget.TextView message = removal[0].findViewById(android.R.id.message);
            check(removal[0].isShowing() && message != null
                            && message.getText().toString().contains(first),
                    "Wallet removal confirmation did not identify the address");
            runOnMainSync(() -> removal[0].getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick());
            check(WalletBalances.extraAddresses(preferences).size() == 2,
                    "Cancelling wallet removal changed storage");
            boolean[] confirmed = new boolean[1];
            runOnMainSync(() -> {
                removal[0] = current.removeExtraWallet(first);
                confirmed[0] = removal[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            });
            check(confirmed[0], "Wallet removal confirmation button did not respond");
            waitForIdleSync();
            check(WalletBalances.extraAddresses(preferences).size() == 1,
                    "Wallet removal did not update storage: " + WalletBalances.extraAddresses(preferences).size());
            check(((java.util.List<?>) cardsField.get(activity)).size() == 1, "Wallet removal did not update the UI");
        } finally {
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            BiometricLockStore.lockAll();
            if (activity != null) {
                WalletActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
            preferences.edit().clear().apply();
            android.content.SharedPreferences.Editor editor = preferences.edit();
            for (java.util.Map.Entry<String, ?> entry : backup.entrySet()) {
                if (entry.getValue() instanceof String) editor.putString(entry.getKey(), (String) entry.getValue());
            }
            editor.apply();
        }
    }

    private void verifySolanaPayScanIntent() throws Exception {
        String uri = "solana:" + SolanaPay.NEIN_MINT + "?amount=1.25&spl-token=" + SolanaPay.NEIN_MINT
                + "&label=Shop%20%26%20Cafe";
        SolanaPay.Transfer transfer = SolanaPay.parseTransferUri(uri);
        android.content.Intent intent = SolanaPayScanActivity.phantomIntent(transfer);
        check(android.content.Intent.ACTION_VIEW.equals(intent.getAction()),
                "Solana Pay confirmation did not create ACTION_VIEW");
        check(uri.equals(intent.getDataString()), "Phantom intent changed the original URI");
        check("app.phantom".equals(intent.getPackage()), "Phantom intent was not package restricted");
        check(intent.getComponent() == null, "Phantom intent unexpectedly targeted another component");

        Context context = getTargetContext();
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        SolanaPayScanActivity activity = null;
        try {
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.lockAll();
            getUiAutomation().grantRuntimePermission(context.getPackageName(),
                    android.Manifest.permission.CAMERA);
            activity = (SolanaPayScanActivity) startActivitySync(new android.content.Intent(
                    context, SolanaPayScanActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            SolanaPayScanActivity current = activity;
            runOnMainSync(() -> current.handleScannedValue("https://example.com/not-solana-pay"));
            android.widget.TextView scanStatus = field(activity, "scanStatus");
            check(scanStatus.getText().toString().equals(
                            LanguageStore.text(activity, LanguageStore.INVALID_SOLANA_PAY_URI)),
                    "Invalid QR value did not show a scanner error");
            File qrFile = new File(context.getCacheDir(), "solana-pay-gallery-test.png");
            android.graphics.Bitmap qr = SolanaPay.qrBitmap(uri, 512);
            try (java.io.FileOutputStream output = new java.io.FileOutputStream(qrFile)) {
                check(qr.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output),
                        "Could not create gallery QR fixture");
            } finally {
                qr.recycle();
            }
            runOnMainSync(() -> current.onActivityResult(SolanaPayScanActivity.REQUEST_QR_IMAGE,
                    Activity.RESULT_OK, new android.content.Intent().setData(android.net.Uri.fromFile(qrFile))));
            android.widget.ScrollView confirmation = field(activity, "confirmationScroll");
            android.widget.LinearLayout scanner = field(activity, "scanContent");
            for (int attempt = 0; attempt < 150
                    && confirmation.getVisibility() != android.view.View.VISIBLE; attempt++) {
                SystemClock.sleep(100);
                waitForIdleSync();
            }
            check(confirmation.getVisibility() == android.view.View.VISIBLE
                            && scanner.getVisibility() == android.view.View.GONE,
                    "Gallery Solana Pay QR did not replace the camera with confirmation");
            android.widget.LinearLayout content = field(activity, "confirmationContent");
            String visibleText = visibleText(content);
            check(visibleText.contains(SolanaPay.NEIN_MINT)
                            && visibleText.contains("1.25")
                            && visibleText.contains("N€IN")
                            && visibleText.contains(uri),
                    "Confirmation did not show the recipient, asset, amount and original URI");
        } finally {
            if (activity != null) {
                SolanaPayScanActivity current = activity;
                runOnMainSync(current::finish);
            }
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            BiometricLockStore.lockAll();
        }
    }

    private void verifyMarketplaceDirectory() throws Exception {
        Context context = getTargetContext();
        MarketplaceActivity activity = null;
        try {
            activity = (MarketplaceActivity) startActivitySync(new android.content.Intent(
                    context, MarketplaceActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(activity.lockScope() == BiometricLockStore.NONE,
                    "Marketplace directory unexpectedly requires wallet biometrics");
            String text = visibleText(activity.getWindow().getDecorView());
            check(text.contains("Magic Eden") && text.contains("Tensor")
                            && text.contains(LanguageStore.text(activity, LanguageStore.MARKETPLACE_NATIVE)),
                    "Marketplace directory is missing full marketplace choices");
            android.content.Intent magicEden = MarketplaceActivity.websiteIntent(
                    activity, MarketplaceActivity.MAGIC_EDEN_URL);
            android.content.Intent tensor = MarketplaceActivity.websiteIntent(
                    activity, MarketplaceActivity.TENSOR_URL);
            check(magicEden.getComponent().getClassName().equals(WebActivity.class.getName())
                            && MarketplaceActivity.MAGIC_EDEN_URL.equals(
                            magicEden.getStringExtra(WebActivity.EXTRA_URL))
                            && MarketplaceActivity.TENSOR_URL.equals(
                            tensor.getStringExtra(WebActivity.EXTRA_URL)),
                    "Full marketplace websites do not open inside NEIN");
            android.content.Intent catalog = MarketplaceActivity.catalogIntent(activity);
            check(catalog.getComponent().getClassName().equals(MarketplaceCatalogActivity.class.getName()),
                    "Optional native catalog is not separated from the marketplace directory");
        } finally {
            if (activity != null) {
                MarketplaceActivity current = activity;
                runOnMainSync(current::finish);
            }
        }
    }

    private void verifyMarketplace() throws Exception {
        Context context = getTargetContext();
        MarketplaceCatalogActivity activity = null;
        boolean previouslyWatched = CollectionWatchStore.isWatched(context, "degods");
        Instrumentation.ActivityMonitor rotationMonitor = addMonitor(
                MarketplaceCatalogActivity.class.getName(), null, false);
        try {
            if (previouslyWatched) CollectionWatchStore.toggleWatched(context, "degods");
            activity = (MarketplaceCatalogActivity) startActivitySync(new android.content.Intent(
                    context, MarketplaceCatalogActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(activity.lockScope() == BiometricLockStore.NONE,
                    "Marketplace unexpectedly requires wallet biometrics");
            ArrayList<MagicEdenApi.Collection> collections = new ArrayList<>();
            collections.add(new MagicEdenApi.Collection("degods", "DeGods", "Test collection",
                    "https://cdn.neincoin.eu/degods.png", 3872500000L, 450, 0, false));
            collections.add(new MagicEdenApi.Collection("mad_lads", "Mad Lads", "Second collection",
                    "https://cdn.neincoin.eu/mad-lads.png", 2000000000L, 100, 0, false));
            MarketplaceCatalogActivity current = activity;
            runOnMainSync(() -> current.applyPopularForTest(collections));
            android.widget.BaseAdapter popular = field(activity, "collectionAdapter");
            check(popular.getCount() == 2 && visibleText(popular.getView(0, null, null))
                            .contains("DeGods"), "Popular marketplace collections did not render");

            CollectionWatchStore.toggleWatched(context, "DeGods");
            check(CollectionWatchStore.isWatched(context, "degods"),
                    "Watched collection was not persisted with normalized capitalization");
            android.widget.Button watchFilter = field(activity, "watchFilterButton");
            runOnMainSync(watchFilter::performClick);
            check(popular.getCount() == 1 && visibleText(popular.getView(0, null, null)).contains("DeGods"),
                    "Watched-only filter did not hide unwatched collections");
            runOnMainSync(watchFilter::performClick);
            check(popular.getCount() == 2, "Leaving watched-only filter did not restore collections");

            Class<?> entryClass = Class.forName("eu.neincoin.app.MarketplaceCatalogActivity$CollectionEntry");
            java.lang.reflect.Constructor<?> constructor = entryClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object previous = constructor.newInstance();
            Object updated = constructor.newInstance();
            java.lang.reflect.Field floor = entryClass.getDeclaredField("floorLamports");
            floor.setAccessible(true);
            floor.setLong(previous, 2000000000L);
            floor.setLong(updated, 3000000000L);
            java.lang.reflect.Method change = MarketplaceCatalogActivity.class.getDeclaredMethod(
                    "floorChange", entryClass, entryClass);
            change.setAccessible(true);
            check("+50.0 %".equals(change.invoke(null, previous, updated)),
                    "Marketplace floor price change was calculated incorrectly");

            ArrayList<String> attributes = new ArrayList<>();
            attributes.add("Trait: Genesis");
            MagicEdenApi.Token listed = new MagicEdenApi.Token(SolanaNfts.GENESIS_ID,
                    "Listed Genesis", "Listed test NFT", "https://neincoin.eu/genesis/nein_logo_final_1024.png",
                    "", "degods", "DeGods", "seller", false, true, new BigDecimal("3.5"), attributes);
            ArrayList<MagicEdenApi.Token> listings = new ArrayList<>();
            listings.add(listed);
            runOnMainSync(() -> current.applyListingsForTest(listings));
            android.widget.BaseAdapter listingAdapter = field(activity, "listingAdapter");
            check(listingAdapter.getCount() == 1, "Active marketplace listings did not render");
            android.widget.EditText marketplaceSearch = field(activity, "search");
            runOnMainSync(() -> {
                marketplaceSearch.setText("DeGods");
                watchFilter.performClick();
                current.showTokenForTest(listed);
            });
            android.widget.LinearLayout detail = field(activity, "detailContent");
            String listedText = visibleText(detail);
            check(listedText.contains("Listed Genesis") && listedText.contains(SolanaNfts.GENESIS_ID)
                            && listedText.contains("3.5 SOL") && listedText.contains("Trait: Genesis")
                            && listedText.contains(LanguageStore.text(activity, LanguageStore.NFT_ACTIVITY))
                            && listedText.contains(LanguageStore.text(activity, LanguageStore.MARKETPLACE_BUY))
                            && listedText.contains(LanguageStore.text(activity, LanguageStore.NFT_SHARE)),
                    "Listed NFT detail is missing price, history, attributes, purchase or share actions");

            removeMonitor(rotationMonitor);
            rotationMonitor = addMonitor(MarketplaceCatalogActivity.class.getName(), null, false);
            runOnMainSync(current::recreate);
            activity = (MarketplaceCatalogActivity) waitForMonitorWithTimeout(rotationMonitor, 10000);
            check(activity != null, "Marketplace activity was not recreated");
            detail = field(activity, "detailContent");
            android.widget.EditText rotatedMarketplaceSearch = field(activity, "search");
            String rotatedText = visibleText(detail);
            check(rotatedText.contains("Listed Genesis") && rotatedText.contains("3.5 SOL")
                            && rotatedText.contains("Trait: Genesis")
                            && rotatedText.contains(LanguageStore.text(activity, LanguageStore.MARKETPLACE_BUY))
                            && "DeGods".equals(rotatedMarketplaceSearch.getText().toString())
                            && (boolean) field(activity, "watchedOnly"),
                    "Rotation lost NFT detail, price, attributes, search or watched-only filter");

            MagicEdenApi.Token unlisted = new MagicEdenApi.Token(SolanaNfts.GENESIS_ID,
                    "Unlisted Genesis", "", "", "", "", "", "", false, false,
                    BigDecimal.ZERO, new ArrayList<>());
            MarketplaceCatalogActivity rotated = activity;
            runOnMainSync(() -> rotated.showTokenForTest(unlisted));
            String unlistedText = visibleText(detail);
            check(unlistedText.contains(LanguageStore.text(activity, LanguageStore.MARKETPLACE_VIEW))
                            && !unlistedText.contains(LanguageStore.text(activity, LanguageStore.MARKETPLACE_BUY)),
                    "Unlisted NFT incorrectly offered a purchase action");
            check(MagicEdenApi.itemUrl(SolanaNfts.GENESIS_ID).equals(
                            "https://magiceden.io/item-details/" + SolanaNfts.GENESIS_ID),
                    "Magic Eden purchase URL changed");
        } finally {
            if (CollectionWatchStore.isWatched(context, "degods") != previouslyWatched) {
                CollectionWatchStore.toggleWatched(context, "degods");
            }
            removeMonitor(rotationMonitor);
            if (activity != null) {
                MarketplaceCatalogActivity current = activity;
                runOnMainSync(current::finish);
            }
        }
    }

    private void verifyMarketplaceCache() throws Exception {
        Context context = getTargetContext();
        String key = "marketplace-test-" + System.nanoTime();
        try {
            org.json.JSONObject value = new org.json.JSONObject()
                    .put("symbol", "degods")
                    .put("floorPrice", 3872500000L);
            MarketplaceCache.save(context, key, value);
            org.json.JSONObject loaded = MarketplaceCache.load(context, key);
            check(loaded != null && "degods".equals(loaded.optString("symbol"))
                            && loaded.optLong("floorPrice") == 3872500000L,
                    "Marketplace cache did not restore collection statistics offline");
            MarketplaceCache.clear(context, key);
            check(MarketplaceCache.load(context, key) == null,
                    "Marketplace cache clear did not remove the entry");
        } finally {
            MarketplaceCache.clear(context, key);
        }
    }

    private void verifyNftCache() throws Exception {
        Context context = getTargetContext();
        String owner = Base58.encode(new byte[32]);
        NftCache.clear(context, owner);
        try {
            SolanaNfts.NftAsset asset = new SolanaNfts.NftAsset(SolanaNfts.GENESIS_ID,
                    "Offline Genesis", "Cached offline", "https://neincoin.eu/genesis/nein_logo_final_1024.png",
                    "https://neincoin.eu/genesis/launch_video.mp4", "", "MplCoreAsset",
                    false, new ArrayList<>(), owner, "https://neincoin.eu/genesis/genesis.json");
            ArrayList<SolanaNfts.NftAsset> items = new ArrayList<>();
            items.add(asset);
            NftCache.save(context, owner, new SolanaNfts.Page(items, 2, 1, true));
            NftCache.Entry first = NftCache.loadPage(context, owner, 1);
            check(first != null && first.items.size() == 1 && first.hasMore
                            && "Offline Genesis".equals(first.items.get(0).name)
                            && owner.equals(first.items.get(0).owner),
                    "NFT cache did not restore its first page offline");
            NftCache.save(context, owner, new SolanaNfts.Page(new ArrayList<>(), 2, 2, false));
            check(NftCache.loadPage(context, owner, 2) != null,
                    "NFT cache did not retain a later page");

            NftCache.save(context, owner, new SolanaNfts.Page(new ArrayList<>(), 0, 1, false));
            NftCache.Entry sold = NftCache.loadPage(context, owner, 1);
            check(sold != null && sold.items.isEmpty() && NftCache.cachedTotal(context, owner) == 0,
                    "Sold NFT was not removed from the offline cache");
            check(NftCache.loadPage(context, owner, 2) == null,
                    "Refreshing page one left stale later pages in the cache");

            String url = "https://cdn.neincoin.eu/offline-cache-test-" + System.nanoTime() + ".png";
            byte[] image = new byte[]{1, 3, 7, 15, 31, 63};
            NftImageCache.write(context, url, image);
            check(java.util.Arrays.equals(image, NftImageCache.read(context, url)),
                    "NFT image was not restored from the offline disk cache");
        } finally {
            NftCache.clear(context, owner);
        }
    }

    private void verifyNftSafetyAndCacheMaintenance() throws Exception {
        Context context = getTargetContext();
        SolanaNfts.NftAsset suspicious = new SolanaNfts.NftAsset(
                "FLgAsX9emBiZfJM9dnSKewDbUNHiViN48HmPDWrwAnLi", "$JUP", "",
                "", "", "", "V1_NFT", true, new ArrayList<>(), "owner",
                "https://gateway.pinata.cloud/ipfs/test");
        check(NftSafety.isSuspicious(suspicious), "Phishing-style NFT was not flagged");
        SolanaNfts.NftAsset genesis = new SolanaNfts.NftAsset(SolanaNfts.GENESIS_ID,
                "N€IN — Genesis Block", "", "", "", "", "MplCoreAsset", false,
                new ArrayList<>(), "owner", "https://neincoin.eu/genesis/genesis.json");
        check(!NftSafety.isSuspicious(genesis), "Genesis was incorrectly flagged as suspicious");

        NftPreferencesStore.toggleFavorite(context, suspicious.id);
        check(NftPreferencesStore.isFavorite(context, suspicious.id), "Favorite was not persisted");
        NftPreferencesStore.toggleHidden(context, suspicious.id);
        check(NftPreferencesStore.isHidden(context, suspicious.id), "Hidden NFT was not persisted");
        NftPreferencesStore.toggleFavorite(context, suspicious.id);
        NftPreferencesStore.toggleHidden(context, suspicious.id);
        check(!NftPreferencesStore.isFavorite(context, suspicious.id)
                        && !NftPreferencesStore.isHidden(context, suspicious.id),
                "Favorite and hidden toggles did not reset");

        String owner = Base58.encode(new byte[32]);
        NftCache.clear(context, owner);
        try {
            NftCache.save(context, owner, new SolanaNfts.Page(new ArrayList<>(), 0, 1, false));
            check(NftCache.size(context) > 0 && NftCache.lastSavedAt(context) > 0,
                    "NFT cache size and last refresh were not maintained");
            NftCache.clearAll(context);
            check(NftCache.size(context) == 0 && NftCache.lastSavedAt(context) == 0,
                    "NFT cache clearAll left stale metadata");
            String validUrl = "https://cdn.neincoin.eu/valid-" + System.nanoTime() + ".png";
            String staleUrl = "https://cdn.neincoin.eu/stale-" + System.nanoTime() + ".png";
            byte[] data = new byte[]{1, 2, 3};
            NftImageCache.write(context, validUrl, data);
            NftImageCache.write(context, staleUrl, data);
            java.util.HashSet<String> valid = new java.util.HashSet<>();
            valid.add(validUrl);
            NftImageCache.prune(context, valid);
            check(NftImageCache.read(context, validUrl) != null
                            && NftImageCache.read(context, staleUrl) == null,
                    "Image pruning did not remove only stale NFT images");
            NftImageCache.clearAll(context);
            ImageLoader.clearMemoryCache();
            check(NftImageCache.read(context, validUrl) == null
                            && NftImageCache.read(context, staleUrl) == null,
                    "Image cache clearAll failed");

            MarketplaceCache.save(context, "maintenance-test", new org.json.JSONObject().put("ok", true));
            check(MarketplaceCache.size(context) > 0, "Marketplace cache size was not calculated");
            MarketplaceCache.clearAll(context);
            check(MarketplaceCache.size(context) == 0, "Marketplace cache clearAll failed");

            NftPreferencesStore.toggleCollectionFavorite(context, "DeGods");
            check(NftPreferencesStore.isCollectionFavorite(context, "degods"),
                    "Trusted collection preference was not persisted");
            NftPreferencesStore.toggleCollectionFavorite(context, "DeGods");
            check(!NftPreferencesStore.isCollectionFavorite(context, "DeGods"),
                    "Trusted collection preference did not reset");
            java.util.ArrayList<SolanaNfts.NftAsset> spam = new java.util.ArrayList<>();
            spam.add(suspicious);
            NftPreferencesStore.hideSuspicious(context, spam);
            check(NftPreferencesStore.isHidden(context, suspicious.id),
                    "Bulk suspicious hiding did not persist the NFT");
            NftPreferencesStore.showAll(context);
            check(!NftPreferencesStore.isHidden(context, suspicious.id),
                    "Show all did not restore hidden NFTs");

            boolean previousWifi = NetworkRules.isWifiOnly(context);
            NetworkRules.setWifiOnly(context, false);
            check(!NetworkRules.isWifiOnly(context) && NetworkRules.canAutoRefresh(context),
                    "Wi-Fi-only preference disabled auto-refresh incorrectly");
            NetworkRules.setWifiOnly(context, true);
            check(NetworkRules.isWifiOnly(context), "Wi-Fi-only preference was not saved");
            NetworkRules.setWifiOnly(context, previousWifi);
            SettingsActivity settings = (SettingsActivity) startActivitySync(new android.content.Intent(
                    context, SettingsActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            String settingsText = visibleText(settings.getWindow().getDecorView());
            check(settingsText.contains(LanguageStore.text(settings, LanguageStore.CACHE))
                            && settingsText.contains(LanguageStore.text(settings, LanguageStore.CACHE_WIFI_ONLY))
                            && settingsText.contains(LanguageStore.text(settings, LanguageStore.CACHE_CLEAR_NFT)),
                    "Cache settings card is missing controls");
            runOnMainSync(settings::finish);
        } finally {
            NftCache.clear(context, owner);
            NftImageCache.clearAll(context);
            MarketplaceCache.clearAll(context);
        }
    }

    private void verifyNftGallery() throws Exception {
        Context context = getTargetContext();
        NftGalleryActivity activity = null;
        byte[] firstOwnerKey = new byte[32];
        byte[] secondOwnerKey = new byte[32];
        firstOwnerKey[31] = 41;
        secondOwnerKey[31] = 42;
        String genesisOwner = Base58.encode(firstOwnerKey);
        String secondOwner = Base58.encode(secondOwnerKey);
        String suspiciousId = "FLgAsX9emBiZfJM9dnSKewDbUNHiViN48HmPDWrwAnLi";
        Instrumentation.ActivityMonitor rotationMonitor = addMonitor(
                NftGalleryActivity.class.getName(), null, false);
        try {
            ArrayList<String> owners = new ArrayList<>();
            owners.add(genesisOwner);
            owners.add(secondOwner);
            activity = (NftGalleryActivity) startActivitySync(NftGalleryActivity.intent(context, owners)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(activity.lockScope() == BiometricLockStore.NONE,
                    "Public NFT gallery unexpectedly requires wallet biometrics");
            ArrayList<String> attributes = new ArrayList<>();
            attributes.add("Token address: " + SolanaPay.NEIN_MINT);
            SolanaNfts.NftAsset genesis = new SolanaNfts.NftAsset(SolanaNfts.GENESIS_ID,
                    "N€IN — Genesis Block", "Genesis certifikát zrodu N€IN.",
                    "https://neincoin.eu/genesis/nein_logo_final_1024.png",
                    "https://neincoin.eu/genesis/launch_video.mp4", "", "MplCoreAsset",
                    false, attributes, genesisOwner);
            SolanaNfts.NftAsset second = new SolanaNfts.NftAsset(SolanaPay.NEIN_MINT,
                    "Second NFT", "", "", "", "DeGods", "V1_NFT", false, new ArrayList<>(),
                    secondOwner);
            SolanaNfts.NftAsset suspicious = new SolanaNfts.NftAsset(suspiciousId,
                    "$JUP", "", "", "", "Scam", "V1_NFT", true, new ArrayList<>(), secondOwner,
                    "https://gateway.pinata.cloud/ipfs/test");
            ArrayList<SolanaNfts.NftAsset> items = new ArrayList<>();
            items.add(genesis);
            items.add(second);
            NftGalleryActivity current = activity;
            ArrayList<String> galleryOwners = field(activity, "owners");
            check(galleryOwners.size() == 2, "NFT gallery lost the requested source wallets");
            runOnMainSync(() -> current.applyPage(new SolanaNfts.Page(items, 2, 1, false), true));
            android.widget.BaseAdapter adapter = field(activity, "adapter");
            check(adapter.getCount() == 2 && adapter.getItem(0) == genesis,
                    "NFT gallery did not combine both wallets");
            check(visibleText(adapter.getView(1, null, null)).contains(
                            WalletActivity.shortAddress(secondOwner)),
                    "Combined NFT gallery does not identify the source wallet");
            android.widget.Spinner filter = field(activity, "filterSpinner");
            android.widget.EditText search = field(activity, "searchInput");
            if (NftPreferencesStore.isFavorite(context, second.id)) {
                NftPreferencesStore.toggleFavorite(context, second.id);
            }
            runOnMainSync(() -> {
                NftPreferencesStore.toggleFavorite(current, second.id);
                filter.setSelection(1);
            });
            waitForIdleSync();
            check(adapter.getCount() == 1 && adapter.getItem(0) == second,
                    "Favorite filter did not show only the favorite NFT");
            runOnMainSync(() -> {
                NftPreferencesStore.toggleHidden(current, second.id);
                filter.setSelection(0);
            });
            SystemClock.sleep(250);
            waitForIdleSync();
            check(adapter.getCount() == 1 && adapter.getItem(0) == genesis,
                    "Hidden NFT remained visible in the normal gallery");
            runOnMainSync(() -> filter.setSelection(5));
            SystemClock.sleep(250);
            waitForIdleSync();
            check(adapter.getCount() == 1 && adapter.getItem(0) == second,
                    "Hidden filter did not show the hidden NFT");
            runOnMainSync(() -> {
                filter.setSelection(0);
                NftPreferencesStore.toggleHidden(current, second.id);
                search.setText("Second");
            });
            waitForIdleSync();
            check(adapter.getCount() == 1 && adapter.getItem(0) == second,
                    "Gallery text search did not find the expected NFT");
            runOnMainSync(() -> search.setText(""));
            waitForIdleSync();
            check(adapter.getCount() == 2, "Unhiding did not restore the NFT to the gallery");

            ArrayList<SolanaNfts.NftAsset> withSuspicious = new ArrayList<>(items);
            withSuspicious.add(suspicious);
            runOnMainSync(() -> {
                current.applyPage(new SolanaNfts.Page(withSuspicious, 3, 1, false), true);
                filter.setSelection(6);
            });
            waitForIdleSync();
            check(adapter.getCount() == 2 && !visibleText(adapter.getView(0, null, null)).contains("$JUP")
                            && !visibleText(adapter.getView(1, null, null)).contains("$JUP"),
                    "Non-suspicious filter did not remove the phishing-style NFT");
            runOnMainSync(() -> {
                NftPreferencesStore.toggleCollectionFavorite(current, "DeGods");
                filter.setSelection(7);
            });
            waitForIdleSync();
            check(adapter.getCount() == 1 && adapter.getItem(0) == second,
                    "Trusted-collection filter did not show only the selected collection");
            runOnMainSync(() -> {
                NftPreferencesStore.toggleCollectionFavorite(current, "degods");
                filter.setSelection(0);
                current.applyPage(new SolanaNfts.Page(items, 2, 1, false), true);
            });
            waitForIdleSync();

            runOnMainSync(() -> {
                try {
                    java.lang.reflect.Method show = NftGalleryActivity.class.getDeclaredMethod(
                            "showDetail", SolanaNfts.NftAsset.class);
                    show.setAccessible(true);
                    show.invoke(current, genesis);
                    ArrayList<MagicEdenApi.Activity> history = new ArrayList<>();
                    history.add(new MagicEdenApi.Activity("buyNow", 1700000002L, "magiceden",
                            "sale-signature", "buyer-address", "seller-address", "seller-address",
                            "buyer-address", new BigDecimal("2.5")));
                    java.lang.reflect.Method render = NftGalleryActivity.class.getDeclaredMethod(
                            "renderActivity", String.class, ArrayList.class, boolean.class);
                    render.setAccessible(true);
                    render.invoke(current, genesis.id, history, false);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            android.widget.ScrollView detail = field(activity, "detailScroll");
            android.widget.LinearLayout detailContent = field(activity, "detailContent");
            check(detail.getVisibility() == android.view.View.VISIBLE,
                    "NFT detail did not open from the gallery");
            String text = visibleText(detailContent);
            check(text.contains("N€IN — Genesis Block")
                            && text.contains(SolanaNfts.GENESIS_ID)
                            && text.contains(genesisOwner)
                            && text.contains(SolanaPay.NEIN_MINT)
                            && text.contains("buyNow") && text.contains("2.5 SOL")
                            && text.contains("sale-signature")
                            && text.contains(LanguageStore.text(activity, LanguageStore.NFT_ACTIVITY))
                            && text.contains(LanguageStore.text(activity, LanguageStore.NFT_PLAY_VIDEO))
                            && text.contains(LanguageStore.text(activity, LanguageStore.NFT_SHARE))
                            && text.contains(LanguageStore.text(activity, LanguageStore.NFT_COPY_WALLET)),
                    "NFT detail is missing metadata, history, video, share or copy actions");

            ArrayList<SolanaNfts.NftAsset> firstCache = new ArrayList<>();
            firstCache.add(genesis);
            ArrayList<SolanaNfts.NftAsset> secondCache = new ArrayList<>();
            secondCache.add(second);
            NftCache.save(context, genesisOwner, new SolanaNfts.Page(firstCache, 1, 1, false));
            NftCache.save(context, secondOwner, new SolanaNfts.Page(secondCache, 1, 1, false));
            removeMonitor(rotationMonitor);
            rotationMonitor = addMonitor(NftGalleryActivity.class.getName(), null, false);
            runOnMainSync(() -> {
                search.setText("Genesis");
                filter.setSelection(0);
                current.recreate();
            });
            activity = (NftGalleryActivity) waitForMonitorWithTimeout(rotationMonitor, 10000);
            check(activity != null, "NFT gallery activity was not recreated");
            NftGalleryActivity rotated = activity;
            android.widget.BaseAdapter rotatedAdapter = field(activity, "adapter");
            android.widget.Spinner rotatedFilter = field(activity, "filterSpinner");
            android.widget.EditText rotatedSearch = field(activity, "searchInput");
            android.widget.ScrollView rotatedDetail = field(activity, "detailScroll");
            android.widget.LinearLayout rotatedDetailContent = field(activity, "detailContent");
            check(rotatedDetail.getVisibility() == android.view.View.VISIBLE
                            && "Genesis".equals(rotatedSearch.getText().toString())
                            && rotatedFilter.getSelectedItemPosition() == 0 && rotatedAdapter.getCount() == 1
                            && visibleText(rotatedDetailContent).contains("N€IN — Genesis Block"),
                    "Rotation lost NFT detail, search, filter or cached gallery items");

            runOnMainSync(rotated::onBackPressed);
            android.widget.LinearLayout gallery = field(activity, "galleryContent");
            check(gallery.getVisibility() == android.view.View.VISIBLE,
                    "Back did not return from NFT detail to the grid");
            runOnMainSync(() -> {
                rotatedSearch.setText("");
                rotated.applyPage(new SolanaNfts.Page(new ArrayList<>(), 0, 1, false), true);
            });
            android.widget.TextView status = field(activity, "status");
            check(status.getText().toString().equals(
                            LanguageStore.text(activity, LanguageStore.NFT_EMPTY)),
                    "NFT gallery did not show its empty state");
        } finally {
            removeMonitor(rotationMonitor);
            NftCache.clear(context, genesisOwner);
            NftCache.clear(context, secondOwner);
            if (NftPreferencesStore.isFavorite(context, SolanaPay.NEIN_MINT)) {
                NftPreferencesStore.toggleFavorite(context, SolanaPay.NEIN_MINT);
            }
            if (NftPreferencesStore.isHidden(context, SolanaPay.NEIN_MINT)) {
                NftPreferencesStore.toggleHidden(context, SolanaPay.NEIN_MINT);
            }
            if (NftPreferencesStore.isHidden(context, suspiciousId)) {
                NftPreferencesStore.toggleHidden(context, suspiciousId);
            }
            if (NftPreferencesStore.isCollectionFavorite(context, "DeGods")) {
                NftPreferencesStore.toggleCollectionFavorite(context, "DeGods");
            }
            if (activity != null) {
                NftGalleryActivity current = activity;
                runOnMainSync(current::finish);
            }
        }
    }

    private static String visibleText(android.view.View view) {
        StringBuilder text = new StringBuilder();
        if (view instanceof android.widget.TextView) {
            text.append(((android.widget.TextView) view).getText()).append('\n');
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                text.append(visibleText(group.getChildAt(index)));
            }
        }
        return text.toString();
    }

    private void verifyWalletRenaming() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        java.util.Map<String, ?> backup = new java.util.HashMap<>(preferences.getAll());
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        Instrumentation.ActivityMonitor monitor = addMonitor(WalletActivity.class.getName(), null, false);
        WalletActivity activity = null;
        ReceivePaymentActivity receive = null;
        String phantom = SolanaPay.NEIN_MINT;
        String pump = Base58.encode(new byte[32]);
        byte[] extraKey = new byte[32];
        extraKey[31] = 2;
        String extra = Base58.encode(extraKey);
        try {
            preferences.edit().clear().apply();
            preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, phantom)
                    .putString(WalletBalances.PUMP_ADDRESS, pump).apply();
            WalletBalances.saveExtraAddresses(preferences,
                    new java.util.ArrayList<>(java.util.Collections.singletonList(extra)));
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.lockAll();
            context.startActivity(new android.content.Intent(context, WalletActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            activity = (WalletActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null, "Wallet activity did not open for rename test");
            android.widget.Button phantomRename = field(activity, "phantomRenameButton");
            android.widget.Button pumpRename = field(activity, "pumpRenameButton");
            check(phantomRename.getVisibility() == android.view.View.VISIBLE
                            && pumpRename.getVisibility() == android.view.View.VISIBLE
                            && visibleText(activity.getWindow().getDecorView()).contains(
                                    LanguageStore.text(activity, LanguageStore.RENAME_WALLET)),
                    "Rename wallet action is not available on wallet cards");

            WalletActivity current = activity;
            android.app.AlertDialog[] dialog = new android.app.AlertDialog[1];
            runOnMainSync(() -> {
                dialog[0] = current.showRenameWalletDialog(phantom, "Phantom", "phantom");
                findEditText(dialog[0].getWindow().getDecorView()).setText("  Fee a NFT  ");
            });
            SystemClock.sleep(200);
            runOnMainSync(() -> dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick());
            java.util.HashMap<String, android.widget.TextView> titles = field(activity, "cardTitles");
            check("Fee a NFT".equals(WalletBalances.name(preferences, phantom, "Phantom"))
                            && "Fee a NFT".equals(titles.get("phantom").getText().toString())
                            && phantom.equals(preferences.getString(WalletBalances.PHANTOM_ADDRESS, "")),
                    "Phantom rename did not trim and persist the custom title");

            runOnMainSync(() -> {
                dialog[0] = current.showRenameWalletDialog(pump, "Pump.fun", "pump");
                findEditText(dialog[0].getWindow().getDecorView()).setText("   ");
            });
            SystemClock.sleep(200);
            runOnMainSync(() -> dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick());
            check(dialog[0].isShowing()
                            && "Pump.fun".equals(WalletBalances.name(preferences, pump, "Pump.fun")),
                    "Blank wallet name was accepted");
            runOnMainSync(() -> {
                findEditText(dialog[0].getWindow().getDecorView()).setText("Obchodná");
                dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            });
            check("Obchodná".equals(titles.get("pump").getText().toString()),
                    "Pump wallet title did not update after rename");

            runOnMainSync(() -> {
                dialog[0] = current.showRenameWalletDialog(extra, "Ďalšia peňaženka 1", "extra:" + extra);
                findEditText(dialog[0].getWindow().getDecorView()).setText("Záložná");
            });
            SystemClock.sleep(200);
            runOnMainSync(() -> dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick());
            check("Záložná".equals(titles.get("extra:" + extra).getText().toString())
                            && WalletBalances.displayName(preferences, extra,
                                    WalletActivity.shortAddress(extra)).startsWith("Záložná · "),
                    "Additional wallet title or display label did not update");

            removeMonitor(monitor);
            monitor = addMonitor(WalletActivity.class.getName(), null, false);
            runOnMainSync(current::recreate);
            activity = (WalletActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null && activity != current, "Wallet activity was not recreated after rename");
            titles = field(activity, "cardTitles");
            check("Fee a NFT".equals(titles.get("phantom").getText().toString())
                            && "Obchodná".equals(titles.get("pump").getText().toString())
                            && "Záložná".equals(titles.get("extra:" + extra).getText().toString()),
                    "Custom wallet names were not restored after rotation");

            receive = (ReceivePaymentActivity) startActivitySync(ReceivePaymentActivity.intent(context, phantom)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            android.widget.Spinner addressInput = field(receive, "addressInput");
            android.widget.TextView paymentUri = field(receive, "uriView");
            check(addressInput.getSelectedItem().toString().contains("Fee a NFT")
                            && addressInput.getSelectedItem().toString().contains(
                                    WalletActivity.shortAddress(phantom))
                            && paymentUri.getText().toString().startsWith("solana:" + phantom),
                    "Payment selector or QR URI confused the custom name with the Solana address");
            WalletActivity renamed = activity;
            ReceivePaymentActivity openReceive = receive;
            runOnMainSync(openReceive::finish);
            receive = null;

            runOnMainSync(() -> {
                dialog[0] = renamed.removeExtraWallet(extra);
                dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            });
            waitForIdleSync();
            check(WalletBalances.extraAddresses(preferences).isEmpty()
                            && "fallback".equals(WalletBalances.name(preferences, extra, "fallback")),
                    "Removing an additional wallet left its custom name behind");
            runOnMainSync(() -> {
                dialog[0] = renamed.removePumpAddress();
                dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            });
            waitForIdleSync();
            check(preferences.getString(WalletBalances.PUMP_ADDRESS, "").isEmpty()
                            && "fallback".equals(WalletBalances.name(preferences, pump, "fallback")),
                    "Removing the Pump wallet left its custom name behind");
        } finally {
            if (receive != null) {
                ReceivePaymentActivity current = receive;
                runOnMainSync(current::finish);
            }
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            BiometricLockStore.lockAll();
            if (activity != null) {
                WalletActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
            preferences.edit().clear().apply();
            android.content.SharedPreferences.Editor editor = preferences.edit();
            for (java.util.Map.Entry<String, ?> entry : backup.entrySet()) {
                if (entry.getValue() instanceof String) {
                    editor.putString(entry.getKey(), (String) entry.getValue());
                }
            }
            editor.apply();
        }
    }

    private void verifyWalletModernization() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        java.util.Map<String, ?> backup = new java.util.HashMap<>(preferences.getAll());
        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        Instrumentation.ActivityMonitor monitor = addMonitor(WalletActivity.class.getName(), null, false);
        WalletActivity activity = null;
        String first = SolanaPay.NEIN_MINT;
        String second = Base58.encode(new byte[32]);
        byte[] thirdKey = new byte[32];
        thirdKey[31] = 2;
        String third = Base58.encode(thirdKey);
        byte[] fourthKey = new byte[32];
        fourthKey[31] = 3;
        String fourth = Base58.encode(fourthKey);
        try {
            preferences.edit().clear().apply();
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.lockAll();
            WalletBalances.saveExtraAddresses(preferences,
                    new java.util.ArrayList<>(java.util.Arrays.asList(first, second)));
            context.startActivity(new android.content.Intent(context, WalletActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            activity = (WalletActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null, "Wallet activity did not open for modernization test");
            check(!activity.isCardCollapsed("phantom"), "Phantom was not expanded by default");
            check(activity.isCardCollapsed("pump"), "Pump was not collapsed by default");
            check(activity.isCardCollapsed("extra:" + first)
                            && activity.isCardCollapsed("extra:" + second),
                    "Additional wallets were not collapsed by default");
            WalletActivity initial = activity;
            runOnMainSync(() -> {
                initial.toggleCard("phantom");
                initial.toggleCard("pump");
                initial.toggleCard("extra:" + first);
            });
            removeMonitor(monitor);
            monitor = addMonitor(WalletActivity.class.getName(), null, false);
            runOnMainSync(initial::recreate);
            waitForIdleSync();
            activity = (WalletActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null && activity != initial, "Wallet activity was not recreated");
            check(activity.isCardCollapsed("phantom"), "Phantom collapse was lost after recreation");
            check(!activity.isCardCollapsed("pump"), "Pump expansion was lost after recreation");
            check(!activity.isCardCollapsed("extra:" + first)
                            && activity.isCardCollapsed("extra:" + second),
                    "Additional wallet collapse was tied to an index instead of its address");
            check(WalletActivity.shortAddress(first).equals(
                            first.substring(0, 7) + "…" + first.substring(first.length() - 7)),
                    "Wallet header did not shorten the address");

            preferences.edit().putString(WalletBalances.PUMP_ADDRESS, third)
                    .putString("balance-nein-" + third, "7.5").apply();
            WalletActivity current = activity;
            runOnMainSync(() -> invoke(current, "renderPump"));
            android.widget.EditText input = field(activity, "pumpInput");
            android.widget.TextView readOnly = field(activity, "pumpAddressView");
            android.widget.Button save = field(activity, "pumpSaveButton");
            android.widget.Button refresh = field(activity, "pumpRefreshButton");
            check(readOnly.getVisibility() == android.view.View.VISIBLE
                            && input.getVisibility() == android.view.View.GONE,
                    "Saved Pump address was editable without Edit");
            runOnMainSync(() -> {
                invoke(current, "beginPumpEdit");
                input.setText("invalid-address");
                invoke(current, "savePumpAddress");
            });
            check(third.equals(preferences.getString(WalletBalances.PUMP_ADDRESS, ""))
                            && "7.5".equals(preferences.getString("balance-nein-" + third, "")),
                    "Invalid Pump save changed the stored address or cache");
            runOnMainSync(() -> {
                input.setText(fourth);
                invoke(current, "cancelPumpEdit");
            });
            check(third.equals(input.getText().toString())
                            && third.equals(preferences.getString(WalletBalances.PUMP_ADDRESS, "")),
                    "Pump Cancel did not restore the original address without saving");
            runOnMainSync(() -> {
                invoke(current, "beginPumpEdit");
                input.setText(first);
                invoke(current, "savePumpAddress");
            });
            check(third.equals(preferences.getString(WalletBalances.PUMP_ADDRESS, ""))
                            && "7.5".equals(preferences.getString("balance-nein-" + third, "")),
                    "Duplicate Pump save changed the stored address or cache");
            runOnMainSync(() -> {
                input.setText(fourth);
                invoke(current, "savePumpAddress");
            });
            check(fourth.equals(preferences.getString(WalletBalances.PUMP_ADDRESS, "")),
                    "Valid Pump address was not saved");
            check(preferences.getString("balance-nein-" + third, null) == null
                            && preferences.getString("balance-nein-" + fourth, null) == null,
                    "Pump save did not invalidate only the relevant cached balances");
            check(save.getVisibility() == android.view.View.GONE
                            && refresh.getVisibility() == android.view.View.VISIBLE
                            && !((boolean) field(current, "pumpBusy")),
                    "Pump Save triggered Refresh instead of keeping it as a separate action");

            preferences.edit().putString("balance-nein-" + fourth, "9").apply();
            android.app.AlertDialog[] removal = new android.app.AlertDialog[1];
            runOnMainSync(() -> removal[0] = current.removePumpAddress());
            android.widget.TextView message = removal[0].findViewById(android.R.id.message);
            check(removal[0].isShowing() && message != null
                            && message.getText().toString().contains(fourth),
                    "Pump removal confirmation did not identify the address");
            runOnMainSync(() -> removal[0].getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick());
            check(fourth.equals(preferences.getString(WalletBalances.PUMP_ADDRESS, ""))
                            && "9".equals(preferences.getString("balance-nein-" + fourth, "")),
                    "Cancelling Pump removal changed storage or cache");
            runOnMainSync(() -> {
                removal[0] = current.removePumpAddress();
                removal[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            });
            waitForIdleSync();
            check(preferences.getString(WalletBalances.PUMP_ADDRESS, "").isEmpty()
                            && preferences.getString("balance-nein-" + fourth, null) == null,
                    "Confirmed Pump removal did not clear only local storage and cache");
        } finally {
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousLock);
            BiometricLockStore.lockAll();
            if (activity != null) {
                WalletActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
            preferences.edit().clear().apply();
            android.content.SharedPreferences.Editor editor = preferences.edit();
            for (java.util.Map.Entry<String, ?> entry : backup.entrySet()) {
                if (entry.getValue() instanceof String) {
                    editor.putString(entry.getKey(), (String) entry.getValue());
                }
            }
            editor.apply();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws ReflectiveOperationException {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private static void invoke(WalletActivity activity, String name) {
        try {
            java.lang.reflect.Method method = WalletActivity.class.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(activity);
        } catch (ReflectiveOperationException error) {
            throw new RuntimeException(error);
        }
    }

    private void addWalletInUi(WalletActivity activity, String address) {
        android.app.AlertDialog[] dialog = new android.app.AlertDialog[1];
        runOnMainSync(() -> {
            dialog[0] = activity.showAddWalletDialog();
            android.widget.EditText input = findEditText(dialog[0].getWindow().getDecorView());
            input.setText(address);
        });
        SystemClock.sleep(200);
        runOnMainSync(() -> dialog[0].getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick());
    }

    private static android.widget.EditText findEditText(android.view.View view) {
        if (view instanceof android.widget.EditText) return (android.widget.EditText) view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                android.widget.EditText result = findEditText(group.getChildAt(index));
                if (result != null) return result;
            }
        }
        return null;
    }

    private void verifyComicLoadingAndImageRetry() throws Exception {
        verifyComicLazyLoading();
        Context context = getTargetContext();
        android.widget.ImageView[] holder = new android.widget.ImageView[1];
        runOnMainSync(() -> {
            holder[0] = new android.widget.ImageView(context);
            ImageLoader.load(holder[0], "https://neincoin.eu/__missing-image__.webp");
        });
        for (int attempt = 0; attempt < 100; attempt++) {
            if (holder[0].getDrawable() != null && holder[0].getTooltipText() != null) break;
            SystemClock.sleep(100);
        }
        check(holder[0].getDrawable() != null, "Failed image did not show an error state");
        check(holder[0].getTooltipText() != null, "Failed image did not offer retry");
        runOnMainSync(() -> holder[0].performClick());
        check(holder[0].getDrawable() == null, "Retry did not start a new image request");
    }

    private void verifyComicLazyLoading() throws Exception {
        Context context = getTargetContext();
        ComicReadingStore.clear(context);
        Instrumentation.ActivityMonitor monitor = addMonitor(ComicActivity.class.getName(), null, false);
        ComicActivity activity = null;
        try {
            context.startActivity(new android.content.Intent(context, ComicActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(ComicActivity.EXTRA_GROUP, 0)
                    .putExtra(ComicActivity.EXTRA_EPISODE, 0));
            activity = (ComicActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null, "Comic activity did not open for lazy loading test");
            SystemClock.sleep(300);
            waitForIdleSync();
            java.lang.reflect.Field panelsField = ComicActivity.class.getDeclaredField("panelViews");
            panelsField.setAccessible(true);
            java.util.List<?> panels = (java.util.List<?>) panelsField.get(activity);
            java.lang.reflect.Field requestedField = panels.get(0).getClass().getDeclaredField("requested");
            requestedField.setAccessible(true);
            int requested = 0;
            for (Object panel : panels) {
                if (requestedField.getBoolean(panel)) requested++;
            }
            check(requested > 0, "Visible comic panels were not requested");
            check(requested < panels.size(), "Comic requested every panel before scrolling");
            java.lang.reflect.Field scrollField = ComicActivity.class.getDeclaredField("scroll");
            scrollField.setAccessible(true);
            android.widget.ScrollView scroll = (android.widget.ScrollView) scrollField.get(activity);
            ComicActivity current = activity;
            for (int step = 0; step < 30; step++) {
                runOnMainSync(() -> scroll.scrollBy(0, Math.max(1, scroll.getHeight() / 3)));
                SystemClock.sleep(100);
                waitForIdleSync();
            }
            runOnMainSync(() -> {
                try {
                    scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                    java.lang.reflect.Method load = ComicActivity.class.getDeclaredMethod("loadVisiblePanels");
                    load.setAccessible(true);
                    load.invoke(current);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            waitForIdleSync();
            java.lang.reflect.Field viewField = panels.get(0).getClass().getDeclaredField("view");
            viewField.setAccessible(true);
            StringBuilder missing = new StringBuilder();
            int panelIndex = 0;
            for (Object panel : panels) {
                if (!requestedField.getBoolean(panel)) {
                    android.widget.ImageView view = (android.widget.ImageView) viewField.get(panel);
                    missing.append(" [").append(panelIndex).append(": top=").append(view.getTop())
                            .append(", bottom=").append(view.getBottom()).append(']');
                }
                panelIndex++;
            }
            check(missing.length() == 0, "Scrolling did not request panels" + missing
                    + "; scrollY=" + scroll.getScrollY() + ", childHeight=" + scroll.getChildAt(0).getHeight());
        } finally {
            if (activity != null) {
                ComicActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
        }
    }

    private void verifyLanguageDefaults() throws Exception {
        Context context = getTargetContext();
        android.content.SharedPreferences preferences = context.getSharedPreferences(
                "nein-language", Context.MODE_PRIVATE);
        android.content.SharedPreferences billingPreferences = context.getSharedPreferences(
                "nein-billing", Context.MODE_PRIVATE);
        java.util.Map<String, ?> backup = new java.util.HashMap<>(preferences.getAll());
        java.util.Map<String, ?> billingBackup = new java.util.HashMap<>(billingPreferences.getAll());
        try {
            check("sk".equals(languageForCountry(context, "en", "SK")),
                    "Slovakia did not select Slovak on first launch");
            check("de".equals(languageForCountry(context, "en", "DE")),
                    "Germany did not select German on first launch");
            check("ru".equals(languageForCountry(context, "en", "RU")),
                    "Russia did not select Russian on first launch");
            check("en".equals(languageForCountry(context, "sk", "US")),
                    "United States did not select English on first launch");
            check("en".equals(languageForCountry(context, "de", "FR")),
                    "Rest of world did not select English on first launch");
            LanguageStore.set(context, "sk");
            Context germany = contextWithLocale(context, "en", "DE");
            check("sk".equals(LanguageStore.get(germany)),
                    "Manual Slovak selection changed after travelling to Germany");
            String labels = visibleText(AppUi.languageSelector(context, () -> {}));
            check(labels.contains("Slovenčina") && labels.contains("English")
                            && labels.contains("Deutsch") && labels.contains("Русский"),
                    "Language settings do not show full native language names");

            billingPreferences.edit().putString("language", "ru").apply();
            LanguageStore.set(context, "en");
            check("en".equals(eu.neincoin.app.billing.ui.BillingText.language(context)),
                    "Legacy billing language overrode the application language");
            check("Invoices".equals(eu.neincoin.app.billing.ui.BillingText.t(context, "billing_title"))
                            && "Receipts & expenses".equals(eu.neincoin.app.billing.ui.BillingText.t(
                                    context, "ex_title"))
                            && "Documents".equals(eu.neincoin.app.billing.ui.BillingText.t(
                                    context, "doc_title")),
                    "Invoices, expenses and documents do not follow English app language");
            LanguageStore.set(context, "de");
            check("de".equals(LanguageStore.get(context)),
                    "The single app language setting did not persist German");
            check("Rechnungen".equals(eu.neincoin.app.billing.ui.BillingText.t(context, "billing_title"))
                            && "Belege & Ausgaben".equals(eu.neincoin.app.billing.ui.BillingText.t(
                                    context, "ex_title"))
                            && "Dokumente".equals(eu.neincoin.app.billing.ui.BillingText.t(
                                    context, "doc_title")),
                    "Invoices, expenses and documents do not follow German app language");

            Activity billingSettings = startActivitySync(new android.content.Intent(context,
                    eu.neincoin.app.billing.settings.BillingSettingsActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            try {
                waitForIdleSync();
                String settingsText = visibleText(billingSettings.getWindow().getDecorView());
                check(settingsText.contains(eu.neincoin.app.billing.ui.BillingText.t(
                                context, "display_currency")), "Billing settings did not open");
                check(settingsText.contains(eu.neincoin.app.billing.ui.BillingText.t(
                                context, "supplier_country")), "Supplier country is missing from billing settings");
                check(!settingsText.contains(eu.neincoin.app.billing.ui.BillingText.t(
                                        context, "billing_language"))
                                && !settingsText.contains(eu.neincoin.app.billing.ui.BillingText.t(
                                        context, "follow_app_language")),
                        "Billing settings still contain a second language selector");
            } finally {
                runOnMainSync(billingSettings::finish);
            }
        } finally {
            preferences.edit().clear().apply();
            android.content.SharedPreferences.Editor editor = preferences.edit();
            for (java.util.Map.Entry<String, ?> entry : backup.entrySet()) {
                if (entry.getValue() instanceof String) {
                    editor.putString(entry.getKey(), (String) entry.getValue());
                }
            }
            editor.apply();
            billingPreferences.edit().clear().apply();
            android.content.SharedPreferences.Editor billingEditor = billingPreferences.edit();
            for (java.util.Map.Entry<String, ?> entry : billingBackup.entrySet()) {
                if (entry.getValue() instanceof String) {
                    billingEditor.putString(entry.getKey(), (String) entry.getValue());
                }
            }
            billingEditor.apply();
        }
    }

    private static String languageForCountry(Context context, String language, String country) {
        context.getSharedPreferences("nein-language", Context.MODE_PRIVATE).edit().clear().apply();
        return LanguageStore.get(contextWithLocale(context, language, country));
    }

    private static Context contextWithLocale(Context context, String language, String country) {
        android.content.res.Configuration configuration = new android.content.res.Configuration(
                context.getResources().getConfiguration());
        configuration.setLocales(new android.os.LocaleList(new java.util.Locale(language, country)));
        return context.createConfigurationContext(configuration);
    }

    private void verifyAppLinks() throws Exception {
        java.util.List<ComicCatalog.Group> groups = java.util.Arrays.asList(
                ComicCatalog.GROUPS.get(1), ComicCatalog.GROUPS.get(0),
                ComicCatalog.GROUPS.get(2), ComicCatalog.GROUPS.get(3));
        checkComicTarget("/comic/", groups, 1, 0);
        checkComicTarget("/comics/episode-02/", groups, 1, 1);
        checkComicTarget("/comics/possible-future/episode-03/", groups, 0, 2);
        checkComicTarget("/comics/present/episode-01/", groups, 2, 0);
        checkComicTarget("/comics/bonus/episode-01/", groups, 3, 0);
        check(ComicLinkResolver.resolve("/comics/possible-future/", groups) == null,
                "Series page was incorrectly resolved as an episode");
        check(ComicLinkResolver.resolve("/comics/episode-99/", groups) == null,
                "Unknown episode path was incorrectly resolved");
        check(BaseActivity.class.isAssignableFrom(AppLinkActivity.class),
                "App links do not respect the activity lock lifecycle");

        Context context = getTargetContext();
        android.content.Intent comic = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/comics/present/episode-01/"), groups);
        check(comic != null && comic.getComponent() != null
                        && ComicActivity.class.getName().equals(comic.getComponent().getClassName())
                        && "/comics/present/episode-01/".equals(comic.getStringExtra(ComicActivity.EXTRA_PATH)),
                "Comic app link did not preserve its stable episode path");
        android.content.Intent series = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/comics/possible-future/"), groups);
        check(series != null && series.getIntExtra(MainActivity.EXTRA_SECTION, -1) == MainActivity.SECTION_COMICS,
                "Series app link did not open the comic catalog");
        android.content.Intent unknown = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/comics/episode-99/"), groups);
        check(unknown != null && unknown.getIntExtra(MainActivity.EXTRA_SECTION, -1) == MainActivity.SECTION_COMICS,
                "Unknown comic path did not fall back to the catalog");
        String id = "0123456789abcdef01234567";
        android.content.Intent news = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/news/#" + id), groups);
        check(news != null && news.getIntExtra(MainActivity.EXTRA_SECTION, -1) == MainActivity.SECTION_NEWS
                        && id.equals(news.getStringExtra(MainActivity.EXTRA_NEWS_ID)),
                "News app link lost its section or post ID");
        android.content.Intent invalidNews = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/news/#not-a-post"), groups);
        check(invalidNews != null && !invalidNews.hasExtra(MainActivity.EXTRA_NEWS_ID),
                "Invalid news fragment was accepted as a post ID");
        android.content.Intent nft = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/nft/?id=" + SolanaNfts.GENESIS_ID), groups);
        check(nft != null && nft.getComponent() != null
                        && NftGalleryActivity.class.getName().equals(nft.getComponent().getClassName())
                        && SolanaNfts.GENESIS_ID.equals(nft.getStringExtra(NftGalleryActivity.EXTRA_ASSET_ID))
                        && NftActions.shareUrl(SolanaNfts.GENESIS_ID).equals(
                                "https://neincoin.eu/nft/?id=" + SolanaNfts.GENESIS_ID),
                "NFT share link did not preserve the asset ID or target gallery");
        android.content.Intent invalidNft = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/nft/"), groups);
        check(invalidNft != null && invalidNft.getStringExtra(NftGalleryActivity.EXTRA_ASSET_ID) == null,
                "NFT route without an asset ID was not handled safely");
        check(AppLinkActivity.route(context,
                        android.net.Uri.parse("http://neincoin.eu/news/#" + id), groups) == null
                        && AppLinkActivity.route(context,
                        android.net.Uri.parse("https://example.com/news/#" + id), groups) == null,
                "App link routing accepted an untrusted URI");

        org.json.JSONObject item = new org.json.JSONObject()
                .put("id", id)
                .put("publishedAt", "2026-01-02T03:04:05Z")
                .put("translations", new org.json.JSONObject().put("en", new org.json.JSONObject()
                        .put("title", "Linked post").put("text", "Post text")));
        java.lang.reflect.Method parsePost = NewsData.class.getDeclaredMethod("parsePost", org.json.JSONObject.class);
        parsePost.setAccessible(true);
        NewsData.Post post = (NewsData.Post) parsePost.invoke(null, item);
        check(id.equals(post.id), "NewsData did not preserve the 24-hex feed ID");
        item.put("type", "video");
        post = (NewsData.Post) parsePost.invoke(null, item);
        check(post.videoUrl.endsWith("video.html?id=" + id), "Native news video URL was not generated");
        check(post.thumbnailUrl.endsWith("media/nein-3d-en-poster.webp?v=2"), "Native news video thumbnail was not generated");

        boolean previousLock = BiometricLockStore.isEnabled(context, BiometricLockStore.APP);
        Instrumentation.ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
        MainActivity activity = null;
        try {
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            BiometricLockStore.lockAll();
            context.startActivity(new android.content.Intent(context, AppLinkActivity.class)
                    .setAction(android.content.Intent.ACTION_VIEW)
                    .setData(android.net.Uri.parse("https://neincoin.eu/news/#" + id))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            activity = (MainActivity) waitForMonitorWithTimeout(monitor, 10000);
            check(activity != null, "AppLinkActivity did not open the news section");
            boolean delivered = false;
            for (int attempt = 0; attempt < 100 && !delivered; attempt++) {
                delivered = id.equals(activity.getIntent().getStringExtra(MainActivity.EXTRA_NEWS_ID));
                if (!delivered) SystemClock.sleep(100);
            }
            check(delivered, "AppLinkActivity lost the news ID while launching");
            java.lang.reflect.Field section = MainActivity.class.getDeclaredField("section");
            section.setAccessible(true);
            check(section.getInt(activity) == MainActivity.SECTION_NEWS,
                    "AppLinkActivity opened the wrong main section");
        } finally {
            if (activity != null) {
                MainActivity current = activity;
                runOnMainSync(current::finish);
            }
            removeMonitor(monitor);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, previousLock);
            BiometricLockStore.lockAll();
        }

        Instrumentation.ActivityMonitor nftMonitor = addMonitor(NftGalleryActivity.class.getName(), null, false);
        NftGalleryActivity nftActivity = null;
        try {
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            context.startActivity(new android.content.Intent(context, AppLinkActivity.class)
                    .setAction(android.content.Intent.ACTION_VIEW)
                    .setData(android.net.Uri.parse(NftActions.shareUrl(SolanaNfts.GENESIS_ID)))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            nftActivity = (NftGalleryActivity) waitForMonitorWithTimeout(nftMonitor, 10000);
            check(nftActivity != null && SolanaNfts.GENESIS_ID.equals(
                            nftActivity.getIntent().getStringExtra(NftGalleryActivity.EXTRA_ASSET_ID)),
                    "Clicking the shared NFT URL did not open the requested asset in the app");
        } finally {
            if (nftActivity != null) {
                NftGalleryActivity current = nftActivity;
                runOnMainSync(current::finish);
            }
            removeMonitor(nftMonitor);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, previousLock);
            BiometricLockStore.lockAll();
        }
    }

    private static void checkComicTarget(String path, java.util.List<ComicCatalog.Group> groups,
                                         int group, int episode) {
        ComicLinkResolver.Target target = ComicLinkResolver.resolve(path, groups);
        check(target != null && target.group == group && target.episode == episode,
                "Comic path resolved to the wrong catalog entry: " + path);
    }

    private static String readText(File file) throws Exception {
        try (java.io.FileInputStream input = new java.io.FileInputStream(file);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return new String(output.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    @SuppressWarnings("unchecked")
    private static void restoreRawPreferences(android.content.SharedPreferences preferences,
                                              java.util.Map<String, ?> backup) {
        android.content.SharedPreferences.Editor editor = preferences.edit().clear();
        for (java.util.Map.Entry<String, ?> entry : backup.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(entry.getKey(), (String) value);
            else if (value instanceof java.util.Set) {
                editor.putStringSet(entry.getKey(), (java.util.Set<String>) value);
            } else if (value instanceof Integer) editor.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) editor.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) editor.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(entry.getKey(), (Boolean) value);
        }
        check(editor.commit(), "Cannot restore wallet preferences after migration test");
    }

    private static void writeDocument(File file, int[] widths) throws Exception {
        try (com.tom_roush.pdfbox.pdmodel.PDDocument document =
                     new com.tom_roush.pdfbox.pdmodel.PDDocument()) {
            for (int width : widths) {
                com.tom_roush.pdfbox.pdmodel.PDPage page = new com.tom_roush.pdfbox.pdmodel.PDPage(
                        new com.tom_roush.pdfbox.pdmodel.common.PDRectangle(width, 600));
                document.addPage(page);
                try (com.tom_roush.pdfbox.pdmodel.PDPageContentStream stream =
                             new com.tom_roush.pdfbox.pdmodel.PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 12);
                    stream.newLineAtOffset(20, 560);
                    stream.showText("Readable text 123");
                    stream.endText();
                }
            }
            document.save(file);
        }
    }

    private static java.math.BigDecimal awaitWalletTotal(
            android.content.SharedPreferences preferences, java.math.BigDecimal expected) {
        java.math.BigDecimal total = null;
        for (int attempt = 0; attempt < 100; attempt++) {
            total = WalletBalances.totalNein(preferences);
            if (expected.equals(total)) return total;
            SystemClock.sleep(100);
        }
        return total;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private long downTime;

    private void touch(PdfContinuousView view, int action, long eventTime, float[] points) {
        if (action == MotionEvent.ACTION_DOWN) downTime = eventTime;
        int count = points.length / 2;
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coordinates = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = i;
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coordinates[i] = new MotionEvent.PointerCoords();
            coordinates[i].x = points[i * 2];
            coordinates[i].y = points[i * 2 + 1];
            coordinates[i].pressure = 1;
            coordinates[i].size = 1;
        }
        MotionEvent event = MotionEvent.obtain(downTime, eventTime, action, count, properties,
                coordinates, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        view.onTouchEvent(event);
        event.recycle();
    }
}
