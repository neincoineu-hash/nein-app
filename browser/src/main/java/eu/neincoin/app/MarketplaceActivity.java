package eu.neincoin.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MarketplaceActivity extends BaseActivity {
    static final String MAGIC_EDEN_URL = "https://magiceden.io/";
    static final String TENSOR_URL = "https://www.tensor.trade/";
    private static final String MAGIC_EDEN_IMAGE = "https://metadata.degods.com/g/6209-dead-rm.png";
    private static final String TENSOR_IMAGE = "https://madlads.s3.us-west-2.amazonaws.com/images/3996.png";
    private static final String CATALOG_IMAGE = "https://prod-tensor-creators-s3.s3.us-east-1.amazonaws.com/drop-metadata/24f27171-430f-42ca-b442-6a75a8daadad/images/2789.png";

    private final java.util.concurrent.ExecutorService executor =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private ImageView magicEdenImage;
    private ImageView tensorImage;
    private ImageView catalogImage;
    private boolean destroyed;

    @Override protected int lockScope() {
        return BiometricLockStore.NONE;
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
        TextView heading = AppUi.heading(this, LanguageStore.text(this, LanguageStore.MARKETPLACE));
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 10),
                AppUi.dp(this, 16), AppUi.dp(this, 24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView hero = AppUi.text(this, LanguageStore.text(this, LanguageStore.MARKETPLACE_HERO),
                29, ThemeStore.text(this));
        hero.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(hero);
        content.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.MARKETPLACE_HERO_SUBTITLE),
                15, ThemeStore.muted(this)));
        content.addView(marketplaceCard(LanguageStore.MARKETPLACE_MAGIC_EDEN,
                LanguageStore.MARKETPLACE_MAGIC_EDEN_DESCRIPTION, MAGIC_EDEN_URL, MAGIC_EDEN_IMAGE));
        content.addView(marketplaceCard(LanguageStore.MARKETPLACE_TENSOR,
                LanguageStore.MARKETPLACE_TENSOR_DESCRIPTION, TENSOR_URL, TENSOR_IMAGE));
        content.addView(catalogCard());
        content.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.MARKETPLACE_WEB_NOTE),
                13, ThemeStore.muted(this)));
        setContentView(root);
        loadArtwork();
    }

    private FrameLayout marketplaceCard(int titleLabel, int descriptionLabel, String url, String imageUrl) {
        FrameLayout card = baseCard();
        ImageView image = new ImageView(this);
        if (MAGIC_EDEN_URL.equals(url)) magicEdenImage = image;
        else if (TENSOR_URL.equals(url)) tensorImage = image;
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(image, new FrameLayout.LayoutParams(-1, -1));
        ImageLoader.loadNft(image, imageUrl);
        addCardText(card, titleLabel, descriptionLabel);
        card.setOnClickListener(view -> startActivity(websiteIntent(this, url)));
        return card;
    }

    private FrameLayout catalogCard() {
        FrameLayout card = baseCard();
        ImageView image = catalogImage = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(image, new FrameLayout.LayoutParams(-1, -1));
        ImageLoader.loadNft(image, CATALOG_IMAGE);
        addCardText(card, LanguageStore.MARKETPLACE_NATIVE, LanguageStore.MARKETPLACE_CHOOSE);
        card.setOnClickListener(view -> startActivity(catalogIntent(this)));
        return card;
    }

    private void loadArtwork() {
        restoreArtwork(magicEdenImage, "art:magic-eden");
        restoreArtwork(tensorImage, "art:tensor");
        restoreArtwork(catalogImage, "art:catalog");
        if (!NetworkRules.canAutoRefresh(this)) return;
        executor.execute(() -> {
            refreshArtwork("degods", magicEdenImage, "art:magic-eden");
            refreshArtwork("mad_lads", tensorImage, "art:tensor");
            refreshArtwork("tensorians", catalogImage, "art:catalog");
        });
    }

    private void restoreArtwork(ImageView image, String key) {
        try {
            org.json.JSONObject value = MarketplaceCache.load(this, key);
            if (value == null) return;
            String url = NftMedia.normalizeUri(value.optString("image"));
            if (!url.isEmpty()) ImageLoader.loadNft(image, url);
        } catch (Exception ignored) {
        }
    }

    private void refreshArtwork(String symbol, ImageView image, String key) {
        try {
            java.util.ArrayList<MagicEdenApi.Token> tokens = MagicEdenApi.listings(symbol, 0, 1);
            if (tokens.isEmpty() || tokens.get(0).imageUrl.isEmpty()) return;
            String url = tokens.get(0).imageUrl;
            MarketplaceCache.save(getApplicationContext(), key,
                    new org.json.JSONObject().put("image", url));
            runOnUiThread(() -> {
                if (!destroyed) ImageLoader.loadNft(image, url);
            });
        } catch (Exception ignored) {
        }
    }

    private FrameLayout baseCard() {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(AppUi.roundRect(ThemeStore.panel(this), ThemeStore.outline(this), this));
        card.setClipToOutline(true);
        card.setElevation(AppUi.dp(this, 6));
        card.setClickable(true);
        card.setFocusable(true);
        card.setForeground(getDrawable(android.R.drawable.list_selector_background));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, AppUi.dp(this, 230));
        params.setMargins(0, AppUi.dp(this, 18), 0, 0);
        card.setLayoutParams(params);
        return card;
    }

    private void addCardText(FrameLayout card, int titleLabel, int descriptionLabel) {
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.TRANSPARENT, 0xE6000000}));
        card.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout labels = AppUi.vertical(this);
        labels.setGravity(Gravity.BOTTOM);
        labels.setPadding(AppUi.dp(this, 18), AppUi.dp(this, 14),
                AppUi.dp(this, 18), AppUi.dp(this, 16));
        TextView title = AppUi.text(this, LanguageStore.text(this, titleLabel), 27, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setShadowLayer(AppUi.dp(this, 2), 0, AppUi.dp(this, 1), 0xA0000000);
        labels.addView(title);
        TextView description = AppUi.text(this, LanguageStore.text(this, descriptionLabel), 14,
                0xE6FFFFFF);
        description.setMaxLines(2);
        labels.addView(description);
        card.addView(labels, new FrameLayout.LayoutParams(-1, -1));
        card.setContentDescription(LanguageStore.text(this, titleLabel));
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        super.onDestroy();
    }

    static Intent websiteIntent(Context context, String url) {
        return new Intent(context, WebActivity.class).putExtra(WebActivity.EXTRA_URL, url);
    }

    static Intent catalogIntent(Context context) {
        return new Intent(context, MarketplaceCatalogActivity.class);
    }
}
