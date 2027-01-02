package eu.neincoin.app.billing.expense;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.ui.BillingActivity;

import static eu.neincoin.app.billing.expense.ExpenseEditor.t;

public final class ExpensesActivity extends BillingActivity {
    private static final int CAMERA = 4101;
    private static final int GALLERY = 4102;
    private static final int IMPORT = 4103;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ExpenseStore store;
    private LinearLayout list;
    private TextView total;
    private Button yearButton;
    private Spinner categorySpinner;
    private Integer year = LocalDate.now().getYear();
    private int categoryPosition;
    private Uri pendingCamera;
    private boolean destroyed;
    private boolean printing;
    private final List<PendingImport> pendingImports = new ArrayList<>();
    private PendingImport activeImport;
    private int importAdded;
    private int importDetected;
    private int importFailed;
    private int importSkipped;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            year = savedInstanceState.containsKey("year") ? savedInstanceState.getInt("year") : null;
            categoryPosition = savedInstanceState.getInt("categoryPosition", 0);
            String camera = savedInstanceState.getString("camera");
            if (camera != null) pendingCamera = Uri.parse(camera);
        }
        store = new ExpenseStore(this);
        setScreen(t(this, "title"));
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_add, t(this, "add_receipt"), this::chooseSource);
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_print, t(this, "print_filtered"), this::printFiltered);

        LinearLayout years = row();
        yearButton = new Button(this);
        yearButton.setOnClickListener(view -> {
            year = year == null ? LocalDate.now().getYear() : null;
            reload();
        });
        years.addView(yearButton, new LinearLayout.LayoutParams(0, -2, 1));
        Button previous = new Button(this);
        previous.setText("‹");
        previous.setContentDescription(t(this, "previous_year"));
        previous.setOnClickListener(view -> {
            year = (year == null ? LocalDate.now().getYear() : year) - 1;
            reload();
        });
        years.addView(previous);
        Button next = new Button(this);
        next.setText("›");
        next.setContentDescription(t(this, "next_year"));
        next.setOnClickListener(view -> {
            year = (year == null ? LocalDate.now().getYear() : year) + 1;
            reload();
        });
        years.addView(next);
        content.addView(years);

        String[] categoryLabels = new String[ExpenseEditor.CATEGORIES.length + 1];
        categoryLabels[0] = t(this, "all_categories");
        for (int index = 0; index < ExpenseEditor.CATEGORIES.length; index++) {
            categoryLabels[index + 1] = ExpenseEditor.category(this, ExpenseEditor.CATEGORIES[index]);
        }
        categorySpinner = new Spinner(this);
        android.widget.ArrayAdapter<String> categoryAdapter = new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, categoryLabels);
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(categoryAdapter);
        categorySpinner.setContentDescription(t(this, "category"));
        categorySpinner.setMinimumHeight(AppUi.dp(this, 48));
        categorySpinner.setSelection(categoryPosition);
        categorySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                categoryPosition = position;
                reload();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        LinearLayout categories = row();
        categories.addView(categorySpinner, new LinearLayout.LayoutParams(-1, -2));
        content.addView(categories);

        total = heading("");
        content.addView(total);
        list = AppUi.vertical(this);
        content.addView(list);
    }

    @Override protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        if (store == null || list == null) return;
        yearButton.setText(year == null ? t(this, "all_years") : String.valueOf(year));
        String category = filteredCategory(categoryPosition);
        List<Expense> expenses = store.list(category, year);
        list.removeAllViews();
        if (expenses.isEmpty()) {
            TextView empty = muted(t(this, "empty"));
            empty.setPadding(0, AppUi.dp(this, 32), 0, AppUi.dp(this, 32));
            empty.setGravity(android.view.Gravity.CENTER);
            list.addView(empty);
        } else {
            for (Expense expense : expenses) list.addView(expenseView(expense));
        }
        String selectedYear = year == null ? t(this, "all_years") : String.valueOf(year);
        StringBuilder totals = new StringBuilder();
        for (java.util.Map.Entry<String, Double> entry : store.netTotals(category, year).entrySet()) {
            if (totals.length() > 0) totals.append(" • ");
            totals.append(ExpenseMath.money(entry.getValue(), entry.getKey()));
        }
        if (totals.length() == 0) totals.append(ExpenseMath.money(0));
        total.setText(String.format(t(this, "total"), selectedYear, totals.toString()));
    }

    static String filteredCategory(int position) {
        if (position <= 0 || position > ExpenseEditor.CATEGORIES.length) return null;
        return ExpenseEditor.CATEGORIES[position - 1];
    }

    private View expenseView(Expense expense) {
        LinearLayout card = row();
        card.setPadding(0, AppUi.dp(this, 8), 0, AppUi.dp(this, 8));
        LinearLayout row = AppUi.horizontal(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int size = AppUi.dp(this, 68);
        if (ExpenseImport.isPdf(expense.imagePath)) {
            TextView pdf = text("PDF", 18);
            pdf.setGravity(android.view.Gravity.CENTER);
            pdf.setTextColor(0xffb3261e);
            row.addView(pdf, new LinearLayout.LayoutParams(size, size));
        } else {
            Bitmap bitmap = ExpenseBitmaps.image(this, expense.imagePath, 160);
            if (bitmap != null) image.setImageBitmap(bitmap);
            else image.setContentDescription(t(this, "receipt"));
            row.addView(image, new LinearLayout.LayoutParams(size, size));
        }
        LinearLayout labels = AppUi.vertical(this);
        labels.setPadding(AppUi.dp(this, 12), 0, AppUi.dp(this, 8), 0);
        TextView title = text(expense.title, 16);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        labels.addView(title);
        labels.addView(muted(expense.date));
        if (expense.amount != null) labels.addView(muted(String.format(t(this, "gross"),
                ExpenseMath.money(expense.amount, expense.currency))));
        if (expense.excluded != 0) labels.addView(muted(String.format(t(this, "excluded_short"),
                ExpenseMath.money(expense.excluded, expense.currency))));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView net = text(ExpenseMath.money(expense.net(), expense.currency), 16);
        net.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        row.addView(net);
        card.addView(row);
        card.setOnClickListener(view -> startActivity(new Intent(this, ExpenseDetailActivity.class)
                .putExtra(ExpenseDetailActivity.EXTRA_ID, expense.id)));
        return card;
    }

    private void chooseSource() {
        String[] actions = {t(this, "camera"), t(this, "gallery"), t(this, "import_files")};
        new AlertDialog.Builder(this).setTitle(t(this, "add_receipt"))
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) openCamera();
                    else if (which == 1) openGallery();
                    else openImports();
                }).show();
    }

    private void openCamera() {
        pendingCamera = ExpenseImport.cameraUri(this);
        if (pendingCamera == null) {
            Toast.makeText(this, t(this, "camera_unavailable"), Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, pendingCamera)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(intent, CAMERA);
        } catch (ActivityNotFoundException | SecurityException error) {
            ExpenseImport.delete(this, pendingCamera);
            pendingCamera = null;
            Toast.makeText(this, t(this, "camera_unavailable"), Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png"});
        try {
            startActivityForResult(intent, GALLERY);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, t(this, "cannot_open"), Toast.LENGTH_LONG).show();
        }
    }

    private void openImports() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, ExpenseImport.MIME_TYPES)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, IMPORT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CAMERA) {
            Uri uri = pendingCamera;
            pendingCamera = null;
            if (resultCode != RESULT_OK || uri == null) {
                ExpenseImport.delete(this, uri);
                return;
            }
            importSingle(uri, true);
        } else if (requestCode == GALLERY) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) importSingle(data.getData(), true);
        } else if (requestCode == IMPORT && resultCode == RESULT_OK) {
            importMultiple(ExpenseImport.uris(data));
        }
    }

    private void importSingle(Uri uri, boolean emptyTitle) {
        executor.execute(() -> {
            String stored = null;
            try {
                if (!ExpenseImport.supported(this, uri)) throw new IOException("Unsupported file");
                stored = ExpenseImport.copy(this, uri);
                ExpenseSuggestion suggestion = analyze(stored);
                String title = suggestion.supplier;
                if (title.isEmpty() && !emptyTitle) title = ExpenseImport.baseName(this, uri);
                Expense expense = importedExpense(suggestion, title, suggestion.date, stored);
                String result = stored;
                runOnUiThread(() -> {
                    if (destroyed) {
                        BillingFiles.delete(this, result);
                        return;
                    }
                    ExpenseEditor.showImported(this, expense, suggestion, new ExpenseEditor.Callback() {
                        @Override public void saved(Expense saved) { reload(); }
                        @Override public void discarded() { BillingFiles.delete(ExpensesActivity.this, result); }
                    });
                });
            } catch (IOException | RuntimeException error) {
                if (stored != null) BillingFiles.delete(this, stored);
                runOnUiThread(() -> {
                    if (!destroyed) Toast.makeText(this, t(this, "import_failed"), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void importMultiple(List<Uri> uris) {
        if (uris.isEmpty() || activeImport != null || !pendingImports.isEmpty()) return;
        importAdded = 0;
        importDetected = 0;
        importFailed = 0;
        importSkipped = 0;
        executor.execute(() -> {
            for (Uri uri : uris) {
                String stored = null;
                try {
                    if (!ExpenseImport.supported(this, uri)) throw new IOException("Unsupported file");
                    stored = ExpenseImport.copy(this, uri);
                    ExpenseSuggestion suggestion = analyze(stored);
                    String title = suggestion.supplier.isEmpty()
                            ? ExpenseImport.baseName(this, uri) : suggestion.supplier;
                    Expense expense = importedExpense(suggestion, title, suggestion.date, stored);
                    pendingImports.add(new PendingImport(stored, suggestion, expense));
                } catch (IOException | RuntimeException error) {
                    if (stored != null) BillingFiles.delete(this, stored);
                    importFailed++;
                }
            }
            runOnUiThread(this::reviewNextImport);
        });
    }

    private void reviewNextImport() {
        if (destroyed) {
            cleanupPendingImports();
            return;
        }
        if (activeImport != null) return;
        if (pendingImports.isEmpty()) {
            showImportSummary();
            return;
        }
        activeImport = pendingImports.remove(0);
        PendingImport current = activeImport;
        ExpenseEditor.showImported(this, current.expense, current.suggestion,
                new ExpenseEditor.Callback() {
                    @Override public void saved(Expense saved) {
                        current.saved = true;
                        importAdded++;
                        if (saved.amount != null) importDetected++;
                        activeImport = null;
                        reviewNextImport();
                    }

                    @Override public void discarded() {
                        BillingFiles.delete(ExpensesActivity.this, current.stored);
                        activeImport = null;
                        importSkipped++;
                        reviewNextImport();
                    }
                });
    }

    private void showImportSummary() {
        if (destroyed) {
            cleanupPendingImports();
            return;
        }
        reload();
        String message = String.format(t(this, "added"), importAdded, importDetected);
        if (importSkipped > 0) message += " " + String.format(t(this, "skipped"), importSkipped);
        if (importFailed > 0) message += " " + String.format(t(this, "imports_failed"), importFailed);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void cleanupPendingImports() {
        if (activeImport != null && !activeImport.saved) {
            BillingFiles.delete(this, activeImport.stored);
        }
        activeImport = null;
        for (PendingImport pending : pendingImports) BillingFiles.delete(this, pending.stored);
        pendingImports.clear();
    }

    private static final class PendingImport {
        final String stored;
        final ExpenseSuggestion suggestion;
        final Expense expense;
        boolean saved;

        PendingImport(String stored, ExpenseSuggestion suggestion, Expense expense) {
            this.stored = stored;
            this.suggestion = suggestion;
            this.expense = expense;
        }
    }

    static Expense importedExpense(ExpenseSuggestion suggestion, String title, String date, String imagePath) {
        return new Expense(title, date, suggestion.amount, suggestion.currency, 0, suggestion.category, imagePath);
    }

    private ExpenseSuggestion analyze(String stored) {
        try {
            return ExpenseParser.parse(ExpenseTextReader.read(this, stored));
        } catch (Exception | OutOfMemoryError error) {
            return new ExpenseSuggestion();
        }
    }

    private void printFiltered() {
        if (printing) return;
        List<Expense> expenses = store.list(filteredCategory(categoryPosition), year);
        if (expenses.isEmpty()) {
            Toast.makeText(this, t(this, "no_items"), Toast.LENGTH_SHORT).show();
            return;
        }
        printing = true;
        executor.execute(() -> {
            File file = null;
            try {
                file = ExpensePrinter.generate(this, new ArrayList<>(expenses));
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

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (year != null) outState.putInt("year", year);
        outState.putInt("categoryPosition", categoryPosition);
        if (pendingCamera != null) outState.putString("camera", pendingCamera.toString());
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (isFinishing() && pendingCamera != null) ExpenseImport.delete(this, pendingCamera);
        cleanupPendingImports();
        executor.shutdownNow();
        super.onDestroy();
    }
}
