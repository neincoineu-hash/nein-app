package eu.neincoin.app.billing.document;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.ui.BillingActivity;
import eu.neincoin.app.billing.ui.BillingText;

public final class DocumentsActivity extends BillingActivity {
    private static final int CAMERA = 4201;
    private static final int IMPORT = 4202;
    private static final String STATE_QUERY = "document-query";
    private static final String STATE_DATE_FROM = "document-date-from";
    private static final String STATE_DATE_TO = "document-date-to";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DocumentStore store;
    private LinearLayout list;
    private EditText searchInput;
    private EditText dateFromInput;
    private EditText dateToInput;
    private String query = "";
    private String dateFrom = "";
    private String dateTo = "";
    private Uri pendingCamera;
    private boolean destroyed;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            if (savedInstanceState.getString("camera") != null) {
                pendingCamera = Uri.parse(savedInstanceState.getString("camera"));
            }
            query = savedInstanceState.getString(STATE_QUERY, "");
            dateFrom = savedInstanceState.getString(STATE_DATE_FROM, "");
            dateTo = savedInstanceState.getString(STATE_DATE_TO, "");
        }
        store = new DocumentStore(this);
        setScreen(t("title"));
        addTopAction(eu.neincoin.app.R.drawable.invoice_ic_add, t("add_document"), this::chooseSource);
        createFilters();
        list = AppUi.vertical(this);
        content.addView(list);
    }

    @Override protected void onResume() {
        super.onResume();
        reload();
    }

    private void createFilters() {
        searchInput = field(common("doc_search"));
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setText(query);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable value) {
                String changed = value.toString();
                if (query.equals(changed)) return;
                query = changed;
                reload();
            }
        });
        content.addView(searchInput);

        LinearLayout dates = row();
        dateFromInput = dateField(common("doc_date_from"), dateFrom);
        dateToInput = dateField(common("doc_date_to"), dateTo);
        dates.addView(dateFromInput, new LinearLayout.LayoutParams(0, -2, 1));
        dates.addView(dateToInput, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(dates);
        LinearLayout actions = row();
        Button apply = button(common("filter_apply"), view -> applyDateFilters());
        Button clear = button(common("filter_clear"), view -> clearFilters());
        actions.addView(apply, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        actions.addView(clear, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        content.addView(actions);
    }

    private EditText dateField(String hint, String value) {
        EditText input = field(hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_DATETIME);
        input.setText(value);
        return input;
    }

    private void applyDateFilters() {
        LocalDate from;
        LocalDate to;
        try {
            from = readDate(dateFromInput);
        } catch (RuntimeException error) {
            dateFromInput.setError(t("invalid_date"));
            return;
        }
        try {
            to = readDate(dateToInput);
        } catch (RuntimeException error) {
            dateToInput.setError(t("invalid_date"));
            return;
        }
        if (from != null && to != null && from.isAfter(to)) {
            dateToInput.setError(common("filter_date_order"));
            return;
        }
        dateFrom = from == null ? "" : from.toString();
        dateTo = to == null ? "" : to.toString();
        dateFromInput.setText(dateFrom);
        dateToInput.setText(dateTo);
        reload();
    }

    private LocalDate readDate(EditText input) {
        input.setError(null);
        String value = input.getText().toString().trim();
        return value.isEmpty() ? null : LocalDate.parse(value);
    }

    private void clearFilters() {
        query = "";
        dateFrom = "";
        dateTo = "";
        searchInput.setText("");
        dateFromInput.setText("");
        dateToInput.setText("");
        dateFromInput.setError(null);
        dateToInput.setError(null);
        reload();
    }

    private void reload() {
        if (store == null || list == null) return;
        list.removeAllViews();
        java.util.List<DocumentItem> documents = DocumentFilter.filter(store.list(), query,
                parseBound(dateFrom), parseBound(dateTo));
        if (documents.isEmpty()) {
            TextView empty = muted(hasFilters() ? common("filter_empty") : t("empty"));
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(0, AppUi.dp(this, 40), 0, AppUi.dp(this, 40));
            list.addView(empty);
            return;
        }
        for (DocumentItem item : documents) list.addView(documentView(item));
    }

    private boolean hasFilters() {
        return !query.trim().isEmpty() || !dateFrom.isEmpty() || !dateTo.isEmpty();
    }

    private LocalDate parseBound(String value) {
        try {
            return value.isEmpty() ? null : LocalDate.parse(value);
        } catch (RuntimeException error) {
            return null;
        }
    }

    private String common(String key) {
        return BillingText.t(this, key);
    }

    private View documentView(DocumentItem item) {
        LinearLayout row = row();
        row.setPadding(0, AppUi.dp(this, 8), 0, AppUi.dp(this, 8));
        android.widget.ImageView type = new android.widget.ImageView(this);
        type.setImageResource(DocumentImport.isPdf(item.imagePath)
                ? eu.neincoin.app.R.drawable.invoice_ic_pdf : eu.neincoin.app.R.drawable.ic_comic);
        row.addView(type, new LinearLayout.LayoutParams(AppUi.dp(this, 40), AppUi.dp(this, 40)));
        LinearLayout labels = AppUi.vertical(this);
        labels.setPadding(AppUi.dp(this, 12), 0, AppUi.dp(this, 12), 0);
        TextView title = text(item.title, 16);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        labels.addView(title);
        labels.addView(muted(String.format(t("added"), item.date)));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageButton delete = AppUi.iconButton(this, eu.neincoin.app.R.drawable.invoice_ic_delete,
                t("delete"));
        delete.setOnClickListener(view -> confirmDelete(item));
        row.addView(delete);
        row.setOnClickListener(view -> startActivity(new Intent(this, DocumentDetailActivity.class)
                .putExtra(DocumentDetailActivity.EXTRA_ID, item.id)));
        return row;
    }

    private void chooseSource() {
        new AlertDialog.Builder(this).setTitle(t("add_document"))
                .setItems(new String[]{t("camera"), t("import_file")}, (dialog, which) -> {
                    if (which == 0) openCamera();
                    else openImport();
                }).show();
    }

    private void openCamera() {
        pendingCamera = DocumentImport.cameraUri(this);
        if (pendingCamera == null) {
            Toast.makeText(this, t("camera_unavailable"), Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, pendingCamera)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(intent, CAMERA);
        } catch (ActivityNotFoundException | SecurityException error) {
            DocumentImport.delete(this, pendingCamera);
            pendingCamera = null;
            Toast.makeText(this, t("camera_unavailable"), Toast.LENGTH_LONG).show();
        }
    }

    private void openImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, DocumentImport.MIME_TYPES);
        startActivityForResult(intent, IMPORT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CAMERA) {
            Uri uri = pendingCamera;
            pendingCamera = null;
            if (resultCode != RESULT_OK || uri == null) {
                DocumentImport.delete(this, uri);
                return;
            }
            importFile(uri);
        } else if (requestCode == IMPORT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importFile(data.getData());
        }
    }

    private void importFile(Uri uri) {
        executor.execute(() -> {
            String stored = null;
            try {
                if (!DocumentImport.supported(this, uri)) throw new IOException("Unsupported file");
                stored = DocumentImport.copy(this, uri);
                DocumentItem item = new DocumentItem();
                item.title = DocumentImport.baseName(this, uri);
                item.date = DocumentImport.today();
                item.imagePath = stored;
                runOnUiThread(() -> {
                    if (destroyed) {
                        BillingFiles.delete(this, item.imagePath);
                        return;
                    }
                    showEditor(item);
                });
            } catch (IOException | RuntimeException error) {
                if (stored != null) BillingFiles.delete(this, stored);
                runOnUiThread(() -> {
                    if (!destroyed) Toast.makeText(this, t("import_failed"), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showEditor(DocumentItem item) {
        LinearLayout fields = AppUi.vertical(this);
        int padding = AppUi.dp(this, 20);
        fields.setPadding(padding, 0, padding, 0);
        EditText title = new EditText(this);
        title.setHint(t("name"));
        title.setInputType(InputType.TYPE_CLASS_TEXT);
        title.setSingleLine(true);
        title.setText(item.title);
        fields.addView(title);
        EditText date = new EditText(this);
        date.setHint(t("date"));
        date.setInputType(InputType.TYPE_CLASS_DATETIME);
        date.setSingleLine(true);
        date.setText(item.date);
        fields.addView(date);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(t("new_document"))
                .setView(fields)
                .setNegativeButton(t("cancel"), null)
                .setPositiveButton(t("save"), null)
                .create();
        boolean[] saved = {false};
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                String value = date.getText().toString().trim();
                LocalDate.parse(value);
                item.date = value;
                String name = title.getText().toString().trim();
                item.title = name.isEmpty() ? t("document") : name;
                store.insert(item);
                saved[0] = true;
                dialog.dismiss();
                reload();
            } catch (DateTimeParseException error) {
                date.setError(t("invalid_date"));
            } catch (RuntimeException error) {
                Toast.makeText(this, t("save_failed"), Toast.LENGTH_LONG).show();
            }
        }));
        dialog.setOnDismissListener(ignored -> {
            if (!saved[0]) BillingFiles.delete(this, item.imagePath);
        });
        dialog.show();
    }

    private void confirmDelete(DocumentItem item) {
        confirm(t("delete_title"), String.format(t("delete_message"), item.title), () -> {
            store.delete(item.id);
            BillingFiles.delete(this, item.imagePath);
            reload();
        });
    }

    private String t(String key) {
        return BillingText.t(this, "doc_" + key);
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (pendingCamera != null) outState.putString("camera", pendingCamera.toString());
        outState.putString(STATE_QUERY, query);
        outState.putString(STATE_DATE_FROM, dateFrom);
        outState.putString(STATE_DATE_TO, dateTo);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (isFinishing() && pendingCamera != null) DocumentImport.delete(this, pendingCamera);
        executor.shutdownNow();
        super.onDestroy();
    }
}
