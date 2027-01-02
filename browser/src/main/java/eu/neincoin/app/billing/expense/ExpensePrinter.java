package eu.neincoin.app.billing.expense;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.print.PrintManager;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class ExpensePrinter {
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;

    private ExpensePrinter() {}

    static File generate(Context context, List<Expense> expenses) throws IOException {
        File output = File.createTempFile("expense-print-", ".pdf", context.getCacheDir());
        PdfDocument document = new PdfDocument();
        int pageNumber = 0;
        try {
            List<Expense> photos = new ArrayList<>();
            List<Expense> pdfs = new ArrayList<>();
            for (Expense expense : expenses) {
                if (ExpenseImport.isPdf(expense.imagePath)) pdfs.add(expense);
                else photos.add(expense);
            }
            for (int from = 0; from < photos.size(); from += 3) {
                int to = Math.min(photos.size(), from + 3);
                List<Bitmap> bitmaps = new ArrayList<>();
                boolean any = false;
                for (int i = from; i < to; i++) {
                    Bitmap bitmap = ExpenseBitmaps.image(context, photos.get(i).imagePath, 1800);
                    bitmaps.add(bitmap);
                    any |= bitmap != null;
                }
                if (any) {
                    PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(
                            PAGE_WIDTH, PAGE_HEIGHT, ++pageNumber).create());
                    drawGridPage(context, page.getCanvas(),
                            String.format(ExpenseEditor.t(context, "pdf_receipts_range"), from + 1, to, photos.size()),
                            photos.subList(from, to), bitmaps);
                    document.finishPage(page);
                }
                recycle(bitmaps);
            }

            List<Expense> wide = new ArrayList<>();
            List<Expense> narrow = new ArrayList<>();
            for (Expense expense : pdfs) {
                if (ExpenseBitmaps.narrowPdf(context, expense.imagePath)) narrow.add(expense);
                else wide.add(expense);
            }
            for (int i = 0; i < wide.size(); i++) {
                Expense expense = wide.get(i);
                ExpenseBitmaps.RenderedPdf rendered = ExpenseBitmaps.firstPdfPage(context, expense.imagePath);
                PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(
                        PAGE_WIDTH, PAGE_HEIGHT, ++pageNumber).create());
                Canvas canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);
                drawText(canvas, String.format(ExpenseEditor.t(context, "pdf_documents_range"), i + 1, wide.size()),
                        18, 27, 14, true, PAGE_WIDTH - 36);
                drawText(canvas, caption(expense), 18, 48, 10, false, PAGE_WIDTH - 36);
                if (rendered == null) {
                    drawText(canvas, String.format(ExpenseEditor.t(context, "cannot_render"), expense.title),
                            36, 120, 12, false, PAGE_WIDTH - 72);
                } else {
                    drawContain(canvas, rendered.bitmap, new RectF(18, 60, PAGE_WIDTH - 18, PAGE_HEIGHT - 20));
                    rendered.bitmap.recycle();
                }
                document.finishPage(page);
            }
            for (int from = 0; from < narrow.size(); from += 2) {
                int to = Math.min(narrow.size(), from + 2);
                List<Expense> chunk = narrow.subList(from, to);
                List<Bitmap> bitmaps = new ArrayList<>();
                for (Expense expense : chunk) {
                    ExpenseBitmaps.RenderedPdf rendered = ExpenseBitmaps.firstPdfPage(context, expense.imagePath);
                    bitmaps.add(rendered == null ? null : rendered.bitmap);
                }
                PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(
                        PAGE_WIDTH, PAGE_HEIGHT, ++pageNumber).create());
                drawGridPage(context, page.getCanvas(),
                        String.format(ExpenseEditor.t(context, "pdf_receipts_range"), from + 1, to, narrow.size()),
                        chunk, bitmaps);
                document.finishPage(page);
                recycle(bitmaps);
            }
            if (pageNumber == 0) throw new IOException("No printable files");
            try (FileOutputStream stream = new FileOutputStream(output)) {
                document.writeTo(stream);
            }
            return output;
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            output.delete();
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof OutOfMemoryError) throw new IOException("Not enough memory", error);
            throw error;
        } finally {
            document.close();
        }
    }

    static void print(Activity activity, File file) throws IOException {
        ExpensePrintAdapter adapter = new ExpensePrintAdapter(activity, file);
        try {
            PrintManager manager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
            if (manager == null) throw new IOException("Print service unavailable");
            manager.print("expenses-" + System.currentTimeMillis(), adapter, null);
        } catch (RuntimeException | IOException error) {
            adapter.onFinish();
            throw error;
        }
    }

    private static void drawGridPage(Context context, Canvas canvas, String heading,
                                     List<Expense> expenses, List<Bitmap> bitmaps) {
        canvas.drawColor(Color.WHITE);
        drawText(canvas, heading, 18, 28, 14, true, PAGE_WIDTH - 36);
        float columnWidth = (PAGE_WIDTH - 36f) / expenses.size();
        for (int i = 0; i < expenses.size(); i++) {
            float left = 18 + i * columnWidth;
            Bitmap bitmap = bitmaps.get(i);
            if (bitmap != null) drawContain(canvas, bitmap,
                    new RectF(left + 5, 48, left + columnWidth - 5, PAGE_HEIGHT - 62));
            else drawText(canvas, String.format(ExpenseEditor.t(context, "cannot_render"), expenses.get(i).title),
                    left + 5, 100, 10, false, columnWidth - 10);
            drawText(canvas, caption(expenses.get(i)), left + 5, PAGE_HEIGHT - 35, 9, false, columnWidth - 10);
        }
    }

    private static String caption(Expense expense) {
        String value = expense.title + " • " + expense.date;
        if (expense.amount != null) value += " • " + ExpenseMath.money(expense.amount, expense.currency);
        return value;
    }

    private static void drawContain(Canvas canvas, Bitmap bitmap, RectF target) {
        float scale = Math.min(target.width() / bitmap.getWidth(), target.height() / bitmap.getHeight());
        float width = bitmap.getWidth() * scale;
        float height = bitmap.getHeight() * scale;
        RectF destination = new RectF(target.centerX() - width / 2, target.centerY() - height / 2,
                target.centerX() + width / 2, target.centerY() + height / 2);
        canvas.drawBitmap(bitmap, null, destination, new Paint(Paint.FILTER_BITMAP_FLAG));
    }

    private static void drawText(Canvas canvas, String value, float x, float baseline,
                                 float size, boolean bold, float maximumWidth) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(size);
        if (bold) paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        CharSequence text = TextUtils.ellipsize(value, paint, maximumWidth, TextUtils.TruncateAt.END);
        canvas.drawText(text.toString(), x, baseline, paint);
    }

    private static void recycle(List<Bitmap> bitmaps) {
        for (Bitmap bitmap : bitmaps) if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
    }
}
