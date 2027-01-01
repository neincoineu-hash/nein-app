package eu.neincoin.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.math.BigDecimal;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WalletHistoryActivity extends BaseActivity {
    static final String EXTRA_ADDRESS = "eu.neincoin.app.extra.HISTORY_ADDRESS";
    private static final String STATE_ASSET = "history-asset";
    private static final String STATE_DIRECTION = "history-direction";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String address;
    private SolanaHistory.Page page = new SolanaHistory.Page(new ArrayList<>(), "", false, false);
    private LinearLayout entries;
    private TextView status;
    private ProgressBar progress;
    private Button refreshButton;
    private Button moreButton;
    private Spinner assetFilter;
    private Spinner directionFilter;
    private boolean loading;
    private boolean destroyed;
    private int generation;

    static Intent intent(Context context, String address) {
        return new Intent(context, WalletHistoryActivity.class).putExtra(EXTRA_ADDRESS, address);
    }

    static Intent solscanIntent(Context context, String signature) {
        if (signature == null || signature.isEmpty()) throw new IllegalArgumentException("Missing signature");
        return new Intent(context, WebActivity.class).putExtra(WebActivity.EXTRA_URL,
                "https://solscan.io/tx/" + Uri.encode(signature));
    }

    @Override protected int lockScope() {
        return BiometricLockStore.WALLET;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        address = getIntent().getStringExtra(EXTRA_ADDRESS);
        if (!Base58.isSolanaAddress(address)) {
            finish();
            return;
        }

        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        top.addView(AppUi.heading(this, LanguageStore.text(this, LanguageStore.WALLET_HISTORY)),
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
        LinearLayout source = AppUi.card(this);
        source.addView(AppUi.sectionHeading(this,
                LanguageStore.text(this, LanguageStore.SEND_SOURCE)));
        source.addView(AppUi.text(this, WalletBalances.displayName(preferences, address,
                WalletActivity.shortAddress(address)), 17, ThemeStore.text(this)));
        TextView addressView = AppUi.text(this, address, 13, ThemeStore.muted(this));
        addressView.setTextIsSelectable(true);
        source.addView(addressView);
        content.addView(source);

        LinearLayout filters = AppUi.horizontal(this);
        assetFilter = spinner(new String[]{LanguageStore.text(this, LanguageStore.NFT_SHOW_ALL),
                "SOL", "N€IN", "NFT"});
        directionFilter = spinner(new String[]{LanguageStore.text(this, LanguageStore.NFT_SHOW_ALL),
                LanguageStore.text(this, LanguageStore.INCOMING),
                LanguageStore.text(this, LanguageStore.OUTGOING)});
        filters.addView(assetFilter, new LinearLayout.LayoutParams(0, -2, 1));
        filters.addView(directionFilter, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(filters);
        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                renderEntries();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {
            }
        };
        assetFilter.setOnItemSelectedListener(listener);
        directionFilter.setOnItemSelectedListener(listener);
        if (savedInstanceState != null) {
            assetFilter.setSelection(savedInstanceState.getInt(STATE_ASSET, 0));
            directionFilter.setSelection(savedInstanceState.getInt(STATE_DIRECTION, 0));
        }

        TextView partial = AppUi.text(this, LanguageStore.text(this, LanguageStore.HISTORY_PARTIAL),
                14, ThemeStore.muted(this));
        partial.setPadding(0, AppUi.dp(this, 10), 0, AppUi.dp(this, 4));
        content.addView(partial);
        status = AppUi.text(this, "", 15, ThemeStore.muted(this));
        content.addView(status);
        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        content.addView(progress);
        entries = AppUi.vertical(this);
        content.addView(entries);
        refreshButton = actionButton(LanguageStore.REFRESH);
        refreshButton.setOnClickListener(view -> load(false));
        content.addView(refreshButton);
        moreButton = actionButton(LanguageStore.LOAD_MORE);
        moreButton.setOnClickListener(view -> load(true));
        content.addView(moreButton);

        SolanaHistory.Page cached = SolanaHistory.loadCache(this, address, "");
        if (cached != null) page = cached;
        renderEntries();
        load(false);
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private Button actionButton(int label) {
        Button button = new Button(this);
        button.setText(LanguageStore.text(this, label));
        button.setTextColor(ThemeStore.text(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.panel(this)));
        button.setAllCaps(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 46));
        params.setMargins(0, AppUi.dp(this, 10), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private void load(boolean more) {
        if (loading || more && !page.hasMore) return;
        loading = true;
        int request = ++generation;
        String before = more ? page.nextBefore : "";
        if (more) {
            SolanaHistory.Page cached = SolanaHistory.loadCache(this, address, before);
            if (cached != null) page = SolanaHistory.merge(page, cached);
        }
        renderEntries();
        updateControls();
        executor.execute(() -> {
            try {
                SolanaHistory.Page loaded = SolanaHistory.load(address, before);
                try {
                    SolanaHistory.saveCache(getApplicationContext(), address, before, loaded);
                } catch (Exception ignored) {
                }
                runOnUiThread(() -> {
                    if (destroyed || request != generation) return;
                    page = more ? SolanaHistory.merge(page, loaded) : loaded;
                    loading = false;
                    status.setText(page.items.isEmpty()
                            ? LanguageStore.text(this, LanguageStore.HISTORY_EMPTY) : "");
                    renderEntries();
                    updateControls();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed || request != generation) return;
                    loading = false;
                    status.setText(LanguageStore.text(this, LanguageStore.HISTORY_ERROR));
                    renderEntries();
                    updateControls();
                });
            }
        });
    }

    private void updateControls() {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        refreshButton.setEnabled(!loading);
        moreButton.setEnabled(!loading && page.hasMore);
        moreButton.setVisibility(page.hasMore ? View.VISIBLE : View.GONE);
        if (loading) status.setText(LanguageStore.text(this, LanguageStore.LOADING));
    }

    void applyPage(SolanaHistory.Page value, boolean reset) {
        page = reset ? value : SolanaHistory.merge(page, value);
        loading = false;
        renderEntries();
        updateControls();
    }

    private void renderEntries() {
        if (entries == null) return;
        entries.removeAllViews();
        int asset = assetFilter == null ? 0 : assetFilter.getSelectedItemPosition();
        int direction = directionFilter == null ? 0 : directionFilter.getSelectedItemPosition();
        int shown = 0;
        for (SolanaHistory.Entry entry : page.items) {
            ArrayList<SolanaHistory.Movement> movements = new ArrayList<>();
            for (SolanaHistory.Movement movement : entry.movements) {
                if (asset == 1 && movement.asset != SolanaHistory.Asset.SOL
                        || asset == 2 && movement.asset != SolanaHistory.Asset.NEIN
                        || asset == 3 && movement.asset != SolanaHistory.Asset.NFT) continue;
                if (direction == 1 && !movement.incoming() || direction == 2 && movement.incoming()) continue;
                movements.add(movement);
            }
            if ((asset != 0 || direction != 0) && movements.isEmpty()) continue;
            shown++;
            entries.addView(entryView(entry, movements));
        }
        if (!loading) {
            boolean error = LanguageStore.text(this, LanguageStore.HISTORY_ERROR).contentEquals(status.getText());
            if (page.items.isEmpty() && !error) {
                status.setText(LanguageStore.text(this, LanguageStore.HISTORY_EMPTY));
            } else if (shown == 0 && !page.items.isEmpty()) {
                status.setText(LanguageStore.text(this, LanguageStore.PDF_NO_RESULTS));
            } else if (!error) {
                status.setText("");
            }
        }
    }

    private LinearLayout entryView(SolanaHistory.Entry entry, ArrayList<SolanaHistory.Movement> movements) {
        LinearLayout card = AppUi.card(this);
        String date = entry.blockTime <= 0 ? "" : DateFormat.getDateTimeInstance()
                .format(new Date(entry.blockTime * 1000L));
        card.addView(AppUi.text(this, date, 13, ThemeStore.muted(this)));
        String confirmation = "finalized".equals(entry.confirmationStatus)
                ? LanguageStore.text(this, LanguageStore.STATUS_FINALIZED) : entry.confirmationStatus;
        if (entry.failed) confirmation += " · " + LanguageStore.text(this, LanguageStore.ERROR);
        card.addView(AppUi.text(this, confirmation, 13, ThemeStore.muted(this)));
        if (movements.isEmpty()) {
            card.addView(AppUi.text(this, "—", 16, ThemeStore.text(this)));
        } else {
            for (SolanaHistory.Movement movement : movements) {
                card.addView(movementView(movement));
            }
        }
        if (!entry.signature.isEmpty()) {
            TextView signature = AppUi.text(this, entry.signature, 12, ThemeStore.muted(this));
            signature.setTextIsSelectable(true);
            signature.setPadding(0, AppUi.dp(this, 8), 0, 0);
            card.addView(signature);
            Button solscan = actionButton(LanguageStore.VIEW_SOLSCAN);
            solscan.setOnClickListener(view -> startActivity(solscanIntent(this, entry.signature)));
            card.addView(solscan);
        }
        return card;
    }

    private TextView movementView(SolanaHistory.Movement movement) {
        BigDecimal amount = movement.amount.stripTrailingZeros();
        String value = (movement.incoming() ? "+" : "") + amount.toPlainString();
        String symbol = movement.asset == SolanaHistory.Asset.SOL ? "SOL"
                : movement.asset == SolanaHistory.Asset.NEIN ? "N€IN"
                : "NFT " + WalletActivity.shortAddress(movement.mint);
        int direction = movement.incoming() ? LanguageStore.INCOMING : LanguageStore.OUTGOING;
        return AppUi.text(this, LanguageStore.text(this, direction) + "  " + value + " " + symbol,
                17, ThemeStore.text(this));
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (assetFilter != null) outState.putInt(STATE_ASSET, assetFilter.getSelectedItemPosition());
        if (directionFilter != null) {
            outState.putInt(STATE_DIRECTION, directionFilter.getSelectedItemPosition());
        }
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        generation++;
        executor.shutdownNow();
        super.onDestroy();
    }
}
