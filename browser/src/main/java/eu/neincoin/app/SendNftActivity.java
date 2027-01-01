package eu.neincoin.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.solana.mobilewalletadapter.clientlib.scenario.LocalAssociationIntentCreator;
import com.solana.mobilewalletadapter.clientlib.scenario.LocalAssociationScenario;
import com.solana.mobilewalletadapter.clientlib.scenario.Scenario;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class SendNftActivity extends BaseActivity {
    static final String EXTRA_ASSET_ID = "eu.neincoin.app.extra.SEND_NFT_ASSET";
    static final String EXTRA_SOURCE = "eu.neincoin.app.extra.SEND_NFT_SOURCE";
    private static final int REQUEST_WALLET = 73;
    private static final String STATE_RECIPIENT = "nft-transfer-recipient";
    private static final String STATE_ACK = "nft-transfer-ack";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private LinearLayout form;
    private LinearLayout review;
    private EditText recipientInput;
    private TextView status;
    private TextView reason;
    private TextView signatureView;
    private Button checkButton;
    private Button solscanButton;
    private Button reviewButton;
    private Button confirmButton;
    private CheckBox suspiciousAck;
    private NftTransferAttemptStore.Attempt attempt;
    private LocalAssociationScenario scenario;
    private String assetId;
    private String source;
    private int generation;
    private boolean busy;
    private boolean checking;
    private boolean destroyed;
    private boolean handoffStarted;
    private boolean completed;

    static Intent intent(Context context, String assetId, String source) {
        return new Intent(context, SendNftActivity.class)
                .putExtra(EXTRA_ASSET_ID, assetId).putExtra(EXTRA_SOURCE, source);
    }

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        assetId = getIntent().getStringExtra(EXTRA_ASSET_ID);
        source = getIntent().getStringExtra(EXTRA_SOURCE);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> navigateBack());
        top.addView(back);
        top.addView(AppUi.heading(this, NftTransferText.text(this, NftTransferText.TITLE)),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8),
                AppUi.dp(this, 16), AppUi.dp(this, 20));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        form = AppUi.card(this);
        content.addView(form);
        if (!Base58.isSolanaAddress(assetId) || !Base58.isSolanaAddress(source) || !sourceAuthorized()) {
            form.addView(AppUi.text(this, NftTransferText.text(this, NftTransferText.REASON_WATCH_ONLY),
                    15, ThemeStore.accent(this)));
            status = AppUi.text(this, "", 14, ThemeStore.muted(this));
            content.addView(status);
            return;
        }
        addDetail(form, NftTransferText.ASSET_ID, assetId);
        addDetail(form, NftTransferText.SOURCE, source);
        form.addView(AppUi.sectionHeading(this, NftTransferText.text(this, NftTransferText.RECIPIENT)));
        recipientInput = new EditText(this);
        recipientInput.setHint(NftTransferText.text(this, NftTransferText.RECIPIENT_HINT));
        recipientInput.setTextColor(ThemeStore.text(this));
        recipientInput.setHintTextColor(ThemeStore.muted(this));
        recipientInput.setSingleLine(true);
        recipientInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(44)});
        form.addView(recipientInput, new LinearLayout.LayoutParams(-1, -2));
        reviewButton = button(NftTransferText.REVIEW);
        reviewButton.setOnClickListener(view -> reviewTransfer());
        form.addView(reviewButton);

        review = AppUi.card(this);
        review.setVisibility(View.GONE);
        content.addView(review);
        status = AppUi.text(this, "", 15, ThemeStore.muted(this));
        content.addView(status);
        reason = AppUi.text(this, "", 14, ThemeStore.accent(this));
        content.addView(reason);
        signatureView = AppUi.text(this, "", 12, ThemeStore.text(this));
        signatureView.setTextIsSelectable(true);
        content.addView(signatureView);
        checkButton = button(NftTransferText.CHECK_STATUS);
        checkButton.setOnClickListener(view -> checkStatus());
        content.addView(checkButton);
        solscanButton = button(NftTransferText.VIEW_SOLSCAN);
        solscanButton.setOnClickListener(view -> {
            if (attempt != null && !attempt.signature.isEmpty()) {
                startActivity(WalletHistoryActivity.solscanIntent(this, attempt.signature));
            }
        });
        content.addView(solscanButton);

        NftTransferAttemptStore.Attempt restored = NftTransferAttemptStore.load(this);
        if (restored != null && assetId.equals(restored.assetId) && source.equals(restored.source)) {
            attempt = restored;
            recipientInput.setText(restored.recipient);
            showReview(restored.preflight());
            if (suspiciousAck != null && savedInstanceState != null) {
                suspiciousAck.setChecked(savedInstanceState.getBoolean(STATE_ACK, false));
            }
        } else if (savedInstanceState != null) {
            recipientInput.setText(savedInstanceState.getString(STATE_RECIPIENT, ""));
        }
        renderStatus();
    }

    private boolean sourceAuthorized() {
        return WalletBalances.contains(WalletBalances.preferences(this), source);
    }

    private void reviewTransfer() {
        if (busy || destroyed) return;
        String recipient = recipientInput.getText().toString().trim();
        if (!Base58.isSolanaAddress(recipient)) {
            recipientInput.setError(NftTransferText.text(this, NftTransferText.INVALID_RECIPIENT));
            return;
        }
        if (!sourceAuthorized()) {
            showRejection(NftTransfer.Rejection.WATCH_ONLY);
            return;
        }
        busy = true;
        int request = ++generation;
        status.setText(NftTransferText.text(this, NftTransferText.LOADING));
        reason.setText("");
        reviewButton.setEnabled(false);
        executor.execute(() -> {
            NftTransfer.Preflight preflight = null;
            NftTransfer.Rejection rejection = null;
            try {
                preflight = NftTransfer.preflight(SolanaRpc::request, assetId, source, recipient, true);
            } catch (NftTransfer.TransferRejection error) {
                rejection = error.reason;
            } catch (Exception error) {
                rejection = NftTransfer.Rejection.RPC;
            }
            NftTransfer.Preflight loaded = preflight;
            NftTransfer.Rejection failed = rejection;
            runOnUiThread(() -> {
                if (destroyed || request != generation) return;
                busy = false;
                reviewButton.setEnabled(true);
                if (loaded == null) showRejection(failed);
                else {
                    attempt = NftTransferAttemptStore.Attempt.review(loaded);
                    NftTransferAttemptStore.save(this, attempt);
                    showReview(loaded);
                    renderStatus();
                }
            });
        });
    }

    private void showReview(NftTransfer.Preflight preflight) {
        if (review == null) return;
        review.removeAllViews();
        addDetail(review, NftTransferText.NFT_NAME, preflight.name.isEmpty()
                ? NftTransferText.text(this, NftTransferText.UNNAMED) : preflight.name);
        addDetail(review, NftTransferText.ASSET_ID, preflight.assetId);
        addDetail(review, NftTransferText.SOURCE, preflight.source);
        addDetail(review, NftTransferText.RECIPIENT, preflight.recipient);
        addDetail(review, NftTransferText.SOURCE_TOKEN, preflight.sourceToken);
        addDetail(review, NftTransferText.DESTINATION_TOKEN, preflight.destinationToken);
        review.addView(AppUi.text(this, NftTransferText.text(this, preflight.createAta
                ? NftTransferText.ATA_CREATE : NftTransferText.ATA_USE), 14, ThemeStore.muted(this)));
        review.addView(AppUi.text(this, NftTransferText.text(this, NftTransferText.IRREVERSIBLE),
                15, ThemeStore.accent(this)));
        suspiciousAck = null;
        if (preflight.suspicious) {
            review.addView(AppUi.text(this, NftTransferText.text(this, NftTransferText.SUSPICIOUS_WARNING),
                    15, ThemeStore.accent(this)));
            suspiciousAck = new CheckBox(this);
            suspiciousAck.setText(NftTransferText.text(this, NftTransferText.SUSPICIOUS_ACK));
            suspiciousAck.setTextColor(ThemeStore.text(this));
            review.addView(suspiciousAck);
        }
        confirmButton = button(NftTransferText.CONFIRM_WALLET);
        confirmButton.setOnClickListener(view -> confirmTransfer());
        review.addView(confirmButton);
        Button edit = button(NftTransferText.EDIT);
        edit.setOnClickListener(view -> showForm());
        review.addView(edit);
        form.setVisibility(View.GONE);
        review.setVisibility(View.VISIBLE);
        boolean editable = attempt != null && (attempt.status == NftTransferCoordinator.Status.REVIEW
                || attempt.status == NftTransferCoordinator.Status.REJECTED
                || attempt.status == NftTransferCoordinator.Status.CANCELLED);
        edit.setVisibility(editable ? View.VISIBLE : View.GONE);
        confirmButton.setVisibility(attempt != null && attempt.status == NftTransferCoordinator.Status.REVIEW
                ? View.VISIBLE : View.GONE);
    }

    private void confirmTransfer() {
        if (busy || attempt == null || attempt.status != NftTransferCoordinator.Status.REVIEW
                || !sourceAuthorized()) return;
        if (attempt.suspicious && (suspiciousAck == null || !suspiciousAck.isChecked())) {
            suspiciousAck.setError(NftTransferText.text(this, NftTransferText.SUSPICIOUS_WARNING));
            return;
        }
        if (!LocalAssociationIntentCreator.isWalletEndpointAvailable(getPackageManager())) {
            reason.setText(NftTransferText.text(this, NftTransferText.WALLET_NOT_FOUND));
            return;
        }
        busy = true;
        completed = false;
        handoffStarted = true;
        attempt.status = NftTransferCoordinator.Status.SUBMITTING;
        attempt.rejection = null;
        NftTransferAttemptStore.save(this, attempt);
        confirmButton.setEnabled(false);
        int request = ++generation;
        NftTransfer.Preflight reviewed = attempt.preflight();
        try {
            scenario = new LocalAssociationScenario(Scenario.DEFAULT_CLIENT_TIMEOUT_MS);
            Intent association = LocalAssociationIntentCreator.createAssociationIntent(
                    null, scenario.getPort(), scenario.getSession());
            startActivityForResult(association, REQUEST_WALLET);
        } catch (RuntimeException error) {
            closeScenario();
            handoffStarted = false;
            completed = true;
            busy = false;
            attempt.status = NftTransferCoordinator.Status.CANCELLED;
            NftTransferAttemptStore.save(this, attempt);
            reason.setText(NftTransferText.text(this, NftTransferText.WALLET_NOT_FOUND));
            renderStatus();
            return;
        }
        NftTransferCoordinator.Wallet wallet = new NftTransferMwaWallet(scenario, getString(R.string.app_name));
        NftTransferAttemptStore.Attempt submittedAttempt = attempt;
        executor.execute(() -> {
            NftTransferCoordinator.Result result = NftTransferCoordinator.confirm(reviewed,
                    sourceAuthorized(), SolanaRpc::request, wallet);
            NftTransfer.Preflight fresh = result.preflight == null ? reviewed : result.preflight;
            NftTransferAttemptStore.Attempt updated = new NftTransferAttemptStore.Attempt(
                    submittedAttempt.id, fresh.name, fresh.assetId, fresh.source, fresh.recipient,
                    fresh.sourceToken, fresh.destinationToken, fresh.blockhash,
                    fresh.lastValidBlockHeight, fresh.minContextSlot, fresh.createAta,
                    fresh.suspicious, result.status, result.signature, result.rejection);
            try {
                NftTransferAttemptStore.Attempt latest = NftTransferAttemptStore.load(getApplicationContext());
                if (latest != null && latest.id.equals(submittedAttempt.id)
                        && (latest.status == NftTransferCoordinator.Status.SUBMITTING
                        || latest.status == NftTransferCoordinator.Status.UNKNOWN)) {
                    NftTransferAttemptStore.save(getApplicationContext(), updated);
                }
            } catch (RuntimeException ignored) {
            }
            runOnUiThread(() -> {
                if (destroyed || request != generation) return;
                completed = true;
                handoffStarted = false;
                busy = false;
                closeScenario();
                attempt = updated;
                NftTransferAttemptStore.save(this, attempt);
                showReview(fresh);
                renderStatus();
            });
        });
    }

    private void checkStatus() {
        if (checking || destroyed || attempt == null || attempt.signature.isEmpty()) return;
        checking = true;
        int request = ++generation;
        NftTransferAttemptStore.Attempt checkingAttempt = attempt;
        checkButton.setEnabled(false);
        status.setText(NftTransferText.text(this, NftTransferText.LOADING));
        executor.execute(() -> {
            SolanaNftTransferVerifier.Result result = SolanaNftTransferVerifier.verify(
                    checkingAttempt.signature, checkingAttempt.preflight(), SolanaRpc::request);
            runOnUiThread(() -> {
                if (destroyed || request != generation || attempt != checkingAttempt) return;
                checking = false;
                switch (result.status) {
                    case FINALIZED:
                        attempt.status = NftTransferCoordinator.Status.FINALIZED;
                        NftCache.clear(this, attempt.source);
                        break;
                    case CONFIRMED:
                        attempt.status = NftTransferCoordinator.Status.CONFIRMED;
                        break;
                    case PENDING:
                        attempt.status = NftTransferCoordinator.Status.PENDING;
                        break;
                    case FAILED:
                        attempt.status = NftTransferCoordinator.Status.FAILED;
                        break;
                    case EXPIRED:
                        attempt.status = NftTransferCoordinator.Status.EXPIRED;
                        break;
                    case MISMATCH:
                        attempt.status = NftTransferCoordinator.Status.MISMATCH;
                        break;
                    default:
                        attempt.status = NftTransferCoordinator.Status.UNKNOWN;
                }
                NftTransferAttemptStore.save(this, attempt);
                renderStatus();
            });
        });
    }

    private void showForm() {
        if (attempt != null && attempt.status != NftTransferCoordinator.Status.REVIEW
                && attempt.status != NftTransferCoordinator.Status.REJECTED
                && attempt.status != NftTransferCoordinator.Status.CANCELLED) return;
        review.setVisibility(View.GONE);
        form.setVisibility(View.VISIBLE);
        reason.setText("");
        status.setText("");
    }

    private void showRejection(NftTransfer.Rejection rejection) {
        status.setText(NftTransferText.text(this, NftTransferText.REJECTED));
        reason.setText(NftTransferText.rejection(this,
                rejection == null ? NftTransfer.Rejection.RPC : rejection));
    }

    private void renderStatus() {
        if (status == null || reason == null) return;
        checkButton.setVisibility(View.GONE);
        solscanButton.setVisibility(View.GONE);
        signatureView.setVisibility(View.GONE);
        if (attempt == null) return;
        int label = NftTransferText.UNKNOWN;
        switch (attempt.status) {
            case REVIEW:
                status.setText("");
                reason.setText(attempt.rejection == null ? ""
                        : NftTransferText.rejection(this, attempt.rejection));
                break;
            case SUBMITTING: label = NftTransferText.LOADING; break;
            case SUBMITTED: label = NftTransferText.SUBMITTED; break;
            case CANCELLED: label = NftTransferText.CANCELLED; break;
            case REJECTED: label = NftTransferText.REJECTED; break;
            case PENDING: label = NftTransferText.PENDING; break;
            case CONFIRMED: label = NftTransferText.CONFIRMED; break;
            case FINALIZED: label = NftTransferText.FINALIZED; break;
            case FAILED: label = NftTransferText.FAILED; break;
            case EXPIRED: label = NftTransferText.EXPIRED; break;
            case MISMATCH: label = NftTransferText.MISMATCH; break;
            default: label = NftTransferText.UNKNOWN;
        }
        if (attempt.status != NftTransferCoordinator.Status.REVIEW) status.setText(NftTransferText.text(this, label));
        if (attempt.status == NftTransferCoordinator.Status.CANCELLED
                && attempt.rejection == NftTransfer.Rejection.OWNER_CHANGED) {
            reason.setText(NftTransferText.text(this, NftTransferText.WRONG_ACCOUNT));
        } else if (attempt.rejection != null) {
            reason.setText(NftTransferText.rejection(this, attempt.rejection));
        } else if (attempt.status != NftTransferCoordinator.Status.REVIEW) {
            reason.setText("");
        }
        if (!attempt.signature.isEmpty()) {
            signatureView.setText(NftTransferText.text(this, NftTransferText.SIGNATURE)
                    + "\n" + attempt.signature);
            signatureView.setVisibility(View.VISIBLE);
            solscanButton.setVisibility(View.VISIBLE);
            if (attempt.status != NftTransferCoordinator.Status.FINALIZED) {
                checkButton.setVisibility(View.VISIBLE);
                checkButton.setEnabled(!checking);
            }
        }
        if (confirmButton != null) {
            boolean editable = attempt.status == NftTransferCoordinator.Status.REVIEW;
            confirmButton.setVisibility(editable ? View.VISIBLE : View.GONE);
            confirmButton.setEnabled(editable && !busy);
        }
    }

    private void addDetail(LinearLayout card, int label, String value) {
        card.addView(AppUi.sectionHeading(this, NftTransferText.text(this, label)));
        TextView view = AppUi.text(this, value, 14, ThemeStore.text(this));
        view.setTextIsSelectable(true);
        card.addView(view);
    }

    private Button button(int label) {
        Button button = new Button(this);
        button.setText(NftTransferText.text(this, label));
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        button.setMinHeight(AppUi.dp(this, 48));
        return button;
    }

    private void markUnknown() {
        if (attempt == null) return;
        attempt.status = NftTransferCoordinator.Status.UNKNOWN;
        NftTransferAttemptStore.save(this, attempt);
    }

    private void closeScenario() {
        if (scenario == null) return;
        try {
            scenario.close().get(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        scenario = null;
    }

    private void navigateBack() {
        if (review != null && review.getVisibility() == View.VISIBLE && attempt != null
                && attempt.status == NftTransferCoordinator.Status.REVIEW) showForm();
        else finish();
    }

    @Override public void onBackPressed() {
        navigateBack();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_WALLET && handoffStarted && !completed && !destroyed) {
            generation++;
            busy = false;
            handoffStarted = false;
            completed = true;
            markUnknown();
            closeScenario();
            renderStatus();
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (recipientInput != null) {
            outState.putString(STATE_RECIPIENT, recipientInput.getText().toString());
            outState.putBoolean(STATE_ACK, suspiciousAck != null && suspiciousAck.isChecked());
        }
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        generation++;
        if (handoffStarted && !completed) markUnknown();
        closeScenario();
        executor.shutdownNow();
        super.onDestroy();
    }
}
