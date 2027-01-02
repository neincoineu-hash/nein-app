package eu.neincoin.app.billing.expense;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.PdfActivity;
import eu.neincoin.app.ZoomImageView;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.ui.BillingActivity;

import static eu.neincoin.app.billing.expense.ExpenseEditor.t;

public final class ExpenseDetailActivity extends BillingActivity {
    public static final String EXTRA_ID = "expense-id";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ExpenseStore store;
    private Expense expense;
    private boolean destroyed;
    private boolean printing;
    private int generation;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ExpenseStore(this);
        expense = store.find(getIntent().getLongExtra(EXTRA_ID, 0));
        if (expense == null) {
            finish();
            return;
        }
        setScreen(expense.title);
        addTopActions();
    }

    private void addTopActions() {
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_edit, t(this, "edit"), this::edit);
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_print, t(this, "print"), this::print);
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_delete, t(this, "delete"), this::delete);
    }

    @Override protected void onResume() {
        super.onResume();
        if (expense == null) return;
        Expense current = store.find(expense.id);
        if (current == null) {
            finish();
            return;
        }
        expense = current;
        render();
    }

    private void render() {
        generation++;
        int requestedGeneration = generation;
        content.removeAllViews();
        content.addView(muted(expense.date));
        content.addView(text(expense.amount == null ? t(this, "amount_manual") :
                String.format(t(this, "gross"), ExpenseMath.money(expense.amount, expense.currency)), 17));
        if (expense.excluded != 0) content.addView(text(String.format(t(this, "excluded_short"),
                ExpenseMath.money(expense.excluded, expense.currency)), 16));
        TextView net = text(String.format(t(this, "net"), ExpenseMath.money(expense.net(), expense.currency)), 20);
        net.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        content.addView(net);

        if (ExpenseImport.isPdf(expense.imagePath)) {
            ImageView preview = new ImageView(this);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setContentDescription(t(this, "open_pdf"));
            preview.setOnClickListener(view -> openPdf());
            content.addView(preview, new LinearLayout.LayoutParams(-1,
                    getResources().getDisplayMetrics().heightPixels * 55 / 100));
            content.addView(button(t(this, "open_pdf"), view -> openPdf()));
            executor.execute(() -> {
                ExpenseBitmaps.RenderedPdf rendered = ExpenseBitmaps.firstPdfPage(this, expense.imagePath);
                if (rendered == null) return;
                runOnUiThread(() -> {
                    if (destroyed || requestedGeneration != generation) {
                        rendered.bitmap.recycle();
                        return;
                    }
                    preview.setImageBitmap(rendered.bitmap);
                });
            });
        } else {
            ZoomImageView image = new ZoomImageView(this, null);
            image.setContentDescription(expense.title);
            content.addView(image, new LinearLayout.LayoutParams(-1,
                    getResources().getDisplayMetrics().heightPixels * 65 / 100));
            executor.execute(() -> {
                Bitmap bitmap = ExpenseBitmaps.image(this, expense.imagePath, 2200);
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

    private void edit() {
        ExpenseEditor.show(this, expense, false, new ExpenseEditor.Callback() {
            @Override public void saved(Expense saved) {
                expense = saved;
                setScreen(expense.title);
                addTopActions();
                render();
            }

            @Override public void discarded() {}
        });
    }

    private void openPdf() {
        try {
            File file = BillingFiles.resolve(this, expense.imagePath);
            Uri uri = eu.neincoin.app.billing.io.BillingShare.uriForFile(this, file);
            startActivity(new Intent(this, PdfActivity.class)
                    .putExtra(PdfActivity.EXTRA_URI, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (IOException | RuntimeException error) {
            Toast.makeText(this, t(this, "cannot_open"), Toast.LENGTH_LONG).show();
        }
    }

    private void print() {
        if (printing) return;
        printing = true;
        Expense requested = expense;
        executor.execute(() -> {
            File file = null;
            try {
                file = ExpensePrinter.generate(this, Collections.singletonList(requested));
                File result = file;
                runOnUiThread(() -> {
                    printing = false;
                    if (destroyed) {
                        result.delete();
                        return;
                    }
                    try {
                        ExpensePrinter.print(this, result);
                    } catch (IOException | RuntimeException error) {
                        Toast.makeText(this, t(this, "print_failed"), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (IOException | RuntimeException error) {
                if (file != null) file.delete();
                runOnUiThread(() -> {
                    printing = false;
                    if (!destroyed) Toast.makeText(this, t(this, "print_failed"), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void delete() {
        confirm(t(this, "delete_title"), String.format(t(this, "delete_message"), expense.title), () -> {
            store.delete(expense.id);
            BillingFiles.delete(this, expense.imagePath);
            finish();
        });
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        super.onDestroy();
    }
}
