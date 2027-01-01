package eu.neincoin.app.billing.invoice;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.time.LocalDate;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.PdfActivity;
import eu.neincoin.app.R;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.io.BillingShare;
import eu.neincoin.app.billing.pdf.InvoicePdf;
import eu.neincoin.app.billing.pdf.InvoicePdfPrinter;
import eu.neincoin.app.billing.ui.BillingActivity;

public final class InvoiceListActivity extends BillingActivity {
    public static final String EXTRA_YEAR = "invoice-year";
    public static final String EXTRA_PAYMENT_STATUS = "invoice-payment-status";
    public static final String EXTRA_CURRENCY = "invoice-currency";
    private static final String STATE_YEAR = "invoice-year";
    private static final String STATE_QUERY = "invoice-query";
    private static final String STATE_STATUS = "invoice-status";
    private static final String STATE_DATE_FROM = "invoice-date-from";
    private static final String STATE_DATE_TO = "invoice-date-to";
    private static final String STATE_CURRENCY = "invoice-currency";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private int year;
    private String query = "";
    private PaymentStatus paymentStatus;
    private String dateFrom = "";
    private String dateTo = "";
    private String currencyFilter = "";
    private TextView yearLabel;
    private EditText searchInput;
    private Spinner statusInput;
    private EditText dateFromInput;
    private EditText dateToInput;
    private LinearLayout list;
    private TextView totalBar;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        year = initialYear(savedInstanceState);
        if (savedInstanceState != null) {
            query = savedInstanceState.getString(STATE_QUERY, "");
            paymentStatus = statusFrom(savedInstanceState.getString(STATE_STATUS, ""));
            dateFrom = savedInstanceState.getString(STATE_DATE_FROM, "");
            dateTo = savedInstanceState.getString(STATE_DATE_TO, "");
            currencyFilter = savedInstanceState.getString(STATE_CURRENCY, "");
        } else {
            paymentStatus = statusFrom(intentStatus());
            currencyFilter = getIntent().getStringExtra(EXTRA_CURRENCY) == null
                    ? "" : InvoiceStore.normalizeCurrency(getIntent().getStringExtra(EXTRA_CURRENCY));
        }
        setScreen(InvoiceText.t(this, "nav_invoices"));
        addTopAction(R.drawable.invoice_ic_add, InvoiceText.t(this, "inv_new"), () -> openEditor(0));
        addTopAction(R.drawable.invoice_ic_print, InvoiceText.t(this, "print_all"), () -> batchPdf(true));
        createFilters();
        totalBar = text("", 18);
        totalBar.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        totalBar.setGravity(Gravity.CENTER);
        totalBar.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 16),
                AppUi.dp(this, 16), AppUi.dp(this, 16));
        totalBar.setBackgroundColor(Color.rgb(30, 64, 96));
        totalBar.setTextColor(Color.WHITE);
        LinearLayout root = (LinearLayout) content.getParent().getParent();
        root.addView(totalBar, new LinearLayout.LayoutParams(-1, -2));
    }

    @Override protected void onResume() {
        super.onResume();
        rebuild();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_YEAR, year);
        outState.putString(STATE_QUERY, query);
        outState.putString(STATE_STATUS, paymentStatus == null ? "" : paymentStatus.name());
        outState.putString(STATE_DATE_FROM, dateFrom);
        outState.putString(STATE_DATE_TO, dateTo);
        outState.putString(STATE_CURRENCY, currencyFilter);
        super.onSaveInstanceState(outState);
    }

    private void createFilters() {
        LinearLayout years = row();
        years.setGravity(Gravity.CENTER);
        ImageButton previous = AppUi.iconButton(this, R.drawable.invoice_ic_chevron_left,
                InvoiceText.t(this, "year") + " -");
        previous.setOnClickListener(view -> changeYear(-1));
        years.addView(previous);
        yearLabel = text(String.valueOf(year), 22);
        yearLabel.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        yearLabel.setGravity(Gravity.CENTER);
        years.addView(yearLabel, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        ImageButton next = AppUi.iconButton(this, R.drawable.invoice_ic_chevron_right,
                InvoiceText.t(this, "year") + " +");
        next.setOnClickListener(view -> changeYear(1));
        years.addView(next);
        content.addView(years);

        searchInput = field(InvoiceText.t(this, "inv_search"));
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
                rebuild();
            }
        });
        content.addView(searchInput);

        PaymentStatus[] statuses = PaymentStatus.values();
        String[] labels = new String[statuses.length + 1];
        labels[0] = InvoiceText.t(this, "inv_all_statuses");
        int selected = 0;
        for (int index = 0; index < statuses.length; index++) {
            labels[index + 1] = InvoiceText.t(this, statuses[index].translationKey());
            if (statuses[index] == paymentStatus) selected = index + 1;
        }
        statusInput = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, labels);
        statusInput.setAdapter(adapter);
        statusInput.setSelection(selected);
        statusInput.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, android.view.View view,
                                                 int position, long id) {
                PaymentStatus changed = position == 0 ? null : statuses[position - 1];
                if (paymentStatus == changed) return;
                paymentStatus = changed;
                rebuild();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        content.addView(statusInput);

        LinearLayout dates = row();
        dateFromInput = dateField(InvoiceText.t(this, "inv_date_from"), dateFrom);
        dateToInput = dateField(InvoiceText.t(this, "inv_date_to"), dateTo);
        dates.addView(dateFromInput, new LinearLayout.LayoutParams(0, -2, 1));
        dates.addView(dateToInput, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(dates);
        LinearLayout actions = row();
        Button apply = button(InvoiceText.t(this, "filter_apply"), view -> applyDateFilters());
        Button clear = button(InvoiceText.t(this, "filter_clear"), view -> clearFilters());
        actions.addView(apply, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        actions.addView(clear, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        content.addView(actions);
        list = AppUi.vertical(this);
        content.addView(list);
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
            dateFromInput.setError(InvoiceText.t(this, "if_invalid_issue"));
            return;
        }
        try {
            to = readDate(dateToInput);
        } catch (RuntimeException error) {
            dateToInput.setError(InvoiceText.t(this, "if_invalid_issue"));
            return;
        }
        if (from != null && to != null && from.isAfter(to)) {
            dateToInput.setError(InvoiceText.t(this, "filter_date_order"));
            return;
        }
        dateFrom = from == null ? "" : InvoiceStore.formatDate(from);
        dateTo = to == null ? "" : InvoiceStore.formatDate(to);
        dateFromInput.setText(dateFrom);
        dateToInput.setText(dateTo);
        rebuild();
    }

    private LocalDate readDate(EditText input) {
        input.setError(null);
        String value = input.getText().toString().trim();
        return value.isEmpty() ? null : InvoiceStore.parseDate(value);
    }

    private void clearFilters() {
        query = "";
        paymentStatus = null;
        dateFrom = "";
        dateTo = "";
        searchInput.setText("");
        statusInput.setSelection(0);
        dateFromInput.setText("");
        dateToInput.setText("");
        dateFromInput.setError(null);
        dateToInput.setError(null);
        rebuild();
    }

    private void rebuild() {
        if (list == null) return;
        yearLabel.setText(String.valueOf(year));
        list.removeAllViews();
        LocalDate today = LocalDate.now();
        List<Invoice> yearly = InvoiceStore.invoices(this, year);
        if (!currencyFilter.isEmpty()) yearly = InvoiceStore.invoicesForCurrency(yearly, currencyFilter);
        List<Invoice> invoices = InvoiceFilter.filter(yearly,
                InvoiceStore.employerNames(this), year, query, paymentStatus, today,
                parseBound(dateFrom), parseBound(dateTo));
        if (invoices.isEmpty()) {
            TextView empty = muted(InvoiceText.t(this,
                    hasFilters() ? "filter_empty" : "inv_none"));
            empty.setPadding(0, AppUi.dp(this, 24), 0, 0);
            list.addView(empty);
        }
        for (Invoice invoice : invoices) addInvoice(invoice);
        if (totalBar != null) {
            StringBuilder totals = new StringBuilder(InvoiceText.f(this, "inv_year", year)).append(":");
            boolean first = true;
            for (java.util.Map.Entry<String, java.math.BigDecimal> entry
                    : InvoiceStore.yearlyTotals(invoices).entrySet()) {
                totals.append(first ? " " : "\n")
                        .append(InvoiceText.money(this, entry.getValue(), entry.getKey()));
                first = false;
            }
            totalBar.setText(totals.toString());
        }
    }

    private boolean hasFilters() {
        return !query.trim().isEmpty() || paymentStatus != null || !dateFrom.isEmpty() || !dateTo.isEmpty();
    }

    private LocalDate parseBound(String value) {
        try {
            return value.isEmpty() ? null : InvoiceStore.parseDate(value);
        } catch (RuntimeException error) {
            return null;
        }
    }

    private int initialYear(Bundle savedInstanceState) {
        int current = Calendar.getInstance().get(Calendar.YEAR);
        if (savedInstanceState != null) return savedInstanceState.getInt(STATE_YEAR, current);
        try {
            return getIntent().getIntExtra(EXTRA_YEAR, current);
        } catch (RuntimeException error) {
            return current;
        }
    }

    private String intentStatus() {
        try {
            return getIntent().getStringExtra(EXTRA_PAYMENT_STATUS);
        } catch (RuntimeException error) {
            return "";
        }
    }

    private PaymentStatus statusFrom(String value) {
        try {
            return value == null || value.isEmpty() ? null : PaymentStatus.valueOf(value);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private void changeYear(int offset) {
        year += offset;
        rebuild();
    }

    private void openEditor(long invoiceId) {
        Intent intent = new Intent(this, InvoiceEditActivity.class).putExtra(InvoiceEditActivity.EXTRA_YEAR, year);
        if (invoiceId != 0) intent.putExtra(InvoiceEditActivity.EXTRA_INVOICE_ID, invoiceId);
        startActivity(intent);
    }

    private void addInvoice(Invoice invoice) {
        LinearLayout tile = row();
        tile.setTag("invoice-row");
        tile.setMinimumHeight(AppUi.dp(this, 96));
        tile.setPadding(0, AppUi.dp(this, 6), 0, AppUi.dp(this, 4));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setForeground(getDrawable(android.R.drawable.list_selector_background));
        tile.setOnClickListener(view -> openEditor(invoice.id));

        ImageButton pdf = AppUi.iconButton(this, R.drawable.invoice_ic_pdf,
                InvoiceText.t(this, "if_preview"));
        pdf.setImageTintList(android.content.res.ColorStateList.valueOf(Color.rgb(239, 83, 80)));
        pdf.setOnClickListener(view -> openPdf(invoice));
        tile.addView(pdf);

        LinearLayout center = AppUi.vertical(this);
        center.setPadding(AppUi.dp(this, 6), 0, AppUi.dp(this, 8), 0);
        TextView number = text(InvoiceText.f(this, "inv_no", invoice.number), 16);
        number.setSingleLine(true);
        number.setEllipsize(android.text.TextUtils.TruncateAt.END);
        center.addView(number);
        TextView subtitle = muted(InvoiceText.f(this, "inv_sub", invoice.issueDate, invoice.dueDate,
                invoice.dateFrom, invoice.dateTo));
        subtitle.setMaxLines(3);
        center.addView(subtitle);
        PaymentStatus statusType = PaymentStatus.of(invoice, java.time.LocalDate.now());
        TextView status = text(InvoiceText.t(this, statusType.translationKey()), 13);
        status.setTag(statusType.tag());
        status.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        status.setTextColor(PaymentStatusStyle.color(this, statusType));
        center.addView(status);
        tile.addView(center, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout trailing = AppUi.vertical(this);
        trailing.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView amount = text(InvoiceText.money(this, invoice.amount,
                InvoiceStore.normalizeCurrency(invoice.currency)), 16);
        amount.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        amount.setSingleLine(true);
        trailing.addView(amount, new LinearLayout.LayoutParams(-2, -2));
        ImageButton delete = AppUi.iconButton(this, R.drawable.invoice_ic_delete,
                InvoiceText.t(this, "inv_del"));
        delete.setImageTintList(android.content.res.ColorStateList.valueOf(ThemeStore.muted(this)));
        delete.setOnClickListener(view -> confirmDelete(invoice));
        trailing.addView(delete, new LinearLayout.LayoutParams(AppUi.dp(this, 40), AppUi.dp(this, 40)));
        tile.addView(trailing, new LinearLayout.LayoutParams(-2, -2));
        list.addView(tile);
    }

    private void confirmDelete(Invoice invoice) {
        confirm(InvoiceText.f(this, "inv_del_q", invoice.number), InvoiceText.t(this, "inv_del_msg"), () -> {
            try {
                InvoiceStore.deleteInvoice(this, invoice);
                Toast.makeText(this, InvoiceText.f(this, "inv_deleted", invoice.number), Toast.LENGTH_SHORT).show();
                rebuild();
            } catch (RuntimeException error) {
                message(InvoiceText.t(this, "inv_del"), InvoiceText.f(this, "inv_del_err", error.getMessage()));
            }
        });
    }

    private void openPdf(Invoice invoice) {
        Toast.makeText(this, InvoiceText.t(this, "working"), Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            try {
                Employer employer = InvoiceStore.employer(this, invoice.employerId);
                if (employer == null) throw new IllegalStateException(InvoiceText.t(this, "inv_no_emp"));
                File file = null;
                if (!invoice.paid) {
                    try {
                        File stored = BillingFiles.resolve(this, invoice.pdfPath);
                        if (stored.isFile()) file = stored;
                    } catch (Exception ignored) {
                    }
                }
                if (file == null) {
                    String oldPdf = invoice.pdfPath;
                    file = InvoicePdf.generate(this, invoice, employer);
                    String relative = BillingFiles.relative(this, file);
                    invoice.pdfPath = relative;
                    InvoiceStore.updatePdfPath(this, invoice.id, relative);
                    if (!oldPdf.isEmpty() && !oldPdf.equals(relative)) BillingFiles.delete(this, oldPdf);
                }
                File result = file;
                runOnUiThread(() -> {
                    if (!isDestroyed()) preview(result);
                });
            } catch (Exception error) {
                showPdfError(error);
            }
        });
    }

    private void batchPdf(boolean print) {
        executor.execute(() -> {
            try {
                List<Invoice> invoices = InvoiceStore.invoices(this, year);
                if (invoices.isEmpty()) throw new IllegalStateException(InvoiceText.t(this, "inv_no_print"));
                File output = InvoicePdf.generateBundle(this, year, invoices);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (print) {
                        InvoicePdfPrinter.print(this, output, InvoiceText.f(this, "inv_year_pdf", year));
                    } else {
                        preview(output);
                    }
                });
            } catch (Exception error) {
                showPdfError(error);
            }
        });
    }

    private void preview(File file) {
        try {
            Uri uri = BillingShare.uriForFile(this, file);
            Intent intent = new Intent(this, PdfActivity.class)
                    .putExtra(PdfActivity.EXTRA_URI, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newUri(getContentResolver(), file.getName(), uri));
            startActivity(intent);
        } catch (Exception error) {
            message(InvoiceText.t(this, "if_preview"), InvoiceText.f(this, "if_pdf_err", error.getMessage()));
        }
    }

    private void showPdfError(Exception error) {
        runOnUiThread(() -> {
            if (!isDestroyed()) message(InvoiceText.t(this, "pdf_error_title"),
                    InvoiceText.f(this, "if_pdf_err", error.getMessage()));
        });
    }

    @Override protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
