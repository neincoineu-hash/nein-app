package eu.neincoin.app;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MarketplaceCatalogActivity extends BaseActivity {
    private static final String[] TIME_RANGES = {"1d", "7d", "30d"};
    private static final String[] FALLBACK_SYMBOLS = {
            "degods", "mad_lads", "tensorians", "famous_fox_federation", "claynosaurz"
    };
    private static final int LISTING_LIMIT = 40;
    private static final int SCREEN_POPULAR = 0;
    private static final int SCREEN_COLLECTION = 1;
    private static final int SCREEN_DETAIL = 2;

    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final ArrayList<CollectionEntry> collections = new ArrayList<>();
    private final ArrayList<CollectionEntry> visibleCollections = new ArrayList<>();
    private final ArrayList<TokenEntry> listings = new ArrayList<>();
    private final Button[] rangeButtons = new Button[TIME_RANGES.length];
    private final NftActivityHistory activityHistory = new NftActivityHistory();

    private boolean destroyed;
    private boolean popularLoading;
    private boolean popularFailed;
    private boolean popularPartialFailure;
    private boolean popularFromCache;
    private boolean statsLoading;
    private boolean listingsLoading;
    private boolean statsFailed;
    private boolean listingsFailed;
    private boolean statsFromCache;
    private boolean listingsFromCache;
    private boolean tokenLoading;
    private boolean tokenFailed;
    private boolean tokenFromCache;
    private int popularRequest;
    private int collectionRequest;
    private int tokenRequest;
    private int activityRequest;
    private int screen = SCREEN_POPULAR;
    private String timeRange = TIME_RANGES[0];
    private boolean activityLoading;
    private boolean activityFailed;
    private Bundle restoredState;
    private boolean popularGridRestorePending;
    private boolean collectionGridRestorePending;

    private TextView heading;
    private EditText search;
    private LinearLayout popularContent;
    private LinearLayout collectionBody;
    private LinearLayout collectionContent;
    private LinearLayout collectionStatsContent;
    private ScrollView detailScroll;
    private LinearLayout detailContent;
    private TextView popularStatus;
    private TextView collectionStatus;
    private TextView detailStatus;
    private ProgressBar popularProgress;
    private ProgressBar collectionProgress;
    private Button refreshButton;
    private CollectionAdapter collectionAdapter;
    private ListingAdapter listingAdapter;
    private GridView popularGrid;
    private GridView collectionGrid;
    private CollectionEntry selectedCollection;
    private TokenEntry currentToken;
    private SolanaNfts.NftAsset currentAsset;
    private LinearLayout activityContainer;
    private boolean watchedOnly;
    private Button watchButton;
    private Button watchFilterButton;

    @Override public int lockScope() {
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
        back.setOnClickListener(view -> navigateBack());
        top.addView(back);
        heading = AppUi.heading(this, text(LanguageStore.MARKETPLACE));
        heading.setMaxLines(1);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        buildPopularView(root);
        collectionBody = AppUi.horizontal(this);
        collectionBody.setOrientation(isWideLayout() ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        buildCollectionView(collectionBody);
        buildDetailView(collectionBody);
        collectionBody.setVisibility(View.GONE);
        root.addView(collectionBody, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        restorePopular();
        restoreMarketplaceState(savedInstanceState);
        if (NetworkRules.canAutoRefresh(this)) startPopularRefresh();
    }

    private void restoreMarketplaceState(Bundle state) {
        if (state == null) return;
        restoredState = state;
        popularGridRestorePending = true;
        collectionGridRestorePending = state.getInt("screen", SCREEN_POPULAR) != SCREEN_POPULAR;
        timeRange = state.getString("timeRange", TIME_RANGES[0]);
        watchedOnly = state.getBoolean("watchedOnly", false);
        updateRangeButtons();
        updateWatchFilterButton();
        search.setText(state.getString("query", ""));
        restorePopularGridPosition();
        int destination = state.getInt("screen", SCREEN_POPULAR);
        if (destination == SCREEN_POPULAR) return;
        showCollection(restoreCollection(state));
        if (destination == SCREEN_DETAIL) showToken(restoreToken(state));
    }

    private void restorePopularGridPosition() {
        if (popularGridRestorePending && NftGalleryActivity.restoreGridPosition(
                popularGrid, restoredState, "popularGrid")) {
            popularGridRestorePending = false;
        }
    }

    private void restoreCollectionGridPosition() {
        if (collectionGridRestorePending && NftGalleryActivity.restoreGridPosition(
                collectionGrid, restoredState, "collectionGrid")) {
            collectionGridRestorePending = false;
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putString("timeRange", timeRange);
        outState.putBoolean("watchedOnly", watchedOnly);
        outState.putString("query", search.getText().toString());
        outState.putInt("screen", screen);
        NftGalleryActivity.saveGridPosition(outState, popularGrid, "popularGrid");
        NftGalleryActivity.saveGridPosition(outState, collectionGrid, "collectionGrid");
        if (selectedCollection != null) saveCollection(outState, selectedCollection);
        if (currentToken != null) saveToken(outState, currentToken);
        super.onSaveInstanceState(outState);
    }

    private static void saveCollection(Bundle state, CollectionEntry collection) {
        state.putString("symbol", collection.symbol);
        state.putString("collectionName", collection.name);
        state.putString("collectionDescription", collection.description);
        state.putString("collectionImage", collection.imageUrl);
        state.putLong("collectionFloor", collection.floorLamports);
        state.putLong("collectionListed", collection.listedCount);
        state.putLong("collectionVolume", collection.volumeLamports);
        state.putBoolean("collectionCnft", collection.hasCnft);
        state.putString("collectionFloorChange", collection.floorChange);
    }

    private static CollectionEntry restoreCollection(Bundle state) {
        CollectionEntry collection = new CollectionEntry();
        collection.symbol = state.getString("symbol", "");
        collection.name = state.getString("collectionName", "");
        collection.description = state.getString("collectionDescription", "");
        collection.imageUrl = state.getString("collectionImage", "");
        collection.floorLamports = state.getLong("collectionFloor", 0);
        collection.listedCount = state.getLong("collectionListed", 0);
        collection.volumeLamports = state.getLong("collectionVolume", 0);
        collection.hasCnft = state.getBoolean("collectionCnft", false);
        collection.floorChange = state.getString("collectionFloorChange", "");
        return collection;
    }

    private static void saveToken(Bundle state, TokenEntry token) {
        state.putString("tokenId", token.id);
        state.putString("tokenName", token.name);
        state.putString("tokenDescription", token.description);
        state.putString("tokenImage", token.imageUrl);
        state.putString("tokenAnimation", token.animationUrl);
        state.putString("tokenCollection", token.collectionSymbol);
        state.putString("tokenCollectionName", token.collectionName);
        state.putString("tokenOwner", token.owner);
        state.putBoolean("tokenCompressed", token.compressed);
        state.putBoolean("tokenListed", token.listed);
        state.putBoolean("tokenListingKnown", token.listingKnown);
        state.putString("tokenPrice", token.priceSol == null ? "" : token.priceSol.toPlainString());
        state.putStringArrayList("tokenAttributes", new ArrayList<>(token.attributes));
    }

    private static TokenEntry restoreToken(Bundle state) {
        TokenEntry token = new TokenEntry();
        token.id = state.getString("tokenId", "");
        token.name = state.getString("tokenName", "");
        token.description = state.getString("tokenDescription", "");
        token.imageUrl = state.getString("tokenImage", "");
        token.animationUrl = state.getString("tokenAnimation", "");
        token.collectionSymbol = state.getString("tokenCollection", "");
        token.collectionName = state.getString("tokenCollectionName", "");
        token.owner = state.getString("tokenOwner", "");
        token.compressed = state.getBoolean("tokenCompressed", false);
        token.listed = state.getBoolean("tokenListed", false);
        token.listingKnown = state.getBoolean("tokenListingKnown", false);
        String price = state.getString("tokenPrice", "");
        if (!price.isEmpty()) {
            try {
                token.priceSol = new BigDecimal(price);
            } catch (NumberFormatException ignored) {
            }
        }
        ArrayList<String> attributes = state.getStringArrayList("tokenAttributes");
        if (attributes != null) token.attributes = new ArrayList<>(attributes);
        return token;
    }

    private void buildPopularView(LinearLayout root) {
        popularContent = AppUi.vertical(this);
        popularContent.setPadding(AppUi.dp(this, 12), 0, AppUi.dp(this, 12), AppUi.dp(this, 10));
        popularContent.addView(AppUi.sectionHeading(this, text(LanguageStore.MARKETPLACE_POPULAR)));

        LinearLayout ranges = AppUi.horizontal(this);
        for (int index = 0; index < TIME_RANGES.length; index++) {
            final String range = TIME_RANGES[index];
            Button button = new Button(this);
            button.setText(range);
            button.setTextSize(12);
            button.setAllCaps(false);
            button.setMinHeight(AppUi.dp(this, 48));
            button.setMinimumHeight(AppUi.dp(this, 48));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMargins(AppUi.dp(this, 3), 0, AppUi.dp(this, 3), 0);
            ranges.addView(button, params);
            rangeButtons[index] = button;
            button.setOnClickListener(view -> selectTimeRange(range));
        }
        popularContent.addView(ranges);
        updateRangeButtons();
        watchFilterButton = actionButton(LanguageStore.NFT_WATCHED);
        watchFilterButton.setOnClickListener(view -> {
            watchedOnly = !watchedOnly;
            updateWatchFilterButton();
            filterCollections();
        });
        popularContent.addView(watchFilterButton);
        updateWatchFilterButton();

        LinearLayout searchRow = AppUi.horizontal(this);
        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(text(LanguageStore.MARKETPLACE_SEARCH_HINT));
        search.setHintTextColor(ThemeStore.muted(this));
        search.setTextColor(ThemeStore.text(this));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN) {
                submitSearch();
                return true;
            }
            return false;
        });
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                filterCollections();
            }
            @Override public void afterTextChanged(android.text.Editable value) {}
        });
        searchRow.addView(search, new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
        Button searchButton = actionButton(LanguageStore.MARKETPLACE_SEARCH);
        searchButton.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        searchButton.setOnClickListener(view -> submitSearch());
        searchRow.addView(searchButton);
        popularContent.addView(searchRow);
        TextView exact = AppUi.text(this, text(LanguageStore.MARKETPLACE_EXACT_SYMBOL), 12,
                ThemeStore.muted(this));
        exact.setPadding(AppUi.dp(this, 4), 0, AppUi.dp(this, 4), AppUi.dp(this, 4));
        popularContent.addView(exact);

        popularStatus = statusText();
        popularContent.addView(popularStatus);
        popularProgress = new ProgressBar(this);
        popularProgress.setVisibility(View.GONE);
        popularContent.addView(popularProgress, centeredProgressParams());

        popularGrid = gridView();
        collectionAdapter = new CollectionAdapter();
        popularGrid.setAdapter(collectionAdapter);
        popularGrid.setOnItemClickListener((parent, view, position, id) ->
                showCollection(visibleCollections.get(position)));
        popularContent.addView(popularGrid, new LinearLayout.LayoutParams(-1, 0, 1));

        refreshButton = actionButton(LanguageStore.REFRESH);
        refreshButton.setOnClickListener(view -> {
            if (!popularLoading) startPopularRefresh();
        });
        popularContent.addView(refreshButton);
        popularContent.addView(attribution());
        root.addView(popularContent, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void buildCollectionView(LinearLayout root) {
        collectionContent = AppUi.vertical(this);
        collectionContent.setPadding(AppUi.dp(this, 12), 0, AppUi.dp(this, 12), AppUi.dp(this, 10));
        collectionStatsContent = AppUi.vertical(this);
        collectionContent.addView(collectionStatsContent);
        collectionStatus = statusText();
        collectionContent.addView(collectionStatus);
        collectionProgress = new ProgressBar(this);
        collectionProgress.setVisibility(View.GONE);
        collectionContent.addView(collectionProgress, centeredProgressParams());

        collectionGrid = gridView();
        listingAdapter = new ListingAdapter();
        collectionGrid.setAdapter(listingAdapter);
        collectionGrid.setOnItemClickListener((parent, view, position, id) -> showToken(listings.get(position)));
        collectionContent.addView(collectionGrid, new LinearLayout.LayoutParams(-1, 0, 1));
        collectionContent.addView(attribution());
        collectionContent.setVisibility(View.GONE);
        root.addView(collectionContent, isWideLayout()
                ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void buildDetailView(LinearLayout root) {
        detailScroll = new ScrollView(this);
        detailContent = AppUi.vertical(this);
        detailContent.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8),
                AppUi.dp(this, 16), AppUi.dp(this, 20));
        detailScroll.addView(detailContent, new ScrollView.LayoutParams(-1, -2));
        detailScroll.setVisibility(View.GONE);
        root.addView(detailScroll, isWideLayout()
                ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private GridView gridView() {
        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(AppUi.dp(this, 180));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(AppUi.dp(this, 10));
        grid.setHorizontalSpacing(AppUi.dp(this, 10));
        grid.setPadding(AppUi.dp(this, 4), AppUi.dp(this, 4), AppUi.dp(this, 4), AppUi.dp(this, 8));
        grid.setClipToPadding(false);
        return grid;
    }

    private LinearLayout.LayoutParams centeredProgressParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        return params;
    }

    private TextView statusText() {
        TextView status = AppUi.text(this, "", 14, ThemeStore.muted(this));
        status.setPadding(AppUi.dp(this, 8), AppUi.dp(this, 4), AppUi.dp(this, 8), AppUi.dp(this, 4));
        return status;
    }

    private TextView attribution() {
        TextView source = AppUi.text(this, text(LanguageStore.MARKETPLACE_ATTRIBUTION), 11,
                ThemeStore.muted(this));
        source.setGravity(android.view.Gravity.CENTER);
        source.setPadding(0, AppUi.dp(this, 6), 0, 0);
        return source;
    }

    private Button actionButton(int label) {
        return AppUi.actionButton(this, label, false);
    }

    private String text(int label) {
        return LanguageStore.text(this, label);
    }

    private void updateRangeButtons() {
        for (int index = 0; index < TIME_RANGES.length; index++) {
            boolean active = TIME_RANGES[index].equals(timeRange);
            rangeButtons[index].setTextColor(active ? ThemeStore.buttonText(this) : ThemeStore.muted(this));
            rangeButtons[index].setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    active ? ThemeStore.buttonBackground(this) : ThemeStore.panel(this)));
        }
    }

    private void updateWatchFilterButton() {
        if (watchFilterButton != null) {
            watchFilterButton.setText(text(watchedOnly ? LanguageStore.NFT_FILTER_ALL : LanguageStore.NFT_WATCHED));
        }
    }

    private void selectTimeRange(String range) {
        if (timeRange.equals(range)) return;
        popularGridRestorePending = false;
        timeRange = range;
        updateRangeButtons();
        popularFailed = false;
        popularPartialFailure = false;
        popularFromCache = false;
        collections.clear();
        visibleCollections.clear();
        collectionAdapter.notifyDataSetChanged();
        restorePopular();
        startPopularRefresh();
    }

    private void restorePopular() {
        JSONObject raw = cacheLoad(popularKey(timeRange));
        ArrayList<CollectionEntry> cached = readPopularCache(raw);
        if (cached.isEmpty()) {
            for (String symbol : FALLBACK_SYMBOLS) {
                addCollection(cached, readStatsCache(symbol, timeRange));
            }
        }
        if (raw != null || !cached.isEmpty()) {
            collections.clear();
            collections.addAll(cached);
            popularFromCache = true;
        }
        filterCollections();
    }

    private void startPopularRefresh() {
        final int request = ++popularRequest;
        final String requestedRange = timeRange;
        popularLoading = true;
        popularFailed = false;
        popularPartialFailure = false;
        popularProgress.setVisibility(View.VISIBLE);
        refreshButton.setEnabled(false);
        updatePopularStatus();
        executor.execute(() -> {
            ArrayList<CollectionEntry> loaded = new ArrayList<>();
            boolean failed = false;
            int fallbackFailures = 0;
            try {
                ArrayList<MagicEdenApi.Collection> response = MagicEdenApi.popular(requestedRange);
                recordFloors(response);
                for (MagicEdenApi.Collection collection : response) addCollection(loaded, from(collection));
                if (!loaded.isEmpty()) {
                    writePopularCache(requestedRange, response);
                } else {
                    for (String symbol : FALLBACK_SYMBOLS) {
                        try {
                            MagicEdenApi.Collection stats = MagicEdenApi.collectionStats(
                                    symbol, statsWindow(requestedRange));
                            if (stats == null) throw new IllegalStateException("Empty collection stats");
                            NftPriceHistoryStore.record(getApplicationContext(), stats.symbol,
                                    stats.floorLamports);
                            stats = withListingMetadata(stats, MagicEdenApi.listings(symbol, 0, 1));
                            writeStatsCache(symbol, requestedRange, stats);
                            addCollection(loaded, from(stats));
                        } catch (Exception error) {
                            android.util.Log.w("NEIN_MARKET", "Fallback collection failed: " + symbol, error);
                            fallbackFailures++;
                            addCollection(loaded, readStatsCache(symbol, requestedRange));
                        }
                    }
                    if (!loaded.isEmpty() || fallbackFailures == 0) {
                        writePopularCache(requestedRange, response);
                    }
                }
            } catch (Exception error) {
                failed = true;
            }
            ArrayList<CollectionEntry> result = loaded;
            int failures = fallbackFailures;
            boolean loadFailed = failed;
            runOnUiThread(() -> {
                if (destroyed || request != popularRequest) return;
                popularLoading = false;
                popularFailed = loadFailed;
                popularPartialFailure = failures > 0;
                if (!result.isEmpty()) {
                    collections.clear();
                    collections.addAll(result);
                    popularFromCache = loadFailed || failures == FALLBACK_SYMBOLS.length;
                } else if (loadFailed || failures > 0) {
                    popularFromCache = !collections.isEmpty();
                } else {
                    collections.clear();
                    popularFromCache = false;
                }
                filterCollections();
                popularProgress.setVisibility(View.GONE);
                refreshButton.setEnabled(true);
                updatePopularStatus();
            });
        });
    }

    private void filterCollections() {
        if (search == null) return;
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visibleCollections.clear();
        for (CollectionEntry collection : collections) {
            if (watchedOnly && !CollectionWatchStore.isWatched(this, collection.symbol)) continue;
            if (query.isEmpty() || collection.symbol.toLowerCase(Locale.ROOT).contains(query)
                    || collection.name.toLowerCase(Locale.ROOT).contains(query)) {
                visibleCollections.add(collection);
            }
        }
        collectionAdapter.notifyDataSetChanged();
        restorePopularGridPosition();
        updatePopularStatus();
    }

    private void updatePopularStatus() {
        if (popularStatus == null) return;
        String query = search == null ? "" : search.getText().toString().trim();
        if (popularLoading && collections.isEmpty()) {
            popularStatus.setText(text(LanguageStore.LOADING));
        } else if (popularFailed && collections.isEmpty()) {
            popularStatus.setText(text(LanguageStore.MARKETPLACE_ERROR));
        } else if (visibleCollections.isEmpty() && !query.isEmpty() && !collections.isEmpty()) {
            popularStatus.setText(text(LanguageStore.MARKETPLACE_SEARCH_EMPTY));
        } else if (collections.isEmpty() && !popularLoading) {
            popularStatus.setText(text(popularFailed || popularPartialFailure
                    ? LanguageStore.MARKETPLACE_ERROR : LanguageStore.MARKETPLACE_EMPTY));
        } else if (popularFailed || popularPartialFailure) {
            popularStatus.setText(text(LanguageStore.MARKETPLACE_ERROR));
        } else if (popularFromCache && popularLoading) {
            popularStatus.setText(text(LanguageStore.MARKETPLACE_OFFLINE));
        } else if (popularLoading && visibleCollections.isEmpty()) {
            popularStatus.setText(text(LanguageStore.LOADING));
        } else {
            popularStatus.setText("");
        }
    }

    private void submitSearch() {
        String query = search.getText().toString().trim();
        if (query.isEmpty()) {
            filterCollections();
            return;
        }
        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
        for (CollectionEntry collection : collections) {
            if (collection.symbol.equalsIgnoreCase(query)) {
                showCollection(collection);
                return;
            }
        }
        CollectionEntry exact = new CollectionEntry();
        exact.symbol = query;
        exact.name = query;
        showCollection(exact);
    }

    private void showCollection(CollectionEntry collection) {
        final int request = ++collectionRequest;
        selectedCollection = copy(collection);
        currentToken = null;
        currentAsset = null;
        listings.clear();
        listingAdapter.notifyDataSetChanged();
        statsFailed = false;
        listingsFailed = false;
        statsFromCache = false;
        listingsFromCache = false;

        CollectionEntry stats = readStatsCache(selectedCollection.symbol, timeRange);
        if (stats != null) {
            selectedCollection = stats;
            statsFromCache = true;
        }
        JSONObject cachedListings = cacheLoad(listingsKey(selectedCollection.symbol));
        if (cachedListings != null) {
            listings.addAll(readListingsCache(cachedListings));
            listingsFromCache = true;
            listingAdapter.notifyDataSetChanged();
        }
        showScreen(SCREEN_COLLECTION);
        restoreCollectionGridPosition();
        renderCollectionStats();
        updateCollectionStatus();
        startCollectionStatsRefresh(request, selectedCollection.symbol, timeRange);
        startListingsRefresh(request, selectedCollection.symbol);
    }

    private void startCollectionStatsRefresh(int request, String symbol, String requestedRange) {
        statsLoading = true;
        updateCollectionStatus();
        CollectionEntry previous = readStatsCache(symbol, requestedRange);
        executor.execute(() -> {
            CollectionEntry loaded = null;
            boolean failed = false;
            try {
                MagicEdenApi.Collection stats = MagicEdenApi.collectionStats(
                        symbol, statsWindow(requestedRange));
                if (stats == null) throw new IllegalStateException("Empty collection stats");
                NftPriceHistoryStore.record(getApplicationContext(), stats.symbol, stats.floorLamports);
                writeStatsCache(symbol, requestedRange, stats);
                loaded = from(stats);
                loaded.floorChange = floorChange(previous, loaded);
            } catch (Exception error) {
                failed = true;
            }
            CollectionEntry result = loaded;
            boolean loadFailed = failed;
            runOnUiThread(() -> {
                if (destroyed || request != collectionRequest) return;
                statsLoading = false;
                statsFailed = loadFailed;
                if (result != null) {
                    selectedCollection = result;
                    statsFromCache = false;
                    renderCollectionStats();
                }
                updateCollectionStatus();
            });
        });
    }

    private void startListingsRefresh(int request, String symbol) {
        listingsLoading = true;
        updateCollectionStatus();
        executor.execute(() -> {
            ArrayList<TokenEntry> loaded = new ArrayList<>();
            boolean failed = false;
            try {
                ArrayList<MagicEdenApi.Token> response = MagicEdenApi.listings(symbol, 0, LISTING_LIMIT);
                writeListingsCache(symbol, response);
                for (MagicEdenApi.Token token : response) loaded.add(from(token));
            } catch (Exception error) {
                failed = true;
            }
            ArrayList<TokenEntry> result = loaded;
            boolean loadFailed = failed;
            runOnUiThread(() -> {
                if (destroyed || request != collectionRequest) return;
                listingsLoading = false;
                listingsFailed = loadFailed;
                if (!loadFailed) {
                    listings.clear();
                    listings.addAll(result);
                    listingsFromCache = false;
                    listingAdapter.notifyDataSetChanged();
                    restoreCollectionGridPosition();
                }
                updateCollectionStatus();
            });
        });
    }

    private void renderCollectionStats() {
        collectionStatsContent.removeAllViews();
        if (selectedCollection == null) return;
        LinearLayout row = AppUi.horizontal(this);
        if (!selectedCollection.imageUrl.isEmpty()) {
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(displayName(selectedCollection));
            row.addView(image, new LinearLayout.LayoutParams(AppUi.dp(this, 72), AppUi.dp(this, 72)));
            ImageLoader.loadNft(image, selectedCollection.imageUrl);
        }
        LinearLayout labels = AppUi.vertical(this);
        labels.setPadding(AppUi.dp(this, selectedCollection.imageUrl.isEmpty() ? 0 : 12), 0, 0, 0);
        TextView name = AppUi.text(this, displayName(selectedCollection), 20, ThemeStore.text(this));
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(name);
        if (!selectedCollection.symbol.isEmpty()) {
            labels.addView(AppUi.text(this, selectedCollection.symbol, 13, ThemeStore.muted(this)));
        }
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        collectionStatsContent.addView(row);
        if (!selectedCollection.description.isEmpty()) {
            TextView description = AppUi.text(this, selectedCollection.description, 14, ThemeStore.muted(this));
            description.setMaxLines(3);
            description.setEllipsize(TextUtils.TruncateAt.END);
            collectionStatsContent.addView(description);
        }
        LinearLayout values = AppUi.horizontal(this);
        values.addView(statValue(text(LanguageStore.MARKETPLACE_FLOOR),
                sol(selectedCollection.floorLamports)), new LinearLayout.LayoutParams(0, -2, 1));
        values.addView(statValue(text(LanguageStore.MARKETPLACE_LISTED_COUNT),
                String.valueOf(selectedCollection.listedCount)), new LinearLayout.LayoutParams(0, -2, 1));
        if (!selectedCollection.floorChange.isEmpty()) {
            collectionStatsContent.addView(AppUi.text(this,
                    text(LanguageStore.NFT_FLOOR_CHANGE) + ": " + selectedCollection.floorChange,
                    14, ThemeStore.accent(this)));
        }
        collectionStatsContent.addView(values);
        ArrayList<NftPriceHistoryStore.Sample> floorHistory = NftPriceHistoryStore.samples(
                this, selectedCollection.symbol);
        if (!floorHistory.isEmpty()) {
            String since = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                    .format(new java.util.Date(floorHistory.get(0).timestamp));
            collectionStatsContent.addView(AppUi.sectionHeading(this,
                    String.format(Locale.ROOT, text(LanguageStore.LOCAL_PRICE_HISTORY), since)));
            NftPriceHistoryView chart = new NftPriceHistoryView(this);
            chart.setSamples(floorHistory);
            collectionStatsContent.addView(chart, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 180)));
        }
        if (!selectedCollection.symbol.isEmpty()) {
            watchButton = actionButton(CollectionWatchStore.isWatched(this, selectedCollection.symbol)
                    ? LanguageStore.NFT_UNWATCH : LanguageStore.NFT_WATCH);
            watchButton.setOnClickListener(view -> {
                CollectionWatchStore.toggleWatched(this, selectedCollection.symbol);
                watchButton.setText(text(CollectionWatchStore.isWatched(this, selectedCollection.symbol)
                        ? LanguageStore.NFT_UNWATCH : LanguageStore.NFT_WATCH));
                filterCollections();
            });
            collectionStatsContent.addView(watchButton);
        }
        if (!selectedCollection.symbol.isEmpty()) {
            Button external = actionButton(LanguageStore.MARKETPLACE_VIEW);
            external.setOnClickListener(view -> openExternal(MagicEdenApi.collectionUrl(selectedCollection.symbol)));
            collectionStatsContent.addView(external);
        }
        TextView source = AppUi.text(this, text(LanguageStore.MARKETPLACE_SOURCE) + ": Magic Eden", 11,
                ThemeStore.muted(this));
        collectionStatsContent.addView(source);
        if (screen == SCREEN_COLLECTION) heading.setText(displayName(selectedCollection));
    }

    private View statValue(String label, String value) {
        LinearLayout layout = AppUi.vertical(this);
        layout.setPadding(AppUi.dp(this, 4), AppUi.dp(this, 6), AppUi.dp(this, 4), 0);
        layout.addView(AppUi.text(this, label, 12, ThemeStore.muted(this)));
        TextView number = AppUi.text(this, value, 17, ThemeStore.accent(this));
        number.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        layout.addView(number);
        return layout;
    }

    private void updateCollectionStatus() {
        if (collectionStatus == null) return;
        collectionProgress.setVisibility(statsLoading || listingsLoading ? View.VISIBLE : View.GONE);
        if ((statsLoading || listingsLoading) && listings.isEmpty() && !statsFromCache && !listingsFromCache) {
            collectionStatus.setText(text(LanguageStore.LOADING));
        } else if (statsFailed || listingsFailed) {
            collectionStatus.setText(text(LanguageStore.MARKETPLACE_ERROR));
        } else if (!listingsLoading && listings.isEmpty()) {
            collectionStatus.setText(text(LanguageStore.MARKETPLACE_NO_LISTINGS));
        } else if ((statsFromCache || listingsFromCache) && (statsLoading || listingsLoading)) {
            collectionStatus.setText(text(LanguageStore.MARKETPLACE_OFFLINE));
        } else if (statsLoading || listingsLoading) {
            collectionStatus.setText(text(LanguageStore.LOADING));
        } else {
            collectionStatus.setText("");
        }
    }

    private void showToken(TokenEntry token) {
        final int request = ++tokenRequest;
        currentToken = copy(token);
        currentAsset = null;
        tokenFailed = false;
        tokenFromCache = false;
        tokenLoading = true;
        String id = currentToken.id;
        if (!id.isEmpty()) {
            TokenEntry cached = readTokenCache(id);
            if (cached != null) {
                currentToken = mergeToken(currentToken, cached);
                tokenFromCache = true;
            }
        }
        TokenEntry initial = copy(currentToken);
        showScreen(SCREEN_DETAIL);
        renderDetail();
        if (id.isEmpty()) {
            tokenLoading = false;
            tokenFailed = true;
            renderDetail();
            return;
        }
        executor.execute(() -> {
            TokenEntry loaded = null;
            boolean failed = false;
            try {
                MagicEdenApi.Token response = MagicEdenApi.token(id);
                if (response == null) throw new IllegalStateException("Empty token");
                writeTokenCache(id, response);
                loaded = from(response);
            } catch (Exception error) {
                failed = true;
            }
            TokenEntry combined = loaded == null ? copy(initial) : mergeToken(initial, loaded);
            SolanaNfts.NftAsset asset = null;
            if (needsAsset(combined) || SolanaNfts.GENESIS_ID.equals(id)) {
                try {
                    asset = SolanaNfts.getAsset(id);
                } catch (Exception ignored) {
                }
            }
            TokenEntry result = loaded;
            SolanaNfts.NftAsset fallback = asset;
            boolean loadFailed = failed;
            runOnUiThread(() -> {
                if (destroyed || request != tokenRequest) return;
                tokenLoading = false;
                tokenFailed = loadFailed;
                if (result != null) {
                    currentToken = mergeToken(currentToken, result);
                    tokenFromCache = false;
                }
                if (fallback != null) currentAsset = fallback;
                renderDetail();
            });
        });
    }

    private boolean needsAsset(TokenEntry token) {
        return token == null || token.name.isEmpty() || token.description.isEmpty()
                || token.imageUrl.isEmpty() || token.collectionName.isEmpty()
                && token.collectionSymbol.isEmpty() || token.attributes.isEmpty();
    }

    private void renderDetail() {
        detailContent.removeAllViews();
        if (currentToken == null) return;
        String name = firstNonEmpty(currentToken.name,
                currentAsset == null ? "" : currentAsset.name, currentToken.id);
        String collection = firstNonEmpty(currentToken.collectionName, currentToken.collectionSymbol,
                currentAsset == null ? "" : currentAsset.collection);
        String description = firstNonEmpty(currentToken.description,
                currentAsset == null ? "" : currentAsset.description);
        String imageUrl = firstNonEmpty(currentToken.imageUrl,
                currentAsset == null ? "" : currentAsset.imageUrl);
        String id = firstNonEmpty(currentToken.id, currentAsset == null ? "" : currentAsset.id);

        if (!imageUrl.isEmpty()) {
            ImageView image = new ImageView(this);
            image.setAdjustViewBounds(true);
            image.setMinimumHeight(AppUi.dp(this, 240));
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription(name);
            detailContent.addView(image, new LinearLayout.LayoutParams(-1, -2));
            ImageLoader.loadNft(image, imageUrl);
        }
        TextView title = AppUi.text(this, name, 25, ThemeStore.text(this));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        detailContent.addView(title);
        detailStatus = statusText();
        detailContent.addView(detailStatus);
        if (!collection.isEmpty()) addDetail(LanguageStore.NFT_COLLECTION, collection);
        if (!description.isEmpty()) {
            detailContent.addView(AppUi.text(this, description, 16, ThemeStore.text(this)));
        }
        if (!id.isEmpty()) addDetail(LanguageStore.NFT_ASSET_ID, id);
        ArrayList<String> attributes = !currentToken.attributes.isEmpty() ? currentToken.attributes
                : currentAsset == null ? new ArrayList<>() : currentAsset.attributes;
        if (attributes != null && !attributes.isEmpty()) {
            detailContent.addView(AppUi.sectionHeading(this, text(LanguageStore.NFT_ATTRIBUTES)));
            for (String attribute : attributes) {
                detailContent.addView(AppUi.text(this, attribute, 15, ThemeStore.muted(this)));
            }
        }
        if (!id.isEmpty()) {
            activityContainer = AppUi.vertical(this);
            detailContent.addView(activityContainer);
            loadActivityHistory(id);
        }
        if (currentToken.listed && currentToken.priceSol != null) {
            TextView price = AppUi.text(this, formatSol(currentToken.priceSol), 18, ThemeStore.accent(this));
            price.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            detailContent.addView(price);
        }
        Button open = actionButton(currentToken.listed
                ? LanguageStore.MARKETPLACE_BUY : LanguageStore.MARKETPLACE_VIEW);
        open.setEnabled(!id.isEmpty());
        open.setOnClickListener(view -> openExternal(MagicEdenApi.itemUrl(id)));
        detailContent.addView(open);
        Button share = actionButton(LanguageStore.NFT_SHARE);
        share.setEnabled(!id.isEmpty());
        share.setOnClickListener(view -> NftActions.share(this, name, id));
        detailContent.addView(share);
        TextView source = AppUi.text(this, text(LanguageStore.MARKETPLACE_ATTRIBUTION), 11,
                ThemeStore.muted(this));
        source.setGravity(android.view.Gravity.CENTER);
        detailContent.addView(source);
        updateDetailStatus();
        detailScroll.scrollTo(0, 0);
    }

    private void loadActivityHistory(String assetId) {
        if (destroyed) return;
        activityRequest++;
        activityHistory.reset();
        activityFailed = false;
        activityLoading = false;
        loadActivityPage(assetId, true);
    }

    private void loadActivityPage(String assetId, boolean reset) {
        if (destroyed || activityLoading || !reset && !activityHistory.hasMore) return;
        final int request = activityRequest;
        final int offset = reset ? 0 : activityHistory.nextOffset;
        activityLoading = true;
        activityFailed = false;
        renderActivityHistory(assetId);
        executor.execute(() -> {
            try {
                MagicEdenApi.ActivityPage page = MagicEdenApi.activitiesPage(assetId, offset, 100);
                runOnUiThread(() -> {
                    if (destroyed || request != activityRequest || currentToken == null
                            || !assetId.equals(currentToken.id)) return;
                    activityHistory.apply(page, reset);
                    activityLoading = false;
                    renderActivityHistory(assetId);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed || request != activityRequest || currentToken == null
                            || !assetId.equals(currentToken.id)) return;
                    activityLoading = false;
                    activityFailed = true;
                    renderActivityHistory(assetId);
                });
            }
        });
    }

    private void renderActivityHistory(String assetId) {
        if (currentToken == null || !assetId.equals(currentToken.id)) return;
        activityContainer.removeAllViews();
        activityContainer.addView(AppUi.sectionHeading(this, text(LanguageStore.NFT_ACTIVITY)));
        if (currentToken.compressed || currentAsset != null && currentAsset.compressed) {
            activityContainer.addView(AppUi.text(this, "Magic Eden cNFT: " + text(LanguageStore.HISTORY_PARTIAL),
                    12, ThemeStore.muted(this)));
        }
        if (activityFailed) {
            activityContainer.addView(AppUi.text(this,
                    text(LanguageStore.NFT_HISTORY_ERROR), 14, ThemeStore.muted(this)));
        }
        if (activityLoading) {
            activityContainer.addView(AppUi.text(this, text(LanguageStore.LOADING), 14, ThemeStore.muted(this)));
        }
        if (activityHistory.items.isEmpty() && !activityLoading && !activityFailed) {
            activityContainer.addView(AppUi.text(this,
                    text(LanguageStore.NFT_NO_ACTIVITY), 14, ThemeStore.muted(this)));
        }
        for (MagicEdenApi.Activity activity : activityHistory.items) {
            StringBuilder line = new StringBuilder(activity.type.isEmpty() ? "—" : activity.type);
            if (!activity.source.isEmpty()) line.append(" · ").append(activity.source);
            if (activity.priceSol.signum() > 0) line.append(" · ")
                    .append(activity.priceSol.stripTrailingZeros().toPlainString()).append(" SOL");
            if (activity.time > 0) line.append("\n").append(java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(new java.util.Date(activity.time * 1000)));
            activityContainer.addView(AppUi.text(this, line.toString(), 13, ThemeStore.muted(this)));
        }
        if (activityHistory.hasMore) {
            Button older = actionButton(LanguageStore.LOAD_OLDER_ACTIVITY);
            older.setEnabled(!activityLoading);
            older.setOnClickListener(view -> loadActivityPage(assetId, false));
            activityContainer.addView(older);
        }
    }

    private void updateDetailStatus() {
        if (detailStatus == null) return;
        if (tokenLoading && tokenFromCache) {
            detailStatus.setText(text(LanguageStore.MARKETPLACE_OFFLINE));
        } else if (tokenLoading) {
            detailStatus.setText(text(LanguageStore.LOADING));
        } else if (tokenFailed) {
            detailStatus.setText(text(LanguageStore.MARKETPLACE_ERROR));
        } else {
            detailStatus.setText("");
        }
    }

    private void addDetail(int label, String value) {
        detailContent.addView(AppUi.sectionHeading(this, text(label)));
        TextView view = AppUi.text(this, value, 15, ThemeStore.text(this));
        view.setTextIsSelectable(true);
        detailContent.addView(view);
    }

    private void openExternal(String url) {
        if (url == null || url.isEmpty()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (RuntimeException error) {
            if (screen == SCREEN_DETAIL && detailStatus != null) {
                detailStatus.setText(text(LanguageStore.MARKETPLACE_ERROR));
            } else if (screen == SCREEN_COLLECTION) {
                collectionStatus.setText(text(LanguageStore.MARKETPLACE_ERROR));
            }
        }
    }

    private void showScreen(int destination) {
        screen = destination;
        popularContent.setVisibility(destination == SCREEN_POPULAR ? View.VISIBLE : View.GONE);
        collectionBody.setVisibility(destination == SCREEN_POPULAR ? View.GONE : View.VISIBLE);
        collectionContent.setVisibility(destination == SCREEN_COLLECTION
                || isWideLayout() && destination == SCREEN_DETAIL ? View.VISIBLE : View.GONE);
        detailScroll.setVisibility(destination == SCREEN_DETAIL ? View.VISIBLE : View.GONE);
        if (destination == SCREEN_POPULAR) heading.setText(text(LanguageStore.MARKETPLACE));
        if (destination == SCREEN_COLLECTION) heading.setText(selectedCollection == null
                ? text(LanguageStore.MARKETPLACE_COLLECTION) : displayName(selectedCollection));
        if (destination == SCREEN_DETAIL) heading.setText(text(LanguageStore.NFT_DETAILS));
    }

    private boolean isWideLayout() {
        return getResources().getConfiguration().screenWidthDp >= 600;
    }

    private void navigateBack() {
        if (screen == SCREEN_DETAIL) {
            tokenRequest++;
            activityRequest++;
            activityLoading = false;
            tokenLoading = false;
            if (selectedCollection == null) {
                selectedCollection = new CollectionEntry();
                if (currentToken != null) {
                    selectedCollection.symbol = currentToken.collectionSymbol;
                    selectedCollection.name = firstNonEmpty(currentToken.collectionName,
                            currentToken.collectionSymbol);
                }
                renderCollectionStats();
            }
            showScreen(SCREEN_COLLECTION);
            updateCollectionStatus();
        } else if (screen == SCREEN_COLLECTION) {
            collectionRequest++;
            collectionGridRestorePending = false;
            statsLoading = false;
            listingsLoading = false;
            showScreen(SCREEN_POPULAR);
        } else {
            finish();
        }
    }

    @Override public void onBackPressed() {
        navigateBack();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        popularRequest++;
        collectionRequest++;
        tokenRequest++;
        activityRequest++;
        executor.shutdownNow();
        super.onDestroy();
    }

    void applyPopularForTest(ArrayList<MagicEdenApi.Collection> items) {
        popularRequest++;
        popularLoading = false;
        popularFailed = false;
        popularPartialFailure = false;
        popularFromCache = false;
        watchedOnly = false;
        updateWatchFilterButton();
        collections.clear();
        if (items != null) {
            for (MagicEdenApi.Collection item : items) addCollection(collections, from(item));
        }
        filterCollections();
        popularProgress.setVisibility(View.GONE);
        refreshButton.setEnabled(true);
        showScreen(SCREEN_POPULAR);
        updatePopularStatus();
    }

    void applyListingsForTest(ArrayList<MagicEdenApi.Token> items) {
        collectionRequest++;
        statsLoading = false;
        listingsLoading = false;
        statsFailed = false;
        listingsFailed = false;
        statsFromCache = false;
        listingsFromCache = false;
        listings.clear();
        if (items != null) {
            for (MagicEdenApi.Token item : items) listings.add(from(item));
        }
        if (selectedCollection == null) selectedCollection = new CollectionEntry();
        if (selectedCollection.symbol.isEmpty() && !listings.isEmpty()) {
            selectedCollection.symbol = listings.get(0).collectionSymbol;
            selectedCollection.name = listings.get(0).collectionName;
        }
        listingAdapter.notifyDataSetChanged();
        restoreCollectionGridPosition();
        renderCollectionStats();
        showScreen(SCREEN_COLLECTION);
        updateCollectionStatus();
    }

    void showTokenForTest(MagicEdenApi.Token token) {
        tokenRequest++;
        currentToken = from(token);
        currentAsset = null;
        tokenLoading = false;
        tokenFailed = false;
        tokenFromCache = false;
        showScreen(SCREEN_DETAIL);
        renderDetail();
    }

    private String popularKey(String range) {
        return "popular:" + range;
    }

    private String statsKey(String symbol, String range) {
        return "collection-stats:" + symbol.toLowerCase(Locale.ROOT) + ":" + range;
    }

    private String listingsKey(String symbol) {
        return "collection-listings:" + symbol.toLowerCase(Locale.ROOT);
    }

    private String tokenKey(String id) {
        return "token:" + id;
    }

    private JSONObject cacheLoad(String key) {
        try {
            return MarketplaceCache.load(this, key);
        } catch (Exception error) {
            return null;
        }
    }

    private void cacheSave(String key, JSONObject value) {
        if (value == null) return;
        try {
            MarketplaceCache.save(getApplicationContext(), key, value);
        } catch (Exception ignored) {
        }
    }

    private String displayName(CollectionEntry collection) {
        return firstNonEmpty(collection.name, collection.symbol,
                text(LanguageStore.MARKETPLACE_COLLECTION));
    }

    private static String floorChange(CollectionEntry previous, CollectionEntry current) {
        if (previous == null || previous.floorLamports <= 0) return "";
        double change = (current.floorLamports - previous.floorLamports) * 100.0 / previous.floorLamports;
        if (Math.abs(change) < 0.05) return "0 %";
        return String.format(Locale.ROOT, "%+.1f %%", change);
    }

    private String sol(long lamports) {
        return formatSol(BigDecimal.valueOf(lamports).movePointLeft(9));
    }

    private String formatSol(BigDecimal value) {
        String amount = value.stripTrailingZeros().toPlainString();
        return String.format(Locale.ROOT, text(LanguageStore.MARKETPLACE_PRICE_SOL), amount);
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) if (value != null && !value.isEmpty()) return value;
        return "";
    }

    private static void addCollection(ArrayList<CollectionEntry> target, CollectionEntry entry) {
        if (entry == null || entry.symbol.isEmpty() && entry.name.isEmpty()) return;
        for (CollectionEntry existing : target) {
            if (!entry.symbol.isEmpty() && existing.symbol.equalsIgnoreCase(entry.symbol)) return;
        }
        target.add(entry);
    }

    private ArrayList<CollectionEntry> readPopularCache(JSONObject raw) {
        ArrayList<CollectionEntry> result = new ArrayList<>();
        if (raw == null) return result;
        JSONArray values = raw.optJSONArray("collections");
        for (MagicEdenApi.Collection collection : MagicEdenApi.parsePopular(values)) {
            addCollection(result, from(collection));
        }
        return result;
    }

    private void recordFloors(Iterable<MagicEdenApi.Collection> items) {
        for (MagicEdenApi.Collection collection : items) {
            NftPriceHistoryStore.record(getApplicationContext(), collection.symbol,
                    collection.floorLamports);
        }
    }

    private void writePopularCache(String range, ArrayList<MagicEdenApi.Collection> items) {
        try {
            JSONArray values = new JSONArray();
            for (MagicEdenApi.Collection item : items) values.put(collectionJson(item));
            cacheSave(popularKey(range), new JSONObject().put("collections", values));
        } catch (Exception ignored) {
        }
    }

    private static MagicEdenApi.Collection withListingMetadata(MagicEdenApi.Collection stats,
            ArrayList<MagicEdenApi.Token> listings) {
        if (listings.isEmpty()) return stats;
        MagicEdenApi.Token token = listings.get(0);
        String name = stats.name.isEmpty() ? firstNonEmpty(token.collectionName, stats.symbol) : stats.name;
        String image = stats.imageUrl.isEmpty() ? token.imageUrl : stats.imageUrl;
        return new MagicEdenApi.Collection(stats.symbol, name, stats.description, image,
                stats.floorLamports, stats.listedCount, stats.volumeLamports,
                stats.hasCnft || token.compressed);
    }

    private CollectionEntry readStatsCache(String symbol, String range) {
        JSONObject raw = cacheLoad(statsKey(symbol, range));
        if (raw == null) return null;
        JSONObject value = raw.optJSONObject("collection");
        return from(MagicEdenApi.parseStats(symbol, value == null ? raw : value));
    }

    private void writeStatsCache(String symbol, String range, MagicEdenApi.Collection collection) {
        try {
            cacheSave(statsKey(symbol, range), new JSONObject().put("collection", collectionJson(collection)));
        } catch (Exception ignored) {
        }
    }

    private ArrayList<TokenEntry> readListingsCache(JSONObject raw) {
        ArrayList<TokenEntry> result = new ArrayList<>();
        JSONArray values = raw.optJSONArray("listings");
        for (MagicEdenApi.Token token : MagicEdenApi.parseListings(values)) result.add(from(token));
        return result;
    }

    private void writeListingsCache(String symbol, ArrayList<MagicEdenApi.Token> items) {
        try {
            JSONArray values = new JSONArray();
            for (MagicEdenApi.Token item : items) values.put(tokenJson(item));
            cacheSave(listingsKey(symbol), new JSONObject().put("listings", values));
        } catch (Exception ignored) {
        }
    }

    private TokenEntry readTokenCache(String id) {
        JSONObject raw = cacheLoad(tokenKey(id));
        if (raw == null) return null;
        JSONObject value = raw.optJSONObject("token");
        MagicEdenApi.Token token = MagicEdenApi.parseToken(value == null ? raw : value);
        if (token.id.isEmpty() && token.name.isEmpty() && token.description.isEmpty()
                && token.imageUrl.isEmpty() && token.attributes.isEmpty()) return null;
        return from(token);
    }

    private void writeTokenCache(String id, MagicEdenApi.Token token) {
        try {
            cacheSave(tokenKey(id), new JSONObject().put("token", tokenJson(token)));
        } catch (Exception ignored) {
        }
    }

    private static JSONObject collectionJson(MagicEdenApi.Collection collection) throws org.json.JSONException {
        return new JSONObject()
                .put("symbol", collection.symbol)
                .put("name", collection.name)
                .put("description", collection.description)
                .put("image", collection.imageUrl)
                .put("floorPrice", collection.floorLamports)
                .put("listedCount", collection.listedCount)
                .put("volumeAll", collection.volumeLamports)
                .put("hasCNFTs", collection.hasCnft);
    }

    private static JSONObject tokenJson(MagicEdenApi.Token token) throws org.json.JSONException {
        JSONArray attributes = new JSONArray();
        if (token.attributes != null) {
            for (String attribute : token.attributes) attributes.put(attribute);
        }
        JSONObject value = new JSONObject()
                .put("id", token.id)
                .put("name", token.name)
                .put("description", token.description)
                .put("image", token.imageUrl)
                .put("animationUrl", token.animationUrl)
                .put("collectionSymbol", token.collectionSymbol)
                .put("collectionName", token.collectionName)
                .put("owner", token.owner)
                .put("compressed", token.compressed)
                .put("listStatus", token.listed ? "listed" : "unlisted")
                .put("attributes", attributes);
        if (token.priceSol != null) value.put("price", token.priceSol);
        return value;
    }

    private static String statsWindow(String range) {
        return "1d".equals(range) ? "24h" : range;
    }

    private static CollectionEntry from(MagicEdenApi.Collection item) {
        if (item == null) return null;
        CollectionEntry result = new CollectionEntry();
        result.symbol = safe(item.symbol);
        result.name = safe(item.name);
        result.description = safe(item.description);
        result.imageUrl = safe(item.imageUrl);
        result.floorLamports = item.floorLamports;
        result.listedCount = item.listedCount;
        result.volumeLamports = item.volumeLamports;
        result.hasCnft = item.hasCnft;
        return result;
    }

    private static TokenEntry from(MagicEdenApi.Token item) {
        if (item == null) return new TokenEntry();
        TokenEntry result = new TokenEntry();
        result.id = safe(item.id);
        result.name = safe(item.name);
        result.description = safe(item.description);
        result.imageUrl = safe(item.imageUrl);
        result.animationUrl = safe(item.animationUrl);
        result.collectionSymbol = safe(item.collectionSymbol);
        result.collectionName = safe(item.collectionName);
        result.owner = safe(item.owner);
        result.compressed = item.compressed;
        result.listed = item.listed;
        result.listingKnown = true;
        result.priceSol = item.priceSol;
        result.attributes = item.attributes == null ? new ArrayList<>() : new ArrayList<>(item.attributes);
        return result;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static CollectionEntry copy(CollectionEntry source) {
        CollectionEntry result = new CollectionEntry();
        if (source == null) return result;
        result.symbol = source.symbol;
        result.name = source.name;
        result.description = source.description;
        result.imageUrl = source.imageUrl;
        result.floorLamports = source.floorLamports;
        result.listedCount = source.listedCount;
        result.volumeLamports = source.volumeLamports;
        result.hasCnft = source.hasCnft;
        result.floorChange = source.floorChange;
        return result;
    }

    private static TokenEntry copy(TokenEntry source) {
        return mergeToken(new TokenEntry(), source);
    }

    private static TokenEntry mergeToken(TokenEntry base, TokenEntry update) {
        TokenEntry result = new TokenEntry();
        if (base != null) {
            result.id = base.id;
            result.name = base.name;
            result.description = base.description;
            result.imageUrl = base.imageUrl;
            result.animationUrl = base.animationUrl;
            result.collectionSymbol = base.collectionSymbol;
            result.collectionName = base.collectionName;
            result.owner = base.owner;
            result.compressed = base.compressed;
            result.listed = base.listed;
            result.listingKnown = base.listingKnown;
            result.priceSol = base.priceSol;
            result.attributes = new ArrayList<>(base.attributes);
        }
        if (update == null) return result;
        if (!update.id.isEmpty()) result.id = update.id;
        if (!update.name.isEmpty()) result.name = update.name;
        if (!update.description.isEmpty()) result.description = update.description;
        if (!update.imageUrl.isEmpty()) result.imageUrl = update.imageUrl;
        if (!update.animationUrl.isEmpty()) result.animationUrl = update.animationUrl;
        if (!update.collectionSymbol.isEmpty()) result.collectionSymbol = update.collectionSymbol;
        if (!update.collectionName.isEmpty()) result.collectionName = update.collectionName;
        if (!update.owner.isEmpty()) result.owner = update.owner;
        result.compressed = result.compressed || update.compressed;
        if (update.listingKnown) {
            result.listingKnown = true;
            result.listed = update.listed;
            result.priceSol = update.listed ? update.priceSol : null;
        }
        if (!update.attributes.isEmpty()) result.attributes = new ArrayList<>(update.attributes);
        return result;
    }

    private static final class CollectionEntry {
        String symbol = "";
        String name = "";
        String description = "";
        String imageUrl = "";
        long floorLamports;
        long listedCount;
        long volumeLamports;
        boolean hasCnft;
        String floorChange = "";
    }

    private static final class TokenEntry {
        String id = "";
        String name = "";
        String description = "";
        String imageUrl = "";
        String animationUrl = "";
        String collectionSymbol = "";
        String collectionName = "";
        String owner = "";
        boolean compressed;
        boolean listed;
        boolean listingKnown;
        BigDecimal priceSol;
        ArrayList<String> attributes = new ArrayList<>();
    }

    private final class CollectionAdapter extends BaseAdapter {
        @Override public int getCount() {
            return visibleCollections.size();
        }

        @Override public CollectionEntry getItem(int position) {
            return visibleCollections.get(position);
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            CollectionEntry collection = getItem(position);
            LinearLayout card = AppUi.card(MarketplaceCatalogActivity.this);
            card.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
            ImageView image = new ImageView(MarketplaceCatalogActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(displayName(collection));
            image.setBackgroundColor(ThemeStore.panel(MarketplaceCatalogActivity.this));
            card.addView(image, new LinearLayout.LayoutParams(-1, AppUi.dp(MarketplaceCatalogActivity.this, 140)));
            if (!collection.imageUrl.isEmpty()) ImageLoader.loadNft(image, collection.imageUrl);
            TextView name = AppUi.text(MarketplaceCatalogActivity.this, displayName(collection), 16,
                    ThemeStore.text(MarketplaceCatalogActivity.this));
            name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(name);
            card.addView(AppUi.text(MarketplaceCatalogActivity.this,
                    text(LanguageStore.MARKETPLACE_FLOOR) + ": " + sol(collection.floorLamports),
                    13, ThemeStore.accent(MarketplaceCatalogActivity.this)));
            card.addView(AppUi.text(MarketplaceCatalogActivity.this,
                    text(LanguageStore.MARKETPLACE_LISTED_COUNT) + ": " + collection.listedCount,
                    13, ThemeStore.muted(MarketplaceCatalogActivity.this)));
            return card;
        }
    }

    private final class ListingAdapter extends BaseAdapter {
        @Override public int getCount() {
            return listings.size();
        }

        @Override public TokenEntry getItem(int position) {
            return listings.get(position);
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            TokenEntry token = getItem(position);
            LinearLayout card = AppUi.card(MarketplaceCatalogActivity.this);
            card.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
            ImageView image = new ImageView(MarketplaceCatalogActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(firstNonEmpty(token.name, token.id));
            image.setBackgroundColor(ThemeStore.panel(MarketplaceCatalogActivity.this));
            card.addView(image, new LinearLayout.LayoutParams(-1, AppUi.dp(MarketplaceCatalogActivity.this, 160)));
            if (!token.imageUrl.isEmpty()) ImageLoader.loadNft(image, token.imageUrl);
            TextView name = AppUi.text(MarketplaceCatalogActivity.this, firstNonEmpty(token.name, token.id), 16,
                    ThemeStore.text(MarketplaceCatalogActivity.this));
            name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(name);
            if (token.listed && token.priceSol != null) {
                card.addView(AppUi.text(MarketplaceCatalogActivity.this, formatSol(token.priceSol), 14,
                        ThemeStore.accent(MarketplaceCatalogActivity.this)));
            }
            if (token.compressed) {
                card.addView(AppUi.text(MarketplaceCatalogActivity.this, "cNFT", 12,
                        ThemeStore.muted(MarketplaceCatalogActivity.this)));
            }
            return card;
        }
    }
}
