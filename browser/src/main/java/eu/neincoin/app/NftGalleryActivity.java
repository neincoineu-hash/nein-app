package eu.neincoin.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NftGalleryActivity extends BaseActivity {
    static final String EXTRA_ADDRESSES = "eu.neincoin.app.extra.NFT_OWNERS";
    static final String EXTRA_ASSET_ID = "eu.neincoin.app.extra.NFT_ASSET_ID";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ArrayList<SolanaNfts.NftAsset> assets = new ArrayList<>();
    private final ArrayList<SolanaNfts.NftAsset> visibleAssets = new ArrayList<>();
    private final ArrayList<String> owners = new ArrayList<>();
    private final java.util.HashMap<String, Integer> nextPages = new java.util.HashMap<>();
    private final java.util.HashSet<String> ownersWithMore = new java.util.HashSet<>();
    private final java.util.LinkedHashSet<String> selectedIds = new java.util.LinkedHashSet<>();
    private final NftActivityHistory activityHistory = new NftActivityHistory();
    private boolean hasMore;
    private boolean loading;
    private boolean offlineCopy;
    private int errorLabel;
    private boolean destroyed;
    private boolean selectionMode;
    private boolean activityLoading;
    private boolean activityFailed;
    private int activityRequest;
    private LinearLayout galleryContent;
    private ScrollView detailScroll;
    private LinearLayout detailContent;
    private TextView heading;
    private TextView status;
    private TextView selectionStatus;
    private ProgressBar progress;
    private Button refreshButton;
    private Button moreButton;
    private Button selectButton;
    private Button selectAllButton;
    private Button clearSelectionButton;
    private Button hideSelectedButton;
    private Button unhideSelectedButton;
    private Button shareSelectedButton;
    private GalleryAdapter adapter;
    private GridView grid;
    private android.widget.EditText searchInput;
    private android.widget.Spinner filterSpinner;
    private android.widget.Spinner sortSpinner;
    private LinearLayout selectionActions;
    private SolanaNfts.NftAsset currentDetail;
    private LinearLayout activityContainer;
    private Bundle pendingGridState;

    static Intent intent(Context context, String address) {
        ArrayList<String> addresses = new ArrayList<>();
        addresses.add(address);
        return intent(context, addresses);
    }

    static Intent intent(Context context, ArrayList<String> addresses) {
        return new Intent(context, NftGalleryActivity.class)
                .putStringArrayListExtra(EXTRA_ADDRESSES, addresses);
    }

    static Intent intentForAsset(Context context, String assetId) {
        return intent(context, WalletBalances.allAddresses(WalletBalances.preferences(context)))
                .putExtra(EXTRA_ASSET_ID, assetId);
    }

    @Override protected int lockScope() {
        return BiometricLockStore.NONE;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeStore.applyWindow(this);
        ArrayList<String> requested = getIntent().getStringArrayListExtra(EXTRA_ADDRESSES);
        if (requested != null) {
            for (String address : requested) {
                if (Base58.isSolanaAddress(address) && !owners.contains(address)) owners.add(address);
            }
        }

        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> navigateBack());
        top.addView(back);
        heading = AppUi.heading(this, LanguageStore.text(this, LanguageStore.NFT_GALLERY));
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));

        galleryContent = AppUi.vertical(this);
        galleryContent.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 4),
                AppUi.dp(this, 12), AppUi.dp(this, 12));
        searchInput = new android.widget.EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setHint(LanguageStore.text(this, LanguageStore.NFT_SEARCH_HINT));
        searchInput.setHintTextColor(ThemeStore.muted(this));
        searchInput.setTextColor(ThemeStore.text(this));
        searchInput.setMinimumHeight(AppUi.dp(this, 48));
        galleryContent.addView(searchInput, new LinearLayout.LayoutParams(-1, -2));
        searchInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                applyFilters();
            }
            @Override public void afterTextChanged(android.text.Editable value) {}
        });
        filterSpinner = new android.widget.Spinner(this);
        int[] filterLabels = {LanguageStore.NFT_FILTER_ALL, LanguageStore.NFT_FILTER_FAVORITES,
                LanguageStore.NFT_FILTER_COLLECTIONS, LanguageStore.NFT_FILTER_CORE,
                LanguageStore.NFT_FILTER_CNFT, LanguageStore.NFT_FILTER_HIDDEN,
                LanguageStore.NFT_FILTER_NOT_SUSPICIOUS, LanguageStore.NFT_FILTER_TRUSTED_COLLECTIONS};
        String[] filters = new String[filterLabels.length];
        for (int index = 0; index < filterLabels.length; index++) {
            filters[index] = LanguageStore.text(this, filterLabels[index]);
        }
        filterSpinner.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, filters));
        filterSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                applyFilters();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        filterSpinner.setMinimumHeight(AppUi.dp(this, 48));
        galleryContent.addView(filterSpinner, new LinearLayout.LayoutParams(-1, -2));
        sortSpinner = new android.widget.Spinner(this);
        int[] sortLabels = {LanguageStore.SORT_NAME, LanguageStore.SORT_COLLECTION,
                LanguageStore.SORT_FIRST_SEEN};
        String[] sorts = new String[sortLabels.length];
        for (int index = 0; index < sortLabels.length; index++) {
            sorts[index] = LanguageStore.text(this, sortLabels[index]);
        }
        sortSpinner.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, sorts));
        sortSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                applyFilters();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        sortSpinner.setMinimumHeight(AppUi.dp(this, 48));
        galleryContent.addView(sortSpinner, new LinearLayout.LayoutParams(-1, -2));
        selectButton = actionButton(LanguageStore.SELECT_NFT);
        selectButton.setOnClickListener(view -> setSelectionMode(true));
        galleryContent.addView(selectButton);
        selectionActions = AppUi.vertical(this);
        selectionStatus = AppUi.text(this, "", 14, ThemeStore.accent(this));
        selectionActions.addView(selectionStatus);
        LinearLayout chooseActions = AppUi.horizontal(this);
        selectAllButton = actionButton(LanguageStore.SELECT_ALL);
        selectAllButton.setOnClickListener(view -> selectAllVisible());
        chooseActions.addView(selectAllButton, new LinearLayout.LayoutParams(0, -2, 1));
        clearSelectionButton = actionButton(LanguageStore.CLEAR_SELECTION);
        clearSelectionButton.setOnClickListener(view -> clearSelection());
        chooseActions.addView(clearSelectionButton, new LinearLayout.LayoutParams(0, -2, 1));
        selectionActions.addView(chooseActions);
        LinearLayout modifyActions = AppUi.horizontal(this);
        hideSelectedButton = actionButton(LanguageStore.HIDE_SELECTED);
        hideSelectedButton.setOnClickListener(view -> setSelectedHidden(true));
        modifyActions.addView(hideSelectedButton, new LinearLayout.LayoutParams(0, -2, 1));
        unhideSelectedButton = actionButton(LanguageStore.UNHIDE_SELECTED);
        unhideSelectedButton.setOnClickListener(view -> setSelectedHidden(false));
        modifyActions.addView(unhideSelectedButton, new LinearLayout.LayoutParams(0, -2, 1));
        selectionActions.addView(modifyActions);
        shareSelectedButton = actionButton(LanguageStore.SHARE_SELECTED);
        shareSelectedButton.setOnClickListener(view -> NftActions.share(this, selectedAssets()));
        selectionActions.addView(shareSelectedButton);
        selectionActions.setVisibility(View.GONE);
        galleryContent.addView(selectionActions);
        LinearLayout bulkActions = AppUi.horizontal(this);
        Button hideSuspicious = actionButton(LanguageStore.NFT_HIDE_SUSPICIOUS);
        hideSuspicious.setOnClickListener(view -> {
            NftPreferencesStore.hideSuspicious(this, assets);
            applyFilters();
        });
        bulkActions.addView(hideSuspicious, new LinearLayout.LayoutParams(0, -2, 1));
        Button showAll = actionButton(LanguageStore.NFT_SHOW_ALL);
        showAll.setOnClickListener(view -> {
            NftPreferencesStore.showAll(this);
            applyFilters();
        });
        bulkActions.addView(showAll, new LinearLayout.LayoutParams(0, -2, 1));
        galleryContent.addView(bulkActions);
        status = AppUi.text(this, "", 15, ThemeStore.muted(this));
        status.setPadding(AppUi.dp(this, 8), AppUi.dp(this, 8),
                AppUi.dp(this, 8), AppUi.dp(this, 8));
        galleryContent.addView(status);
        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        galleryContent.addView(progress);
        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(AppUi.dp(this, 180));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(AppUi.dp(this, 10));
        grid.setHorizontalSpacing(AppUi.dp(this, 10));
        grid.setPadding(AppUi.dp(this, 4), AppUi.dp(this, 4),
                AppUi.dp(this, 4), AppUi.dp(this, 4));
        adapter = new GalleryAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            SolanaNfts.NftAsset asset = visibleAssets.get(position);
            if (selectionMode) toggleSelected(asset.id);
            else showDetail(asset);
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            setSelectionMode(true);
            toggleSelected(visibleAssets.get(position).id);
            return true;
        });
        galleryContent.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        refreshButton = actionButton(LanguageStore.REFRESH);
        refreshButton.setOnClickListener(view -> loadPage(true));
        galleryContent.addView(refreshButton);
        moreButton = actionButton(LanguageStore.NFT_LOAD_MORE);
        moreButton.setOnClickListener(view -> loadPage(false));
        moreButton.setVisibility(View.GONE);
        galleryContent.addView(moreButton);

        detailScroll = new ScrollView(this);
        detailContent = AppUi.vertical(this);
        detailContent.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8),
                AppUi.dp(this, 16), AppUi.dp(this, 20));
        detailScroll.addView(detailContent, new ScrollView.LayoutParams(-1, -2));
        detailScroll.setVisibility(View.GONE);
        LinearLayout body = AppUi.horizontal(this);
        boolean wide = isWideLayout();
        body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams galleryParams = wide
                ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1);
        body.addView(galleryContent, galleryParams);
        LinearLayout.LayoutParams detailParams = wide
                ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1);
        body.addView(detailScroll, detailParams);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        String deepLinkId = getIntent().getStringExtra(EXTRA_ASSET_ID);
        if (deepLinkId != null && !deepLinkId.isEmpty()) {
            if (!owners.isEmpty()) restoreCache();
            loadDeepLink(deepLinkId);
        } else if (!owners.isEmpty()) {
            restoreCache();
            if (NetworkRules.canAutoRefresh(this)) loadPage(true);
        } else {
            errorLabel = LanguageStore.INVALID_SOLANA_ADDRESS;
            updateStatus();
        }
        restoreViewState(savedInstanceState, deepLinkId);
    }

    private void restoreViewState(Bundle state, String deepLinkId) {
        if (state == null) return;
        searchInput.setText(state.getString("search", ""));
        filterSpinner.setSelection(state.getInt("filter", 0));
        sortSpinner.setSelection(state.getInt("sort", NftAssetSorter.NAME));
        selectionMode = state.getBoolean("selectionMode", false);
        ArrayList<String> restoredSelection = state.getStringArrayList("selectedIds");
        if (restoredSelection != null) selectedIds.addAll(restoredSelection);
        updateSelectionControls();
        applyFilters();
        pendingGridState = state;
        restorePendingGridPosition();
        if (!state.getBoolean("detail", false)) return;
        if (deepLinkId != null && !deepLinkId.isEmpty()) return;
        String assetId = state.getString("asset", "");
        for (SolanaNfts.NftAsset asset : visibleAssets) {
            if (asset.id.equals(assetId)) {
                showDetail(asset);
                return;
            }
        }
        if (!assetId.isEmpty()) loadDeepLink(assetId);
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putString("search", searchInput.getText().toString());
        outState.putInt("filter", filterSpinner.getSelectedItemPosition());
        outState.putInt("sort", sortSpinner.getSelectedItemPosition());
        outState.putBoolean("selectionMode", selectionMode);
        outState.putStringArrayList("selectedIds", new ArrayList<>(selectedIds));
        saveGridPosition(outState, grid, "grid");
        outState.putBoolean("detail", detailScroll.getVisibility() == View.VISIBLE);
        if (currentDetail != null) outState.putString("asset", currentDetail.id);
        super.onSaveInstanceState(outState);
    }

    static void saveGridPosition(Bundle state, GridView grid, String prefix) {
        if (grid == null) return;
        state.putInt(prefix + "Position", grid.getFirstVisiblePosition());
        View first = grid.getChildAt(0);
        state.putInt(prefix + "Top", first == null ? 0 : first.getTop());
    }

    static boolean restoreGridPosition(GridView grid, Bundle state, String prefix) {
        if (grid == null || state == null || grid.getAdapter() == null || grid.getAdapter().getCount() == 0) {
            return false;
        }
        int position = Math.max(0, Math.min(state.getInt(prefix + "Position", 0),
                grid.getAdapter().getCount() - 1));
        int top = state.getInt(prefix + "Top", 0);
        grid.setSelection(position);
        grid.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                android.view.ViewTreeObserver observer = grid.getViewTreeObserver();
                if (observer.isAlive()) observer.removeOnPreDrawListener(this);
                if (grid.getAdapter() != null && grid.getAdapter().getCount() > 0) {
                    grid.smoothScrollToPositionFromTop(
                            Math.min(position, grid.getAdapter().getCount() - 1), top, 0);
                }
                return true;
            }
        });
        return true;
    }

    private void restorePendingGridPosition() {
        if (pendingGridState != null && restoreGridPosition(grid, pendingGridState, "grid")) {
            pendingGridState = null;
        }
    }

    private void loadDeepLink(String assetId) {
        if (!Base58.isSolanaAddress(assetId)) {
            errorLabel = LanguageStore.INVALID_SOLANA_ADDRESS;
            updateStatus();
            return;
        }
        errorLabel = 0;
        loading = true;
        updateControls();
        executor.execute(() -> {
            try {
                SolanaNfts.NftAsset asset = SolanaNfts.getAsset(assetId);
                runOnUiThread(() -> {
                    if (destroyed) return;
                    loading = false;
                    errorLabel = asset == null ? LanguageStore.NFT_ERROR : 0;
                    if (asset != null) showDetail(asset);
                    updateControls();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed) return;
                    loading = false;
                    errorLabel = LanguageStore.NFT_ERROR;
                    updateControls();
                });
            }
        });
    }

    private Button actionButton(int label) {
        return AppUi.actionButton(this, label, false);
    }

    private boolean isWideLayout() {
        return getResources().getConfiguration().screenWidthDp >= 600;
    }

    private void restoreCache() {
        assets.clear();
        nextPages.clear();
        ownersWithMore.clear();
        errorLabel = 0;
        boolean restored = false;
        for (String owner : owners) {
            int page = 1;
            NftCache.Entry entry;
            while ((entry = NftCache.loadPage(this, owner, page)) != null) {
                restored = true;
                addAssets(entry.items);
                if (entry.hasMore) {
                    ownersWithMore.add(owner);
                    nextPages.put(owner, entry.nextPage);
                }
                page++;
            }
        }
        hasMore = !ownersWithMore.isEmpty();
        offlineCopy = showOfflineCopy(restored, NetworkRules.canAutoRefresh(this));
        applyFilters();
    }

    static boolean showOfflineCopy(boolean restored, boolean canAutoRefresh) {
        return restored && !canAutoRefresh;
    }

    private void loadPage(boolean reset) {
        if (loading || (!reset && !hasMore)) return;
        if (reset) {
            nextPages.clear();
            ownersWithMore.clear();
            hasMore = false;
        }
        errorLabel = 0;
        loading = true;
        updateControls();
        executor.execute(() -> {
            ArrayList<SolanaNfts.NftAsset> loaded = new ArrayList<>();
            java.util.HashMap<String, Integer> updatedPages = new java.util.HashMap<>(nextPages);
            java.util.HashSet<String> updatedMore = new java.util.HashSet<>();
            int failures = 0;
            for (String owner : owners) {
                if (!reset && !ownersWithMore.contains(owner)) continue;
                int requestedPage = reset ? 1 : nextPages.getOrDefault(owner, 1);
                try {
                    SolanaNfts.Page page = SolanaNfts.load(owner, requestedPage);
                    try {
                        NftCache.save(getApplicationContext(), owner, page);
                    } catch (Exception ignored) {
                    }
                    loaded.addAll(page.items);
                    if (page.hasMore) {
                        updatedMore.add(owner);
                        updatedPages.put(owner, page.page + 1);
                    } else {
                        updatedPages.remove(owner);
                    }
                } catch (Exception error) {
                    failures++;
                }
            }
            int failedCount = failures;
            runOnUiThread(() -> {
                if (destroyed) return;
                if (reset && (failedCount == 0 || !loaded.isEmpty())) assets.clear();
                addAssets(loaded);
                if (failedCount == 0) {
                    java.util.HashSet<String> validUrls = new java.util.HashSet<>();
                    for (SolanaNfts.NftAsset asset : assets) {
                        if (!asset.imageUrl.isEmpty()) validUrls.add(asset.imageUrl);
                    }
                    NftImageCache.prune(getApplicationContext(), validUrls);
                }
                nextPages.clear();
                nextPages.putAll(updatedPages);
                ownersWithMore.clear();
                ownersWithMore.addAll(updatedMore);
                hasMore = !updatedMore.isEmpty();
                loading = false;
                if (failedCount > 0) {
                    errorLabel = assets.isEmpty() ? LanguageStore.NFT_ERROR : LanguageStore.NFT_PARTIAL_ERROR;
                } else {
                    errorLabel = 0;
                    offlineCopy = false;
                }
                applyFilters();
                updateControls();
            });
        });
    }

    void applyPage(SolanaNfts.Page page, boolean reset) {
        if (reset) assets.clear();
        addAssets(page.items);
        hasMore = page.hasMore;
        loading = false;
        errorLabel = 0;
        offlineCopy = false;
        applyFilters();
        if (reset) galleryContent.requestFocus();
    }

    private void addAssets(Iterable<SolanaNfts.NftAsset> additions) {
        java.util.HashSet<String> ids = new java.util.HashSet<>();
        for (SolanaNfts.NftAsset asset : assets) ids.add(asset.id);
        ArrayList<SolanaNfts.NftAsset> added = new ArrayList<>();
        for (SolanaNfts.NftAsset asset : additions) {
            if (asset != null && ids.add(asset.id)) {
                assets.add(asset);
                added.add(asset);
            }
        }
        NftLocalHistoryStore.observe(this, added);
    }

    private void setSelectionMode(boolean enabled) {
        selectionMode = enabled;
        if (!enabled) selectedIds.clear();
        updateSelectionControls();
        adapter.notifyDataSetChanged();
    }

    private void toggleSelected(String assetId) {
        if (!selectedIds.add(assetId)) selectedIds.remove(assetId);
        updateSelectionControls();
        adapter.notifyDataSetChanged();
    }

    private void selectAllVisible() {
        selectionMode = true;
        selectedIds.clear();
        for (SolanaNfts.NftAsset asset : visibleAssets) selectedIds.add(asset.id);
        updateSelectionControls();
        adapter.notifyDataSetChanged();
    }

    private void clearSelection() {
        setSelectionMode(false);
    }

    private void setSelectedHidden(boolean hidden) {
        if (selectedIds.isEmpty()) return;
        NftPreferencesStore.setHidden(this, selectedIds, hidden);
        clearSelection();
        applyFilters();
    }

    private ArrayList<SolanaNfts.NftAsset> selectedAssets() {
        ArrayList<SolanaNfts.NftAsset> result = new ArrayList<>();
        for (SolanaNfts.NftAsset asset : assets) {
            if (selectedIds.contains(asset.id)) result.add(asset);
        }
        return result;
    }

    private void updateSelectionControls() {
        if (selectionActions == null) return;
        selectionActions.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        selectButton.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        selectionStatus.setText(String.format(java.util.Locale.ROOT,
                LanguageStore.text(this, LanguageStore.SELECTED_COUNT), selectedIds.size()));
        boolean hasSelection = !selectedIds.isEmpty();
        clearSelectionButton.setEnabled(hasSelection);
        hideSelectedButton.setEnabled(hasSelection);
        unhideSelectedButton.setEnabled(hasSelection);
        shareSelectedButton.setEnabled(hasSelection);
    }

    private void applyFilters() {
        if (filterSpinner == null || searchInput == null) return;
        String query = searchInput.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        int filter = filterSpinner.getSelectedItemPosition();
        visibleAssets.clear();
        for (SolanaNfts.NftAsset asset : assets) {
            boolean hidden = NftPreferencesStore.isHidden(this, asset.id);
            if (filter == 5 ? !hidden : hidden) continue;
            if (filter == 1 && !NftPreferencesStore.isFavorite(this, asset.id)) continue;
            if (filter == 2 && asset.collection.isEmpty()) continue;
            if (filter == 3 && !"MplCoreAsset".equals(asset.interfaceName)) continue;
            if (filter == 4 && !asset.compressed) continue;
            if (filter == 6 && NftSafety.isSuspicious(asset)) continue;
            if (filter == 7 && !NftPreferencesStore.isCollectionFavorite(this, asset.collection)) continue;
            if (!query.isEmpty() && !asset.name.toLowerCase(java.util.Locale.ROOT).contains(query)
                    && !asset.collection.toLowerCase(java.util.Locale.ROOT).contains(query)
                    && !asset.id.toLowerCase(java.util.Locale.ROOT).contains(query)) continue;
            visibleAssets.add(asset);
        }
        int sort = sortSpinner == null ? NftAssetSorter.NAME : sortSpinner.getSelectedItemPosition();
        NftAssetSorter.sortInPlace(visibleAssets, sort,
                assetId -> NftLocalHistoryStore.firstSeen(this, assetId),
                java.text.Collator.getInstance(getResources().getConfiguration().getLocales().get(0)));
        adapter.notifyDataSetChanged();
        updateSelectionControls();
        restorePendingGridPosition();
        updateStatus();
    }

    private void updateControls() {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        refreshButton.setEnabled(!loading);
        moreButton.setEnabled(!loading);
        moreButton.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        updateStatus();
    }

    private void updateStatus() {
        if (status == null) return;
        String query = searchInput.getText().toString().trim();
        boolean filtered = !query.isEmpty() || filterSpinner.getSelectedItemPosition() != 0;
        int label = statusLabel(errorLabel, loading, offlineCopy,
                !assets.isEmpty() && visibleAssets.isEmpty() && filtered, !assets.isEmpty());
        status.setText(label == 0 ? "" : LanguageStore.text(this, label));
    }

    static int statusLabel(int errorLabel, boolean loading, boolean offlineCopy,
            boolean filterEmpty, boolean hasAssets) {
        if (errorLabel != 0) return errorLabel;
        if (loading && !hasAssets) return LanguageStore.LOADING;
        if (offlineCopy) return LanguageStore.NFT_OFFLINE;
        if (filterEmpty) return LanguageStore.NFT_FILTER_EMPTY;
        if (!hasAssets) return LanguageStore.NFT_EMPTY;
        return 0;
    }

    private String displayName(SolanaNfts.NftAsset asset) {
        return asset.name.isEmpty() ? LanguageStore.text(this, LanguageStore.NFT_UNNAMED) : asset.name;
    }

    private String displayCollection(SolanaNfts.NftAsset asset) {
        return asset.collection.isEmpty()
                ? LanguageStore.text(this, LanguageStore.NFT_NO_COLLECTION) : asset.collection;
    }

    private void showDetail(SolanaNfts.NftAsset asset) {
        currentDetail = asset;
        ArrayList<SolanaNfts.NftAsset> observed = new ArrayList<>();
        observed.add(asset);
        NftLocalHistoryStore.observe(this, observed);
        heading.setText(LanguageStore.text(this, LanguageStore.NFT_DETAILS));
        galleryContent.setVisibility(isWideLayout() ? View.VISIBLE : View.GONE);
        detailScroll.setVisibility(View.VISIBLE);
        detailContent.removeAllViews();
        if (!asset.imageUrl.isEmpty()) {
            ImageView image = new ImageView(this);
            image.setAdjustViewBounds(true);
            image.setMinimumHeight(AppUi.dp(this, 240));
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription(displayName(asset));
            detailContent.addView(image, new LinearLayout.LayoutParams(-1, -2));
            ImageLoader.loadNft(image, asset.imageUrl);
        }
        TextView name = AppUi.text(this, displayName(asset), 25, ThemeStore.text(this));
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        detailContent.addView(name);
        if (NftSafety.isSuspicious(asset)) {
            detailContent.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.NFT_WARNING),
                    14, ThemeStore.accent(this)));
        }
        addDetail(LanguageStore.NFT_COLLECTION, displayCollection(asset));
        if (!asset.owner.isEmpty()) addDetail(LanguageStore.NFT_WALLET,
                WalletBalances.displayName(WalletBalances.preferences(this), asset.owner,
                        WalletActivity.shortAddress(asset.owner)) + "\n" + asset.owner);
        if (!asset.description.isEmpty()) detailContent.addView(
                AppUi.text(this, asset.description, 16, ThemeStore.text(this)));
        addDetail(LanguageStore.NFT_ASSET_ID, asset.id);
        long firstSeen = NftLocalHistoryStore.firstSeen(this, asset.id);
        if (firstSeen != Long.MAX_VALUE) {
            addDetail(LanguageStore.SORT_FIRST_SEEN, java.text.DateFormat.getDateInstance(
                    java.text.DateFormat.MEDIUM).format(new java.util.Date(firstSeen)));
        }
        Button trustedCollection = actionButton(NftPreferencesStore.isCollectionFavorite(this, asset.collection)
                ? LanguageStore.NFT_UNTRUSTED_COLLECTION : LanguageStore.NFT_TRUSTED_COLLECTION);
        trustedCollection.setOnClickListener(view -> {
            NftPreferencesStore.toggleCollectionFavorite(this, asset.collection);
            applyFilters();
            showDetail(currentDetail);
        });
        detailContent.addView(trustedCollection);
        activityContainer = AppUi.vertical(this);
        detailContent.addView(activityContainer);
        loadActivity(asset.id);
        if (!asset.attributes.isEmpty()) {
            detailContent.addView(AppUi.sectionHeading(this,
                    LanguageStore.text(this, LanguageStore.NFT_ATTRIBUTES)));
            for (String attribute : asset.attributes) {
                detailContent.addView(AppUi.text(this, attribute, 15, ThemeStore.muted(this)));
            }
        }
        if (!asset.videoUrl.isEmpty()) {
            Button video = actionButton(LanguageStore.NFT_PLAY_VIDEO);
            video.setOnClickListener(view -> startActivity(new Intent(this, MediaActivity.class)
                    .putExtra(MediaActivity.EXTRA_URL, asset.videoUrl)
                    .putExtra(MediaActivity.EXTRA_VIDEO, true)));
            detailContent.addView(video);
        }
        Button favorite = actionButton(NftPreferencesStore.isFavorite(this, asset.id)
                ? LanguageStore.NFT_FAVORITE_REMOVE : LanguageStore.NFT_FAVORITE_ADD);
        favorite.setOnClickListener(view -> {
            NftPreferencesStore.toggleFavorite(this, asset.id);
            applyFilters();
            showDetail(currentDetail);
        });
        detailContent.addView(favorite);
        Button hide = actionButton(NftPreferencesStore.isHidden(this, asset.id)
                ? LanguageStore.NFT_UNHIDE : LanguageStore.NFT_HIDE);
        hide.setOnClickListener(view -> {
            NftPreferencesStore.toggleHidden(this, asset.id);
            applyFilters();
            if (NftPreferencesStore.isHidden(this, asset.id)) navigateBack();
            else showDetail(currentDetail);
        });
        detailContent.addView(hide);
        Button send = new Button(this);
        send.setText(NftTransferText.text(this, NftTransferText.SEND));
        send.setTextColor(ThemeStore.buttonText(this));
        send.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeStore.buttonBackground(this)));
        send.setAllCaps(false);
        send.setOnClickListener(view -> {
            NftTransfer.Rejection rejection = NftTransfer.galleryRejection(asset,
                    WalletBalances.allAddresses(WalletBalances.preferences(this)));
            if (rejection == null) startActivity(SendNftActivity.intent(this, asset.id, asset.owner));
            else android.widget.Toast.makeText(this, NftTransferText.rejection(this, rejection),
                    android.widget.Toast.LENGTH_LONG).show();
        });
        detailContent.addView(send);
        Button share = actionButton(LanguageStore.NFT_SHARE);
        share.setOnClickListener(view -> NftActions.share(this, asset));
        detailContent.addView(share);
        if (!asset.owner.isEmpty()) {
            Button copy = actionButton(LanguageStore.NFT_COPY_WALLET);
            copy.setOnClickListener(view -> {
                NftActions.copyWallet(this, asset.owner);
                android.widget.Toast.makeText(this, LanguageStore.text(this, LanguageStore.NFT_COPIED),
                        android.widget.Toast.LENGTH_SHORT).show();
            });
            detailContent.addView(copy);
        }
        Button marketplace = actionButton(LanguageStore.MARKETPLACE_VIEW);
        marketplace.setOnClickListener(view -> startActivity(new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse(MagicEdenApi.itemUrl(asset.id)))));
        detailContent.addView(marketplace);
        detailScroll.scrollTo(0, 0);
    }

    private void loadActivity(String assetId) {
        if (destroyed) return;
        activityRequest++;
        activityHistory.reset();
        activityFailed = false;
        activityLoading = false;
        loadActivityPage(assetId, true);
    }

    private void renderActivity(String assetId, ArrayList<MagicEdenApi.Activity> activities,
            boolean failed) {
        activityRequest++;
        activityHistory.reset();
        activityHistory.items.addAll(MagicEdenApi.mergeActivities(new ArrayList<>(), activities));
        activityHistory.hasMore = false;
        activityLoading = false;
        activityFailed = failed;
        renderActivity(assetId);
    }

    private void loadActivityPage(String assetId, boolean reset) {
        if (destroyed || activityLoading || !reset && !activityHistory.hasMore) return;
        final int request = activityRequest;
        final int offset = reset ? 0 : activityHistory.nextOffset;
        activityLoading = true;
        activityFailed = false;
        renderActivity(assetId);
        executor.execute(() -> {
            try {
                MagicEdenApi.ActivityPage page = MagicEdenApi.activitiesPage(assetId, offset, 100);
                runOnUiThread(() -> {
                    if (destroyed || request != activityRequest || currentDetail == null
                            || !assetId.equals(currentDetail.id)) return;
                    activityHistory.apply(page, reset);
                    activityLoading = false;
                    renderActivity(assetId);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (destroyed || request != activityRequest || currentDetail == null
                            || !assetId.equals(currentDetail.id)) return;
                    activityLoading = false;
                    activityFailed = true;
                    renderActivity(assetId);
                });
            }
        });
    }

    private void renderActivity(String assetId) {
        if (currentDetail == null || !assetId.equals(currentDetail.id)) return;
        activityContainer.removeAllViews();
        activityContainer.addView(AppUi.sectionHeading(this,
                LanguageStore.text(this, LanguageStore.NFT_ACTIVITY)));
        if (currentDetail.compressed) {
            activityContainer.addView(AppUi.text(this, "Magic Eden cNFT: "
                    + LanguageStore.text(this, LanguageStore.HISTORY_PARTIAL), 12, ThemeStore.muted(this)));
        }
        if (activityFailed) {
            activityContainer.addView(AppUi.text(this,
                    LanguageStore.text(this, LanguageStore.NFT_HISTORY_ERROR), 14, ThemeStore.muted(this)));
        }
        if (activityLoading) {
            activityContainer.addView(AppUi.text(this, LanguageStore.text(this, LanguageStore.LOADING),
                    14, ThemeStore.muted(this)));
        }
        if (activityHistory.items.isEmpty() && !activityLoading && !activityFailed) {
            activityContainer.addView(AppUi.text(this,
                    LanguageStore.text(this, LanguageStore.NFT_NO_ACTIVITY), 14, ThemeStore.muted(this)));
        }
        for (MagicEdenApi.Activity activity : activityHistory.items) {
            StringBuilder line = new StringBuilder(activity.type.isEmpty() ? "—" : activity.type);
            if (!activity.source.isEmpty()) line.append(" · ").append(activity.source);
            if (activity.priceSol.signum() > 0) line.append(" · ")
                    .append(activity.priceSol.stripTrailingZeros().toPlainString()).append(" SOL");
            if (activity.time > 0) line.append("\n").append(java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(new java.util.Date(activity.time * 1000)));
            if (!activity.from.isEmpty() || !activity.to.isEmpty()) {
                line.append("\n").append(activity.from.isEmpty() ? "—" : WalletActivity.shortAddress(activity.from))
                        .append(" → ")
                        .append(activity.to.isEmpty() ? "—" : WalletActivity.shortAddress(activity.to));
            }
            activityContainer.addView(AppUi.text(this, line.toString(), 13, ThemeStore.muted(this)));
            if (!activity.signature.isEmpty()) {
                TextView signature = AppUi.text(this, activity.signature, 11, ThemeStore.muted(this));
                signature.setTextIsSelectable(true);
                activityContainer.addView(signature);
            }
        }
        if (activityHistory.hasMore) {
            Button older = actionButton(LanguageStore.LOAD_OLDER_ACTIVITY);
            older.setEnabled(!activityLoading);
            older.setOnClickListener(view -> loadActivityPage(assetId, false));
            activityContainer.addView(older);
        }
    }

    private void addDetail(int label, String value) {
        detailContent.addView(AppUi.sectionHeading(this, LanguageStore.text(this, label)));
        TextView view = AppUi.text(this, value, 15, ThemeStore.text(this));
        view.setTextIsSelectable(true);
        detailContent.addView(view);
    }

    private void navigateBack() {
        if (selectionMode) {
            clearSelection();
        } else if (detailScroll.getVisibility() == View.VISIBLE) {
            activityRequest++;
            activityLoading = false;
            currentDetail = null;
            detailScroll.setVisibility(View.GONE);
            galleryContent.setVisibility(View.VISIBLE);
            heading.setText(LanguageStore.text(this, LanguageStore.NFT_GALLERY));
        } else {
            finish();
        }
    }

    @Override public void onBackPressed() {
        navigateBack();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        super.onDestroy();
    }

    private final class GalleryAdapter extends BaseAdapter {
        @Override public int getCount() {
            return visibleAssets.size();
        }

        @Override public SolanaNfts.NftAsset getItem(int position) {
            return position < 0 || position >= visibleAssets.size() ? null : visibleAssets.get(position);
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            SolanaNfts.NftAsset asset = getItem(position);
            if (asset == null) return new View(NftGalleryActivity.this);
            LinearLayout card = AppUi.card(NftGalleryActivity.this);
            card.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
            ImageView image = new ImageView(NftGalleryActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(displayName(asset));
            image.setBackgroundColor(ThemeStore.panel(NftGalleryActivity.this));
            card.addView(image, new LinearLayout.LayoutParams(-1, AppUi.dp(NftGalleryActivity.this, 170)));
            if (!asset.imageUrl.isEmpty()) ImageLoader.loadNft(image, asset.imageUrl);
            TextView name = AppUi.text(NftGalleryActivity.this, displayName(asset), 16,
                    ThemeStore.text(NftGalleryActivity.this));
            name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(name);
            TextView collection = AppUi.text(NftGalleryActivity.this, displayCollection(asset), 13,
                    ThemeStore.muted(NftGalleryActivity.this));
            collection.setMaxLines(1);
            collection.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(collection);
            if (owners.size() > 1 && !asset.owner.isEmpty()) {
                TextView owner = AppUi.text(NftGalleryActivity.this,
                        WalletBalances.displayName(WalletBalances.preferences(NftGalleryActivity.this),
                                asset.owner, WalletActivity.shortAddress(asset.owner)), 12,
                        ThemeStore.accent(NftGalleryActivity.this));
                owner.setMaxLines(1);
                owner.setEllipsize(TextUtils.TruncateAt.END);
                card.addView(owner);
            }
            ArrayList<String> badges = new ArrayList<>();
            if (selectedIds.contains(asset.id)) badges.add("✓");
            if (NftPreferencesStore.isFavorite(NftGalleryActivity.this, asset.id)) badges.add("★");
            if (NftSafety.isSuspicious(asset)) {
                badges.add(LanguageStore.text(NftGalleryActivity.this, LanguageStore.NFT_WARNING_SHORT));
            }
            if (SolanaNfts.GENESIS_ID.equals(asset.id)) {
                badges.add(LanguageStore.text(NftGalleryActivity.this, LanguageStore.NFT_GENESIS));
            }
            if (asset.compressed) badges.add(LanguageStore.text(NftGalleryActivity.this,
                    LanguageStore.NFT_COMPRESSED));
            if (!badges.isEmpty()) {
                card.addView(AppUi.text(NftGalleryActivity.this, TextUtils.join(" · ", badges), 13,
                        ThemeStore.accent(NftGalleryActivity.this)));
            }
            return card;
        }
    }
}
