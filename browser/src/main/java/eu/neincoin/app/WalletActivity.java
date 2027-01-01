package eu.neincoin.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.solana.mobilewalletadapter.clientlib.protocol.MobileWalletAdapterClient;
import com.solana.mobilewalletadapter.clientlib.scenario.LocalAssociationIntentCreator;
import com.solana.mobilewalletadapter.clientlib.scenario.LocalAssociationScenario;
import com.solana.mobilewalletadapter.clientlib.scenario.Scenario;
import com.solana.mobilewalletadapter.common.ProtocolContract;

import java.math.BigDecimal;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class WalletActivity extends BaseActivity {
    private static final int REQUEST_WALLET = 41;
    private static final String ADDRESS = "address";
    private static final String AUTH_TOKEN = "auth-token";
    private static final String WALLET_URI = "wallet-uri";
    private static final String PUMP_ADDRESS = "pump-address";
    private static final String PHANTOM_CARD = "phantom";
    private static final String PUMP_CARD = "pump";
    private static final String STATE_COLLAPSED = "collapsed-cards";
    private static final String STATE_PUMP_EDITING = "pump-editing";
    private static final String STATE_PUMP_DRAFT = "pump-draft";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService nftExecutor = Executors.newFixedThreadPool(2);
    private final ExecutorService rateExecutor = Executors.newSingleThreadExecutor();
    private final ArrayList<ExtraWalletCard> extraCards = new ArrayList<>();
    private final HashSet<String> extraBusy = new HashSet<>();
    private final HashSet<String> collapsedCards = new HashSet<>();
    private final HashMap<String, TextView> cardArrows = new HashMap<>();
    private final HashMap<String, TextView> cardTitles = new HashMap<>();
    private final HashMap<String, TextView> cardAddresses = new HashMap<>();
    private final HashMap<String, LinearLayout> cardDetails = new HashMap<>();
    private final HashMap<String, TextView> cardSolFiats = new HashMap<>();
    private final HashMap<String, TextView> cardNeinFiats = new HashMap<>();
    private final HashMap<String, TextView> cardRateStatuses = new HashMap<>();
    private final HashMap<String, Button> cardRateRetries = new HashMap<>();
    private SharedPreferences preferences;
    private LocalAssociationScenario scenario;
    private InvoiceRateService.Provider rateProvider;
    private RateQuotes rateQuotes;
    private String displayedRateCurrency = "";
    private String requestedRateCurrency = "";
    private int rateGeneration;
    private boolean ratesLoading;
    private boolean destroyed;
    private boolean busy;
    private boolean pumpBusy;
    private boolean pumpEditing;
    private boolean completed;
    private TextView status;
    private TextView addressView;
    private TextView solView;
    private TextView neinView;
    private TextView phantomHeaderNein;
    private ImageButton balancePrivacyButton;
    private Button connectButton;
    private Button refreshButton;
    private Button receiveButton;
    private Button phantomNftButton;
    private Button phantomRenameButton;
    private Button phantomHistoryButton;
    private Button phantomSendButton;
    private ProgressBar progress;
    private TextView pumpAddressView;
    private EditText pumpInput;
    private TextView pumpStatus;
    private TextView pumpSolView;
    private TextView pumpNeinView;
    private TextView pumpHeaderNein;
    private Button pumpEditButton;
    private Button pumpSaveButton;
    private Button pumpCancelButton;
    private Button pumpRefreshButton;
    private Button pumpRemoveButton;
    private Button pumpReceiveButton;
    private Button pumpNftButton;
    private Button pumpRenameButton;
    private Button pumpHistoryButton;
    private Button pumpSendButton;
    private ProgressBar pumpProgress;
    private LinearLayout extraContainer;

    private static final class ExtraWalletCard {
        String address;
        TextView status;
        TextView sol;
        TextView nein;
        TextView headerNein;
        ProgressBar progress;
        Button refresh;
        Button remove;
    }

    static final class RateQuotes {
        InvoiceRateService.Quote sol;
        InvoiceRateService.Quote nein;
    }

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        preferences = WalletBalances.preferences(this);
        rateProvider = new InvoiceRateService(this)::quoteWithFallback;
        restoreState(savedInstanceState);

        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        TextView heading = AppUi.heading(this, LanguageStore.text(this, LanguageStore.WALLET));
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        balancePrivacyButton = AppUi.iconButton(this, R.drawable.ic_eye, "");
        balancePrivacyButton.setOnClickListener(view -> {
            BalancePrivacyStore.toggle(this);
            renderBalancePrivacy();
        });
        top.addView(balancePrivacyButton);
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8), AppUi.dp(this, 16), AppUi.dp(this, 16));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout phantomDetails = AppUi.vertical(this);
        status = AppUi.text(this, "", 17, ThemeStore.text(this));
        phantomDetails.addView(status);
        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        phantomDetails.addView(progress);
        phantomDetails.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.ADDRESS)));
        addressView = AppUi.text(this, "", 14, ThemeStore.muted(this));
        addressView.setTextIsSelectable(true);
        phantomDetails.addView(addressView);
        phantomDetails.addView(balanceRow("SOL"));
        solView = balanceValue(phantomDetails);
        phantomDetails.addView(balanceRow("N€IN"));
        neinView = balanceValue(phantomDetails);
        addRateViews(PHANTOM_CARD, phantomDetails);
        connectButton = primaryActionButton(LanguageStore.CONNECT);
        connectButton.setOnClickListener(view -> {
            if (connected()) disconnectWallet();
            else connectWallet();
        });
        phantomDetails.addView(connectButton);
        phantomRenameButton = actionButton(LanguageStore.RENAME_WALLET);
        phantomRenameButton.setOnClickListener(view -> showRenameWalletDialog(
                preferences.getString(ADDRESS, ""), "Phantom", PHANTOM_CARD));
        refreshButton = actionButton(LanguageStore.REFRESH);
        refreshButton.setOnClickListener(view -> {
            loadBalances();
            loadNftCount(preferences.getString(ADDRESS, ""), phantomNftButton);
            loadRates();
        });
        phantomDetails.addView(actionRow(phantomRenameButton, refreshButton));
        receiveButton = actionButton(LanguageStore.RECEIVE_PAYMENT);
        receiveButton.setOnClickListener(view -> openReceivePayment(preferences.getString(ADDRESS, "")));
        phantomNftButton = nftButton(preferences.getString(ADDRESS, ""));
        phantomDetails.addView(actionRow(receiveButton, phantomNftButton));
        phantomHistoryButton = actionButton(LanguageStore.WALLET_HISTORY);
        phantomHistoryButton.setOnClickListener(view -> openHistory(preferences.getString(ADDRESS, "")));
        phantomSendButton = actionButton(LanguageStore.SEND_PAYMENT);
        phantomSendButton.setOnClickListener(view -> openSend(preferences.getString(ADDRESS, "")));
        phantomDetails.addView(actionRow(phantomHistoryButton, phantomSendButton));
        String phantomAddress = preferences.getString(ADDRESS, "");
        content.addView(collapsibleCard(WalletBalances.name(preferences, phantomAddress, "Phantom"),
                PHANTOM_CARD, phantomAddress, phantomDetails, phantomHeaderNein = headerBalance()));

        LinearLayout pumpDetails = AppUi.vertical(this);
        pumpDetails.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.PUMP_ADDRESS)));
        pumpAddressView = AppUi.text(this, "", 14, ThemeStore.text(this));
        pumpAddressView.setTextIsSelectable(true);
        pumpDetails.addView(pumpAddressView);
        pumpInput = new EditText(this);
        pumpInput.setHint(LanguageStore.text(this, LanguageStore.PUMP_ADDRESS_HINT));
        pumpInput.setTextColor(ThemeStore.text(this));
        pumpInput.setHintTextColor(ThemeStore.muted(this));
        pumpInput.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        pumpInput.setSingleLine(true);
        pumpInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        pumpDetails.addView(pumpInput, new LinearLayout.LayoutParams(-1, -2));
        pumpStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        pumpDetails.addView(pumpStatus);
        pumpProgress = new ProgressBar(this);
        pumpProgress.setVisibility(View.GONE);
        pumpDetails.addView(pumpProgress);
        pumpDetails.addView(balanceRow("SOL"));
        pumpSolView = balanceValue(pumpDetails);
        pumpDetails.addView(balanceRow("N€IN"));
        pumpNeinView = balanceValue(pumpDetails);
        addRateViews(PUMP_CARD, pumpDetails);
        pumpEditButton = actionButton(LanguageStore.EDIT_ADDRESS);
        pumpEditButton.setOnClickListener(view -> beginPumpEdit());
        pumpRefreshButton = actionButton(LanguageStore.REFRESH);
        pumpRefreshButton.setOnClickListener(view -> {
            loadPumpBalances();
            loadNftCount(pumpAddress(), pumpNftButton);
            loadRates();
        });
        pumpDetails.addView(actionRow(pumpEditButton, pumpRefreshButton));
        pumpRenameButton = actionButton(LanguageStore.RENAME_WALLET);
        pumpRenameButton.setOnClickListener(view -> showRenameWalletDialog(
                pumpAddress(), "Pump.fun", PUMP_CARD));
        pumpReceiveButton = actionButton(LanguageStore.RECEIVE_PAYMENT);
        pumpReceiveButton.setOnClickListener(view -> openReceivePayment(pumpAddress()));
        pumpDetails.addView(actionRow(pumpRenameButton, pumpReceiveButton));
        pumpSaveButton = actionButton(LanguageStore.SAVE_ADDRESS);
        pumpSaveButton.setOnClickListener(view -> savePumpAddress());
        pumpCancelButton = actionButton(LanguageStore.CANCEL);
        pumpCancelButton.setOnClickListener(view -> cancelPumpEdit());
        pumpDetails.addView(actionRow(pumpSaveButton, pumpCancelButton));
        pumpNftButton = nftButton(pumpAddress());
        pumpDetails.addView(pumpNftButton);
        pumpHistoryButton = actionButton(LanguageStore.WALLET_HISTORY);
        pumpHistoryButton.setOnClickListener(view -> openHistory(pumpAddress()));
        pumpSendButton = actionButton(LanguageStore.SEND_PAYMENT);
        pumpSendButton.setOnClickListener(view -> openSend(pumpAddress()));
        pumpDetails.addView(actionRow(pumpHistoryButton, pumpSendButton));
        pumpRemoveButton = destructiveButton(LanguageStore.REMOVE_ADDRESS);
        pumpRemoveButton.setOnClickListener(view -> removePumpAddress());
        pumpDetails.addView(pumpRemoveButton);
        content.addView(collapsibleCard(WalletBalances.name(preferences, pumpAddress(), "Pump.fun"),
                PUMP_CARD, pumpAddress(), pumpDetails, pumpHeaderNein = headerBalance()));

        extraContainer = AppUi.vertical(this);
        content.addView(extraContainer);
        Button scanButton = actionButton(LanguageStore.SCAN_SOLANA_PAY);
        scanButton.setOnClickListener(view -> startActivity(new Intent(this, SolanaPayScanActivity.class)));
        content.addView(scanButton);
        Button addWalletButton = actionButton(LanguageStore.ADD_WALLET);
        addWalletButton.setOnClickListener(view -> showAddWalletDialog());
        content.addView(addWalletButton);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        render();
        renderPump();
        renderExtraWallets();
        renderBalancePrivacy();
        if (connected()) loadBalances();
        if (!pumpAddress().isEmpty()) loadPumpBalances();
        for (String address : WalletBalances.extraAddresses(preferences)) loadExtraBalances(address);
        loadRates();
    }

    private void restoreState(Bundle savedInstanceState) {
        if (savedInstanceState == null) {
            collapsedCards.add(PUMP_CARD);
            for (String address : WalletBalances.extraAddresses(preferences)) {
                collapsedCards.add(extraCardKey(address));
            }
            return;
        }
        ArrayList<String> saved = savedInstanceState.getStringArrayList(STATE_COLLAPSED);
        if (saved != null) collapsedCards.addAll(saved);
        pumpEditing = savedInstanceState.getBoolean(STATE_PUMP_EDITING, false);
        String draft = savedInstanceState.getString(STATE_PUMP_DRAFT);
        if (draft != null) pumpInputDraft = draft;
    }

    private String pumpInputDraft;

    private TextView headerBalance() {
        TextView value = AppUi.text(this, "—", 17, ThemeStore.accent(this));
        value.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return value;
    }

    private LinearLayout collapsibleCard(String title, String key, String address,
                                         LinearLayout details, TextView headerNein) {
        LinearLayout card = AppUi.card(this);
        LinearLayout header = AppUi.horizontal(this);
        header.setMinimumHeight(AppUi.dp(this, 56));
        header.setClickable(true);
        header.setFocusable(true);
        header.setForeground(getDrawable(android.R.drawable.list_selector_background));
        TextView arrow = AppUi.text(this, "▸", 24, ThemeStore.accent(this));
        header.addView(arrow, new LinearLayout.LayoutParams(AppUi.dp(this, 32), -2));
        LinearLayout labels = AppUi.vertical(this);
        TextView titleView = AppUi.text(this, title, 18, ThemeStore.text(this));
        titleView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titleView.setMaxLines(1);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(titleView);
        TextView addressView = AppUi.text(this, shortAddress(address), 13, ThemeStore.muted(this));
        labels.addView(addressView);
        header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        headerNein.setText(cachedBalance(WalletBalances.nein(preferences, address), 6));
        header.addView(headerNein, new LinearLayout.LayoutParams(-2, -2));
        card.addView(header);
        card.addView(details);
        cardArrows.put(key, arrow);
        cardTitles.put(key, titleView);
        cardAddresses.put(key, addressView);
        cardDetails.put(key, details);
        header.setOnClickListener(view -> toggleCard(key));
        updateCollapsible(key);
        return card;
    }

    static String shortAddress(String address) {
        if (address == null || address.isEmpty()) return "—";
        if (address.length() <= 15) return address;
        return address.substring(0, 7) + "…" + address.substring(address.length() - 7);
    }

    boolean isCardCollapsed(String key) {
        return collapsedCards.contains(key);
    }

    void toggleCard(String key) {
        if (!collapsedCards.add(key)) collapsedCards.remove(key);
        updateCollapsible(key);
    }

    private void updateCollapsible(String key) {
        boolean collapsed = collapsedCards.contains(key);
        TextView arrow = cardArrows.get(key);
        LinearLayout details = cardDetails.get(key);
        if (arrow != null) arrow.setText(collapsed ? "▸" : "▾");
        if (details != null) details.setVisibility(collapsed ? View.GONE : View.VISIBLE);
    }

    private String extraCardKey(String address) {
        return "extra:" + address;
    }

    private void renderExtraWallets() {
        extraContainer.removeAllViews();
        extraCards.clear();
        cardArrows.keySet().removeIf(key -> key.startsWith("extra:"));
        cardTitles.keySet().removeIf(key -> key.startsWith("extra:"));
        cardAddresses.keySet().removeIf(key -> key.startsWith("extra:"));
        cardDetails.keySet().removeIf(key -> key.startsWith("extra:"));
        cardSolFiats.keySet().removeIf(key -> key.startsWith("extra:"));
        cardNeinFiats.keySet().removeIf(key -> key.startsWith("extra:"));
        cardRateStatuses.keySet().removeIf(key -> key.startsWith("extra:"));
        cardRateRetries.keySet().removeIf(key -> key.startsWith("extra:"));
        int index = 0;
        for (String address : WalletBalances.extraAddresses(preferences)) {
            index++;
            ExtraWalletCard card = new ExtraWalletCard();
            card.address = address;
            LinearLayout details = AppUi.vertical(this);
            TextView fullAddress = AppUi.text(this, address, 14, ThemeStore.muted(this));
            fullAddress.setTextIsSelectable(true);
            details.addView(fullAddress);
            card.status = AppUi.text(this, "", 14, ThemeStore.muted(this));
            details.addView(card.status);
            card.progress = new ProgressBar(this);
            card.progress.setVisibility(View.GONE);
            details.addView(card.progress);
            details.addView(balanceRow("SOL"));
            card.sol = balanceValue(details);
            card.sol.setText(cachedBalance(WalletBalances.sol(preferences, address), 9));
            details.addView(balanceRow("N€IN"));
            card.nein = balanceValue(details);
            card.nein.setText(cachedBalance(WalletBalances.nein(preferences, address), 6));
            addRateViews(extraCardKey(address), details);
            String defaultName = LanguageStore.text(this, LanguageStore.EXTRA_WALLET) + " " + index;
            Button rename = actionButton(LanguageStore.RENAME_WALLET);
            rename.setOnClickListener(clicked -> showRenameWalletDialog(
                    address, defaultName, extraCardKey(address)));
            card.refresh = actionButton(LanguageStore.REFRESH);
            details.addView(actionRow(rename, card.refresh));
            Button receive = actionButton(LanguageStore.RECEIVE_PAYMENT);
            receive.setOnClickListener(clicked -> openReceivePayment(address));
            Button nftButton = nftButton(address);
            details.addView(actionRow(receive, nftButton));
            Button history = actionButton(LanguageStore.WALLET_HISTORY);
            history.setOnClickListener(clicked -> openHistory(address));
            Button send = actionButton(LanguageStore.SEND_PAYMENT);
            send.setOnClickListener(clicked -> openSend(address));
            details.addView(actionRow(history, send));
            card.refresh.setOnClickListener(clicked -> {
                loadExtraBalances(address);
                loadNftCount(address, nftButton);
                loadRates();
            });
            card.remove = destructiveButton(LanguageStore.REMOVE_ADDRESS);
            card.remove.setOnClickListener(clicked -> removeExtraWallet(address));
            details.addView(card.remove);
            card.headerNein = headerBalance();
            extraContainer.addView(collapsibleCard(WalletBalances.name(preferences, address, defaultName),
                    extraCardKey(address), address, details, card.headerNein));
            extraCards.add(card);
            setExtraBusy(address, extraBusy.contains(address));
        }
        renderRateState();
    }

    private TextView balanceValue(LinearLayout details) {
        return (TextView) ((LinearLayout) details.getChildAt(details.getChildCount() - 1)).getChildAt(1);
    }

    private String cachedBalance(String value, int decimals) {
        if (value == null || value.isEmpty()) return "—";
        try {
            return displayBalance(format(new BigDecimal(value), decimals));
        } catch (NumberFormatException error) {
            return "—";
        }
    }

    private String displayBalance(String value) {
        if (value == null || "—".equals(value)) return "—";
        if (walletLocked()) return "•••";
        if (BalancePrivacyStore.isHidden(this)) return "••••";
        return value;
    }

    private boolean walletLocked() {
        return (BiometricLockStore.isEnabled(this, BiometricLockStore.APP)
                && !BiometricLockStore.isUnlocked(BiometricLockStore.APP))
                || (BiometricLockStore.isEnabled(this, BiometricLockStore.WALLET)
                && !BiometricLockStore.isUnlocked(BiometricLockStore.WALLET));
    }

    private void renderBalancePrivacy() {
        boolean hidden = BalancePrivacyStore.isHidden(this);
        balancePrivacyButton.setImageResource(hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye);
        balancePrivacyButton.setContentDescription(LanguageStore.text(this,
                hidden ? LanguageStore.SHOW_BALANCES : LanguageStore.HIDE_BALANCES));
        String phantomAddress = preferences.getString(ADDRESS, "");
        solView.setText(cachedBalance(WalletBalances.sol(preferences, phantomAddress), 9));
        neinView.setText(cachedBalance(WalletBalances.nein(preferences, phantomAddress), 6));
        phantomHeaderNein.setText(cachedBalance(WalletBalances.nein(preferences, phantomAddress), 6));
        String pumpAddress = pumpAddress();
        pumpSolView.setText(cachedBalance(WalletBalances.sol(preferences, pumpAddress), 9));
        pumpNeinView.setText(cachedBalance(WalletBalances.nein(preferences, pumpAddress), 6));
        pumpHeaderNein.setText(cachedBalance(WalletBalances.nein(preferences, pumpAddress), 6));
        for (ExtraWalletCard card : extraCards) {
            card.sol.setText(cachedBalance(WalletBalances.sol(preferences, card.address), 9));
            card.nein.setText(cachedBalance(WalletBalances.nein(preferences, card.address), 6));
            card.headerNein.setText(cachedBalance(WalletBalances.nein(preferences, card.address), 6));
        }
        renderRateState();
    }

    private void addRateViews(String key, LinearLayout details) {
        cardSolFiats.put(key, addRateValue(details, "SOL"));
        cardNeinFiats.put(key, addRateValue(details, "N€IN"));
        TextView rateStatus = AppUi.text(this, "", 13, ThemeStore.muted(this));
        details.addView(rateStatus);
        cardRateStatuses.put(key, rateStatus);
        Button retry = actionButton(LanguageStore.RATE_RETRY);
        retry.setVisibility(View.GONE);
        retry.setOnClickListener(view -> loadRates());
        details.addView(retry);
        cardRateRetries.put(key, retry);
    }

    private TextView addRateValue(LinearLayout details, String symbol) {
        LinearLayout row = AppUi.horizontal(this);
        TextView label = AppUi.text(this, symbol, 13, ThemeStore.muted(this));
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = AppUi.text(this, "—", 13, ThemeStore.muted(this));
        row.addView(value);
        details.addView(row);
        return value;
    }

    static RateQuotes sharedRateQuotes(InvoiceRateService.Provider provider, String currency) {
        RateQuotes result = new RateQuotes();
        try {
            result.sol = provider.quote("SOL", currency);
        } catch (Exception ignored) {
        }
        try {
            result.nein = provider.quote("NEIN", currency);
        } catch (Exception ignored) {
        }
        return result;
    }

    static String formatFiatValue(String savedBalance, InvoiceRateService.Quote quote, Locale locale) {
        BigDecimal balance = parseBalance(savedBalance);
        if (balance == null || quote == null || quote.rate == null || quote.rate.signum() <= 0) return null;
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMaximumFractionDigits(2);
        format.setMinimumFractionDigits(0);
        return "≈ " + format.format(balance.multiply(quote.rate)) + " " + quote.currency;
    }

    private static BigDecimal parseBalance(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            BigDecimal balance = new BigDecimal(value);
            return balance.signum() < 0 ? null : balance;
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private void loadRates() {
        if (destroyed) return;
        String currency = DisplayCurrencyStore.get(this);
        if (WalletBalances.allAddresses(preferences).isEmpty()) {
            rateGeneration++;
            ratesLoading = false;
            rateQuotes = null;
            displayedRateCurrency = currency;
            renderRateState();
            return;
        }
        if (ratesLoading && currency.equals(requestedRateCurrency)) return;
        int request = ++rateGeneration;
        ratesLoading = true;
        requestedRateCurrency = currency;
        renderRateState();
        InvoiceRateService.Provider provider = rateProvider;
        rateExecutor.execute(() -> {
            RateQuotes quotes = sharedRateQuotes(provider, currency);
            runOnUiThread(() -> {
                if (destroyed || request != rateGeneration) return;
                ratesLoading = false;
                rateQuotes = quotes;
                displayedRateCurrency = currency;
                renderRateState();
            });
        });
    }

    private void renderRateState() {
        for (TextView value : cardSolFiats.values()) value.setText("—");
        for (TextView value : cardNeinFiats.values()) value.setText("—");
        for (TextView value : cardRateStatuses.values()) value.setText("");
        for (Button retry : cardRateRetries.values()) retry.setVisibility(View.GONE);
        boolean hasDisplayedQuotes = rateQuotes != null && displayedRateCurrency.equals(
                DisplayCurrencyStore.get(this));
        for (String address : WalletBalances.allAddresses(preferences)) {
            String key = cardKey(address);
            TextView solFiat = cardSolFiats.get(key);
            TextView neinFiat = cardNeinFiats.get(key);
            if (solFiat == null || neinFiat == null) continue;
            String savedSol = WalletBalances.sol(preferences, address);
            String savedNein = WalletBalances.nein(preferences, address);
            BigDecimal solBalance = parseBalance(savedSol);
            BigDecimal neinBalance = parseBalance(savedNein);
            InvoiceRateService.Quote sol = hasDisplayedQuotes ? rateQuotes.sol : null;
            InvoiceRateService.Quote nein = hasDisplayedQuotes ? rateQuotes.nein : null;
            solFiat.setText(rateValue(savedSol, sol, solBalance));
            neinFiat.setText(rateValue(savedNein, nein, neinBalance));
            TextView rateStatus = cardRateStatuses.get(key);
            Button retry = cardRateRetries.get(key);
            if (walletLocked() || BalancePrivacyStore.isHidden(this)) continue;
            if (solBalance == null && neinBalance == null) continue;
            if (ratesLoading) {
                if (rateStatus != null) {
                    rateStatus.setText(LanguageStore.text(this, LanguageStore.RATE_LOADING));
                }
                continue;
            }
            if (!hasDisplayedQuotes) continue;
            boolean missing = (solBalance != null && sol == null) || (neinBalance != null && nein == null);
            boolean stale = (solBalance != null && sol != null && sol.stale)
                    || (neinBalance != null && nein != null && nein.stale);
            if (rateStatus != null) {
                if (missing) {
                    rateStatus.setText(LanguageStore.text(this, LanguageStore.RATE_ERROR));
                } else if (stale) {
                    long timestamp = staleTimestamp(solBalance != null, neinBalance != null, sol, nein);
                    String formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT,
                            new Locale(LanguageStore.get(this))).format(new Date(timestamp));
                    rateStatus.setText(String.format(Locale.ROOT,
                            LanguageStore.text(this, LanguageStore.RATE_STALE), formatted));
                }
            }
            if (retry != null && (missing || stale)) retry.setVisibility(View.VISIBLE);
        }
    }

    private String rateValue(String savedBalance, InvoiceRateService.Quote quote, BigDecimal balance) {
        if (balance == null) return "—";
        if (walletLocked() || BalancePrivacyStore.isHidden(this)) return displayBalance("0");
        String value = formatFiatValue(savedBalance, quote, new Locale(LanguageStore.get(this)));
        if (value != null) return value;
        if (ratesLoading) return "≈ … " + requestedRateCurrency;
        return "—";
    }

    private static long staleTimestamp(boolean needsSol, boolean needsNein,
                                       InvoiceRateService.Quote sol, InvoiceRateService.Quote nein) {
        long timestamp = Long.MAX_VALUE;
        if (needsSol && sol != null && sol.stale) timestamp = Math.min(timestamp, sol.timestamp);
        if (needsNein && nein != null && nein.stale) timestamp = Math.min(timestamp, nein.timestamp);
        return timestamp == Long.MAX_VALUE ? 0L : timestamp;
    }

    private String cardKey(String address) {
        if (address.equals(preferences.getString(ADDRESS, ""))) return PHANTOM_CARD;
        if (address.equals(pumpAddress())) return PUMP_CARD;
        return extraCardKey(address);
    }

    private Button nftButton(String address) {
        Button button = actionButton(LanguageStore.NFT_GALLERY);
        button.setOnClickListener(view -> openNftGallery(address));
        loadNftCount(address, button);
        return button;
    }

    private void openNftGallery(String address) {
        if (Base58.isSolanaAddress(address)) startActivity(NftGalleryActivity.intent(this, address));
    }

    private void loadNftCount(String address, Button button) {
        if (button == null) return;
        button.setText(LanguageStore.text(this, LanguageStore.NFT_GALLERY));
        if (!Base58.isSolanaAddress(address)) {
            button.setEnabled(false);
            return;
        }
        button.setEnabled(true);
        int cachedTotal = NftCache.cachedTotal(this, address);
        if (cachedTotal >= 0) {
            button.setText(String.format(Locale.ROOT,
                    LanguageStore.text(this, LanguageStore.NFT_GALLERY_COUNT), cachedTotal));
        }
        nftExecutor.execute(() -> {
            try {
                SolanaNfts.Page page = SolanaNfts.load(address, 1);
                try {
                    NftCache.save(getApplicationContext(), address, page);
                } catch (Exception ignored) {
                }
                runOnUiThread(() -> {
                    if (destroyed) return;
                    button.setText(String.format(Locale.ROOT,
                            LanguageStore.text(this, LanguageStore.NFT_GALLERY_COUNT), page.total));
                });
            } catch (Exception ignored) {
            }
        });
    }

    AlertDialog showAddWalletDialog() {
        LinearLayout wrapper = AppUi.vertical(this);
        wrapper.setPadding(AppUi.dp(this, 20), 0, AppUi.dp(this, 20), 0);
        EditText input = new EditText(this);
        input.setHint(LanguageStore.text(this, LanguageStore.SOLANA_ADDRESS_HINT));
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        wrapper.addView(input, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(LanguageStore.text(this, LanguageStore.ADD_WALLET))
                .setView(wrapper)
                .setNegativeButton(LanguageStore.text(this, LanguageStore.CANCEL), null)
                .setPositiveButton(LanguageStore.text(this, LanguageStore.ADD_WALLET), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String address = input.getText().toString().trim();
                    if (!Base58.isSolanaAddress(address)) {
                        input.setError(LanguageStore.text(this, LanguageStore.INVALID_SOLANA_ADDRESS));
                        return;
                    }
                    if (WalletBalances.contains(preferences, address)) {
                        input.setError(LanguageStore.text(this, LanguageStore.DUPLICATE_ADDRESS));
                        return;
                    }
                    ArrayList<String> addresses = WalletBalances.extraAddresses(preferences);
                    addresses.add(address);
                    WalletBalances.saveExtraAddresses(preferences, addresses);
                    collapsedCards.remove(extraCardKey(address));
                    dialog.dismiss();
                    renderExtraWallets();
                    loadExtraBalances(address);
                    loadRates();
                }));
        dialog.show();
        return dialog;
    }

    AlertDialog showRenameWalletDialog(String address, String defaultName, String cardKey) {
        if (!Base58.isSolanaAddress(address)) return null;
        LinearLayout wrapper = AppUi.vertical(this);
        wrapper.setPadding(AppUi.dp(this, 20), 0, AppUi.dp(this, 20), 0);
        EditText input = new EditText(this);
        input.setHint(LanguageStore.text(this, LanguageStore.WALLET_NAME_HINT));
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        input.setText(WalletBalances.name(preferences, address, defaultName));
        wrapper.addView(input, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(LanguageStore.text(this, LanguageStore.RENAME_WALLET))
                .setView(wrapper)
                .setNegativeButton(LanguageStore.text(this, LanguageStore.CANCEL), null)
                .setPositiveButton(LanguageStore.text(this, LanguageStore.SAVE_NAME), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        input.setError(LanguageStore.text(this, LanguageStore.WALLET_NAME_EMPTY));
                        return;
                    }
                    WalletBalances.setName(preferences, address, name);
                    TextView title = cardTitles.get(cardKey);
                    if (title != null) title.setText(WalletBalances.name(preferences, address, defaultName));
                    dialog.dismiss();
                }));
        dialog.show();
        return dialog;
    }

    AlertDialog removeExtraWallet(String address) {
        return showRemoveAddressDialog(address, () -> {
            WalletBalances.removeExtra(preferences, address);
            NftCache.clear(this, address);
            SolanaHistory.clearCache(this, address);
            collapsedCards.remove(extraCardKey(address));
            renderExtraWallets();
        });
    }

    private AlertDialog showRemoveAddressDialog(String address, Runnable remove) {
        String message = String.format(Locale.ROOT,
                LanguageStore.text(this, LanguageStore.REMOVE_ADDRESS_CONFIRMATION), address);
        return new AlertDialog.Builder(this)
                .setTitle(LanguageStore.text(this, LanguageStore.REMOVE_ADDRESS))
                .setMessage(message)
                .setNegativeButton(LanguageStore.text(this, LanguageStore.CANCEL), null)
                .setPositiveButton(LanguageStore.text(this, LanguageStore.REMOVE_ADDRESS),
                        (dialog, which) -> remove.run())
                .show();
    }

    private ExtraWalletCard findExtraCard(String address) {
        for (ExtraWalletCard card : extraCards) {
            if (card.address.equals(address)) return card;
        }
        return null;
    }

    private void setExtraBusy(String address, boolean value) {
        if (value) extraBusy.add(address);
        else extraBusy.remove(address);
        ExtraWalletCard card = findExtraCard(address);
        if (card == null) return;
        card.progress.setVisibility(value ? View.VISIBLE : View.GONE);
        card.refresh.setEnabled(!value);
        card.remove.setEnabled(!value);
    }

    private void loadExtraBalances(String address) {
        if (extraBusy.contains(address)) return;
        setExtraBusy(address, true);
        executor.execute(() -> {
            try {
                SolanaRpc.Balances balances = SolanaRpc.load(address);
                WalletBalances.save(preferences, address, balances);
                runOnUiThread(() -> {
                    if (destroyed) return;
                    ExtraWalletCard card = findExtraCard(address);
                    if (card != null) {
                        card.sol.setText(displayBalance(format(balances.sol, 9)));
                        card.nein.setText(displayBalance(format(balances.nein, 6)));
                        card.headerNein.setText(displayBalance(format(balances.nein, 6)));
                        card.status.setText("");
                    }
                    setExtraBusy(address, false);
                    renderRateState();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed) return;
                    ExtraWalletCard card = findExtraCard(address);
                    if (card != null) card.status.setText(LanguageStore.text(this, LanguageStore.ERROR));
                    setExtraBusy(address, false);
                });
            }
        });
    }

    private LinearLayout balanceRow(String symbol) {
        LinearLayout row = AppUi.horizontal(this);
        TextView label = AppUi.text(this, symbol, 16, ThemeStore.text(this));
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = AppUi.text(this, "—", 16, ThemeStore.accent(this));
        row.addView(value);
        row.setPadding(0, AppUi.dp(this, 10), 0, AppUi.dp(this, 3));
        return row;
    }

    private Button actionButton(int label) {
        return actionButton(label, false);
    }

    private Button primaryActionButton(int label) {
        return actionButton(label, true);
    }

    private Button actionButton(int label, boolean primary) {
        return AppUi.actionButton(this, label, primary);
    }

    private Button destructiveButton(int label) {
        Button button = actionButton(label);
        button.setTextColor(ThemeStore.accent(this));
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) button.getLayoutParams();
        params.topMargin = AppUi.dp(this, 14);
        return button;
    }

    private LinearLayout actionRow(Button first, Button second) {
        LinearLayout row = AppUi.horizontal(this);
        LinearLayout.LayoutParams firstParams = new LinearLayout.LayoutParams(0, -2, 1);
        firstParams.setMargins(0, AppUi.dp(this, 6), AppUi.dp(this, 3), 0);
        row.addView(first, firstParams);
        LinearLayout.LayoutParams secondParams = new LinearLayout.LayoutParams(0, -2, 1);
        secondParams.setMargins(AppUi.dp(this, 3), AppUi.dp(this, 6), 0, 0);
        row.addView(second, secondParams);
        return row;
    }

    private String pumpAddress() {
        return preferences.getString(PUMP_ADDRESS, "").trim();
    }

    private void openReceivePayment(String address) {
        if (WalletBalances.contains(preferences, address)) {
            startActivity(ReceivePaymentActivity.intent(this, address));
        }
    }

    private void openHistory(String address) {
        if (WalletBalances.contains(preferences, address)) {
            startActivity(WalletHistoryActivity.intent(this, address));
        }
    }

    private void openSend(String address) {
        if (WalletBalances.contains(preferences, address)) {
            startActivity(SendPaymentActivity.intent(this, address));
        }
    }

    private void beginPumpEdit() {
        if (pumpBusy || pumpAddress().isEmpty()) return;
        pumpEditing = true;
        pumpInput.setText(pumpAddress());
        pumpStatus.setText("");
        renderPump();
        pumpInput.requestFocus();
        pumpInput.setSelection(pumpInput.getText().length());
    }

    private void cancelPumpEdit() {
        if (pumpBusy) return;
        pumpInput.setText(pumpAddress());
        pumpEditing = false;
        renderPump();
    }

    private void renderPump() {
        String savedAddress = pumpAddress();
        boolean hasAddress = !savedAddress.isEmpty();
        boolean editing = pumpEditing || !hasAddress;
        if (pumpInputDraft != null) {
            pumpInput.setText(pumpInputDraft);
            pumpInputDraft = null;
        } else if (!pumpEditing) {
            pumpInput.setText(savedAddress);
        }
        pumpAddressView.setText(savedAddress);
        pumpAddressView.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpInput.setVisibility(editing ? View.VISIBLE : View.GONE);
        pumpEditButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpRefreshButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpRenameButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpSaveButton.setVisibility(editing ? View.VISIBLE : View.GONE);
        pumpCancelButton.setVisibility(hasAddress && pumpEditing ? View.VISIBLE : View.GONE);
        pumpRemoveButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpReceiveButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpNftButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpHistoryButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpSendButton.setVisibility(hasAddress && !editing ? View.VISIBLE : View.GONE);
        pumpNftButton.setText(LanguageStore.text(this, LanguageStore.NFT_GALLERY));
        pumpNftButton.setEnabled(hasAddress && !editing);
        pumpStatus.setText(hasAddress || pumpEditing ? "" : LanguageStore.text(this, LanguageStore.PUMP_EMPTY));
        pumpHeaderNein.setText(cachedBalance(WalletBalances.nein(preferences, savedAddress), 6));
        TextView headerTitle = cardTitles.get(PUMP_CARD);
        if (headerTitle != null) headerTitle.setText(WalletBalances.name(preferences, savedAddress, "Pump.fun"));
        TextView headerAddress = cardAddresses.get(PUMP_CARD);
        if (headerAddress != null) headerAddress.setText(shortAddress(savedAddress));
        setPumpBusy(pumpBusy);
    }

    private void setPumpBusy(boolean value) {
        pumpBusy = value;
        pumpInput.setEnabled(!value);
        pumpEditButton.setEnabled(!value);
        pumpSaveButton.setEnabled(!value);
        pumpCancelButton.setEnabled(!value);
        pumpRefreshButton.setEnabled(!value);
        pumpRenameButton.setEnabled(!value);
        pumpRemoveButton.setEnabled(!value);
        pumpReceiveButton.setEnabled(!value);
        pumpHistoryButton.setEnabled(!value);
        pumpSendButton.setEnabled(!value);
        pumpProgress.setVisibility(value ? View.VISIBLE : View.GONE);
    }

    private void savePumpAddress() {
        if (pumpBusy) return;
        String address = pumpInput.getText().toString().trim();
        if (address.isEmpty()) {
            pumpStatus.setText(LanguageStore.text(this, LanguageStore.PUMP_EMPTY));
            return;
        }
        if (!Base58.isSolanaAddress(address)) {
            pumpStatus.setText(LanguageStore.text(this, LanguageStore.INVALID_SOLANA_ADDRESS));
            return;
        }
        if (address.equals(preferences.getString(ADDRESS, ""))
                || WalletBalances.extraAddresses(preferences).contains(address)) {
            pumpStatus.setText(LanguageStore.text(this, LanguageStore.DUPLICATE_ADDRESS));
            return;
        }
        String previous = pumpAddress();
        if (!previous.equals(address)) {
            WalletBalances.clear(preferences, previous);
            WalletBalances.clear(preferences, address);
            NftCache.clear(this, previous);
            NftCache.clear(this, address);
            SolanaHistory.clearCache(this, previous);
            SolanaHistory.clearCache(this, address);
            preferences.edit().putString(PUMP_ADDRESS, address).apply();
            pumpSolView.setText("—");
            pumpNeinView.setText("—");
        }
        pumpEditing = false;
        pumpStatus.setText("");
        renderPump();
        loadNftCount(address, pumpNftButton);
        loadRates();
    }

    AlertDialog removePumpAddress() {
        if (pumpBusy || pumpAddress().isEmpty()) return null;
        String address = pumpAddress();
        return showRemoveAddressDialog(address, () -> {
            WalletBalances.clear(preferences, address);
            NftCache.clear(this, address);
            SolanaHistory.clearCache(this, address);
            preferences.edit().remove(PUMP_ADDRESS).apply();
            pumpEditing = false;
            pumpInput.setText("");
            pumpSolView.setText("—");
            pumpNeinView.setText("—");
            renderPump();
            renderRateState();
        });
    }

    private void loadPumpBalances() {
        if (pumpBusy || pumpEditing || pumpAddress().isEmpty()) return;
        final String address = pumpAddress();
        setPumpBusy(true);
        executor.execute(() -> {
            try {
                SolanaRpc.Balances balances = SolanaRpc.load(address);
                WalletBalances.save(preferences, address, balances);
                runOnUiThread(() -> {
                    if (destroyed) return;
                    pumpSolView.setText(displayBalance(format(balances.sol, 9)));
                    pumpNeinView.setText(displayBalance(format(balances.nein, 6)));
                    pumpHeaderNein.setText(displayBalance(format(balances.nein, 6)));
                    pumpStatus.setText("");
                    setPumpBusy(false);
                    renderRateState();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!destroyed) {
                        setPumpBusy(false);
                        pumpStatus.setText(LanguageStore.text(this, LanguageStore.ERROR));
                    }
                });
            }
        });
    }

    private boolean connected() {
        return !preferences.getString(ADDRESS, "").isEmpty();
    }

    private void render() {
        boolean connected = connected();
        status.setText(LanguageStore.text(this, connected ? LanguageStore.WALLET_CONNECTED : LanguageStore.WALLET_EMPTY));
        addressView.setText(connected ? preferences.getString(ADDRESS, "") : "—");
        connectButton.setText(LanguageStore.text(this, connected ? LanguageStore.DISCONNECT : LanguageStore.CONNECT));
        refreshButton.setVisibility(connected ? View.VISIBLE : View.GONE);
        receiveButton.setVisibility(connected ? View.VISIBLE : View.GONE);
        phantomRenameButton.setVisibility(connected ? View.VISIBLE : View.GONE);
        phantomNftButton.setVisibility(connected ? View.VISIBLE : View.GONE);
        phantomHistoryButton.setVisibility(connected ? View.VISIBLE : View.GONE);
        phantomSendButton.setVisibility(connected ? View.VISIBLE : View.GONE);
        phantomNftButton.setText(LanguageStore.text(this, LanguageStore.NFT_GALLERY));
        phantomNftButton.setEnabled(connected);
        String phantomAddress = preferences.getString(ADDRESS, "");
        phantomHeaderNein.setText(cachedBalance(WalletBalances.nein(preferences, phantomAddress), 6));
        TextView headerTitle = cardTitles.get(PHANTOM_CARD);
        if (headerTitle != null) headerTitle.setText(WalletBalances.name(preferences, phantomAddress, "Phantom"));
        TextView headerAddress = cardAddresses.get(PHANTOM_CARD);
        if (headerAddress != null) headerAddress.setText(shortAddress(phantomAddress));
        setBusy(false);
    }

    private void setBusy(boolean value) {
        busy = value;
        connectButton.setEnabled(!value);
        refreshButton.setEnabled(!value);
        phantomRenameButton.setEnabled(!value);
        phantomHistoryButton.setEnabled(!value);
        phantomSendButton.setEnabled(!value);
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
    }

    private void connectWallet() {
        if (busy) return;
        if (!LocalAssociationIntentCreator.isWalletEndpointAvailable(getPackageManager())) {
            status.setText(LanguageStore.text(this, LanguageStore.WALLET_NOT_FOUND));
            return;
        }
        completed = false;
        setBusy(true);
        try {
            scenario = new LocalAssociationScenario(Scenario.DEFAULT_CLIENT_TIMEOUT_MS);
            String savedEndpoint = preferences.getString(WALLET_URI, "");
            Uri endpoint = savedEndpoint.isEmpty() ? null : Uri.parse(savedEndpoint);
            Intent intent = LocalAssociationIntentCreator.createAssociationIntent(
                    endpoint, scenario.getPort(), scenario.getSession());
            startActivityForResult(intent, REQUEST_WALLET);
        } catch (RuntimeException error) {
            closeScenario();
            setBusy(false);
            status.setText(LanguageStore.text(this, LanguageStore.WALLET_NOT_FOUND));
            return;
        }
        executor.execute(() -> {
            try {
                MobileWalletAdapterClient client = scenario.start().get(60, TimeUnit.SECONDS);
                MobileWalletAdapterClient.AuthorizationResult result = client.authorize(
                        Uri.parse("https://neincoin.eu"),
                        Uri.parse("assets/nein_icon_64.png"),
                        getString(R.string.app_name),
                        ProtocolContract.CHAIN_SOLANA_MAINNET,
                        null, null, null, null).get();
                String address = Base58.encode(result.accounts[0].publicKey);
                String walletUri = result.walletUriBase == null ? "" : result.walletUriBase.toString();
                completed = true;
                preferences.edit()
                        .putString(ADDRESS, address)
                        .putString(AUTH_TOKEN, result.authToken)
                        .putString(WALLET_URI, walletUri)
                        .apply();
                runOnUiThread(() -> {
                    if (destroyed) return;
                    render();
                    loadBalances();
                    loadNftCount(address, phantomNftButton);
                    loadRates();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!destroyed) {
                        setBusy(false);
                        status.setText(LanguageStore.text(this, LanguageStore.WALLET_FAILURE));
                    }
                });
            } finally {
                closeScenario();
            }
        });
    }

    private void disconnectWallet() {
        if (busy) return;
        final String token = preferences.getString(AUTH_TOKEN, "");
        if (token.isEmpty() || !LocalAssociationIntentCreator.isWalletEndpointAvailable(getPackageManager())) {
            clearWallet();
            return;
        }
        completed = false;
        setBusy(true);
        try {
            scenario = new LocalAssociationScenario(Scenario.DEFAULT_CLIENT_TIMEOUT_MS);
            String savedEndpoint = preferences.getString(WALLET_URI, "");
            Uri endpoint = savedEndpoint.isEmpty() ? null : Uri.parse(savedEndpoint);
            startActivityForResult(LocalAssociationIntentCreator.createAssociationIntent(
                    endpoint, scenario.getPort(), scenario.getSession()), REQUEST_WALLET);
        } catch (RuntimeException error) {
            closeScenario();
            clearWallet();
            return;
        }
        executor.execute(() -> {
            try {
                MobileWalletAdapterClient client = scenario.start().get(60, TimeUnit.SECONDS);
                client.deauthorize(token).get();
            } catch (Exception ignored) {
            } finally {
                closeScenario();
                runOnUiThread(() -> {
                    if (!destroyed) clearWallet();
                });
            }
        });
    }

    private void clearWallet() {
        completed = true;
        String address = preferences.getString(ADDRESS, "");
        WalletBalances.clear(preferences, address);
        NftCache.clear(this, address);
        SolanaHistory.clearCache(this, address);
        preferences.edit().remove(ADDRESS).remove(AUTH_TOKEN).remove(WALLET_URI).apply();
        solView.setText("—");
        neinView.setText("—");
        phantomHeaderNein.setText("—");
        render();
        renderRateState();
    }

    private void loadBalances() {
        if (busy || !connected()) return;
        final String address = preferences.getString(ADDRESS, "");
        setBusy(true);
        executor.execute(() -> {
            try {
                SolanaRpc.Balances balances = SolanaRpc.load(address);
                WalletBalances.save(preferences, address, balances);
                runOnUiThread(() -> {
                    if (destroyed) return;
                    solView.setText(displayBalance(format(balances.sol, 9)));
                    neinView.setText(displayBalance(format(balances.nein, 6)));
                    phantomHeaderNein.setText(displayBalance(format(balances.nein, 6)));
                    status.setText(LanguageStore.text(this, LanguageStore.WALLET_CONNECTED));
                    setBusy(false);
                    renderRateState();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!destroyed) {
                        setBusy(false);
                        status.setText(LanguageStore.text(this, LanguageStore.ERROR));
                    }
                });
            }
        });
    }

    private String format(BigDecimal value, int decimals) {
        NumberFormat format = NumberFormat.getNumberInstance(new Locale(LanguageStore.get(this)));
        format.setMaximumFractionDigits(decimals);
        format.setMinimumFractionDigits(0);
        return format.format(value);
    }

    private void closeScenario() {
        if (scenario == null) return;
        try {
            scenario.close().get(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        scenario = null;
    }

    @Override protected void onResume() {
        super.onResume();
        renderBalancePrivacy();
        String currency = DisplayCurrencyStore.get(this);
        if (rateQuotes == null || !currency.equals(displayedRateCurrency)) loadRates();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putStringArrayList(STATE_COLLAPSED, new ArrayList<>(collapsedCards));
        outState.putBoolean(STATE_PUMP_EDITING, pumpEditing);
        if (pumpInput != null) outState.putString(STATE_PUMP_DRAFT, pumpInput.getText().toString());
        super.onSaveInstanceState(outState);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_WALLET && !completed && !destroyed) {
            closeScenario();
            setBusy(false);
            status.setText(LanguageStore.text(this, LanguageStore.WALLET_FAILURE));
        }
    }

    @Override protected void onDestroy() {
        destroyed = true;
        rateGeneration++;
        executor.shutdownNow();
        nftExecutor.shutdownNow();
        rateExecutor.shutdownNow();
        closeScenario();
        super.onDestroy();
    }
}
