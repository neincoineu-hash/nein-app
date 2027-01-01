package eu.neincoin.app;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SendPaymentActivity extends BaseActivity {
    static final String EXTRA_ADDRESS = "eu.neincoin.app.extra.SEND_ADDRESS";
    private static final String STATE_RECIPIENT = "send-recipient";
    private static final String STATE_AMOUNT = "send-amount";
    private static final String STATE_SOURCE = "send-source";
    private static final String STATE_ASSET = "send-asset";
    private static final String STATE_REVIEW = "send-review";
    private static final String STATE_URI = "send-uri";
    private static final String STATE_HANDED_OFF = "send-handed-off";
    private static final String STATE_INSPECTION = "send-inspection";
    private static final String STATE_SIGNATURE = "send-signature";
    private static final String STATE_PAID_AT = "send-paid-at";
    private static final String STATE_CHECK_COUNT = "send-check-count";
    private static final int MAX_PAYMENT_CHECKS = 3;

    interface PaymentInspector {
        SolanaPaymentVerifier.Inspection inspect(SolanaPay.Transfer payment);
    }

    private final ArrayList<String> walletAddresses = new ArrayList<>();
    private final ExecutorService paymentExecutor = Executors.newSingleThreadExecutor();
    private LinearLayout form;
    private LinearLayout review;
    private Spinner sourceInput;
    private Spinner assetInput;
    private EditText recipientInput;
    private EditText amountInput;
    private TextView status;
    private Button retryButton;
    private Button solscanButton;
    private SolanaPay.Transfer transfer;
    private PaymentInspector paymentInspector = SendPaymentActivity::inspectPayment;
    private SolanaPaymentVerifier.InspectStatus inspectionStatus;
    private String finalizedSignature = "";
    private long paidAt;
    private int paymentCheckCount;
    private int paymentGeneration;
    private boolean handedOff;
    private boolean checking;
    private boolean destroyed;

    static Intent intent(Context context, String address) {
        return new Intent(context, SendPaymentActivity.class).putExtra(EXTRA_ADDRESS, address);
    }

    static SolanaPay.Transfer createTransfer(String recipient, SolanaPay.Asset asset, String amount) {
        if (recipient == null || recipient.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing recipient");
        }
        if (amount == null || amount.trim().isEmpty()) throw new IllegalArgumentException("Missing amount");
        String uri = SolanaPay.createUri(recipient.trim(), asset, amount, "", "", Base58.randomAddress());
        return SolanaPay.parseTransferUri(uri);
    }

    static Intent phantomIntent(SolanaPay.Transfer payment) {
        if (payment == null) throw new IllegalArgumentException("Missing payment");
        return new Intent(Intent.ACTION_VIEW, Uri.parse(payment.originalUri)).setPackage("app.phantom");
    }

    static int handoffStatus(SolanaPay.Transfer payment) {
        if (payment == null) throw new IllegalArgumentException("Missing payment");
        return payment.reference.isEmpty() ? LanguageStore.PAYMENT_TRACKING_UNAVAILABLE
                : LanguageStore.PAYMENT_HANDED_OFF;
    }

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        top.addView(AppUi.heading(this, LanguageStore.text(this, LanguageStore.SEND_PAYMENT)),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8),
                AppUi.dp(this, 16), AppUi.dp(this, 16));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        android.content.SharedPreferences preferences = WalletBalances.preferences(this);
        walletAddresses.addAll(WalletBalances.allAddresses(preferences));
        if (walletAddresses.isEmpty()) {
            content.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.NO_WALLET_ADDRESSES),
                    16, ThemeStore.muted(this)));
            return;
        }

        form = AppUi.card(this);
        content.addView(form);
        form.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.SEND_SOURCE)));
        ArrayList<String> sources = new ArrayList<>();
        for (String address : walletAddresses) {
            sources.add(WalletBalances.displayName(preferences, address, WalletActivity.shortAddress(address)));
        }
        sourceInput = spinner(sources);
        form.addView(sourceInput, new LinearLayout.LayoutParams(-1, -2));
        TextView sourceAddress = AppUi.text(this, "", 12, ThemeStore.muted(this));
        sourceAddress.setTextIsSelectable(true);
        form.addView(sourceAddress);
        sourceInput.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                if (position >= 0 && position < walletAddresses.size()) {
                    sourceAddress.setText(walletAddresses.get(position));
                }
            }

            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {
                sourceAddress.setText("");
            }
        });
        form.addView(AppUi.text(this, sourceWarning(), 13, ThemeStore.muted(this)));

        form.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.SEND_RECIPIENT)));
        recipientInput = input(LanguageStore.SOLANA_ADDRESS_HINT, 64);
        form.addView(recipientInput, new LinearLayout.LayoutParams(-1, -2));
        form.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.ASSET)));
        ArrayList<String> assets = new ArrayList<>();
        assets.add("SOL");
        assets.add("N€IN");
        assetInput = spinner(assets);
        form.addView(assetInput, new LinearLayout.LayoutParams(-1, -2));
        form.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.AMOUNT)));
        amountInput = input(LanguageStore.AMOUNT, 40);
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(amountInput, new LinearLayout.LayoutParams(-1, -2));
        Button reviewButton = actionButton(LanguageStore.SEND_CONFIRM);
        reviewButton.setOnClickListener(view -> reviewPayment());
        form.addView(reviewButton);

        review = AppUi.card(this);
        review.setVisibility(View.GONE);
        content.addView(review);
        status = AppUi.text(this, "", 14, ThemeStore.muted(this));
        content.addView(status);
        retryButton = actionButton(LanguageStore.RETRY);
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(view -> inspectPayment());
        content.addView(retryButton);
        solscanButton = actionButton(LanguageStore.VIEW_SOLSCAN);
        solscanButton.setVisibility(View.GONE);
        solscanButton.setOnClickListener(view -> {
            if (inspectionStatus == SolanaPaymentVerifier.InspectStatus.FINALIZED
                    && !finalizedSignature.isEmpty()) {
                startActivity(WalletHistoryActivity.solscanIntent(this, finalizedSignature));
            }
        });
        content.addView(solscanButton);

        String requestedAddress = getIntent().getStringExtra(EXTRA_ADDRESS);
        int requestedIndex = requestedAddress == null ? -1 : walletAddresses.indexOf(requestedAddress);
        if (requestedIndex >= 0) sourceInput.setSelection(requestedIndex);
        if (savedInstanceState != null) restoreState(savedInstanceState);
        renderPaymentStatus();
    }

    private Spinner spinner(ArrayList<String> values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private EditText input(int label, int maxLength) {
        EditText input = new EditText(this);
        input.setHint(LanguageStore.text(this, label));
        input.setTextColor(ThemeStore.text(this));
        input.setHintTextColor(ThemeStore.muted(this));
        input.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        return input;
    }

    private Button actionButton(int label) {
        Button button = new Button(this);
        button.setText(LanguageStore.text(this, label));
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 48));
        params.setMargins(0, AppUi.dp(this, 16), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private String sourceWarning() {
        return LanguageStore.text(this, LanguageStore.SEND_SOURCE)
                + ": select the same account in Phantom. The payment link cannot enforce the source account. "
                + "Verify every detail in Phantom; NEIN does not receive a signing or submission result.";
    }

    private void reviewPayment() {
        String recipient = recipientInput.getText().toString().trim();
        if (!Base58.isSolanaAddress(recipient)) {
            recipientInput.setError(LanguageStore.text(this, LanguageStore.INVALID_SOLANA_ADDRESS));
            return;
        }
        String amount = amountInput.getText().toString().trim();
        if (amount.isEmpty()) {
            amountInput.setError(LanguageStore.text(this, LanguageStore.INVALID_AMOUNT));
            return;
        }
        SolanaPay.Asset asset = assetInput.getSelectedItemPosition() == 1
                ? SolanaPay.Asset.NEIN : SolanaPay.Asset.SOL;
        try {
            transfer = createTransfer(recipient, asset, amount);
        } catch (IllegalArgumentException error) {
            amountInput.setError(LanguageStore.text(this, LanguageStore.INVALID_AMOUNT));
            return;
        }
        resetPaymentTracking();
        showReview();
    }

    private void showReview() {
        if (transfer == null) return;
        review.removeAllViews();
        addDetail(review, LanguageStore.SEND_SOURCE, sourceAddress());
        addDetail(review, LanguageStore.SEND_RECIPIENT, transfer.address);
        addDetail(review, LanguageStore.ASSET, transfer.asset == SolanaPay.Asset.NEIN ? "N€IN" : "SOL");
        addDetail(review, LanguageStore.AMOUNT, transfer.amount);
        addDetail(review, LanguageStore.PAYMENT_URI, transfer.originalUri);
        review.addView(AppUi.text(this, sourceWarning(), 14, ThemeStore.muted(this)));
        Button open = actionButton(LanguageStore.CONTINUE_PHANTOM);
        open.setOnClickListener(view -> openInPhantom());
        review.addView(open);
        Button edit = actionButton(LanguageStore.EDIT_ADDRESS);
        edit.setOnClickListener(view -> showForm());
        review.addView(edit);
        form.setVisibility(View.GONE);
        review.setVisibility(View.VISIBLE);
    }

    private void addDetail(LinearLayout card, int label, String value) {
        card.addView(AppUi.sectionHeading(this, LanguageStore.text(this, label)));
        TextView view = AppUi.text(this, value, 15, ThemeStore.text(this));
        view.setTextIsSelectable(true);
        card.addView(view);
    }

    private String sourceAddress() {
        int position = sourceInput.getSelectedItemPosition();
        return position >= 0 && position < walletAddresses.size() ? walletAddresses.get(position) : "";
    }

    private void showForm() {
        resetPaymentTracking();
        review.setVisibility(View.GONE);
        form.setVisibility(View.VISIBLE);
        renderPaymentStatus();
    }

    private void resetPaymentTracking() {
        paymentGeneration++;
        handedOff = false;
        checking = false;
        inspectionStatus = null;
        finalizedSignature = "";
        paidAt = 0;
        paymentCheckCount = 0;
    }

    private void openInPhantom() {
        if (transfer == null) return;
        try {
            startActivity(phantomIntent(transfer));
            paymentGeneration++;
            handedOff = true;
            checking = false;
            inspectionStatus = null;
            finalizedSignature = "";
            paidAt = 0;
            paymentCheckCount = 0;
            renderPaymentStatus();
        } catch (ActivityNotFoundException error) {
            status.setText(LanguageStore.text(this, LanguageStore.PHANTOM_NOT_FOUND));
        }
    }

    private static SolanaPaymentVerifier.Inspection inspectPayment(SolanaPay.Transfer payment) {
        return SolanaPaymentVerifier.inspect(payment.address,
                payment.asset == SolanaPay.Asset.NEIN ? "NEIN" : "SOL",
                payment.amount, payment.reference);
    }

    private void inspectPayment() {
        if (destroyed || !handedOff || checking || transfer == null || transfer.reference.isEmpty()
                || inspectionStatus == SolanaPaymentVerifier.InspectStatus.FINALIZED
                || paymentCheckCount >= MAX_PAYMENT_CHECKS) return;
        checking = true;
        inspectionStatus = SolanaPaymentVerifier.InspectStatus.CHECKING;
        paymentCheckCount++;
        int request = ++paymentGeneration;
        SolanaPay.Transfer payment = transfer;
        PaymentInspector inspector = paymentInspector;
        renderPaymentStatus();
        paymentExecutor.execute(() -> {
            SolanaPaymentVerifier.Inspection result;
            try {
                result = inspector.inspect(payment);
                if (result == null || result.status == SolanaPaymentVerifier.InspectStatus.CHECKING) {
                    result = SolanaPaymentVerifier.Inspection.rpcError();
                }
            } catch (RuntimeException error) {
                result = SolanaPaymentVerifier.Inspection.rpcError();
            }
            SolanaPaymentVerifier.Inspection inspected = result;
            runOnUiThread(() -> {
                if (destroyed || request != paymentGeneration) return;
                checking = false;
                if (inspected.status == SolanaPaymentVerifier.InspectStatus.FINALIZED
                        && !inspected.signature.isEmpty()) {
                    inspectionStatus = SolanaPaymentVerifier.InspectStatus.FINALIZED;
                    finalizedSignature = inspected.signature;
                    paidAt = inspected.paidAt;
                } else {
                    inspectionStatus = inspected.status == SolanaPaymentVerifier.InspectStatus.NOT_FOUND_YET
                            ? SolanaPaymentVerifier.InspectStatus.NOT_FOUND_YET
                            : SolanaPaymentVerifier.InspectStatus.RPC_ERROR;
                    finalizedSignature = "";
                    paidAt = 0;
                }
                renderPaymentStatus();
            });
        });
    }

    private void renderPaymentStatus() {
        if (status == null) return;
        if (!handedOff) {
            status.setText("");
        } else {
            int label = LanguageStore.PAYMENT_HANDED_OFF;
            if (inspectionStatus == null && transfer != null) label = handoffStatus(transfer);
            else if (inspectionStatus == SolanaPaymentVerifier.InspectStatus.CHECKING) {
                label = LanguageStore.PAYMENT_CHECKING;
            } else if (inspectionStatus == SolanaPaymentVerifier.InspectStatus.NOT_FOUND_YET) {
                label = LanguageStore.PAYMENT_NOT_FOUND;
            } else if (inspectionStatus == SolanaPaymentVerifier.InspectStatus.RPC_ERROR) {
                label = LanguageStore.PAYMENT_RPC_ERROR;
            } else if (inspectionStatus == SolanaPaymentVerifier.InspectStatus.FINALIZED) {
                label = LanguageStore.PAYMENT_FINALIZED;
            }
            status.setText(LanguageStore.text(this, label));
        }
        boolean finalized = inspectionStatus == SolanaPaymentVerifier.InspectStatus.FINALIZED
                && !finalizedSignature.isEmpty();
        solscanButton.setVisibility(finalized ? View.VISIBLE : View.GONE);
        boolean trackable = handedOff && transfer != null && !transfer.reference.isEmpty() && !finalized;
        boolean canCheck = trackable && paymentCheckCount < MAX_PAYMENT_CHECKS;
        retryButton.setVisibility(canCheck ? View.VISIBLE : View.GONE);
        retryButton.setEnabled(!checking);
    }

    private void restoreState(Bundle state) {
        recipientInput.setText(state.getString(STATE_RECIPIENT, ""));
        amountInput.setText(state.getString(STATE_AMOUNT, ""));
        sourceInput.setSelection(state.getInt(STATE_SOURCE, sourceInput.getSelectedItemPosition()));
        assetInput.setSelection(state.getInt(STATE_ASSET, 0));
        String uri = state.getString(STATE_URI, "");
        if (state.getBoolean(STATE_REVIEW) && !uri.isEmpty()) {
            try {
                transfer = SolanaPay.parseTransferUri(uri);
                handedOff = state.getBoolean(STATE_HANDED_OFF, false);
                String savedStatus = state.getString(STATE_INSPECTION, "");
                if (!savedStatus.isEmpty()) {
                    inspectionStatus = SolanaPaymentVerifier.InspectStatus.valueOf(savedStatus);
                }
                finalizedSignature = state.getString(STATE_SIGNATURE, "");
                paidAt = state.getLong(STATE_PAID_AT, 0);
                paymentCheckCount = state.getInt(STATE_CHECK_COUNT, 0);
                if (inspectionStatus == SolanaPaymentVerifier.InspectStatus.FINALIZED
                        && finalizedSignature.isEmpty()) {
                    inspectionStatus = null;
                    paidAt = 0;
                }
                showReview();
            } catch (IllegalArgumentException error) {
                transfer = null;
                showForm();
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        inspectPayment();
    }

    @Override public void onBackPressed() {
        if (review != null && review.getVisibility() == View.VISIBLE) showForm();
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (recipientInput != null) {
            outState.putString(STATE_RECIPIENT, recipientInput.getText().toString());
            outState.putString(STATE_AMOUNT, amountInput.getText().toString());
            outState.putInt(STATE_SOURCE, sourceInput.getSelectedItemPosition());
            outState.putInt(STATE_ASSET, assetInput.getSelectedItemPosition());
            outState.putBoolean(STATE_REVIEW, review.getVisibility() == View.VISIBLE);
            outState.putString(STATE_URI, transfer == null ? "" : transfer.originalUri);
            outState.putBoolean(STATE_HANDED_OFF, handedOff);
            outState.putString(STATE_INSPECTION, inspectionStatus == null || checking
                    ? "" : inspectionStatus.name());
            outState.putString(STATE_SIGNATURE, finalizedSignature);
            outState.putLong(STATE_PAID_AT, paidAt);
            outState.putInt(STATE_CHECK_COUNT, Math.max(0, paymentCheckCount - (checking ? 1 : 0)));
        }
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        paymentGeneration++;
        paymentExecutor.shutdownNow();
        super.onDestroy();
    }
}
