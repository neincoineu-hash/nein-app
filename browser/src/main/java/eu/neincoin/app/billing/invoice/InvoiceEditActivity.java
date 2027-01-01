package eu.neincoin.app.billing.invoice;

import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.math.BigDecimal;
import java.text.DateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.InvoicePaymentSupport;
import eu.neincoin.app.InvoiceRateService;
import eu.neincoin.app.PdfActivity;
import eu.neincoin.app.R;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.io.BillingShare;
import eu.neincoin.app.billing.pdf.InvoicePdf;
import eu.neincoin.app.billing.pdf.InvoicePdfPrinter;
import eu.neincoin.app.billing.settings.BillingFormat;
import eu.neincoin.app.billing.ui.BillingActivity;

public final class InvoiceEditActivity extends BillingActivity {
    public static final String EXTRA_INVOICE_ID = "invoice-id";
    public static final String EXTRA_YEAR = "invoice-year";

    private static final long RATE_DEBOUNCE_MILLIS = 400L;
    private static final InvoiceRateService.Provider DEFAULT_RATE_PROVIDER = new InvoiceRateService()::quote;
    private static volatile InvoiceRateService.Provider rateProvider = DEFAULT_RATE_PROVIDER;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService rateExecutor = Executors.newSingleThreadExecutor();
    private final Handler rateHandler = new Handler(Looper.getMainLooper());
    private final List<Button> actionButtons = new ArrayList<>();
    private List<Employer> employers = new ArrayList<>();
    private Employer selectedEmployer;
    private Invoice existing;
    private Spinner employerSpinner;
    private EditText number;
    private EditText issue;
    private EditText due;
    private EditText project;
    private EditText description;
    private EditText place;
    private EditText from;
    private EditText to;
    private EditText amount;
    private EditText vatRate;
    private Spinner currencySpinner;
    private Spinner vatCategorySpinner;
    private Spinner recipientSpinner;
    private Spinner assetSpinner;
    private EditText recipient;
    private EditText cryptoAmount;
    private TextView paymentStatus;
    private TextView rateStatus;
    private Future<?> rateFuture;
    private Runnable pendingRateRequest;
    private long rateGeneration;
    private boolean autoConversionEnabled = true;
    private boolean settingAutomaticAmount;
    private String lastAutomaticAmount = "";
    private String automaticRate = "";
    private String automaticRateCurrency = "";
    private String automaticRateSource = "";
    private long automaticRateAt;
    private String currentRateAsset = "SOL";
    private String currentRateCurrency = "EUR";
    private int currentRecipientPosition;
    private boolean rateStatusError;
    private final List<String> walletAddresses = new ArrayList<>();
    private String paymentReference = "";
    private String lastAutomaticNumber = "";
    private boolean clientListenerReady;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long invoiceId = getIntent().getLongExtra(EXTRA_INVOICE_ID, 0);
        existing = invoiceId == 0 ? null : InvoiceStore.invoice(this, invoiceId);
        if (invoiceId != 0 && existing == null) {
            finish();
            return;
        }
        setScreen(InvoiceText.t(this, existing == null ? "inv_new" : "if_edit"));
        employers = InvoiceStore.employers(this);
        buildForm(savedInstanceState);
    }

    private void buildForm(Bundle state) {
        content.addView(muted(InvoiceText.t(this, "if_employer")));
        employerSpinner = new Spinner(this);
        List<String> names = new ArrayList<>();
        for (Employer employer : employers) names.add(employer.name);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        employerSpinner.setAdapter(adapter);
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56));
        spinnerParams.bottomMargin = AppUi.dp(this, 12);
        content.addView(employerSpinner, spinnerParams);
        if (employers.isEmpty()) content.addView(muted(InvoiceText.t(this, "if_no_emp")));

        number = addField("if_number", InputType.TYPE_CLASS_TEXT, false);
        LinearLayout issueDue = row();
        issueDue.setTag("invoice-issue-due-row");
        issue = addDateField(issueDue, "if_issued", true);
        due = addDateField(issueDue, "if_due_short", false);
        addDateRow(issueDue);
        project = addField("if_project", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        description = addField("if_desc", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE, false);
        place = addField("if_place", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        LinearLayout workDates = row();
        workDates.setTag("invoice-work-dates-row");
        from = addDateField(workDates, "if_from", true);
        to = addDateField(workDates, "if_to", false);
        addDateRow(workDates);
        amount = addField("if_amount", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, false);
        amount.setTag("invoice-fiat-amount");
        String selectedCurrency = existing == null
                ? BillingFormat.currencyCode(InvoiceStore.currency(this))
                : InvoiceStore.normalizeCurrency(existing.currency);
        if (state != null) selectedCurrency = state.getString("currency", selectedCurrency);
        currentRateCurrency = InvoiceStore.normalizeCurrency(selectedCurrency);
        amount.setHint(InvoiceText.f(this, "if_amount", BillingFormat.symbol(currentRateCurrency)));
        content.addView(muted(InvoiceText.t(this, "display_currency")));
        currencySpinner = new Spinner(this);
        currencySpinner.setTag("invoice-currency");
        String[] currencies = eu.neincoin.app.FiatCurrencies.values();
        String[] currencyLabels = new String[currencies.length];
        for (int index = 0; index < currencies.length; index++) {
            currencyLabels[index] = eu.neincoin.app.FiatCurrencies.label(currencies[index]);
        }
        ArrayAdapter<String> currencyAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, currencyLabels);
        currencyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        currencySpinner.setAdapter(currencyAdapter);
        currencySpinner.setSelection(Math.max(0, java.util.Arrays.asList(currencies).indexOf(currentRateCurrency)));
        LinearLayout.LayoutParams currencyParams = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56));
        currencyParams.bottomMargin = AppUi.dp(this, 12);
        content.addView(currencySpinner, currencyParams);
        vatRate = addField("if_vat_rate", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, false);
        vatRate.setTag("invoice-vat-rate");

        if (existing == null) {
            LocalDate today = LocalDate.now();
            issue.setText(InvoiceStore.formatDate(today));
            due.setText(InvoiceStore.formatDate(today.plusDays(14)));
            lastAutomaticNumber = InvoiceStore.nextInvoiceNumber(this, today.getYear());
            number.setText(lastAutomaticNumber);
        } else {
            number.setText(existing.number);
            issue.setText(existing.issueDate);
            due.setText(existing.dueDate);
            project.setText(existing.project);
            description.setText(existing.description);
            place.setText(existing.place);
            from.setText(existing.dateFrom);
            to.setText(existing.dateTo);
            amount.setText(existing.amount.toPlainString());
            selectedEmployer = InvoiceStore.employer(this, existing.employerId);
        }
        vatRate.setText(existing == null ? "0" : existing.vatRate.stripTrailingZeros().toPlainString());
        content.addView(muted(InvoiceText.t(this, "if_vat_category")));
        vatCategorySpinner = new Spinner(this);
        vatCategorySpinner.setTag("invoice-vat-category");
        String[] categories = {"S", "Z", "E", "O"};
        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, categories);
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        vatCategorySpinner.setAdapter(categoryAdapter);
        String savedCategory = existing == null ? "S" : existing.vatCategory;
        vatCategorySpinner.setSelection(Math.max(0, java.util.Arrays.asList(categories).indexOf(savedCategory)));
        content.addView(vatCategorySpinner, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        int selectedIndex = indexOf(selectedEmployer == null ? 0 : selectedEmployer.id);
        if (selectedIndex >= 0) {
            employerSpinner.setSelection(selectedIndex);
            selectedEmployer = employers.get(selectedIndex);
        }
        if (existing == null && state == null && selectedEmployer != null) {
            applyClientDefaults(selectedEmployer);
        }
        if (state != null) restore(state);
        buildPaymentForm(state);
        updateDueHint();
        currencySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String chosen = eu.neincoin.app.FiatCurrencies.values()[position];
                if (chosen.equals(currentRateCurrency)) return;
                currentRateCurrency = chosen;
                amount.setHint(InvoiceText.f(InvoiceEditActivity.this, "if_amount",
                        BillingFormat.symbol(chosen)));
                clearAutomaticRate();
                if (autoConversionEnabled) clearObsoleteAutomaticAmount();
                showRateStatus("", false);
                scheduleRateRequest();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        employerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!clientListenerReady) {
                    clientListenerReady = true;
                    return;
                }
                Employer chosen = employers.get(position);
                if (selectedEmployer != null && selectedEmployer.id == chosen.id) return;
                selectedEmployer = chosen;
                applyClientDefaults(chosen);
                updateDueHint();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        issue.setOnFocusChangeListener((view, focused) -> {
            if (!focused) updateAutomaticNumber();
        });

        actionButtons.add(addAction("if_preview", R.drawable.invoice_ic_eye, true, view -> preview(false)));
        actionButtons.add(addAction("if_save", R.drawable.invoice_ic_save, false, view -> save(false)));
        actionButtons.add(addAction("if_save_email", R.drawable.invoice_ic_email, true, view -> save(true)));
        actionButtons.add(addAction("if_export_ubl", R.drawable.invoice_ic_email, true, view -> exportUbl()));
        if (existing != null) actionButtons.add(addAction("if_duplicate", R.drawable.invoice_ic_add, true,
                view -> duplicateInvoice()));
        actionButtons.add(addPaymentAction("if_share_payment", view -> sharePayment()));
        if (existing != null && !existing.paid) {
            if (existing.hasCryptoPayment()) {
                actionButtons.add(addPaymentAction("if_verify_payment", view -> verifyPayment()));
            }
            actionButtons.add(addPaymentAction("if_mark_paid", view -> confirmManualPaid()));
        }
        if (existing != null && existing.paid) {
            actionButtons.add(addPaymentAction("if_reset_paid", view -> confirmResetPaid()));
        }
        applyPaidLock();
    }

    private void buildPaymentForm(Bundle state) {
        content.addView(heading(InvoiceText.t(this, "if_crypto_heading")));
        paymentStatus = text("", 14);
        paymentStatus.setTag("invoice-payment-status");
        paymentStatus.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(paymentStatus);

        walletAddresses.clear();
        walletAddresses.addAll(InvoicePaymentSupport.walletAddresses(this));
        List<String> choices = new ArrayList<>();
        choices.add(InvoiceText.t(this, "if_no_crypto"));
        for (String address : walletAddresses) {
            choices.add(InvoicePaymentSupport.walletName(this, address) + " · " + shortAddress(address));
        }
        choices.add(InvoiceText.t(this, "if_custom_address"));
        recipientSpinner = new Spinner(this);
        recipientSpinner.setTag("invoice-recipient-selector");
        ArrayAdapter<String> recipients = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, choices);
        recipients.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        recipientSpinner.setAdapter(recipients);
        content.addView(recipientSpinner, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        recipient = addField("if_recipient", InputType.TYPE_CLASS_TEXT, false);
        recipient.setTag("invoice-crypto-recipient");
        recipient.setSingleLine(true);
        assetSpinner = new Spinner(this);
        assetSpinner.setTag("invoice-asset-selector");
        ArrayAdapter<String> assets = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new String[]{"SOL", "NEIN"});
        assets.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        assetSpinner.setAdapter(assets);
        content.addView(assetSpinner, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        cryptoAmount = addField("if_crypto_amount", InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL, false);
        cryptoAmount.setTag("invoice-crypto-amount");
        rateStatus = text("", 13);
        rateStatus.setTag("invoice-rate-status");
        content.addView(rateStatus, new LinearLayout.LayoutParams(-1, -2));

        String savedRecipient = existing == null ? "" : existing.cryptoRecipient;
        String savedAmount = existing == null ? "" : existing.cryptoAmount;
        String savedAsset = existing == null ? "SOL" : existing.cryptoAsset;
        paymentReference = existing == null ? "" : existing.paymentReference;
        if (state != null) {
            savedRecipient = state.getString("cryptoRecipient", savedRecipient);
            savedAmount = state.getString("cryptoAmount", savedAmount);
            savedAsset = state.getString("cryptoAsset", savedAsset);
            paymentReference = state.getString("paymentReference", paymentReference);
            autoConversionEnabled = state.getBoolean("autoConversionEnabled", true);
            lastAutomaticAmount = state.getString("lastAutomaticAmount", "");
            automaticRate = state.getString("automaticRate", "");
            automaticRateCurrency = state.getString("automaticRateCurrency", "");
            automaticRateSource = state.getString("automaticRateSource", "");
            automaticRateAt = state.getLong("automaticRateAt", 0);
            rateStatusError = state.getBoolean("rateStatusError", false);
        }
        savedAsset = "NEIN".equals(savedAsset) ? "NEIN" : "SOL";
        currentRateAsset = savedAsset;
        recipient.setText(savedRecipient);
        cryptoAmount.setText(savedAmount);
        assetSpinner.setSelection("NEIN".equals(savedAsset) ? 1 : 0);
        int position = 0;
        if (!savedRecipient.isEmpty()) {
            position = choices.size() - 1;
            int savedIndex = walletAddresses.indexOf(savedRecipient);
            if (savedIndex >= 0) position = savedIndex + 1;
        }
        if (state != null) position = state.getInt("cryptoPosition", position);
        currentRecipientPosition = position;
        recipientSpinner.setSelection(position);
        updatePaymentVisibility();
        updatePaymentStatus();
        if (state != null) showRateStatus(state.getString("rateStatus", ""), rateStatusError);
        else if (existing != null && existing.hasCryptoRateProvenance()) {
            showRateStatus(rateProvenance(existing.cryptoAsset, existing.cryptoRate,
                    existing.cryptoRateCurrency, existing.cryptoRateSource, existing.cryptoRateAt), false);
        }
        recipientSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int selected, long id) {
                if (selected == currentRecipientPosition) return;
                currentRecipientPosition = selected;
                if (selected == 0) {
                    autoConversionEnabled = true;
                    lastAutomaticAmount = "";
                    clearAutomaticRate();
                    recipient.setText("");
                    replaceCryptoAmount("");
                    paymentReference = "";
                } else if (selected <= walletAddresses.size()) {
                    recipient.setText(walletAddresses.get(selected - 1));
                }
                updatePaymentVisibility();
                scheduleRateRequest();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        assetSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int selected, long id) {
                String chosen = selected == 1 ? "NEIN" : "SOL";
                if (chosen.equals(currentRateAsset)) return;
                currentRateAsset = chosen;
                autoConversionEnabled = true;
                lastAutomaticAmount = "";
                clearAutomaticRate();
                replaceCryptoAmount("");
                scheduleRateRequest();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        amount.addTextChangedListener(rateInputWatcher());
        recipient.addTextChangedListener(rateInputWatcher());
        cryptoAmount.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable value) {
                if (settingAutomaticAmount) return;
                autoConversionEnabled = false;
                lastAutomaticAmount = "";
                clearAutomaticRate();
                cancelRateRequest();
                showRateStatus("", false);
            }
        });
        if (state == null) scheduleRateRequest();
    }

    public static void setRateProviderForTesting(InvoiceRateService.Provider provider) {
        rateProvider = provider == null ? DEFAULT_RATE_PROVIDER : provider;
    }

    private TextWatcher rateInputWatcher() {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable value) {
                scheduleRateRequest();
            }
        };
    }

    private void scheduleRateRequest() {
        cancelRateRequest();
        if (rateStatus == null) return;
        if ((existing != null && existing.paid) || !autoConversionEnabled
                || recipientSpinner.getSelectedItemPosition() <= 0 || !canWriteAutomaticAmount()) return;
        showRateStatus("", false);
        String address = recipient.getText().toString().trim();
        if (!InvoicePaymentSupport.isValidAddress(address)) {
            clearObsoleteAutomaticAmount();
            return;
        }
        BigDecimal fiatAmount = validFiatAmount();
        if (fiatAmount == null) {
            clearObsoleteAutomaticAmount();
            return;
        }
        String asset = assetSpinner.getSelectedItemPosition() == 1 ? "NEIN" : "SOL";
        String currency = currentRateCurrency;
        long request = rateGeneration;
        pendingRateRequest = () -> startRateRequest(request, fiatAmount, asset, currency, address);
        rateHandler.postDelayed(pendingRateRequest, RATE_DEBOUNCE_MILLIS);
    }

    private void startRateRequest(long request, BigDecimal fiatAmount, String asset,
                                  String currency, String address) {
        pendingRateRequest = null;
        if (request != rateGeneration) return;
        showRateStatus(InvoiceText.t(this, "if_rate_loading"), false);
        InvoiceRateService.Provider provider = rateProvider;
        rateFuture = rateExecutor.submit(() -> {
            try {
                InvoiceRateService.Quote quote = provider.quote(asset, currency);
                String converted = InvoiceRateService.convert(quote, fiatAmount);
                runOnUiThread(() -> {
                    if (!isRateRequestCurrent(request, fiatAmount, asset, currency, address)) return;
                    lastAutomaticAmount = converted;
                    automaticRate = quote.rate.stripTrailingZeros().toPlainString();
                    automaticRateCurrency = quote.currency;
                    automaticRateSource = quote.source;
                    automaticRateAt = quote.timestamp > 0 ? quote.timestamp : System.currentTimeMillis();
                    replaceCryptoAmount(converted);
                    showRateStatus(rateProvenance(quote.asset, automaticRate, automaticRateCurrency,
                            automaticRateSource, automaticRateAt), false);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (isRateRequestCurrent(request, fiatAmount, asset, currency, address)) {
                        showRateStatus(InvoiceText.t(this, "if_rate_failed"), true);
                    }
                });
            }
        });
    }

    private boolean isRateRequestCurrent(long request, BigDecimal fiatAmount, String asset,
                                         String currency, String address) {
        if (isDestroyed() || request != rateGeneration || !autoConversionEnabled
                || (existing != null && existing.paid) || recipientSpinner.getSelectedItemPosition() <= 0
                || !canWriteAutomaticAmount()) return false;
        String selectedAsset = assetSpinner.getSelectedItemPosition() == 1 ? "NEIN" : "SOL";
        BigDecimal currentFiat = validFiatAmount();
        return asset.equals(selectedAsset) && currency.equals(currentRateCurrency)
                && address.equals(recipient.getText().toString().trim())
                && currentFiat != null && fiatAmount.compareTo(currentFiat) == 0;
    }

    private BigDecimal validFiatAmount() {
        try {
            BigDecimal value = new BigDecimal(amount.getText().toString().trim().replace(',', '.'));
            return value.signum() > 0 ? value : null;
        } catch (RuntimeException error) {
            return null;
        }
    }

    private boolean canWriteAutomaticAmount() {
        String current = cryptoAmount.getText().toString().trim();
        return current.isEmpty() || (!lastAutomaticAmount.isEmpty() && current.equals(lastAutomaticAmount));
    }

    private void clearObsoleteAutomaticAmount() {
        String current = cryptoAmount.getText().toString().trim();
        if (!lastAutomaticAmount.isEmpty() && current.equals(lastAutomaticAmount)) {
            lastAutomaticAmount = "";
            clearAutomaticRate();
            replaceCryptoAmount("");
        }
    }

    private void clearAutomaticRate() {
        automaticRate = "";
        automaticRateCurrency = "";
        automaticRateSource = "";
        automaticRateAt = 0;
    }

    private String rateProvenance(String asset, String rate, String currency, String source, long at) {
        String time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT,
                BillingFormat.locale(this)).format(new Date(at));
        return InvoiceText.f(this, "if_rate_provenance", asset, rate, currency, source, time);
    }

    private void replaceCryptoAmount(String value) {
        settingAutomaticAmount = true;
        cryptoAmount.setText(value);
        settingAutomaticAmount = false;
    }

    private void cancelRateRequest() {
        rateGeneration++;
        if (pendingRateRequest != null) {
            rateHandler.removeCallbacks(pendingRateRequest);
            pendingRateRequest = null;
        }
        if (rateFuture != null) {
            rateFuture.cancel(true);
            rateFuture = null;
        }
    }

    private void showRateStatus(String value, boolean error) {
        rateStatusError = error;
        rateStatus.setText(value);
        rateStatus.setTextColor(error ? Color.rgb(190, 60, 40) : ThemeStore.muted(this));
    }

    private void updatePaymentVisibility() {
        int position = recipientSpinner.getSelectedItemPosition();
        boolean enabled = position > 0;
        boolean paid = existing != null && existing.paid;
        recipient.setVisibility(enabled ? View.VISIBLE : View.GONE);
        assetSpinner.setVisibility(enabled ? View.VISIBLE : View.GONE);
        cryptoAmount.setVisibility(enabled ? View.VISIBLE : View.GONE);
        boolean showRate = enabled && (!paid || rateStatus.getText().length() > 0);
        rateStatus.setVisibility(showRate ? View.VISIBLE : View.GONE);
        boolean custom = position == walletAddresses.size() + 1;
        recipient.setEnabled(custom && !paid);
        if (!enabled || paid) cancelRateRequest();
    }

    private void updatePaymentStatus() {
        PaymentStatus status = existing == null ? PaymentStatus.UNPAID
                : PaymentStatus.of(existing, LocalDate.now());
        paymentStatus.setText(InvoiceText.t(this, status.translationKey()));
        paymentStatus.setTextColor(PaymentStatusStyle.color(this, status));
    }

    private Button addPaymentAction(String key, View.OnClickListener listener) {
        Button button = button(InvoiceText.t(this, key), listener);
        button.setTag("invoice-action-" + key);
        content.addView(button);
        return button;
    }

    private String shortAddress(String address) {
        return address.length() < 14 ? address : address.substring(0, 6) + "…"
                + address.substring(address.length() - 6);
    }

    private void duplicateInvoice() {
        if (existing == null) return;
        confirm(InvoiceText.t(this, "if_duplicate_q"), InvoiceText.t(this, "if_duplicate_msg"), () -> {
            try {
                Employer employer = InvoiceStore.employer(this, existing.employerId);
                int dueDays = employer == null ? 14 : employer.dueDays;
                Invoice duplicate = InvoiceRecurrence.duplicate(existing, LocalDate.now(), dueDays);
                InvoiceStore.saveInvoice(this, duplicate, true);
                startActivity(new Intent(this, InvoiceEditActivity.class)
                        .putExtra(EXTRA_INVOICE_ID, duplicate.id));
                finish();
            } catch (InvoiceStore.ValidationException error) {
                showValidation(error);
            }
        });
    }

    private void applyPaidLock() {
        boolean locked = existing != null && existing.paid;
        EditText[] fields = {number, issue, due, project, description, place, from, to, amount, vatRate, cryptoAmount};
        for (EditText field : fields) field.setEnabled(!locked);
        employerSpinner.setEnabled(!locked);
        currencySpinner.setEnabled(!locked);
        vatCategorySpinner.setEnabled(!locked);
        recipientSpinner.setEnabled(!locked);
        assetSpinner.setEnabled(!locked);
        updatePaymentVisibility();
        for (Button button : actionButtons) {
            Object tag = button.getTag();
            if ("invoice-action-if_save".equals(tag) || "invoice-action-if_save_email".equals(tag)) {
                button.setEnabled(!locked);
            }
        }
    }

    private EditText addField(String label, int inputType, boolean date) {
        EditText field = field(InvoiceText.t(this, label));
        field.setInputType(inputType);
        field.setSingleLine(!((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = AppUi.dp(this, 12);
        content.addView(field, params);
        return field;
    }

    private EditText addDateField(LinearLayout parent, String label, boolean first) {
        EditText field = field(InvoiceText.t(this, label));
        field.setTag("invoice-date-field");
        field.setInputType(InputType.TYPE_CLASS_DATETIME);
        field.setSingleLine(true);
        Drawable calendar = getDrawable(R.drawable.invoice_ic_calendar).mutate();
        calendar.setTint(ThemeStore.muted(this));
        field.setCompoundDrawablesWithIntrinsicBounds(null, null, calendar, null);
        field.setCompoundDrawablePadding(AppUi.dp(this, 8));
        field.setContentDescription(InvoiceText.t(this, label) + ", " + InvoiceText.t(this, "pick_date"));
        field.setOnTouchListener((view, event) -> {
            Drawable end = field.getCompoundDrawables()[2];
            if (event.getAction() == android.view.MotionEvent.ACTION_UP && end != null
                    && event.getX() >= field.getWidth() - field.getPaddingRight()
                    - end.getBounds().width() - AppUi.dp(this, 16)) {
                pickDate(field);
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, AppUi.dp(this, 56), 1);
        if (first) params.rightMargin = AppUi.dp(this, 8);
        parent.addView(field, params);
        return field;
    }

    private void addDateRow(LinearLayout row) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = AppUi.dp(this, 12);
        content.addView(row, params);
    }

    private Button addAction(String key, int icon, boolean outlined, View.OnClickListener listener) {
        Button button = button(InvoiceText.t(this, key), listener);
        button.setTag("invoice-action-" + key);
        content.addView(button);
        int tint = outlined ? ThemeStore.accent(this) : ThemeStore.buttonText(this);
        Drawable drawable = getDrawable(icon).mutate();
        drawable.setTint(tint);
        int size = AppUi.dp(this, 22);
        drawable.setBounds(0, 0, size, size);
        button.setCompoundDrawablesRelative(drawable, null, null, null);
        int gap = AppUi.dp(this, 10);
        button.setCompoundDrawablePadding(gap);
        button.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        if (outlined) {
            GradientDrawable background = new GradientDrawable();
            background.setColor(ThemeStore.panel(this));
            background.setCornerRadius(AppUi.dp(this, 24));
            background.setStroke(AppUi.dp(this, 1), ThemeStore.accent(this));
            button.setBackgroundTintList(null);
            button.setBackground(background);
            button.setTextColor(ThemeStore.accent(this));
            button.setElevation(0);
        }
        button.post(() -> {
            float groupWidth = size + gap + button.getPaint().measureText(button.getText().toString());
            int start = Math.max(AppUi.dp(this, 12), Math.round((button.getWidth() - groupWidth) / 2));
            if (button.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
                button.setPadding(AppUi.dp(this, 12), button.getPaddingTop(), start, button.getPaddingBottom());
            } else {
                button.setPadding(start, button.getPaddingTop(), AppUi.dp(this, 12), button.getPaddingBottom());
            }
        });
        return button;
    }

    private void pickDate(EditText target) {
        LocalDate initial;
        try {
            initial = InvoiceStore.parseDate(target.getText().toString());
        } catch (RuntimeException error) {
            initial = LocalDate.now();
        }
        DatePickerDialog dialog = createDatePicker(this, (view, year, month, day) -> {
            target.setText(InvoiceStore.formatDate(LocalDate.of(year, month + 1, day)));
            if (target == issue) updateAutomaticNumber();
        }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
        dialog.show();
    }

    static DatePickerDialog createDatePicker(android.content.Context context,
                                             DatePickerDialog.OnDateSetListener listener,
                                             int year, int month, int day) {
        java.util.Locale previous = java.util.Locale.getDefault();
        java.util.Locale.setDefault(BillingFormat.locale(context));
        try {
            DatePickerDialog dialog = new DatePickerDialog(datePickerContext(context),
                    listener, year, month, day);
            dialog.setOnDismissListener(value -> java.util.Locale.setDefault(previous));
            return dialog;
        } catch (RuntimeException error) {
            java.util.Locale.setDefault(previous);
            throw error;
        }
    }

    static android.content.Context datePickerContext(android.content.Context context) {
        android.content.res.Configuration configuration = new android.content.res.Configuration(
                context.getResources().getConfiguration());
        configuration.setLocale(BillingFormat.locale(context));
        android.view.ContextThemeWrapper localized = new android.view.ContextThemeWrapper(context, 0);
        localized.applyOverrideConfiguration(configuration);
        return localized;
    }

    private void updateAutomaticNumber() {
        if (existing != null) return;
        String current = number.getText().toString().trim();
        if (!current.isEmpty() && !current.equals(lastAutomaticNumber)) return;
        try {
            int issueYear = InvoiceStore.parseDate(issue.getText().toString()).getYear();
            lastAutomaticNumber = InvoiceStore.nextInvoiceNumber(this, issueYear);
            number.setText(lastAutomaticNumber);
        } catch (RuntimeException ignored) {
        }
    }

    private void applyClientDefaults(Employer employer) {
        project.setText(employer.defProject);
        description.setText(employer.defDescription);
        place.setText(employer.defPlace);
        try {
            LocalDate issued = InvoiceStore.parseDate(issue.getText().toString());
            due.setText(InvoiceStore.formatDate(issued.plusDays(employer.dueDays)));
        } catch (RuntimeException ignored) {
        }
    }

    private void updateDueHint() {
        int days = selectedEmployer == null ? 14 : selectedEmployer.dueDays;
        due.setHint(InvoiceText.f(this, "if_due", days));
    }

    private Invoice readInvoice(boolean checkDuplicate) throws InvoiceStore.ValidationException {
        if (selectedEmployer == null) throw new InvoiceStore.ValidationException("if_select_emp");
        Invoice invoice = new Invoice();
        invoice.id = existing == null ? 0 : existing.id;
        invoice.employerId = selectedEmployer.id;
        try {
            invoice.year = InvoiceStore.parseDate(issue.getText().toString()).getYear();
        } catch (RuntimeException error) {
            throw new InvoiceStore.ValidationException("if_invalid_issue");
        }
        try {
            InvoiceStore.parseDate(due.getText().toString());
        } catch (RuntimeException error) {
            throw new InvoiceStore.ValidationException("if_invalid_due");
        }
        validateOptionalDate(from.getText().toString(), "if_invalid_from");
        validateOptionalDate(to.getText().toString(), "if_invalid_to");
        try {
            invoice.amount = InvoiceStore.parseAmount(amount.getText().toString());
        } catch (RuntimeException error) {
            throw new InvoiceStore.ValidationException("if_invalid_amount");
        }
        try {
            invoice.vatRate = InvoiceStore.parseAmount(vatRate.getText().toString());
            if (invoice.vatRate.signum() < 0 || invoice.vatRate.compareTo(new BigDecimal("100")) > 0) {
                throw new NumberFormatException();
            }
        } catch (RuntimeException error) {
            throw new InvoiceStore.ValidationException("if_invalid_vat_rate");
        }
        invoice.vatCategory = vatCategorySpinner.getSelectedItem().toString();
        invoice.currency = currentRateCurrency;
        invoice.number = number.getText().toString().trim();
        if (invoice.number.isEmpty() || (existing == null && invoice.number.equals(lastAutomaticNumber))) {
            invoice.number = InvoiceStore.nextInvoiceNumber(this, invoice.year);
            lastAutomaticNumber = invoice.number;
            number.setText(invoice.number);
        }
        if (checkDuplicate && InvoiceStore.duplicateNumber(this, invoice.number, invoice.year, invoice.id)) {
            throw new InvoiceStore.ValidationException("if_duplicate");
        }
        invoice.issueDate = issue.getText().toString().trim();
        invoice.dueDate = due.getText().toString().trim();
        invoice.project = project.getText().toString().trim();
        invoice.description = description.getText().toString().trim();
        invoice.place = place.getText().toString().trim();
        invoice.dateFrom = from.getText().toString().trim();
        invoice.dateTo = to.getText().toString().trim();
        invoice.pdfPath = existing == null ? "" : existing.pdfPath;
        invoice.paid = existing != null && existing.paid;
        invoice.paymentSignature = existing == null ? "" : existing.paymentSignature;
        invoice.paidAt = existing == null ? 0 : existing.paidAt;
        if (recipientSpinner.getSelectedItemPosition() > 0) {
            invoice.cryptoRecipient = recipient.getText().toString().trim();
            if (!InvoicePaymentSupport.isValidAddress(invoice.cryptoRecipient)) {
                throw new InvoiceStore.ValidationException("if_invalid_recipient");
            }
            invoice.cryptoAsset = assetSpinner.getSelectedItemPosition() == 1 ? "NEIN" : "SOL";
            try {
                invoice.cryptoAmount = InvoicePaymentSupport.normalizeAmount(
                        invoice.cryptoAsset, cryptoAmount.getText().toString());
            } catch (RuntimeException error) {
                throw new InvoiceStore.ValidationException("if_invalid_crypto_amount");
            }
            if (paymentReference.isEmpty()) paymentReference = InvoicePaymentSupport.newPaymentReference();
            invoice.paymentReference = paymentReference;
            if (autoConversionEnabled && !lastAutomaticAmount.isEmpty()
                    && invoice.cryptoAmount.equals(lastAutomaticAmount) && automaticRateAt > 0
                    && !automaticRate.isEmpty() && !automaticRateCurrency.isEmpty()
                    && !automaticRateSource.isEmpty()) {
                invoice.cryptoRate = automaticRate;
                invoice.cryptoRateCurrency = automaticRateCurrency;
                invoice.cryptoRateSource = automaticRateSource;
                invoice.cryptoRateAt = automaticRateAt;
            } else if (existing != null && invoice.currency.equals(InvoiceStore.normalizeCurrency(existing.currency))
                    && invoice.cryptoAsset.equals(existing.cryptoAsset)
                    && invoice.cryptoAmount.equals(existing.cryptoAmount)) {
                invoice.cryptoRate = existing.cryptoRate;
                invoice.cryptoRateCurrency = existing.cryptoRateCurrency;
                invoice.cryptoRateSource = existing.cryptoRateSource;
                invoice.cryptoRateAt = existing.cryptoRateAt;
            }
        } else {
            invoice.cryptoAsset = "SOL";
            invoice.cryptoRecipient = "";
            invoice.cryptoAmount = "";
            invoice.paymentReference = "";
            paymentReference = "";
        }
        return invoice;
    }

    private void validateOptionalDate(String value, String errorKey) throws InvoiceStore.ValidationException {
        if (value.trim().isEmpty()) return;
        try {
            InvoiceStore.parseDate(value);
        } catch (RuntimeException error) {
            throw new InvoiceStore.ValidationException(errorKey);
        }
    }

    private void preview(boolean print) {
        Invoice invoice;
        try {
            invoice = readInvoice(false);
        } catch (InvoiceStore.ValidationException error) {
            showValidation(error);
            return;
        }
        Employer employer = selectedEmployer;
        setBusy(true);
        executor.execute(() -> {
            try {
                File file = InvoicePdf.generatePreview(this, invoice, employer);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    if (print) InvoicePdfPrinter.print(this, file,
                            InvoiceText.f(this, "if_subject", invoice.number));
                    else openReader(file);
                });
            } catch (Exception error) {
                showBackgroundError(error);
            }
        });
    }

    private void save(boolean email) {
        Invoice invoice;
        try {
            invoice = readInvoice(true);
        } catch (InvoiceStore.ValidationException error) {
            showValidation(error);
            return;
        }
        String oldPdf = existing == null ? "" : existing.pdfPath;
        setBusy(true);
        executor.execute(() -> {
            boolean saved = false;
            String generatedPath = "";
            try {
                Employer employer = InvoiceStore.employer(this, invoice.employerId);
                if (employer == null) throw new InvoiceStore.ValidationException("if_select_emp");
                File file = InvoicePdf.generate(this, invoice, employer);
                generatedPath = BillingFiles.relative(this, file);
                invoice.pdfPath = generatedPath;
                InvoiceStore.saveInvoice(this, invoice, true);
                saved = true;
                if (!oldPdf.isEmpty() && !oldPdf.equals(generatedPath)) BillingFiles.delete(this, oldPdf);
                Map<String, String> supplier = InvoiceStore.supplier(this);
                String supplierName = supplier.get("name");
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    Toast.makeText(this, InvoiceText.t(this, "if_saved"), Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    if (email) {
                        if (openEmail(invoice, employer, supplierName == null ? "" : supplierName, file)) finish();
                    } else {
                        finish();
                    }
                });
            } catch (Exception error) {
                if (!saved && invoice.id == 0 && !generatedPath.isEmpty()) BillingFiles.delete(this, generatedPath);
                if (error instanceof InvoiceStore.ValidationException) {
                    runOnUiThread(() -> {
                        if (!isDestroyed()) {
                            setBusy(false);
                            showValidation((InvoiceStore.ValidationException) error);
                        }
                    });
                } else {
                    showBackgroundError(error);
                }
            }
        });
    }

    private void exportUbl() {
        Invoice invoice;
        try {
            invoice = readInvoice(true);
        } catch (InvoiceStore.ValidationException error) {
            showValidation(error);
            return;
        }
        Employer employer = selectedEmployer;
        setBusy(true);
        executor.execute(() -> {
            try {
                File file = InvoiceUblExport.create(this, invoice, employer);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    openUblEmail(invoice, employer, file);
                });
            } catch (InvoiceUbl.ValidationException error) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    message(InvoiceText.t(this, "if_export_ubl"),
                            InvoiceText.t(this, error.translationKey));
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    message(InvoiceText.t(this, "if_export_ubl"),
                            InvoiceText.f(this, "if_ubl_err", String.valueOf(error.getMessage())));
                });
            }
        });
    }

    private void openUblEmail(Invoice invoice, Employer employer, File file) {
        try {
            Uri uri = BillingShare.uriForFile(this, file);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/xml");
            if (!employer.email.trim().isEmpty()) {
                send.putExtra(Intent.EXTRA_EMAIL, new String[]{employer.email.trim()});
            }
            send.putExtra(Intent.EXTRA_SUBJECT, InvoiceText.f(this, "if_subject", invoice.number));
            send.putExtra(Intent.EXTRA_TEXT, InvoiceText.f(this, "if_body", invoice.number));
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newUri(getContentResolver(), file.getName(), uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, InvoiceText.t(this, "if_choose_email"));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (ActivityNotFoundException error) {
            message(InvoiceText.t(this, "if_export_ubl"), InvoiceText.t(this, "if_ubl_email_unavailable"));
        } catch (Exception error) {
            message(InvoiceText.t(this, "if_export_ubl"),
                    InvoiceText.f(this, "if_ubl_err", String.valueOf(error.getMessage())));
        }
    }

    private void sharePayment() {
        Invoice invoice;
        try {
            invoice = readInvoice(false);
            if (!invoice.hasCryptoPayment()) throw new InvoiceStore.ValidationException("if_payment_missing");
            String uri = InvoiceStore.paymentUri(invoice, InvoiceText.f(this, "inv_no", invoice.number),
                    InvoiceText.f(this, "if_subject", invoice.number));
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, InvoiceText.f(this, "if_subject", invoice.number));
            send.putExtra(Intent.EXTRA_TEXT, uri);
            startActivity(Intent.createChooser(send, InvoiceText.t(this, "if_share_payment")));
        } catch (InvoiceStore.ValidationException error) {
            showValidation(error);
        } catch (ActivityNotFoundException error) {
            message(InvoiceText.t(this, "if_share_payment"), InvoiceText.t(this, "if_share_unavailable"));
        }
    }

    private void confirmManualPaid() {
        confirm(InvoiceText.t(this, "if_mark_paid"), InvoiceText.t(this, "if_mark_paid_confirm"),
                () -> changePaymentStatus("manual"));
    }

    private void confirmResetPaid() {
        confirm(InvoiceText.t(this, "if_reset_paid"), InvoiceText.t(this, "if_reset_paid_confirm"),
                () -> changePaymentStatus("reset"));
    }

    private void verifyPayment() {
        changePaymentStatus("verify");
    }

    private void changePaymentStatus(String action) {
        if (existing == null) return;
        setBusy(true);
        executor.execute(() -> {
            try {
                Invoice updated;
                if ("verify".equals(action)) updated = InvoiceStore.verifyPayment(this, existing.id);
                else if ("manual".equals(action)) updated = InvoiceStore.markManualPaid(this, existing.id);
                else updated = InvoiceStore.resetPaid(this, existing.id);
                regenerateChangedPdf(updated);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    Toast.makeText(this, InvoiceText.t(this, "if_payment_updated"), Toast.LENGTH_SHORT).show();
                    recreate();
                });
            } catch (InvoiceStore.PaymentException error) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    message(InvoiceText.t(this, "if_crypto_heading"), InvoiceText.t(this, error.translationKey));
                });
            } catch (Exception error) {
                showBackgroundError(error);
            }
        });
    }

    private void regenerateChangedPdf(Invoice invoice) throws Exception {
        Employer employer = InvoiceStore.employer(this, invoice.employerId);
        if (employer == null) throw new InvoiceStore.ValidationException("if_select_emp");
        String oldPdf = invoice.pdfPath;
        File file = InvoicePdf.generate(this, invoice, employer);
        String path = BillingFiles.relative(this, file);
        InvoiceStore.updatePdfPath(this, invoice.id, path);
        invoice.pdfPath = path;
        if (!oldPdf.isEmpty() && !oldPdf.equals(path)) BillingFiles.delete(this, oldPdf);
    }

    private boolean openEmail(Invoice invoice, Employer employer, String supplierName, File file) {
        try {
            Uri uri = BillingShare.uriForFile(this, file);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/pdf");
            if (!employer.email.trim().isEmpty()) {
                send.putExtra(Intent.EXTRA_EMAIL, new String[]{employer.email.trim()});
            }
            send.putExtra(Intent.EXTRA_SUBJECT, InvoiceText.f(this, "if_subject", invoice.number));
            String body = InvoiceText.f(this, "if_body", invoice.number) + supplierName;
            String paymentUri = InvoiceStore.paymentUri(invoice, InvoiceText.f(this, "inv_no", invoice.number),
                    InvoiceText.f(this, "if_subject", invoice.number));
            if (!paymentUri.isEmpty()) body += "\n\n" + paymentUri;
            send.putExtra(Intent.EXTRA_TEXT, body);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newUri(getContentResolver(), file.getName(), uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, InvoiceText.t(this, "if_choose_email"));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
            return true;
        } catch (ActivityNotFoundException error) {
            message(InvoiceText.t(this, "if_save_email"), InvoiceText.t(this, "if_email_unavailable"));
            return false;
        } catch (Exception error) {
            message(InvoiceText.t(this, "if_save_email"), InvoiceText.f(this, "if_pdf_err", error.getMessage()));
            return false;
        }
    }

    private void openReader(File file) {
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

    private void showValidation(InvoiceStore.ValidationException error) {
        message(InvoiceText.t(this, existing == null ? "inv_new" : "if_edit"),
                InvoiceText.t(this, error.translationKey));
    }

    private void showBackgroundError(Exception error) {
        runOnUiThread(() -> {
            if (isDestroyed()) return;
            setBusy(false);
            message(InvoiceText.t(this, "pdf_error_title"), InvoiceText.f(this, "if_pdf_err", error.getMessage()));
        });
    }

    private void setBusy(boolean busy) {
        for (Button button : actionButtons) button.setEnabled(!busy);
        if (!busy) applyPaidLock();
    }

    private int indexOf(long employerId) {
        for (int index = 0; index < employers.size(); index++) {
            if (employers.get(index).id == employerId) return index;
        }
        return employers.isEmpty() ? -1 : 0;
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        saveField(outState, "number", number);
        saveField(outState, "issue", issue);
        saveField(outState, "due", due);
        saveField(outState, "project", project);
        saveField(outState, "description", description);
        saveField(outState, "place", place);
        saveField(outState, "from", from);
        saveField(outState, "to", to);
        saveField(outState, "amount", amount);
        outState.putString("currency", currentRateCurrency);
        saveField(outState, "vatRate", vatRate);
        outState.putInt("vatCategory", vatCategorySpinner.getSelectedItemPosition());
        saveField(outState, "cryptoRecipient", recipient);
        saveField(outState, "cryptoAmount", cryptoAmount);
        outState.putInt("cryptoPosition", recipientSpinner.getSelectedItemPosition());
        outState.putString("cryptoAsset", assetSpinner.getSelectedItemPosition() == 1 ? "NEIN" : "SOL");
        outState.putString("paymentReference", paymentReference);
        outState.putBoolean("autoConversionEnabled", autoConversionEnabled);
        outState.putString("lastAutomaticAmount", lastAutomaticAmount);
        outState.putString("automaticRate", automaticRate);
        outState.putString("automaticRateCurrency", automaticRateCurrency);
        outState.putString("automaticRateSource", automaticRateSource);
        outState.putLong("automaticRateAt", automaticRateAt);
        outState.putString("rateStatus", rateStatus.getText().toString());
        outState.putBoolean("rateStatusError", rateStatusError);
        outState.putLong("employer", selectedEmployer == null ? 0 : selectedEmployer.id);
        outState.putString("automatic", lastAutomaticNumber);
        super.onSaveInstanceState(outState);
    }

    private void restore(Bundle state) {
        number.setText(state.getString("number", number.getText().toString()));
        issue.setText(state.getString("issue", issue.getText().toString()));
        due.setText(state.getString("due", due.getText().toString()));
        project.setText(state.getString("project", project.getText().toString()));
        description.setText(state.getString("description", description.getText().toString()));
        place.setText(state.getString("place", place.getText().toString()));
        from.setText(state.getString("from", from.getText().toString()));
        to.setText(state.getString("to", to.getText().toString()));
        amount.setText(state.getString("amount", amount.getText().toString()));
        vatRate.setText(state.getString("vatRate", vatRate.getText().toString()));
        vatCategorySpinner.setSelection(state.getInt("vatCategory",
                vatCategorySpinner.getSelectedItemPosition()));
        lastAutomaticNumber = state.getString("automatic", lastAutomaticNumber);
        int index = indexOf(state.getLong("employer"));
        if (index >= 0) {
            employerSpinner.setSelection(index);
            selectedEmployer = employers.get(index);
        }
    }

    private static void saveField(Bundle state, String key, EditText field) {
        state.putString(key, field.getText().toString());
    }

    @Override protected void onDestroy() {
        cancelRateRequest();
        rateExecutor.shutdownNow();
        executor.shutdownNow();
        super.onDestroy();
    }
}
