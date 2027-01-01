package eu.neincoin.app;

import android.content.ActivityNotFoundException;
import android.view.View;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SettingsActivity extends BaseActivity {
    private static final int INSTALL_PERMISSION = 80;
    private static final int CHANGE_LOCK = 81;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final java.util.LinkedHashMap<Integer, android.widget.Switch> lockSwitches = new java.util.LinkedHashMap<>();
    private TextView lockStatus;
    private TextView updateStatus;
    private Button updateButton;
    private TextView cacheSize;
    private TextView cacheLastRefresh;
    private TextView cacheStatus;
    private TextView settingsBackupStatus;
    private Button clearNftButton;
    private Button clearMarketplaceButton;
    private Button clearComicButton;
    private Button clearNewsButton;
    private AppUpdate.Release availableRelease;
    private File pendingInstall;
    private boolean busy;
    private boolean cacheBusy;
    private boolean destroyed;
    private ScrollView scroll;
    private final java.util.LinkedHashSet<String> expandedSections = new java.util.LinkedHashSet<>();

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            java.util.ArrayList<String> expanded = savedInstanceState.getStringArrayList("expandedSections");
            if (expanded != null) expandedSections.addAll(expanded);
        }
        ThemeStore.applyWindow(this);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        TextView heading = AppUi.heading(this, LanguageStore.text(this, LanguageStore.SETTINGS));
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8), AppUi.dp(this, 16), AppUi.dp(this, 16));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        LinearLayout card = AppUi.card(this);
        TextView theme = AppUi.text(this, LanguageStore.text(this, LanguageStore.THEME), 18, ThemeStore.text(this));
        theme.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        card.addView(theme);
        RadioGroup choices = new RadioGroup(this);
        choices.setPadding(0, AppUi.dp(this, 8), 0, 0);
        addChoice(choices, ThemeStore.DARK, LanguageStore.DARK);
        addChoice(choices, ThemeStore.LIGHT, LanguageStore.LIGHT);
        addChoice(choices, ThemeStore.NEIN, LanguageStore.NEIN);
        card.addView(choices);
        addCollapsibleSection(content, LanguageStore.APPEARANCE, card);

        LinearLayout languageCard = AppUi.card(this);
        languageCard.addView(AppUi.languageSelector(this, this::recreate));
        addCollapsibleSection(content, LanguageStore.LANGUAGE, languageCard);

        LinearLayout currencyCard = AppUi.card(this);
        currencyCard.addView(AppUi.currencySelector(this, this::recreate));
        addCollapsibleSection(content, LanguageStore.DISPLAY_CURRENCY, currencyCard);

        LinearLayout securityCard = AppUi.card(this);
        TextView lockSummary = AppUi.text(this, LanguageStore.text(this, LanguageStore.BIOMETRIC_LOCK_SUMMARY),
                14, ThemeStore.muted(this));
        securityCard.addView(lockSummary);
        addLockSwitch(securityCard, BiometricLockStore.APP, LanguageStore.BIOMETRIC_LOCK);
        securityCard.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.LOCKED_FEATURES)));
        addLockSwitch(securityCard, BiometricLockStore.BILLING, LanguageStore.BILLING);
        addLockSwitch(securityCard, BiometricLockStore.PDF, LanguageStore.PDF_TOOLS);
        addLockSwitch(securityCard, BiometricLockStore.WALLET, LanguageStore.WALLET);
        lockStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        securityCard.addView(lockStatus);
        Button securitySettings = AppUi.actionButton(this, LanguageStore.OPEN_SECURITY_SETTINGS, false);
        securitySettings.setOnClickListener(view -> startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)));
        securityCard.addView(securitySettings);
        addCollapsibleSection(content, LanguageStore.SECURITY, securityCard);
        refreshLockControls();

        LinearLayout cacheCard = AppUi.card(this);
        cacheSize = AppUi.text(this, "", 16, ThemeStore.text(this));
        cacheCard.addView(cacheSize);
        cacheLastRefresh = AppUi.text(this, "", 14, ThemeStore.muted(this));
        cacheLastRefresh.setPadding(0, AppUi.dp(this, 4), 0, AppUi.dp(this, 8));
        cacheCard.addView(cacheLastRefresh);
        android.widget.Switch wifiOnly = new android.widget.Switch(this);
        wifiOnly.setText(LanguageStore.text(this, LanguageStore.CACHE_WIFI_ONLY));
        wifiOnly.setTextSize(17);
        wifiOnly.setTextColor(ThemeStore.text(this));
        wifiOnly.setPadding(AppUi.dp(this, 4), AppUi.dp(this, 8), AppUi.dp(this, 4), 0);
        wifiOnly.setChecked(NetworkRules.isWifiOnly(this));
        wifiOnly.setOnCheckedChangeListener((button, checked) -> NetworkRules.setWifiOnly(this, checked));
        cacheCard.addView(wifiOnly, new LinearLayout.LayoutParams(-1, -2));
        TextView wifiOnlySummary = AppUi.text(this,
                LanguageStore.text(this, LanguageStore.CACHE_WIFI_ONLY_SUMMARY), 14, ThemeStore.muted(this));
        wifiOnlySummary.setPadding(AppUi.dp(this, 4), 0, AppUi.dp(this, 4), AppUi.dp(this, 8));
        cacheCard.addView(wifiOnlySummary);
        cacheStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        cacheStatus.setPadding(0, 0, 0, AppUi.dp(this, 8));
        cacheCard.addView(cacheStatus);
        clearNftButton = AppUi.actionButton(this, LanguageStore.CACHE_CLEAR_NFT, false);
        clearNftButton.setOnClickListener(view -> clearCaches(0));
        cacheCard.addView(clearNftButton);
        clearMarketplaceButton = AppUi.actionButton(this, LanguageStore.CACHE_CLEAR_MARKETPLACE, false);
        clearMarketplaceButton.setOnClickListener(view -> clearCaches(1));
        cacheCard.addView(clearMarketplaceButton);
        clearComicButton = AppUi.actionButton(this, LanguageStore.CACHE_CLEAR_COMICS, false);
        clearComicButton.setOnClickListener(view -> clearCaches(2));
        cacheCard.addView(clearComicButton);
        clearNewsButton = AppUi.actionButton(this, LanguageStore.CACHE_CLEAR_NEWS, false);
        clearNewsButton.setOnClickListener(view -> clearCaches(3));
        cacheCard.addView(clearNewsButton);
        addCollapsibleSection(content, LanguageStore.CACHE, cacheCard);
        refreshCacheInfo();

        LinearLayout backupCard = AppUi.card(this);
        Button backupButton = AppUi.actionButton(this, LanguageStore.SETTINGS_BACKUP, false);
        backupButton.setOnClickListener(view -> startActivity(AppBackupActivity.intent(this)));
        backupCard.addView(backupButton);
        settingsBackupStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        settingsBackupStatus.setPadding(0, AppUi.dp(this, 8), 0, 0);
        backupCard.addView(settingsBackupStatus);
        addCollapsibleSection(content, LanguageStore.SETTINGS_BACKUP, backupCard);
        refreshBackupStatus();

        LinearLayout updateCard = AppUi.card(this);
        TextView version = AppUi.text(this, LanguageStore.text(this, LanguageStore.VERSION)
                + ": " + BuildConfig.VERSION_NAME, 18, ThemeStore.text(this));
        version.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        updateCard.addView(version);
        updateStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        updateStatus.setPadding(0, AppUi.dp(this, 8), 0, AppUi.dp(this, 8));
        updateCard.addView(updateStatus);
        updateButton = AppUi.actionButton(this, LanguageStore.CHECK_UPDATES, false);
        updateButton.setOnClickListener(view -> {
            if (pendingInstall != null) installDownloadedApk();
            else if (availableRelease != null) downloadUpdate();
            else checkUpdates();
        });
        updateCard.addView(updateButton);
        addCollapsibleSection(content, LanguageStore.APPLICATION, updateCard);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (savedInstanceState != null) {
            int scrollY = savedInstanceState.getInt("scrollY", 0);
            scroll.post(() -> scroll.scrollTo(0, scrollY));
        }
        checkUpdates();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("scrollY", scroll.getScrollY());
        outState.putStringArrayList("expandedSections", new java.util.ArrayList<>(expandedSections));
        super.onSaveInstanceState(outState);
    }

    private void refreshCacheInfo() {
        executor.execute(() -> {
            try {
                long[] info = readCacheInfo();
                runOnUiThread(() -> {
                    if (destroyed) return;
                    showCacheInfo(info);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed) return;
                    cacheStatus.setText(LanguageStore.text(this, LanguageStore.ERROR));
                });
            }
        });
    }

    private long[] readCacheInfo() {
        android.content.Context context = getApplicationContext();
        long bytes = NftCache.size(context) + NftImageCache.size(context)
                + MarketplaceCache.size(context) + ComicImageCache.size(context)
                + NewsMediaCache.size(context) + NewsData.persistentSize(context);
        return new long[]{bytes, NftCache.lastSavedAt(context)};
    }

    private void showCacheInfo(long[] info) {
        cacheSize.setText(LanguageStore.text(this, LanguageStore.CACHE_SIZE) + ": " + formatCacheSize(info[0]));
        String lastRefresh = info[1] > 0
                ? java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                        .format(new java.util.Date(info[1]))
                : LanguageStore.text(this, LanguageStore.CACHE_NEVER);
        cacheLastRefresh.setText(LanguageStore.text(this, LanguageStore.CACHE_LAST_REFRESH) + ": " + lastRefresh);
    }

    private String formatCacheSize(long bytes) {
        if (bytes >= 1024 * 1024) {
            return String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        if (bytes >= 1024) {
            return String.format(java.util.Locale.getDefault(), "%.1f KB", bytes / 1024.0);
        }
        return bytes + " " + LanguageStore.text(this, LanguageStore.CACHE_BYTES);
    }

    private void clearCaches(int mode) {
        if (cacheBusy) return;
        cacheBusy = true;
        setCacheButtonsEnabled(false);
        executor.execute(() -> {
            try {
                android.content.Context context = getApplicationContext();
                if (mode == 1) {
                    MarketplaceCache.clearAll(context);
                } else if (mode == 2) {
                    ComicImageCache.clearAll(context);
                    ComicOfflineStore.clearAll(context);
                } else if (mode == 3) {
                    NewsMediaCache.clearAll(context);
                    NewsData.clearPersistent(context);
                } else {
                    NftCache.clearAll(context);
                    NftImageCache.clearAll(context);
                    MarketplaceCache.clearAll(context);
                }
                long[] info = readCacheInfo();
                runOnUiThread(() -> {
                    if (destroyed) return;
                    if (mode != 1) ImageLoader.clearMemoryCache();
                    showCacheInfo(info);
                    cacheStatus.setText(LanguageStore.text(this, LanguageStore.CACHE_CLEARED));
                    cacheBusy = false;
                    setCacheButtonsEnabled(true);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed) return;
                    cacheStatus.setText(LanguageStore.text(this, LanguageStore.ERROR));
                    cacheBusy = false;
                    setCacheButtonsEnabled(true);
                });
            }
        });
    }

    private void setCacheButtonsEnabled(boolean enabled) {
        clearNftButton.setEnabled(enabled);
        clearMarketplaceButton.setEnabled(enabled);
        clearComicButton.setEnabled(enabled);
        clearNewsButton.setEnabled(enabled);
    }

    private void addCollapsibleSection(LinearLayout parent, int label, View card) {
        String sectionId = Integer.toString(label);
        boolean expanded = expandedSections.contains(sectionId);
        TextView header = AppUi.sectionHeading(this,
                (expanded ? "▾ " : "▸ ") + LanguageStore.text(this, label));
        header.setTextSize(18);
        header.setClickable(true);
        header.setFocusable(true);
        header.setForeground(getDrawable(android.R.drawable.list_selector_background));
        card.setVisibility(expanded ? View.VISIBLE : View.GONE);
        parent.addView(header);
        parent.addView(card);
        header.setOnClickListener(view -> {
            boolean expand = card.getVisibility() != View.VISIBLE;
            if (expand) expandedSections.add(sectionId);
            else expandedSections.remove(sectionId);
            card.setVisibility(expand ? View.VISIBLE : View.GONE);
            header.setText((expand ? "▾ " : "▸ ") + LanguageStore.text(this, label));
        });
    }

    private void checkUpdates() {
        if (busy) return;
        busy = true;
        availableRelease = null;
        pendingInstall = null;
        updateButton.setEnabled(false);
        updateStatus.setText(LanguageStore.text(this, LanguageStore.CHECKING_UPDATES));
        executor.execute(() -> {
            try {
                AppUpdate.Release release = AppUpdate.load();
                runOnUiThread(() -> showRelease(release));
            } catch (Exception error) {
                runOnUiThread(() -> showError(LanguageStore.UPDATE_CHECK_FAILED));
            }
        });
    }

    private void showRelease(AppUpdate.Release release) {
        if (destroyed) return;
        busy = false;
        updateButton.setEnabled(true);
        if (release.isNewerThanCurrent()) {
            availableRelease = release;
            updateStatus.setText(LanguageStore.text(this, LanguageStore.UPDATE_AVAILABLE) + " " + release.versionName);
            updateButton.setText(LanguageStore.text(this, LanguageStore.DOWNLOAD_UPDATE));
        } else {
            updateStatus.setText(LanguageStore.text(this, LanguageStore.LATEST_VERSION));
            updateButton.setText(LanguageStore.text(this, LanguageStore.CHECK_UPDATES));
        }
    }

    private void downloadUpdate() {
        if (busy || availableRelease == null) return;
        busy = true;
        updateButton.setEnabled(false);
        updateStatus.setText(LanguageStore.text(this, LanguageStore.DOWNLOADING_UPDATE));
        AppUpdate.Release release = availableRelease;
        executor.execute(() -> {
            try {
                File apk = AppUpdate.download(this, release);
                runOnUiThread(() -> {
                    if (destroyed) return;
                    busy = false;
                    updateButton.setEnabled(true);
                    pendingInstall = apk;
                    installDownloadedApk();
                });
            } catch (Exception error) {
                runOnUiThread(() -> showError(LanguageStore.UPDATE_DOWNLOAD_FAILED));
            }
        });
    }

    private void installDownloadedApk() {
        if (pendingInstall == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            updateStatus.setText(LanguageStore.text(this, LanguageStore.INSTALL_PERMISSION));
            Intent permission = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(permission, INSTALL_PERMISSION);
            return;
        }
        Intent install = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(AppUpdate.contentUri(), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(install);
            updateStatus.setText(LanguageStore.text(this, LanguageStore.INSTALL_UPDATE));
        } catch (ActivityNotFoundException error) {
            showError(LanguageStore.UPDATE_DOWNLOAD_FAILED);
        }
    }

    private void showError(int message) {
        if (destroyed) return;
        busy = false;
        updateButton.setEnabled(true);
        updateStatus.setText(LanguageStore.text(this, message));
        if (pendingInstall == null) {
            updateButton.setText(LanguageStore.text(this, availableRelease == null
                    ? LanguageStore.RETRY : LanguageStore.DOWNLOAD_UPDATE));
        }
    }

    private void addLockSwitch(LinearLayout card, int scope, int label) {
        android.widget.Switch choice = new android.widget.Switch(this);
        choice.setText(LanguageStore.text(this, label));
        choice.setTextSize(17);
        choice.setTextColor(ThemeStore.text(this));
        choice.setPadding(AppUi.dp(this, 4), AppUi.dp(this, 12), AppUi.dp(this, 4), AppUi.dp(this, 12));
        choice.setChecked(BiometricLockStore.isEnabled(this, scope));
        choice.setOnClickListener(view -> {
            boolean enable = choice.isChecked();
            choice.setChecked(!enable);
            if (!BiometricLockStore.canAuthenticate(this)) {
                lockStatus.setText(LanguageStore.text(this, LanguageStore.NO_SCREEN_LOCK));
                return;
            }
            startActivityForResult(BiometricLockActivity.intent(this,
                    enable ? BiometricLockActivity.MODE_ENABLE : BiometricLockActivity.MODE_DISABLE, scope), CHANGE_LOCK);
        });
        lockSwitches.put(scope, choice);
        card.addView(choice, new LinearLayout.LayoutParams(-1, -2));
    }

    private void refreshLockControls() {
        for (java.util.Map.Entry<Integer, android.widget.Switch> entry : lockSwitches.entrySet()) {
            entry.getValue().setChecked(BiometricLockStore.isEnabled(this, entry.getKey()));
        }
        if (lockStatus != null && !BiometricLockStore.canAuthenticate(this)) {
            lockStatus.setText(LanguageStore.text(this, LanguageStore.NO_SCREEN_LOCK));
        } else if (lockStatus != null) {
            lockStatus.setText("");
        }
    }

    private void refreshBackupStatus() {
        if (settingsBackupStatus == null) return;
        long timestamp = AppBackup.lastSuccessfulBackupAt(this);
        if (timestamp == 0) {
            settingsBackupStatus.setText(LanguageStore.text(this, LanguageStore.LAST_BACKUP_NEVER));
            return;
        }
        String date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT).format(new java.util.Date(timestamp));
        settingsBackupStatus.setText(String.format(java.util.Locale.ROOT,
                LanguageStore.text(this, LanguageStore.SETTINGS_LAST_BACKUP), date));
    }

    @Override protected void onResume() {
        super.onResume();
        refreshLockControls();
        refreshBackupStatus();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == INSTALL_PERMISSION && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && getPackageManager().canRequestPackageInstalls()) {
            installDownloadedApk();
        }
        if (requestCode == CHANGE_LOCK) refreshLockControls();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        super.onDestroy();
    }

    private void addChoice(RadioGroup group, int theme, int label) {
        RadioButton choice = new RadioButton(this);
        choice.setText(LanguageStore.text(this, label));
        choice.setTextSize(16);
        choice.setTextColor(ThemeStore.text(this));
        choice.setButtonTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        choice.setPadding(AppUi.dp(this, 4), AppUi.dp(this, 10), AppUi.dp(this, 4), AppUi.dp(this, 10));
        choice.setChecked(ThemeStore.get(this) == theme);
        choice.setOnClickListener(view -> {
            if (ThemeStore.get(this) != theme) {
                ThemeStore.set(this, theme);
                recreate();
            }
        });
        group.addView(choice, new RadioGroup.LayoutParams(-1, -2));
    }
}
