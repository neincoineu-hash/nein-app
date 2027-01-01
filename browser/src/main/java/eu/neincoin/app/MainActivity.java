package eu.neincoin.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends BaseActivity {
    static final int SECTION_NEWS = 0;
    static final int SECTION_COMICS = 1;
    static final String EXTRA_SECTION = "main-section";
    static final String EXTRA_NEWS_ID = "news-id";
    private static final Pattern CITATION = Pattern.compile("\\[(\\d{1,2})\\]");
    static final String TOKEN_URL = "https://pump.fun/coin/9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
    private static final long UPDATE_CHECK_INTERVAL = 6 * 60 * 60 * 1000L;
    private static long lastUpdateCheck;
    private static AppUpdate.Release cachedUpdate;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private LinearLayout main;
    private FrameLayout drawer;
    private TextView walletTotal;
    private TextView walletFiatTotal;
    private ImageButton walletPrivacyButton;
    private android.widget.Button walletRateRetry;
    private final InvoiceRateService rateService = new InvoiceRateService();
    private InvoiceRateService.Provider rateProvider = rateService::quoteWithFallback;
    private int fiatRequest;
    private TextView updateBanner;
    private AppUpdate.Release availableUpdate;
    private int section;
    private int appliedTheme;
    private String appliedLanguage;
    private boolean updateCheckRunning;
    private boolean destroyed;
    private boolean resumed;
    private List<NewsData.Post> posts;
    private ScrollView newsScroll;
    private LinearLayout newsColumn;
    private String newsId;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        section = savedInstanceState == null
                ? getIntent().getIntExtra(EXTRA_SECTION, SECTION_NEWS)
                : savedInstanceState.getInt("section", SECTION_NEWS);
        if (section != SECTION_COMICS) section = SECTION_NEWS;
        newsId = validNewsId(savedInstanceState == null
                ? getIntent().getStringExtra(EXTRA_NEWS_ID)
                : savedInstanceState.getString("newsId"));
        appliedTheme = ThemeStore.get(this);
        appliedLanguage = LanguageStore.get(this);
        availableUpdate = cachedUpdate;
        ThemeStore.applyWindow(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(ThemeStore.background(this));
        main = AppUi.vertical(this);
        main.setFitsSystemWindows(true);
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        createDrawer();
        render();
    }

    private void render() {
        main.removeAllViews();
        LinearLayout top = AppUi.horizontal(this);
        ImageButton menu = AppUi.iconButton(this, R.drawable.ic_menu, getString(R.string.menu));
        menu.setOnClickListener(view -> toggleDrawer());
        top.addView(menu);
        TextView brand = AppUi.heading(this, getString(R.string.app_name));
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        main.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        updateBanner = AppUi.text(this, "", 15, ThemeStore.accent(this));
        updateBanner.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        updateBanner.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 12), AppUi.dp(this, 16), AppUi.dp(this, 12));
        updateBanner.setBackgroundColor(ThemeStore.panel(this));
        updateBanner.setOnClickListener(view -> startActivity(new Intent(this, SettingsActivity.class)));
        main.addView(updateBanner);
        showAvailableUpdate();
        if (section == 0) {
            main.addView(buildNews(), new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            main.addView(buildComics(), new LinearLayout.LayoutParams(-1, 0, 1));
        }
        LinearLayout navigation = AppUi.horizontal(this);
        navigation.setGravity(Gravity.CENTER);
        navigation.addView(navigationButton(R.drawable.ic_news, LanguageStore.NEWS, 0),
                new LinearLayout.LayoutParams(0, -1, 1));
        navigation.addView(navigationButton(R.drawable.ic_comic, LanguageStore.COMICS, 1),
                new LinearLayout.LayoutParams(0, -1, 1));
        main.addView(navigation, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 60)));
    }

    private void checkForUpdates() {
        if (updateCheckRunning || destroyed) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (lastUpdateCheck > 0 && now - lastUpdateCheck < UPDATE_CHECK_INTERVAL) return;
        updateCheckRunning = true;
        executor.execute(() -> {
            try {
                AppUpdate.Release release = AppUpdate.load();
                mainHandler.post(() -> {
                    lastUpdateCheck = android.os.SystemClock.elapsedRealtime();
                    cachedUpdate = release.isNewerThanCurrent() ? release : null;
                    applyUpdate(cachedUpdate);
                });
            } catch (Exception error) {
                mainHandler.post(() -> updateCheckRunning = false);
            }
        });
    }

    void applyUpdate(AppUpdate.Release release) {
        updateCheckRunning = false;
        if (destroyed) return;
        availableUpdate = release;
        showAvailableUpdate();
    }

    private void showAvailableUpdate() {
        if (updateBanner == null) return;
        boolean visible = availableUpdate != null;
        updateBanner.setText(visible ? LanguageStore.text(this, LanguageStore.UPDATE_AVAILABLE)
                + " " + availableUpdate.versionName : "");
        updateBanner.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private View navigationButton(int icon, int label, int target) {
        LinearLayout item = AppUi.navigationItem(this, icon, LanguageStore.text(this, label));
        item.setGravity(Gravity.CENTER);
        item.setOnClickListener(view -> showSection(target));
        return item;
    }

    private ScrollView contentScroll() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        return scroll;
    }

    private LinearLayout contentColumn(ScrollView scroll) {
        LinearLayout column = AppUi.vertical(this);
        column.setPadding(AppUi.dp(this, 16), 0, AppUi.dp(this, 16), AppUi.dp(this, 16));
        scroll.addView(column, new ScrollView.LayoutParams(-1, -2));
        return column;
    }

    private ScrollView buildNews() {
        newsScroll = contentScroll();
        LinearLayout column = contentColumn(newsScroll);
        newsColumn = column;
        column.addView(AppUi.screenTitle(this, LanguageStore.text(this, LanguageStore.NEWS)));
        if (posts != null) {
            renderPosts(column);
            if (newsId != null && !containsPost(newsId)) openPermalink();
        } else {
            column.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.LOADING), 16,
                    ThemeStore.muted(this)));
            loadNews(column);
        }
        return newsScroll;
    }

    private void openPermalink() {
        String target = NewsData.permalinkUrl(newsId);
        newsId = null;
        if (!target.isEmpty()) startActivity(new android.content.Intent(this, WebActivity.class)
                .putExtra(WebActivity.EXTRA_URL, target));
    }

    private boolean containsPost(String id) {
        if (posts == null) return false;
        for (NewsData.Post post : posts) {
            if (post.id.equals(id)) return true;
        }
        return false;
    }

    private void loadNews(LinearLayout column) {
        executor.execute(() -> {
            try {
                try {
                    List<NewsData.Post> restored = NewsData.readPersistent(getApplicationContext());
                    mainHandler.post(() -> displayNews(column, restored, false));
                } catch (Exception ignored) {
                }
                List<NewsData.Post> loaded = NewsData.load(getApplicationContext());
                mainHandler.post(() -> displayNews(column, loaded, true));
            } catch (Exception error) {
                mainHandler.post(() -> {
                    if (destroyed || section != 0 || posts != null) return;
                    column.removeAllViews();
                    column.addView(AppUi.screenTitle(this, LanguageStore.text(this, LanguageStore.NEWS)));
                    TextView message = AppUi.text(this, LanguageStore.text(this, LanguageStore.ERROR), 16,
                            ThemeStore.muted(this));
                    column.addView(message);
                    TextView retry = AppUi.text(this, LanguageStore.text(this, LanguageStore.RETRY), 16,
                            ThemeStore.accent(this));
                    retry.setPadding(0, AppUi.dp(this, 20), 0, 0);
                    retry.setOnClickListener(view -> recreate());
                    column.addView(retry);
                });
            }
        });
    }

    private void displayNews(LinearLayout column, List<NewsData.Post> loaded, boolean preserveScroll) {
        if (destroyed || section != 0) return;
        int scrollY = preserveScroll && newsScroll != null ? newsScroll.getScrollY() : 0;
        posts = loaded;
        column.removeAllViews();
        column.addView(AppUi.screenTitle(this, LanguageStore.text(this, LanguageStore.NEWS)));
        renderPosts(column);
        if (scrollY > 0 && newsId == null && newsScroll != null) {
            newsScroll.post(() -> newsScroll.scrollTo(0, scrollY));
        }
    }

    private void renderPosts(LinearLayout column) {
        View requestedPost = null;
        for (NewsData.Post post : posts) {
            LinearLayout card = AppUi.card(this);
            card.setTag(post.id);
            if (post.id.equals(newsId)) requestedPost = card;
            LinearLayout meta = AppUi.horizontal(this);
            TextView date = AppUi.text(this, post.date(LanguageStore.get(this)), 12, ThemeStore.muted(this));
            meta.addView(date, new LinearLayout.LayoutParams(0, -2, 1));
            ImageButton share = AppUi.iconButton(this, R.drawable.ic_share,
                    LanguageStore.text(this, LanguageStore.SHARE));
            share.setOnClickListener(view -> NewsShare.share(this, post, LanguageStore.get(this)));
            meta.addView(share);
            card.addView(meta);
            TextView title = AppUi.text(this, post.title(LanguageStore.get(this)), 22, ThemeStore.text(this));
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setPadding(0, AppUi.dp(this, 6), 0, AppUi.dp(this, 10));
            card.addView(title);
            if (!post.videoUrl.isEmpty()) {
                ImageView thumbnail = new ImageView(this);
                thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbnail.setBackgroundColor(ThemeStore.background(this));
                thumbnail.setContentDescription(post.title(LanguageStore.get(this)));
                card.addView(thumbnail, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 200)));
                String thumbnailUrl = post.posterUrl(LanguageStore.get(this));
                ImageLoader.load(thumbnail, thumbnailUrl, view -> {
                    LinkOpener.open(this, post.mediaUrl(LanguageStore.get(this)));
                });
            }
            String fullText = post.text(LanguageStore.get(this));
            if (NewsData.shouldCollapseText(fullText)) {
                NewsData.ArticleParts parts = NewsData.splitArticleText(fullText);
                card.addView(linkedText(post, parts.preview));
                LinearLayout expanded = AppUi.vertical(this);
                if (!parts.remainder.isEmpty()) expanded.addView(linkedText(post, parts.remainder));
                addSources(expanded, post);
                boolean expandedByLink = post.id.equals(newsId);
                expanded.setVisibility(expandedByLink ? View.VISIBLE : View.GONE);
                TextView toggle = AppUi.text(this,
                        LanguageStore.text(this, expandedByLink
                                ? LanguageStore.CLOSE_ARTICLE : LanguageStore.READ_ARTICLE), 16, ThemeStore.accent(this));
                toggle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                toggle.setPadding(0, AppUi.dp(this, 14), 0, AppUi.dp(this, 4));
                toggle.setMinHeight(AppUi.dp(this, 48));
                toggle.setClickable(true);
                toggle.setFocusable(true);
                toggle.setTag("news-expand-" + post.id);
                toggle.setOnClickListener(view -> {
                    boolean show = expanded.getVisibility() != View.VISIBLE;
                    expanded.setVisibility(show ? View.VISIBLE : View.GONE);
                    toggle.setText(LanguageStore.text(this, show
                            ? LanguageStore.CLOSE_ARTICLE : LanguageStore.READ_ARTICLE));
                });
                card.addView(toggle);
                card.addView(expanded);
            } else {
                card.addView(linkedText(post, fullText));
                addSources(card, post);
            }
            column.addView(card);
        }
        if (requestedPost != null && newsScroll != null) {
            View target = requestedPost;
            newsScroll.post(() -> newsScroll.scrollTo(0, target.getTop()));
        }
    }

    private TextView linkedText(NewsData.Post post, String content) {
        SpannableStringBuilder text = new SpannableStringBuilder(content);
        Matcher matcher = CITATION.matcher(text);
        while (matcher.find()) {
            int sourceIndex = Integer.parseInt(matcher.group(1)) - 1;
            if (sourceIndex < 0 || sourceIndex >= post.sources.size()) continue;
            NewsData.Source source = post.sources.get(sourceIndex);
            text.setSpan(new ClickableSpan() {
                @Override public void onClick(View view) {
                    LinkOpener.open(MainActivity.this, source.url);
                }

                @Override public void updateDrawState(android.text.TextPaint paint) {
                    paint.setColor(ThemeStore.accent(MainActivity.this));
                    paint.setUnderlineText(false);
                    paint.setFakeBoldText(true);
                }
            }, matcher.start(), matcher.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView view = AppUi.text(this, text, 16, ThemeStore.text(this));
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setLineSpacing(AppUi.dp(this, 4), 1.05f);
        return view;
    }

    private void addSources(LinearLayout card, NewsData.Post post) {
        if (post.sources.isEmpty()) return;
        card.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.SOURCES)));
        for (int i = 0; i < post.sources.size(); i++) {
            NewsData.Source source = post.sources.get(i);
            TextView link = AppUi.text(this, (i + 1) + ". " + source.label, 14, ThemeStore.accent(this));
            link.setPadding(0, AppUi.dp(this, 5), 0, AppUi.dp(this, 5));
            link.setOnClickListener(view -> LinkOpener.open(this, source.url));
            card.addView(link);
        }
    }

    private ScrollView buildComics() {
        ScrollView scroll = contentScroll();
        LinearLayout column = contentColumn(scroll);
        column.addView(AppUi.screenTitle(this, LanguageStore.text(this, LanguageStore.COMICS)));
        List<ComicCatalog.Group> cached = ComicCatalogLoader.cached(getApplicationContext());
        renderContinueReading(column, cached);
        renderComicGroups(column, cached);
        loadComics(column);
        return scroll;
    }

    private void loadComics(LinearLayout column) {
        executor.execute(() -> {
            List<ComicCatalog.Group> groups = ComicCatalogLoader.load(getApplicationContext());
            mainHandler.post(() -> {
                if (destroyed || section != 1) return;
                column.removeAllViews();
                column.addView(AppUi.screenTitle(this, LanguageStore.text(this, LanguageStore.COMICS)));
                renderContinueReading(column, groups);
                renderComicGroups(column, groups);
            });
        });
    }

    private void renderContinueReading(LinearLayout column, List<ComicCatalog.Group> groups) {
        ComicReadingStore.Position position = ComicReadingStore.load(this);
        if (position == null) return;
        ComicLinkResolver.Target target = ComicLinkResolver.resolve("/comics/" + position.path, groups);
        if (target == null) return;
        ComicCatalog.Episode episode = groups.get(target.group).episodes.get(target.episode);
        String label = LanguageStore.text(this, LanguageStore.CONTINUE_READING)
                + " · " + episode.title(LanguageStore.get(this));
        TextView entry = AppUi.text(this, label, 16, ThemeStore.accent(this));
        entry.setTag("continue-reading");
        entry.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        entry.setGravity(Gravity.CENTER_VERTICAL);
        entry.setMinHeight(AppUi.dp(this, 48));
        entry.setPadding(0, AppUi.dp(this, 4), 0, AppUi.dp(this, 8));
        entry.setClickable(true);
        entry.setFocusable(true);
        entry.setForeground(getDrawable(android.R.drawable.list_selector_background));
        entry.setOnClickListener(view -> startActivity(new Intent(this, ComicActivity.class)
                .putExtra(ComicActivity.EXTRA_PATH, "/comics/" + episode.path)
                .putExtra(ComicActivity.EXTRA_RESTORE_POSITION, true)));
        column.addView(entry);
    }

    private void renderComicGroups(LinearLayout column, List<ComicCatalog.Group> groups) {
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            ComicCatalog.Group group = groups.get(groupIndex);
            TextView groupHeader = AppUi.sectionHeading(this, "▸ " + group.title(LanguageStore.get(this)));
            groupHeader.setClickable(true);
            groupHeader.setFocusable(true);
            groupHeader.setForeground(getDrawable(android.R.drawable.list_selector_background));
            column.addView(groupHeader);
            LinearLayout episodesColumn = AppUi.vertical(this);
            episodesColumn.setVisibility(View.GONE);
            column.addView(episodesColumn);
            groupHeader.setOnClickListener(view -> {
                boolean expand = episodesColumn.getVisibility() != View.VISIBLE;
                episodesColumn.setVisibility(expand ? View.VISIBLE : View.GONE);
                groupHeader.setText((expand ? "▾ " : "▸ ") + group.title(LanguageStore.get(this)));
            });
            for (int episodeIndex = 0; episodeIndex < group.episodes.size(); episodeIndex++) {
                ComicCatalog.Episode episode = group.episodes.get(episodeIndex);
                LinearLayout card = AppUi.card(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                ImageView cover = new ImageView(this);
                cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                cover.setBackgroundColor(ThemeStore.background(this));
                card.addView(cover, new LinearLayout.LayoutParams(AppUi.dp(this, 88), AppUi.dp(this, 110)));
                ImageLoader.load(cover, episode.coverUrl());
                TextView title = AppUi.text(this, episode.title(LanguageStore.get(this)), 17, ThemeStore.text(this));
                title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                title.setPadding(AppUi.dp(this, 16), 0, 0, 0);
                card.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
                card.setOnClickListener(view -> startActivity(new Intent(this, ComicActivity.class)
                        .putExtra(ComicActivity.EXTRA_PATH, "/comics/" + episode.path)));
                episodesColumn.addView(card);
            }
        }
    }

    private void showSection(int selected) {
        section = selected;
        closeDrawer();
        render();
    }

    private void createDrawer() {
        drawer = new FrameLayout(this);
        drawer.setBackgroundColor(0x80000000);
        drawer.setVisibility(View.GONE);
        drawer.setOnClickListener(view -> closeDrawer());
        LinearLayout panel = AppUi.vertical(this);
        panel.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 12), AppUi.dp(this, 12), AppUi.dp(this, 12));
        panel.setFitsSystemWindows(true);
        panel.setBackgroundColor(ThemeStore.panel(this));
        panel.setOnClickListener(view -> {});
        drawer.addView(panel, new FrameLayout.LayoutParams(AppUi.dp(this, 280), -1));
        TextView drawerTitle = AppUi.heading(this, getString(R.string.app_name));
        drawerTitle.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 8), 0, AppUi.dp(this, 8));
        panel.addView(drawerTitle);
        LinearLayout walletSummary = AppUi.horizontal(this);
        walletTotal = AppUi.text(this, "", 20, ThemeStore.accent(this));
        walletTotal.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        walletTotal.setPadding(AppUi.dp(this, 12), 0, 0, AppUi.dp(this, 8));
        walletSummary.addView(walletTotal, new LinearLayout.LayoutParams(0, -2, 1));
        walletPrivacyButton = AppUi.iconButton(this, R.drawable.ic_eye, "");
        walletPrivacyButton.setOnClickListener(view -> {
            BalancePrivacyStore.toggle(this);
            renderWalletTotal();
        });
        walletSummary.addView(walletPrivacyButton);
        panel.addView(walletSummary);
        walletFiatTotal = AppUi.text(this, "", 14, ThemeStore.muted(this));
        walletFiatTotal.setPadding(AppUi.dp(this, 12), 0, 0, AppUi.dp(this, 8));
        walletFiatTotal.setVisibility(View.GONE);
        panel.addView(walletFiatTotal);
        walletRateRetry = AppUi.actionButton(this, LanguageStore.RATE_RETRY, false);
        walletRateRetry.setVisibility(View.GONE);
        walletRateRetry.setOnClickListener(view -> renderWalletTotal());
        panel.addView(walletRateRetry);
        renderWalletTotal();
        ScrollView navigationScroll = new ScrollView(this);
        LinearLayout navigation = AppUi.vertical(this);
        navigationScroll.addView(navigation, new ScrollView.LayoutParams(-1, -2));
        panel.addView(navigationScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        navigation.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.CONTENT)));
        LinearLayout news = AppUi.navigationItem(this, R.drawable.ic_news, LanguageStore.text(this, LanguageStore.NEWS));
        news.setOnClickListener(view -> showSection(0));
        navigation.addView(news);
        LinearLayout comics = AppUi.navigationItem(this, R.drawable.ic_comic, LanguageStore.text(this, LanguageStore.COMICS));
        comics.setOnClickListener(view -> showSection(1));
        navigation.addView(comics);
        LinearLayout pdfTools = AppUi.navigationItem(this, R.drawable.ic_pdf, LanguageStore.text(this, LanguageStore.PDF_TOOLS));
        pdfTools.setOnClickListener(view -> {
            closeDrawer();
            startActivity(new Intent(this, PdfToolsActivity.class));
        });
        navigation.addView(pdfTools);
        LinearLayout billing = AppUi.navigationItem(this, R.drawable.ic_invoice, LanguageStore.text(this, LanguageStore.BILLING));
        billing.setOnClickListener(view -> {
            closeDrawer();
            startActivity(new Intent(this, eu.neincoin.app.billing.BillingHomeActivity.class));
        });
        navigation.addView(billing);
        navigation.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.WALLET)));
        LinearLayout wallet = AppUi.navigationItem(this, R.drawable.ic_wallet, LanguageStore.text(this, LanguageStore.WALLET));
        wallet.setOnClickListener(view -> {
            closeDrawer();
            startActivity(new Intent(this, WalletActivity.class));
        });
        navigation.addView(wallet);
        LinearLayout token = AppUi.navigationItem(this, R.drawable.ic_chart, LanguageStore.text(this, LanguageStore.TOKEN));
        token.setOnClickListener(view -> {
            closeDrawer();
            LinkOpener.open(this, TOKEN_URL);
        });
        navigation.addView(token);
        navigation.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.NFT_GROUP)));
        LinearLayout nfts = AppUi.navigationItem(this, R.drawable.ic_gallery,
                LanguageStore.text(this, LanguageStore.NFT_ALL_WALLETS));
        nfts.setOnClickListener(view -> {
            closeDrawer();
            startActivity(NftGalleryActivity.intent(this,
                    WalletBalances.allAddresses(WalletBalances.preferences(this))));
        });
        navigation.addView(nfts);
        LinearLayout marketplace = AppUi.navigationItem(this, R.drawable.ic_marketplace,
                LanguageStore.text(this, LanguageStore.MARKETPLACE));
        marketplace.setOnClickListener(view -> {
            closeDrawer();
            startActivity(new Intent(this, MarketplaceActivity.class));
        });
        navigation.addView(marketplace);
        navigation.addView(AppUi.sectionHeading(this, LanguageStore.text(this, LanguageStore.SETTINGS)));
        LinearLayout settings = AppUi.navigationItem(this, R.drawable.ic_settings, LanguageStore.text(this, LanguageStore.SETTINGS));
        settings.setOnClickListener(view -> {
            closeDrawer();
            startActivity(new Intent(this, SettingsActivity.class));
        });
        navigation.addView(settings);
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
    }

    void renderWalletTotal() {
        if (walletTotal == null) return;
        int request = ++fiatRequest;
        boolean hidden = BalancePrivacyStore.isHidden(this);
        walletPrivacyButton.setImageResource(hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye);
        walletPrivacyButton.setContentDescription(LanguageStore.text(this,
                hidden ? LanguageStore.SHOW_BALANCES : LanguageStore.HIDE_BALANCES));
        String value = "—";
        walletFiatTotal.setVisibility(View.GONE);
        walletRateRetry.setVisibility(View.GONE);
        java.math.BigDecimal total = WalletBalances.totalNein(WalletBalances.preferences(this));
        if (total != null) {
            if (walletLocked()) {
                value = "•••";
            } else if (hidden) {
                value = "••••";
            } else {
                java.text.NumberFormat format = java.text.NumberFormat.getNumberInstance(
                        new java.util.Locale(LanguageStore.get(this)));
                format.setMaximumFractionDigits(6);
                format.setMinimumFractionDigits(0);
                value = format.format(total);
                loadFiatTotal(total, request);
            }
        }
        walletTotal.setText(value);
    }

    private boolean walletLocked() {
        return (BiometricLockStore.isEnabled(this, BiometricLockStore.APP)
                && !BiometricLockStore.isUnlocked(BiometricLockStore.APP))
                || (BiometricLockStore.isEnabled(this, BiometricLockStore.WALLET)
                && !BiometricLockStore.isUnlocked(BiometricLockStore.WALLET));
    }

    private void loadFiatTotal(java.math.BigDecimal total, int request) {
        String currency = DisplayCurrencyStore.get(this);
        walletFiatTotal.setVisibility(View.VISIBLE);
        walletFiatTotal.setText(LanguageStore.text(this, LanguageStore.RATE_LOADING));
        executor.execute(() -> {
            try {
                InvoiceRateService.Quote quote = rateProvider.quote("NEIN", currency);
                runOnUiThread(() -> {
                    if (destroyed || request != fiatRequest || walletLocked()
                            || BalancePrivacyStore.isHidden(MainActivity.this)) return;
                    String summary = formatFiatSummary(total, quote);
                    if (quote.stale) {
                        String time = java.text.DateFormat.getDateTimeInstance(
                                java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                                .format(new java.util.Date(quote.timestamp));
                        summary += "\n" + String.format(java.util.Locale.ROOT,
                                LanguageStore.text(MainActivity.this, LanguageStore.RATE_STALE), time);
                    }
                    walletFiatTotal.setText(summary);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed || request != fiatRequest || walletLocked()
                            || BalancePrivacyStore.isHidden(MainActivity.this)) return;
                    walletFiatTotal.setText(LanguageStore.text(MainActivity.this, LanguageStore.RATE_ERROR));
                    walletRateRetry.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    static String formatFiatSummary(java.math.BigDecimal total, InvoiceRateService.Quote quote) {
        java.math.BigDecimal converted = total.multiply(quote.rate);
        java.text.NumberFormat format = java.text.NumberFormat.getNumberInstance(java.util.Locale.US);
        format.setMaximumFractionDigits(2);
        format.setMinimumFractionDigits(0);
        return "≈ " + format.format(converted) + " " + quote.currency;
    }

    private void toggleDrawer() {
        renderWalletTotal();
        drawer.setVisibility(drawer.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }

    private void closeDrawer() {
        if (drawer != null) drawer.setVisibility(View.GONE);
    }

    @Override protected void onResume() {
        super.onResume();
        if (appliedTheme != ThemeStore.get(this) || !appliedLanguage.equals(LanguageStore.get(this))) {
            recreate();
            return;
        }
        if (resumed && section == SECTION_COMICS) render();
        if (resumed && section == SECTION_NEWS && posts != null && newsColumn != null) loadNews(newsColumn);
        resumed = true;
        checkForUpdates();
        renderWalletTotal();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        section = intent.getIntExtra(EXTRA_SECTION, SECTION_NEWS);
        if (section != SECTION_COMICS) section = SECTION_NEWS;
        newsId = validNewsId(intent.getStringExtra(EXTRA_NEWS_ID));
        render();
    }

    private static String validNewsId(String id) {
        return id != null && id.matches("[a-f0-9]{24}") ? id : null;
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("section", section);
        outState.putString("newsId", newsId);
        super.onSaveInstanceState(outState);
    }

    @Override public void onBackPressed() {
        if (drawer.getVisibility() == View.VISIBLE) {
            closeDrawer();
        } else if (section != 0) {
            showSection(0);
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        destroyed = true;
        fiatRequest++;
        executor.shutdownNow();
        super.onDestroy();
    }
}
