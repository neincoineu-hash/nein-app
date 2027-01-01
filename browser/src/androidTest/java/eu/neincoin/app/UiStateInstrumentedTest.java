package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public final class UiStateInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(this);
            result.putString("result", "Settings, NFT and marketplace UI state tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Instrumentation instrumentation) throws Exception {
        ArrayList<Activity> activities = new ArrayList<>();
        try {
            verifyStatusPrecedence();
            SettingsActivity settings = verifySettingsRecreation(instrumentation, activities);
            verifyGridOffsets(instrumentation, settings);
            verifyNftStatusTransitions(instrumentation, activities);
            verifyMarketplaceStatus(instrumentation, activities);
        } finally {
            for (int index = activities.size() - 1; index >= 0; index--) {
                Activity activity = activities.get(index);
                if (!activity.isDestroyed()) instrumentation.runOnMainSync(activity::finish);
            }
        }
    }

    private static SettingsActivity verifySettingsRecreation(Instrumentation instrumentation,
            ArrayList<Activity> activities) throws Exception {
        Context context = instrumentation.getTargetContext();
        SettingsActivity activity = (SettingsActivity) instrumentation.startActivitySync(
                new android.content.Intent(context, SettingsActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(activity);
        instrumentation.runOnMainSync(() -> {
            LinearLayout content = settingsContent(activity);
            for (int index = 0; index < content.getChildCount(); index += 2) {
                content.getChildAt(index).performClick();
            }
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            ScrollView scroll = field(activity, "scroll");
            scroll.scrollTo(0, 240);
        });
        instrumentation.waitForIdleSync();
        Set<String> expanded = new HashSet<>(field(activity, "expandedSections"));
        ScrollView before = field(activity, "scroll");
        int scrollY = before.getScrollY();
        check(!expanded.isEmpty() && scrollY > 0, "Settings did not expand and scroll before recreation");

        ActivityMonitor monitor = instrumentation.addMonitor(SettingsActivity.class.getName(), null, false);
        SettingsActivity recreated;
        try {
            instrumentation.runOnMainSync(activity::recreate);
            recreated = (SettingsActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        check(recreated != null && recreated != activity, "Settings activity was not recreated");
        activities.add(recreated);
        instrumentation.waitForIdleSync();
        Set<String> restored = new HashSet<>(field(recreated, "expandedSections"));
        check(expanded.equals(restored), "Settings expanded section IDs did not survive recreation");
        LinearLayout content = settingsContent(recreated);
        for (int index = 1; index < content.getChildCount(); index += 2) {
            check(content.getChildAt(index).getVisibility() == View.VISIBLE,
                    "A restored settings section is collapsed");
        }
        ScrollView after = field(recreated, "scroll");
        check(after.getScrollY() == scrollY, "Settings scrollY did not survive recreation");
        verifyButtonStyles(recreated);
        return recreated;
    }

    private static LinearLayout settingsContent(SettingsActivity activity) {
        ScrollView scroll = field(activity, "scroll");
        return (LinearLayout) scroll.getChildAt(0);
    }

    private static void verifyButtonStyles(SettingsActivity activity) {
        ArrayList<android.widget.Button> buttons = new ArrayList<>();
        collectButtons(settingsContent(activity), buttons);
        boolean newsClearPresent = false;
        boolean backupPresent = false;
        boolean updatesPresent = false;
        boolean securityPresent = false;
        for (android.widget.Button button : buttons) {
            String label = button.getText().toString();
            if (LanguageStore.text(activity, LanguageStore.CACHE_CLEAR_NEWS).contentEquals(label)) {
                newsClearPresent = true;
            }
            if (LanguageStore.text(activity, LanguageStore.SETTINGS_BACKUP).contentEquals(label)) {
                backupPresent = true;
            }
            if (LanguageStore.text(activity, LanguageStore.CHECK_UPDATES).contentEquals(label)) {
                updatesPresent = true;
            }
            if (LanguageStore.text(activity, LanguageStore.OPEN_SECURITY_SETTINGS).contentEquals(label)) {
                securityPresent = true;
            }
            check(button.getBackground() instanceof android.graphics.drawable.RippleDrawable,
                    "Settings button has a different background: " + label);
            check(button.getMinHeight() == AppUi.dp(activity, 48)
                            && button.getMinimumHeight() == AppUi.dp(activity, 48),
                    "Settings button has a different height: " + label);
            check(button.getMaxLines() == 2, "Settings button has different text wrapping: " + label);
            float textSize = button.getTextSize()
                    / activity.getResources().getDisplayMetrics().scaledDensity;
            check(Math.abs(textSize - 13) < 0.01, "Settings button has a different text size: " + label);
        }
        check(newsClearPresent && backupPresent && updatesPresent && securityPresent,
                "Required settings buttons are missing");
    }

    private static void collectButtons(View view, ArrayList<android.widget.Button> buttons) {
        if (view.getClass() == android.widget.Button.class) buttons.add((android.widget.Button) view);
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            collectButtons(group.getChildAt(index), buttons);
        }
    }

    private static void verifyGridOffsets(Instrumentation instrumentation, SettingsActivity host)
            throws Exception {
        GridView nftGrid = grid(host, instrumentation);
        GridAdapter nftAdapter = new GridAdapter(host);
        Bundle nftState = offset("grid", 6, -13);
        NftGalleryActivity[] nftHolder = new NftGalleryActivity[1];
        instrumentation.runOnMainSync(() -> nftHolder[0] = new NftGalleryActivity());
        NftGalleryActivity nft = nftHolder[0];
        setField(nft, "grid", nftGrid);
        setField(nft, "pendingGridState", nftState);
        instrumentation.runOnMainSync(() -> {
            nftGrid.setAdapter(nftAdapter);
            invoke(nft, "restorePendingGridPosition");
        });
        check(field(nft, "pendingGridState") == nftState,
                "NFT consumed its grid offset with an empty adapter");
        android.os.SystemClock.sleep(150);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            nftAdapter.setCount(20);
            invoke(nft, "restorePendingGridPosition");
        });
        instrumentation.waitForIdleSync();
        android.os.SystemClock.sleep(150);
        instrumentation.waitForIdleSync();
        check(field(nft, "pendingGridState") == null, "NFT grid offset remained pending with data");
        checkOffset(nftGrid, 6, -13, "NFT");
        Bundle saved = new Bundle();
        instrumentation.runOnMainSync(() -> NftGalleryActivity.saveGridPosition(saved, nftGrid, "saved"));
        check(saved.getInt("savedPosition") == 6 && saved.getInt("savedTop") == -13,
                "NFT grid offset was not saved exactly");

        GridView popularGrid = grid(host, instrumentation);
        GridAdapter popularAdapter = new GridAdapter(host);
        MarketplaceCatalogActivity[] popularHolder = new MarketplaceCatalogActivity[1];
        instrumentation.runOnMainSync(() -> popularHolder[0] = new MarketplaceCatalogActivity());
        MarketplaceCatalogActivity popular = popularHolder[0];
        setField(popular, "popularGrid", popularGrid);
        setField(popular, "restoredState", offset("popularGrid", 4, -9));
        setField(popular, "popularGridRestorePending", true);
        instrumentation.runOnMainSync(() -> {
            popularGrid.setAdapter(popularAdapter);
            invoke(popular, "restorePopularGridPosition");
        });
        check((boolean) field(popular, "popularGridRestorePending"),
                "Marketplace popular offset was consumed with an empty adapter");
        android.os.SystemClock.sleep(150);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            popularAdapter.setCount(20);
            invoke(popular, "restorePopularGridPosition");
        });
        instrumentation.waitForIdleSync();
        android.os.SystemClock.sleep(150);
        instrumentation.waitForIdleSync();
        check(!((boolean) field(popular, "popularGridRestorePending")),
                "Marketplace popular offset remained pending with data");
        checkOffset(popularGrid, 4, -9, "Marketplace popular");

        GridView collectionGrid = grid(host, instrumentation);
        GridAdapter collectionAdapter = new GridAdapter(host);
        MarketplaceCatalogActivity[] collectionHolder = new MarketplaceCatalogActivity[1];
        instrumentation.runOnMainSync(() -> collectionHolder[0] = new MarketplaceCatalogActivity());
        MarketplaceCatalogActivity collection = collectionHolder[0];
        setField(collection, "collectionGrid", collectionGrid);
        setField(collection, "restoredState", offset("collectionGrid", 8, -17));
        setField(collection, "collectionGridRestorePending", true);
        instrumentation.runOnMainSync(() -> {
            collectionGrid.setAdapter(collectionAdapter);
            invoke(collection, "restoreCollectionGridPosition");
        });
        check((boolean) field(collection, "collectionGridRestorePending"),
                "Marketplace collection offset was consumed with an empty adapter");
        android.os.SystemClock.sleep(150);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            collectionAdapter.setCount(20);
            invoke(collection, "restoreCollectionGridPosition");
        });
        instrumentation.waitForIdleSync();
        android.os.SystemClock.sleep(150);
        instrumentation.waitForIdleSync();
        check(!((boolean) field(collection, "collectionGridRestorePending")),
                "Marketplace collection offset remained pending with data");
        checkOffset(collectionGrid, 8, -17, "Marketplace collection");
    }

    private static GridView grid(SettingsActivity host, Instrumentation instrumentation) {
        GridView[] result = new GridView[1];
        instrumentation.runOnMainSync(() -> {
            GridView grid = new GridView(host);
            grid.setNumColumns(1);
            host.setContentView(grid, new ViewGroup.LayoutParams(-1, 480));
            int width = host.getResources().getDisplayMetrics().widthPixels;
            grid.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY));
            grid.layout(0, 0, width, 480);
            result[0] = grid;
        });
        instrumentation.waitForIdleSync();
        return result[0];
    }

    private static Bundle offset(String prefix, int position, int top) {
        Bundle state = new Bundle();
        state.putInt(prefix + "Position", position);
        state.putInt(prefix + "Top", top);
        return state;
    }

    private static void checkOffset(GridView grid, int position, int top, String label) {
        int actualPosition = grid.getFirstVisiblePosition();
        int actualTop = grid.getChildAt(0) == null ? Integer.MIN_VALUE : grid.getChildAt(0).getTop();
        String firstText = grid.getChildAt(0) instanceof TextView
                ? ((TextView) grid.getChildAt(0)).getText().toString() : "none";
        String actual = label + " grid offset: expected " + position + "/" + top
                + ", actual " + actualPosition + "/" + actualTop + ", count "
                + (grid.getAdapter() == null ? -1 : grid.getAdapter().getCount()) + ", children "
                + grid.getChildCount() + ", firstText " + firstText + ", attached " + grid.isAttachedToWindow()
                + ", laidOut " + grid.isLaidOut() + ", size " + grid.getWidth() + "x" + grid.getHeight();
        check(actualPosition == position, actual);
        check(actualTop == top, actual);
    }

    private static void verifyStatusPrecedence() {
        check(NftGalleryActivity.statusLabel(LanguageStore.NFT_ERROR, true, true, true, true)
                        == LanguageStore.NFT_ERROR, "NFT error does not have highest status precedence");
        check(NftGalleryActivity.statusLabel(0, true, true, true, false)
                        == LanguageStore.LOADING, "NFT empty loading state has the wrong precedence");
        check(NftGalleryActivity.statusLabel(0, true, true, true, true)
                        == LanguageStore.NFT_OFFLINE, "NFT cached background refresh is not identified");
        check(NftGalleryActivity.statusLabel(0, false, false, true, true)
                        == LanguageStore.NFT_FILTER_EMPTY, "NFT filter-empty state is missing");
        check(NftGalleryActivity.statusLabel(0, false, false, false, false)
                        == LanguageStore.NFT_EMPTY, "NFT empty state is missing");
        check(NftGalleryActivity.statusLabel(0, false, false, false, true) == 0,
                "NFT populated gallery has stale status text");
        check(NftGalleryActivity.statusLabel(0, false, false, true, true)
                        == LanguageStore.NFT_FILTER_EMPTY,
                "NFT offline text was shown without an allowed background refresh");
    }

    private static void verifyNftStatusTransitions(Instrumentation instrumentation,
            ArrayList<Activity> activities) throws Exception {
        Context context = instrumentation.getTargetContext();
        byte[] owner = new byte[32];
        owner[31] = 117;
        NftGalleryActivity activity = (NftGalleryActivity) instrumentation.startActivitySync(
                NftGalleryActivity.intent(context, Base58.encode(owner))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(activity);
        setField(activity, "destroyed", true);
        SolanaNfts.NftAsset asset = new SolanaNfts.NftAsset("ui-state-status-asset", "Status NFT",
                "", "", "", "Collection", "V1_NFT", false, new ArrayList<>());
        ArrayList<SolanaNfts.NftAsset> items = new ArrayList<>();
        items.add(asset);
        NftPreferencesStore.setHidden(context, java.util.Collections.singletonList(asset.id), false);
        instrumentation.runOnMainSync(() -> {
            activity.applyPage(new SolanaNfts.Page(items, 1, 1, false), true);
            android.widget.EditText search = field(activity, "searchInput");
            search.setText("no-matching-nft");
        });
        instrumentation.waitForIdleSync();
        TextView status = field(activity, "status");
        check(LanguageStore.text(activity, LanguageStore.NFT_FILTER_EMPTY).contentEquals(status.getText()),
                "NFT filter-empty status was not rendered");
        instrumentation.runOnMainSync(() -> {
            android.widget.EditText search = field(activity, "searchInput");
            search.setText("");
        });
        instrumentation.waitForIdleSync();
        check(status.getText().length() == 0, "NFT filter-empty status remained after clearing the filter");
    }

    private static void verifyMarketplaceStatus(Instrumentation instrumentation,
            ArrayList<Activity> activities) throws Exception {
        Context context = instrumentation.getTargetContext();
        MarketplaceCatalogActivity activity = (MarketplaceCatalogActivity) instrumentation.startActivitySync(
                new android.content.Intent(context, MarketplaceCatalogActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(activity);
        ArrayList<MagicEdenApi.Collection> items = new ArrayList<>();
        items.add(new MagicEdenApi.Collection("ui-state-collection", "UI state", "", "",
                1, 1, 1, false));
        instrumentation.runOnMainSync(() -> {
            activity.applyPopularForTest(items);
            setField(activity, "popularFromCache", true);
            setField(activity, "popularLoading", false);
            invoke(activity, "updatePopularStatus");
        });
        TextView status = field(activity, "popularStatus");
        check(status.getText().length() == 0,
                "Marketplace cache text claims refresh while automatic refresh is disabled");
        instrumentation.runOnMainSync(() -> {
            setField(activity, "popularLoading", true);
            invoke(activity, "updatePopularStatus");
        });
        check(LanguageStore.text(activity, LanguageStore.MARKETPLACE_OFFLINE).contentEquals(status.getText()),
                "Marketplace cached background refresh is not identified");
        instrumentation.runOnMainSync(() -> {
            setField(activity, "popularLoading", false);
            setField(activity, "popularFailed", true);
            invoke(activity, "updatePopularStatus");
        });
        check(LanguageStore.text(activity, LanguageStore.MARKETPLACE_ERROR).contentEquals(status.getText()),
                "Marketplace cache text hides a completed refresh failure");
    }

    private static void invoke(Object target, String name) {
        try {
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(target);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void setField(Object target, String name, Object value) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class GridAdapter extends BaseAdapter {
        private final Context context;
        private int count;

        GridAdapter(Context context) {
            this.context = context;
        }

        void setCount(int value) {
            count = value;
            notifyDataSetChanged();
        }

        @Override public int getCount() {
            return count;
        }

        @Override public Object getItem(int position) {
            return position;
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            TextView view = convertView instanceof TextView ? (TextView) convertView : new TextView(context);
            view.setText(Integer.toString(position));
            view.setLayoutParams(new AbsListView.LayoutParams(-1, 60));
            return view;
        }
    }
}
