package eu.neincoin.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ComicSourcesActivity extends BaseActivity {
    private static final String EXTRA_PATH = "comic-sources-path";
    private ComicCatalog.Episode episode;
    private LinearLayout content;
    private ExecutorService executor;
    private boolean destroyed;

    static Intent intent(Context context, ComicCatalog.Episode episode) {
        return new Intent(context, ComicSourcesActivity.class).putExtra(EXTRA_PATH, episode.path);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(EXTRA_PATH);
        List<ComicCatalog.Group> groups = ComicCatalogLoader.cached(getApplicationContext());
        for (ComicCatalog.Group group : groups) {
            for (ComicCatalog.Episode candidate : group.episodes) {
                if (candidate.path.equals(path)) episode = candidate;
            }
        }
        if (episode == null) {
            for (ComicCatalog.Group group : ComicCatalog.GROUPS) {
                for (ComicCatalog.Episode candidate : group.episodes) {
                    if (candidate.path.equals(path)) episode = candidate;
                }
            }
        }
        if (episode == null || !episode.hasSources()) {
            finish();
            return;
        }
        ThemeStore.applyWindow(this);
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        int title = episode.hasFictionSources() ? LanguageStore.SOURCES_FICTION_TITLE : LanguageStore.SOURCES_TITLE;
        top.addView(AppUi.heading(this, LanguageStore.text(this, title)), new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        root.addView(AppUi.languageSelector(this, this::recreate));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 8), 0, AppUi.dp(this, 8), AppUi.dp(this, 20));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        executor = Executors.newSingleThreadExecutor();
        load();
    }

    private void load() {
        content.removeAllViews();
        addEpisodeHeader();
        content.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.SOURCES_LOADING), 16, ThemeStore.muted(this)));
        executor.execute(() -> {
            try {
                ComicSourcesCatalog.Result result = ComicSourcesCatalog.load(getApplicationContext(), episode);
                runOnUiThread(() -> {
                    if (!destroyed) render(result);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!destroyed) showError();
                });
            }
        });
    }

    private void addEpisodeHeader() {
        TextView title = AppUi.text(this, episode.title(LanguageStore.get(this)), 24, ThemeStore.text(this));
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        title.setPadding(AppUi.dp(this, 8), AppUi.dp(this, 8), AppUi.dp(this, 8), AppUi.dp(this, 12));
        content.addView(title);
        int intro = episode.hasFictionSources() ? LanguageStore.SOURCES_FICTION_INTRO : LanguageStore.SOURCES_INTRO;
        TextView description = AppUi.text(this, LanguageStore.text(this, intro), 16, ThemeStore.muted(this));
        description.setPadding(AppUi.dp(this, 8), 0, AppUi.dp(this, 8), AppUi.dp(this, 16));
        content.addView(description);
    }

    private void render(ComicSourcesCatalog.Result result) {
        content.removeAllViews();
        addEpisodeHeader();
        if (result.source != ComicSourcesCatalog.SOURCE_NETWORK) {
            TextView offline = AppUi.text(this, LanguageStore.text(this, LanguageStore.SOURCES_OFFLINE), 14, ThemeStore.muted(this));
            offline.setPadding(AppUi.dp(this, 8), 0, AppUi.dp(this, 8), AppUi.dp(this, 12));
            content.addView(offline);
        }
        String language = LanguageStore.get(this);
        JSONObject data = result.data;
        JSONArray rules = ComicSourcesCatalog.localizedArray(data.optJSONObject("rules"), language);
        if (rules.length() > 0) addNoteCard(LanguageStore.SOURCES_RULES, rules);
        JSONArray documents = data.optJSONArray("documents");
        for (int index = 0; index < documents.length(); index++) {
            addDocument(documents.optJSONObject(index), false);
        }
        if (data.has("article")) addDocument(data.optJSONObject("article"), true);
        JSONArray notices = ComicSourcesCatalog.localizedArray(data.optJSONObject("notices"), language);
        if (notices.length() > 0) addNoteCard(LanguageStore.SOURCES_NOTES, notices);
    }

    private void addDocument(JSONObject document, boolean article) {
        String language = LanguageStore.get(this);
        LinearLayout card = AppUi.card(this);
        card.addView(AppUi.text(this, ComicSourcesCatalog.localized(document.optJSONObject("titles"), language),
                20, ThemeStore.text(this)));
        JSONArray panels = document.optJSONArray("panels");
        if (panels != null && panels.length() > 0) {
            StringBuilder joined = new StringBuilder();
            for (int index = 0; index < panels.length(); index++) {
                if (index > 0) joined.append(", ");
                joined.append(panels.optInt(index));
            }
            TextView panelLabel = AppUi.text(this,
                    LanguageStore.text(this, LanguageStore.SOURCES_PANELS) + joined, 14, ThemeStore.accent(this));
            panelLabel.setPadding(0, AppUi.dp(this, 6), 0, 0);
            card.addView(panelLabel);
        }
        TextView description = AppUi.text(this,
                ComicSourcesCatalog.localized(document.optJSONObject("descriptions"), language),
                16, ThemeStore.muted(this));
        description.setPadding(0, AppUi.dp(this, 10), 0, AppUi.dp(this, 12));
        card.addView(description);
        android.widget.Button open = AppUi.actionButton(this,
                article ? LanguageStore.SOURCES_OPEN_ARTICLE : LanguageStore.SOURCES_OPEN_DOCUMENT, false);
        open.setOnClickListener(view -> LinkOpener.open(this, document.optString("url")));
        card.addView(open);
        content.addView(card);
    }

    private void addNoteCard(int label, JSONArray values) {
        LinearLayout card = AppUi.card(this);
        card.addView(AppUi.text(this, LanguageStore.text(this, label), 20, ThemeStore.accent(this)));
        for (int index = 0; index < values.length(); index++) {
            TextView value = AppUi.text(this, values.optString(index), 16, ThemeStore.muted(this));
            value.setPadding(0, AppUi.dp(this, 10), 0, 0);
            card.addView(value);
        }
        content.addView(card);
    }

    private void showError() {
        content.removeAllViews();
        addEpisodeHeader();
        content.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.SOURCES_ERROR), 16, ThemeStore.muted(this)));
        android.widget.Button retry = AppUi.actionButton(this, LanguageStore.RETRY, false);
        retry.setOnClickListener(view -> load());
        content.addView(retry);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (executor != null) executor.shutdownNow();
        super.onDestroy();
    }
}
