package eu.neincoin.app;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;

import eu.neincoin.app.billing.io.BillingShare;

public final class ReceivePaymentActivity extends BaseActivity {
    static final String EXTRA_ADDRESS = "eu.neincoin.app.extra.RECEIVE_ADDRESS";

    private Spinner addressInput;
    private Spinner assetInput;
    private ArrayList<String> walletAddresses = new ArrayList<>();
    private EditText amountInput;
    private EditText labelInput;
    private EditText messageInput;
    private ImageView qrView;
    private TextView uriView;
    private TextView status;
    private Button shareButton;
    private Bitmap qrBitmap;
    private String paymentUri = "";
    private String paymentReference = "";

    static Intent intent(Context context, String address) {
        return new Intent(context, ReceivePaymentActivity.class).putExtra(EXTRA_ADDRESS, address);
    }

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) paymentReference = savedInstanceState.getString("paymentReference", "");
        if (paymentReference.isEmpty()) paymentReference = InvoicePaymentSupport.newPaymentReference();
        ThemeStore.applyWindow(this);
        BillingShare.clear(this);

        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        top.addView(AppUi.heading(this, LanguageStore.text(this, LanguageStore.RECEIVE_PAYMENT)),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8), AppUi.dp(this, 16), AppUi.dp(this, 16));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        android.content.SharedPreferences preferences = WalletBalances.preferences(this);
        walletAddresses = WalletBalances.allAddresses(preferences);
        if (walletAddresses.isEmpty()) {
            content.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.NO_WALLET_ADDRESSES),
                    16, ThemeStore.muted(this)));
            return;
        }

        ArrayList<String> displayAddresses = new ArrayList<>();
        for (String address : walletAddresses) {
            displayAddresses.add(WalletBalances.displayName(preferences, address,
                    WalletActivity.shortAddress(address)));
        }
        LinearLayout card = AppUi.card(this);
        content.addView(card);
        card.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.ADDRESS)));
        addressInput = spinner(displayAddresses);
        card.addView(addressInput, new LinearLayout.LayoutParams(-1, -2));
        String requestedAddress = getIntent().getStringExtra(EXTRA_ADDRESS);
        int requestedIndex = requestedAddress == null ? -1 : walletAddresses.indexOf(requestedAddress);
        if (requestedIndex >= 0) addressInput.setSelection(requestedIndex);

        card.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.ASSET)));
        ArrayList<String> assets = new ArrayList<>();
        assets.add("SOL");
        assets.add("N€IN");
        assetInput = spinner(assets);
        card.addView(assetInput, new LinearLayout.LayoutParams(-1, -2));

        amountInput = input(LanguageStore.AMOUNT_OPTIONAL, 40);
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        card.addView(amountInput, new LinearLayout.LayoutParams(-1, -2));
        labelInput = input(LanguageStore.LABEL_OPTIONAL, 64);
        card.addView(labelInput, new LinearLayout.LayoutParams(-1, -2));
        messageInput = input(LanguageStore.MESSAGE_OPTIONAL, 256);
        card.addView(messageInput, new LinearLayout.LayoutParams(-1, -2));

        qrView = new ImageView(this);
        qrView.setContentDescription(LanguageStore.text(this, LanguageStore.RECEIVE_PAYMENT));
        qrView.setBackgroundColor(android.graphics.Color.WHITE);
        int qrPadding = AppUi.dp(this, 8);
        qrView.setPadding(qrPadding, qrPadding, qrPadding, qrPadding);
        LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 320));
        qrParams.setMargins(0, AppUi.dp(this, 16), 0, 0);
        card.addView(qrView, qrParams);
        uriView = AppUi.text(this, "", 13, ThemeStore.muted(this));
        uriView.setTextIsSelectable(true);
        uriView.setPadding(0, AppUi.dp(this, 16), 0, 0);
        card.addView(uriView);
        status = AppUi.text(this, "", 14, ThemeStore.muted(this));
        card.addView(status);
        Button copyButton = actionButton(LanguageStore.COPY_PAYMENT_LINK);
        copyButton.setOnClickListener(view -> copyPaymentLink());
        card.addView(copyButton);
        shareButton = actionButton(LanguageStore.SHARE_PAYMENT);
        shareButton.setOnClickListener(view -> sharePayment());
        card.addView(shareButton);

        if (savedInstanceState != null) {
            String savedAddress = savedInstanceState.getString("address", "");
            int savedAddressIndex = walletAddresses.indexOf(savedAddress);
            if (savedAddressIndex >= 0) addressInput.setSelection(savedAddressIndex);
            assetInput.setSelection(savedInstanceState.getInt("asset", 0) == 1 ? 1 : 0);
            amountInput.setText(savedInstanceState.getString("amount", ""));
            labelInput.setText(savedInstanceState.getString("label", ""));
            messageInput.setText(savedInstanceState.getString("message", ""));
        }

        AdapterView.OnItemSelectedListener selectionListener = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                renderPayment();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {
                renderPayment();
            }
        };
        addressInput.setOnItemSelectedListener(selectionListener);
        assetInput.setOnItemSelectedListener(selectionListener);
        TextWatcher textWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}

            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                renderPayment();
            }

            @Override public void afterTextChanged(Editable value) {}
        };
        amountInput.addTextChangedListener(textWatcher);
        labelInput.addTextChangedListener(textWatcher);
        messageInput.addTextChangedListener(textWatcher);
        renderPayment();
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
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 48));
        params.setMargins(0, AppUi.dp(this, 16), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private void renderPayment() {
        if (shareButton == null) return;
        try {
            String address = walletAddresses.get(addressInput.getSelectedItemPosition());
            SolanaPay.Asset asset = assetInput.getSelectedItemPosition() == 1
                    ? SolanaPay.Asset.NEIN : SolanaPay.Asset.SOL;
            paymentUri = SolanaPay.createUri(address, asset, amountInput.getText().toString(),
                    labelInput.getText().toString(), messageInput.getText().toString(), paymentReference);
            qrBitmap = SolanaPay.qrBitmap(paymentUri, 768);
            qrView.setImageBitmap(qrBitmap);
            uriView.setText(paymentUri);
            status.setText("");
            shareButton.setEnabled(true);
        } catch (IllegalArgumentException error) {
            paymentUri = "";
            qrBitmap = null;
            qrView.setImageDrawable(null);
            uriView.setText("");
            status.setText(LanguageStore.text(this, LanguageStore.INVALID_AMOUNT));
            shareButton.setEnabled(false);
        } catch (Exception error) {
            paymentUri = "";
            qrBitmap = null;
            qrView.setImageDrawable(null);
            uriView.setText("");
            status.setText(LanguageStore.text(this, LanguageStore.PAYMENT_SHARE_FAILED));
            shareButton.setEnabled(false);
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putString("paymentReference", paymentReference);
        if (addressInput != null && addressInput.getSelectedItemPosition() >= 0
                && addressInput.getSelectedItemPosition() < walletAddresses.size()) {
            outState.putString("address", walletAddresses.get(addressInput.getSelectedItemPosition()));
        }
        if (assetInput != null) outState.putInt("asset", assetInput.getSelectedItemPosition());
        if (amountInput != null) outState.putString("amount", amountInput.getText().toString());
        if (labelInput != null) outState.putString("label", labelInput.getText().toString());
        if (messageInput != null) outState.putString("message", messageInput.getText().toString());
        super.onSaveInstanceState(outState);
    }

    private void copyPaymentLink() {
        if (paymentUri.isEmpty()) return;
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) throw new IllegalStateException("Clipboard unavailable");
            clipboard.setPrimaryClip(ClipData.newPlainText(
                    LanguageStore.text(this, LanguageStore.COPY_PAYMENT_LINK), paymentUri));
            status.setText(LanguageStore.text(this, LanguageStore.PAYMENT_LINK_COPIED));
        } catch (RuntimeException error) {
            status.setText(LanguageStore.text(this, LanguageStore.PAYMENT_SHARE_FAILED));
        }
    }

    private void sharePayment() {
        if (qrBitmap == null || paymentUri.isEmpty()) return;
        File source = null;
        try {
            source = File.createTempFile("solana-pay-", ".png", getCacheDir());
            try (FileOutputStream output = new FileOutputStream(source)) {
                if (!qrBitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw new IOException("Cannot encode payment QR");
                }
            }
            Uri contentUri = BillingShare.uriForFile(this, source);
            Intent share = new Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, contentUri)
                    .putExtra(Intent.EXTRA_TEXT, paymentUri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            share.setClipData(ClipData.newRawUri("Solana Pay", contentUri));
            startActivity(Intent.createChooser(share, LanguageStore.text(this, LanguageStore.SHARE_PAYMENT))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (IOException | ActivityNotFoundException error) {
            status.setText(LanguageStore.text(this, LanguageStore.PAYMENT_SHARE_FAILED));
        } finally {
            if (source != null) source.delete();
        }
    }
}
