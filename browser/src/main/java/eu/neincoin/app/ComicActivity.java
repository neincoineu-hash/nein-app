package eu.neincoin.app;

import android.os.Bundle;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public final class ComicActivity extends BaseActivity {
    static final String EXTRA_GROUP = "comic-group";
    static final String EXTRA_EPISODE = "comic-episode";
    static final String EXTRA_PATH = "comic-path";
    static final String EXTRA_RESTORE_POSITION = "comic-restore-position";
    private static final String STATE_PATH = "reading-path";
    private static final String STATE_PANEL = "reading-panel";
    private static final String STATE_OFFSET = "reading-offset";
    private static final String STATE_PANEL_HEIGHT = "reading-panel-height";

    private final ArrayList<Panel> panelViews = new ArrayList<>();
    private ComicCatalog.Episode episode;
    private ScrollView scroll;
    private LinearLayout panels;
    private ViewTreeObserver.OnScrollChangedListener scrollListener;
    private ViewTreeObserver.OnPreDrawListener preDrawListener;
    private View.OnLayoutChangeListener layoutListener;
    private ComicReadingStore.Position pendingPosition;
    private boolean loadingVisible;
    private android.widget.Button offlineButton;
    private TextView offlineStatus;
    private ComicOfflineDownloader offlineDownloader;
    private boolean offlineFailed;
    private int offlineCompleted;
    private int offlineTotal;

    private static final class Panel {
        ImageView view;
        String url;
        boolean requested;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        List<ComicCatalog.Group> groups = ComicCatalogLoader.cached(getApplicationContext());
        String path = getIntent().getStringExtra(EXTRA_PATH);
        if (path != null) {
            ComicLinkResolver.Target target = ComicLinkResolver.resolve(path, groups);
            if (target == null) {
                startActivity(new android.content.Intent(this, MainActivity.class)
                        .putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_COMICS));
                finish();
                return;
            }
            episode = groups.get(target.group).episodes.get(target.episode);
        } else {
            int groupIndex = getIntent().getIntExtra(EXTRA_GROUP, -1);
            int episodeIndex = getIntent().getIntExtra(EXTRA_EPISODE, -1);
            if (groupIndex < 0 || groupIndex >= groups.size()) {
                finish();
                return;
            }
            ComicCatalog.Group group = groups.get(groupIndex);
            if (episodeIndex < 0 || episodeIndex >= group.episodes.size()) {
                finish();
                return;
            }
            episode = group.episodes.get(episodeIndex);
        }
        pendingPosition = requestedPosition(savedInstanceState, groups);
        ThemeStore.applyWindow(this);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        TextView heading = AppUi.heading(this, LanguageStore.text(this, LanguageStore.COMICS));
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        root.addView(AppUi.languageSelector(this, this::recreate));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        panels = AppUi.vertical(this);
        panels.setPadding(AppUi.dp(this, 8), 0, AppUi.dp(this, 8), AppUi.dp(this, 16));
        scroll.addView(panels, new ScrollView.LayoutParams(-1, -2));
        TextView title = AppUi.text(this, episode.title(LanguageStore.get(this)), 24, ThemeStore.text(this));
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        title.setPadding(AppUi.dp(this, 8), AppUi.dp(this, 8), AppUi.dp(this, 8), AppUi.dp(this, 16));
        panels.addView(title);
        offlineButton = AppUi.actionButton(this, LanguageStore.DOWNLOAD_OFFLINE, false);
        offlineButton.setOnClickListener(view -> startOfflineDownload());
        panels.addView(offlineButton);
        offlineStatus = AppUi.text(this, "", 14, ThemeStore.muted(this));
        offlineStatus.setPadding(AppUi.dp(this, 8), 0, AppUi.dp(this, 8), AppUi.dp(this, 8));
        panels.addView(offlineStatus);
        offlineDownloader = new ComicOfflineDownloader(getApplicationContext());
        refreshOfflineState();
        for (int panel = 1; panel <= episode.panelCount; panel++) {
            ImageView image = new ImageView(this);
            image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setMinimumHeight(AppUi.dp(this, 160));
            image.setContentDescription(getString(R.string.page, panel, episode.panelCount));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMargins(0, 0, 0, AppUi.dp(this, 10));
            panels.addView(image, params);
            Panel item = new Panel();
            item.view = image;
            item.url = episode.panelUrl(LanguageStore.get(this), panel);
            panelViews.add(item);
        }
        if (episode.hasSources()) {
            LinearLayout card = AppUi.card(this);
            int sourceTitle = episode.hasFictionSources() ? LanguageStore.SOURCES_FICTION_TITLE : LanguageStore.SOURCES_TITLE;
            int meta = episode.hasFictionSources() ? LanguageStore.SOURCES_FICTION_META : LanguageStore.SOURCES_META;
            card.addView(AppUi.text(this, LanguageStore.text(this, sourceTitle), 22, ThemeStore.accent(this)));
            TextView description = AppUi.text(this, LanguageStore.text(this, meta), 14, ThemeStore.muted(this));
            description.setPadding(0, AppUi.dp(this, 6), 0, 0);
            card.addView(description);
            TextView arrow = AppUi.text(this, "→", 28, ThemeStore.accent(this));
            arrow.setPadding(0, AppUi.dp(this, 8), 0, 0);
            card.addView(arrow);
            card.setOnClickListener(view -> startActivity(ComicSourcesActivity.intent(this, episode)));
            panels.addView(card);
        }
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        scrollListener = () -> {
            loadVisiblePanels();
            saveReadingPosition();
        };
        scroll.getViewTreeObserver().addOnScrollChangedListener(scrollListener);
        preDrawListener = () -> {
            restorePendingPosition();
            return true;
        };
        scroll.getViewTreeObserver().addOnPreDrawListener(preDrawListener);
        layoutListener = (view, left, changedTop, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            loadVisiblePanels();
            restorePendingPosition();
        };
        panels.addOnLayoutChangeListener(layoutListener);
        requestRestoreAnchor();
        scroll.post(() -> {
            loadVisiblePanels();
            restorePendingPosition();
        });
    }

    private ComicReadingStore.Position requestedPosition(Bundle state, List<ComicCatalog.Group> groups) {
        if (state != null) {
            if (state.containsKey(STATE_PANEL)) {
                String path = state.getString(STATE_PATH, "");
                int panel = state.getInt(STATE_PANEL, 0);
                int panelHeight = state.getInt(STATE_PANEL_HEIGHT, 0);
                if (matchesEpisode(path, groups) && panel > 0 && panelHeight > 0) {
                    return new ComicReadingStore.Position(path, panel,
                            state.getInt(STATE_OFFSET, 0), panelHeight);
                }
            }
            return null;
        }
        if (!getIntent().getBooleanExtra(EXTRA_RESTORE_POSITION, false)) return null;
        ComicReadingStore.Position stored = ComicReadingStore.load(this);
        return stored != null && matchesEpisode(stored.path, groups) ? stored : null;
    }

    private boolean matchesEpisode(String path, List<ComicCatalog.Group> groups) {
        String resolvedPath = path != null && path.startsWith("/") ? path : "/comics/" + path;
        ComicLinkResolver.Target target = ComicLinkResolver.resolve(resolvedPath, groups);
        return target != null && groups.get(target.group).episodes.get(target.episode) == episode;
    }

    private void requestRestoreAnchor() {
        if (pendingPosition == null || pendingPosition.panel > panelViews.size()) {
            pendingPosition = null;
            return;
        }
        for (int index = 0; index < pendingPosition.panel; index++) {
            requestPanel(panelViews.get(index));
        }
    }

    private Panel pendingAnchor() {
        if (pendingPosition == null) return null;
        if (pendingPosition.panel > panelViews.size()) {
            pendingPosition = null;
            return null;
        }
        return panelViews.get(pendingPosition.panel - 1);
    }

    private void requestPanel(Panel panel) {
        if (panel.requested) return;
        panel.requested = true;
        ImageLoader.loadComic(panel.view, panel.url);
    }

    private void loadVisiblePanels() {
        if (loadingVisible || scroll == null || panels == null) return;
        loadingVisible = true;
        try {
            int preload = Math.max(scroll.getHeight(), AppUi.dp(this, 600));
            int visibleTop = scroll.getScrollY() - preload;
            int visibleBottom = scroll.getScrollY() + scroll.getHeight() + preload;
            for (Panel panel : panelViews) {
                if (panel.view.getBottom() < visibleTop || panel.view.getTop() > visibleBottom) continue;
                requestPanel(panel);
            }
        } finally {
            loadingVisible = false;
        }
    }

    private void restorePendingPosition() {
        Panel anchor = pendingAnchor();
        if (anchor == null) return;
        requestRestoreAnchor();
        if (!scroll.isLaidOut() || scroll.getHeight() == 0
                || scroll.isLayoutRequested() || panels.isLayoutRequested()) {
            return;
        }
        for (int index = 0; index < pendingPosition.panel; index++) {
            ImageView view = panelViews.get(index).view;
            if (!view.isLaidOut() || view.getHeight() == 0 || view.getDrawable() == null
                    || view.isLayoutRequested()) {
                return;
            }
        }
        int scaledOffset = Math.round(pendingPosition.offset
                * (anchor.view.getHeight() / (float) pendingPosition.panelHeight));
        int targetY = anchor.view.getTop() + scaledOffset;
        pendingPosition = null;
        scroll.scrollTo(0, targetY);
        loadVisiblePanels();
        saveReadingPosition();
    }

    private void startOfflineDownload() {
        if (offlineDownloader == null || offlineDownloader.isRunning()) return;
        offlineFailed = false;
        ArrayList<String> urls = episodeUrls();
        offlineDownloader.download(urls, (completed, total, running, error) -> {
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                offlineCompleted = completed;
                offlineTotal = total;
                offlineFailed = error != null && !error.isEmpty();
                refreshOfflineState();
            });
        });
        refreshOfflineState();
    }

    private void refreshOfflineState() {
        if (offlineButton == null || offlineStatus == null || episode == null) return;
        ArrayList<String> urls = episodeUrls();
        boolean complete = ComicOfflineStore.isComplete(this, urls);
        boolean running = offlineDownloader != null && offlineDownloader.isRunning();
        if (offlineTotal == 0) offlineTotal = urls.size();
        if (!running) offlineCompleted = cachedPanelCount(urls);
        String progress = String.format(java.util.Locale.ROOT,
                LanguageStore.text(this, LanguageStore.OFFLINE_PANELS_PROGRESS), offlineCompleted, offlineTotal);
        if (complete) {
            offlineButton.setText(LanguageStore.text(this, LanguageStore.OFFLINE_DOWNLOADED));
            offlineButton.setEnabled(false);
            offlineStatus.setText("");
        } else if (running) {
            offlineButton.setText(LanguageStore.text(this, LanguageStore.OFFLINE_DOWNLOADING));
            offlineButton.setEnabled(false);
            offlineStatus.setText(progress);
        } else {
            offlineButton.setText(LanguageStore.text(this,
                    offlineFailed ? LanguageStore.RETRY : LanguageStore.DOWNLOAD_OFFLINE));
            offlineButton.setEnabled(true);
            offlineStatus.setText(offlineFailed
                    ? LanguageStore.text(this, LanguageStore.OFFLINE_DOWNLOAD_FAILED)
                            + (offlineCompleted > 0 ? "\n" + progress : "")
                    : offlineCompleted > 0 ? progress : "");
        }
    }

    private int cachedPanelCount(ArrayList<String> urls) {
        int count = 0;
        for (String url : urls) if (ComicImageCache.contains(this, url)) count++;
        return count;
    }

    private ArrayList<String> episodeUrls() {
        ArrayList<String> urls = new ArrayList<>();
        String language = LanguageStore.get(this);
        for (int panel = 1; panel <= episode.panelCount; panel++) {
            urls.add(episode.panelUrl(language, panel));
        }
        return urls;
    }

    private ComicReadingStore.Position currentPosition() {
        if (scroll == null || scroll.getHeight() == 0 || episode == null) return null;
        int scrollY = scroll.getScrollY();
        int viewportBottom = scrollY + scroll.getHeight();
        for (int index = 0; index < panelViews.size(); index++) {
            ImageView view = panelViews.get(index).view;
            if (view.getHeight() > 0 && view.getBottom() > scrollY && view.getTop() < viewportBottom) {
                return new ComicReadingStore.Position(episode.path, index + 1,
                        view.getTop() - scrollY, view.getHeight());
            }
        }
        return null;
    }

    private void saveReadingPosition() {
        if (pendingPosition != null) return;
        ComicReadingStore.Position position = currentPosition();
        if (position != null) ComicReadingStore.save(getApplicationContext(), position);
    }

    @Override protected void onPause() {
        saveReadingPosition();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        ComicReadingStore.Position position = pendingPosition != null ? pendingPosition : currentPosition();
        if (position != null) {
            outState.putString(STATE_PATH, position.path);
            outState.putInt(STATE_PANEL, position.panel);
            outState.putInt(STATE_OFFSET, position.offset);
            outState.putInt(STATE_PANEL_HEIGHT, position.panelHeight);
        }
        saveReadingPosition();
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        if (scroll != null && scroll.getViewTreeObserver().isAlive()) {
            if (scrollListener != null) {
                scroll.getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
            }
            if (preDrawListener != null) {
                scroll.getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
            }
        }
        if (panels != null && layoutListener != null) panels.removeOnLayoutChangeListener(layoutListener);
        if (offlineDownloader != null) offlineDownloader.shutdown();
        super.onDestroy();
    }
}
