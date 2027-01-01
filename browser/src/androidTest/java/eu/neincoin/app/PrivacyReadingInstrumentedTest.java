package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class PrivacyReadingInstrumentedTest {
    private PrivacyReadingInstrumentedTest() {}

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        verifyStoresAndLocalization(context);
        verifyWalletPrivacy(instrumentation);
        verifyMainPrivacyAndDelayedRates(instrumentation);
        verifyComicContinueAndRestore(instrumentation);
    }

    private static void verifyStoresAndLocalization(Context context) {
        SharedPreferences privacy = context.getSharedPreferences(
                BalancePrivacyStore.PREFERENCES, Context.MODE_PRIVATE);
        SharedPreferences reading = context.getSharedPreferences(
                ComicReadingStore.PREFERENCES, Context.MODE_PRIVATE);
        SharedPreferences language = context.getSharedPreferences("nein-language", Context.MODE_PRIVATE);
        Map<String, ?> privacyBackup = backup(privacy);
        Map<String, ?> readingBackup = backup(reading);
        Map<String, ?> languageBackup = backup(language);
        try {
            check(privacy.edit().clear().commit() && reading.edit().clear().commit(),
                    "Could not clear feature stores");
            check(!BalancePrivacyStore.isHidden(context), "Balances are hidden by default");
            check(BalancePrivacyStore.toggle(context), "First privacy toggle did not hide balances");
            check(privacy.getBoolean(BalancePrivacyStore.KEY_BALANCES_HIDDEN, false),
                    "Privacy toggle was not persisted");
            check(!BalancePrivacyStore.toggle(context), "Second privacy toggle did not show balances");

            ComicReadingStore.save(context, new ComicReadingStore.Position(
                    "episode-02/", 7, -93, 1440));
            ComicReadingStore.Position restored = ComicReadingStore.load(context);
            check(restored != null && "episode-02/".equals(restored.path) && restored.panel == 7
                            && restored.offset == -93 && restored.panelHeight == 1440,
                    "Reading store lost the signed exact position");
            ComicReadingStore.save(context, new ComicReadingStore.Position("missing/episode/", 2, 11, 300));
            check(ComicLinkResolver.resolve(ComicReadingStore.load(context).path,
                            ComicCatalog.GROUPS) == null,
                    "Missing comic unexpectedly resolved");
            check("missing/episode/".equals(reading.getString(ComicReadingStore.KEY_PATH, "")),
                    "Resolving a missing comic removed its stored record");

            for (String code : LanguageStore.languages()) {
                LanguageStore.set(context, code);
                check(!LanguageStore.text(context, LanguageStore.HIDE_BALANCES).isEmpty()
                                && !LanguageStore.text(context, LanguageStore.SHOW_BALANCES).isEmpty()
                                && !LanguageStore.text(context, LanguageStore.CONTINUE_READING).isEmpty(),
                        "Missing privacy or reading localization for " + code);
            }
        } finally {
            restore(privacy, privacyBackup);
            restore(reading, readingBackup);
            restore(language, languageBackup);
        }
    }

    private static void verifyWalletPrivacy(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        SharedPreferences wallet = WalletBalances.preferences(context);
        SharedPreferences privacy = context.getSharedPreferences(
                BalancePrivacyStore.PREFERENCES, Context.MODE_PRIVATE);
        SharedPreferences locks = context.getSharedPreferences("nein-biometric-lock", Context.MODE_PRIVATE);
        Map<String, ?> walletBackup = backup(wallet);
        Map<String, ?> privacyBackup = backup(privacy);
        Map<String, ?> lockBackup = backup(locks);
        boolean[] unlocked = lockState();
        WalletActivity activity = null;
        try {
            prepareWallets(context, wallet);
            privacy.edit().clear().commit();
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            activity = (WalletActivity) instrumentation.startActivitySync(
                    new Intent(context, WalletActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            WalletActivity original = activity;
            ImageButton toggle = field(original, "balancePrivacyButton");
            check(toggle.getLayoutParams().width == AppUi.dp(original, 48)
                            && toggle.getLayoutParams().height == AppUi.dp(original, 48),
                    "Wallet privacy control is not 48dp");

            CountDownLatch rateStarted = new CountDownLatch(1);
            CountDownLatch releaseRate = new CountDownLatch(1);
            InvoiceRateService.Provider delayed = (asset, currency) -> {
                rateStarted.countDown();
                try {
                    releaseRate.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                }
                return new InvoiceRateService.Quote(asset, currency, BigDecimal.ONE,
                        BigDecimal.ZERO, "Delayed test quote");
            };
            instrumentation.runOnMainSync(() -> {
                setField(original, "rateProvider", delayed);
                setField(original, "ratesLoading", false);
                setField(original, "rateGeneration", ((int) field(original, "rateGeneration")) + 1);
                invoke(original, "loadRates");
            });
            check(rateStarted.await(5, TimeUnit.SECONDS), "Delayed wallet rate did not start");
            setField(original, "destroyed", true);
            instrumentation.runOnMainSync(toggle::performClick);
            releaseRate.countDown();
            instrumentation.waitForIdleSync();
            check(BalancePrivacyStore.isHidden(original), "Wallet eye did not persist hidden state");
            check(LanguageStore.text(original, LanguageStore.SHOW_BALANCES)
                            .contentEquals(toggle.getContentDescription()),
                    "Wallet eye does not describe the show action");
            assertWalletMasked(original, "••••");

            instrumentation.runOnMainSync(toggle::performClick);
            check(!BalancePrivacyStore.isHidden(original), "Wallet eye did not reveal balances");
            TextView phantomNein = field(original, "neinView");
            check(!"••••".contentEquals(phantomNein.getText()) && phantomNein.getText().length() > 0,
                    "Wallet reveal did not restore the cached balance");
            instrumentation.runOnMainSync(toggle::performClick);

            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    WalletActivity.class.getName(), null, false);
            WalletActivity recreated;
            try {
                WalletActivity before = activity;
                instrumentation.runOnMainSync(before::recreate);
                recreated = (WalletActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
            } finally {
                instrumentation.removeMonitor(monitor);
            }
            check(recreated != null && recreated != original, "Wallet was not recreated");
            activity = recreated;
            setField(recreated, "destroyed", true);
            assertWalletMasked(recreated, "••••");

            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, true);
            BiometricLockStore.lockAll();
            WalletActivity locked = recreated;
            instrumentation.runOnMainSync(() -> invoke(locked, "renderBalancePrivacy"));
            assertWalletMasked(locked, "•••");
        } finally {
            if (activity != null) {
                WalletActivity current = activity;
                instrumentation.runOnMainSync(current::finish);
            }
            restore(wallet, walletBackup);
            restore(privacy, privacyBackup);
            restore(locks, lockBackup);
            restoreLockState(unlocked);
        }
    }

    private static void assertWalletMasked(WalletActivity activity, String mask) throws Exception {
        TextView sol = field(activity, "solView");
        TextView nein = field(activity, "neinView");
        TextView phantomHeader = field(activity, "phantomHeaderNein");
        TextView pumpSol = field(activity, "pumpSolView");
        TextView pumpNein = field(activity, "pumpNeinView");
        TextView pumpHeader = field(activity, "pumpHeaderNein");
        android.content.SharedPreferences preferences = WalletBalances.preferences(activity);
        String phantomAddress = preferences.getString(WalletBalances.PHANTOM_ADDRESS, "");
        String expectedSol = WalletBalances.sol(preferences, phantomAddress).isEmpty() ? "—" : mask;
        check(expectedSol.contentEquals(sol.getText()),
                "SOL balance did not preserve its known/unknown state while masked");
        check(mask.contentEquals(nein.getText()) && mask.contentEquals(phantomHeader.getText())
                        && mask.contentEquals(pumpSol.getText()) && mask.contentEquals(pumpNein.getText())
                        && mask.contentEquals(pumpHeader.getText()),
                "Phantom or Pump balance was not masked with " + mask);
        ArrayList<Object> extras = field(activity, "extraCards");
        check(extras.size() == 1, "Extra wallet card is missing");
        Object extra = extras.get(0);
        check(mask.contentEquals(((TextView) field(extra, "sol")).getText())
                        && mask.contentEquals(((TextView) field(extra, "nein")).getText())
                        && mask.contentEquals(((TextView) field(extra, "headerNein")).getText()),
                "Extra wallet or collapsed header was not masked");
        HashMap<String, TextView> solFiats = field(activity, "cardSolFiats");
        HashMap<String, TextView> neinFiats = field(activity, "cardNeinFiats");
        for (Map.Entry<String, TextView> entry : neinFiats.entrySet()) {
            check(mask.contentEquals(entry.getValue().getText()), "A N€IN fiat value was not masked");
            TextView solFiat = solFiats.get(entry.getKey());
            if ("phantom".equals(entry.getKey())) {
                check(expectedSol.contentEquals(solFiat.getText()),
                        "SOL fiat did not preserve its known/unknown state while masked");
            } else {
                check(mask.contentEquals(solFiat.getText()), "A SOL fiat value was not masked");
            }
        }
        HashMap<String, android.widget.Button> retries = field(activity, "cardRateRetries");
        for (android.widget.Button retry : retries.values()) {
            check(retry.getVisibility() != View.VISIBLE, "A rate retry is visible while balances are masked");
        }
    }

    private static void verifyMainPrivacyAndDelayedRates(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        SharedPreferences wallet = WalletBalances.preferences(context);
        SharedPreferences privacy = context.getSharedPreferences(
                BalancePrivacyStore.PREFERENCES, Context.MODE_PRIVATE);
        SharedPreferences locks = context.getSharedPreferences("nein-biometric-lock", Context.MODE_PRIVATE);
        Map<String, ?> walletBackup = backup(wallet);
        Map<String, ?> privacyBackup = backup(privacy);
        Map<String, ?> lockBackup = backup(locks);
        boolean[] unlocked = lockState();
        MainActivity activity = null;
        try {
            prepareWallets(context, wallet);
            privacy.edit().clear().commit();
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            activity = (MainActivity) instrumentation.startActivitySync(
                    new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            MainActivity current = activity;
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            InvoiceRateService.Provider provider = (asset, currency) -> {
                started.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                }
                throw new java.io.IOException("Delayed test failure");
            };
            ImageButton toggle = field(current, "walletPrivacyButton");
            instrumentation.runOnMainSync(() -> {
                setField(current, "rateProvider", provider);
                current.renderWalletTotal();
            });
            check(started.await(5, TimeUnit.SECONDS), "Main fiat request did not start");
            instrumentation.runOnMainSync(toggle::performClick);
            release.countDown();
            instrumentation.waitForIdleSync();
            SystemClock.sleep(100);
            instrumentation.waitForIdleSync();
            TextView total = field(current, "walletTotal");
            TextView fiat = field(current, "walletFiatTotal");
            android.widget.Button retry = field(current, "walletRateRetry");
            check("••••".contentEquals(total.getText()), "Main wallet total is not masked");
            check(fiat.getVisibility() != View.VISIBLE && retry.getVisibility() != View.VISIBLE,
                    "Late fiat callback exposed main wallet text or retry");

            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, true);
            BiometricLockStore.lockAll();
            instrumentation.runOnMainSync(current::renderWalletTotal);
            check("•••".contentEquals(total.getText()), "Privacy display overrode the biometric lock");
        } finally {
            if (activity != null) {
                MainActivity current = activity;
                instrumentation.runOnMainSync(current::finish);
            }
            restore(wallet, walletBackup);
            restore(privacy, privacyBackup);
            restore(locks, lockBackup);
            restoreLockState(unlocked);
        }
    }

    private static void verifyComicContinueAndRestore(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        SharedPreferences reading = context.getSharedPreferences(
                ComicReadingStore.PREFERENCES, Context.MODE_PRIVATE);
        SharedPreferences catalog = context.getSharedPreferences("comic-catalog", Context.MODE_PRIVATE);
        Map<String, ?> readingBackup = backup(reading);
        Map<String, ?> catalogBackup = backup(catalog);
        List<ComicCatalog.Group> originalGroups = ComicCatalog.currentGroups();
        MainActivity main = null;
        ComicActivity comic = null;
        try {
            String path = "privacy-reading/episode/";
            ComicCatalog.Episode episode = new ComicCatalog.Episode(
                    new String[]{"Test", "Test", "Test", "Test"}, path, "v1", 12);
            List<ComicCatalog.Group> groups = Collections.singletonList(new ComicCatalog.Group(
                    new String[]{"Test group", "Test group", "Test group", "Test group"},
                    Collections.singletonList(episode)));
            ComicCatalog.useGroups(groups);
            String catalogJson = "{\"schemaVersion\":1,\"groups\":[{\"titles\":[\"Test group\",\"Test group\",\"Test group\",\"Test group\"],"
                    + "\"episodes\":[{\"titles\":[\"Test\",\"Test\",\"Test\",\"Test\"],\"path\":\"" + path
                    + "\",\"version\":\"v1\",\"panelCount\":12,\"extension\":\"webp\",\"publishedBase\":null}]}]}";
            catalog.edit().putString("json", catalogJson).commit();
            ComicReadingStore.save(context, new ComicReadingStore.Position(path, 6, -73, 240));
            main = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_COMICS));
            setField(main, "destroyed", true);
            java.util.concurrent.ExecutorService mainExecutor = field(main, "executor");
            mainExecutor.shutdownNow();
            mainExecutor.awaitTermination(5, TimeUnit.SECONDS);
            setField(main, "executor", new NoOpExecutorService());
            catalog.edit().putString("json", catalogJson).commit();
            ComicCatalog.useGroups(groups);
            LinearLayout continueColumn = continueColumn(instrumentation, main, groups);
            View continueEntry = findTag(continueColumn, "continue-reading");
            ComicReadingStore.Position stored = ComicReadingStore.load(context);
            List<ComicCatalog.Group> currentGroups = ComicCatalogLoader.cached(context);
            ComicLinkResolver.Target resolved = ComicLinkResolver.resolve("/comics/" + path, currentGroups);
            check(continueEntry != null, "Resolved reading record has no Continue entry: section="
                    + field(main, "section") + ", stored=" + (stored == null ? "null" : stored.path)
                    + ", resolved=" + (resolved == null ? "null" : resolved.group + "/" + resolved.episode)
                    + ", groups=" + currentGroups.size());

            Instrumentation.ActivityMonitor continueMonitor = instrumentation.addMonitor(
                    ComicActivity.class.getName(), null, false);
            try {
                instrumentation.runOnMainSync(continueEntry::performClick);
                comic = (ComicActivity) instrumentation.waitForMonitorWithTimeout(continueMonitor, 10000);
            } finally {
                instrumentation.removeMonitor(continueMonitor);
            }
            check(comic != null && comic.getIntent().getBooleanExtra(
                            ComicActivity.EXTRA_RESTORE_POSITION, false)
                            && ("/comics/" + path).equals(comic.getIntent().getStringExtra(ComicActivity.EXTRA_PATH)),
                    "Continue did not open the stable path with explicit restoration");
            List<ComicCatalog.Group> comicGroups = ComicCatalogLoader.cached(context);
            ComicLinkResolver.Target comicTarget = ComicLinkResolver.resolve(
                    comic.getIntent().getStringExtra(ComicActivity.EXTRA_PATH), comicGroups);
            ArrayList<Object> initializedPanels = field(comic, "panelViews");
            check(!initializedPanels.isEmpty(), "Comic did not initialize panels: target="
                    + (comicTarget == null ? "null" : comicTarget.group + "/" + comicTarget.episode)
                    + ", groups=" + comicGroups.size() + ", finishing=" + comic.isFinishing());
            MainActivity currentMain = main;
            instrumentation.runOnMainSync(() -> ComicReadingStore.save(currentMain,
                    new ComicReadingStore.Position("missing/episode/", 2, 0, 200)));
            LinearLayout missingColumn = continueColumn(instrumentation, main, groups);
            check(findTag(missingColumn, "continue-reading") == null,
                    "Missing comic still shows Continue");
            check("missing/episode/".equals(ComicReadingStore.load(context).path),
                    "Missing comic record was cleared instead of hidden");
            ComicReadingStore.save(context, new ComicReadingStore.Position(path, 6, -73, 240));

            ComicActivity current = comic;
            ComicReadingStore.Position pending = field(current, "pendingPosition");
            if (pending != null) {
                instrumentation.runOnMainSync(() -> {
                    invoke(current, "saveReadingPosition");
                    Bundle state = new Bundle();
                    invoke(current, "onSaveInstanceState", Bundle.class, state);
                    check(state.getInt("reading-offset") == -73,
                            "Pending restore was overwritten by temporary top scroll");
                });
                ComicReadingStore.Position stillStored = ComicReadingStore.load(context);
                check(stillStored.panel == 6 && stillStored.offset == -73,
                        "Temporary scrollY=0 replaced the pending reading target");
            }
            settleAnchor(instrumentation, current);
            awaitRestored(instrumentation, current);
            assertRestoredOffset(current, new ComicReadingStore.Position(path, 6, -73, 240));

            ScrollView scroll = field(current, "scroll");
            instrumentation.runOnMainSync(() -> scroll.scrollTo(0, scroll.getScrollY() + 30));
            instrumentation.waitForIdleSync();
            Bundle rotationState = new Bundle();
            ComicActivity beforeRotationActivity = current;
            instrumentation.runOnMainSync(() -> invoke(beforeRotationActivity,
                    "onSaveInstanceState", Bundle.class, rotationState));
            ComicReadingStore.Position beforeRotation = ComicReadingStore.load(context);
            check(rotationState.getInt("reading-offset") == beforeRotation.offset,
                    "Rotation state offset mismatch: bundle=" + rotationState.getInt("reading-offset")
                            + ", store=" + beforeRotation.offset);
            Instrumentation.ActivityMonitor rotationMonitor = instrumentation.addMonitor(
                    ComicActivity.class.getName(), null, false);
            ComicActivity recreated;
            try {
                instrumentation.runOnMainSync(current::recreate);
                recreated = (ComicActivity) instrumentation.waitForMonitorWithTimeout(rotationMonitor, 10000);
            } finally {
                instrumentation.removeMonitor(rotationMonitor);
            }
            check(recreated != null && recreated != current, "Comic was not recreated");
            comic = recreated;
            settleAnchor(instrumentation, recreated);
            awaitRestored(instrumentation, recreated);
            assertRestoredOffset(recreated, beforeRotation);

            instrumentation.runOnMainSync(recreated::finish);
            comic = (ComicActivity) instrumentation.startActivitySync(new Intent(context, ComicActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(ComicActivity.EXTRA_PATH, "/comics/" + path));
            check(field(comic, "pendingPosition") == null, "Ordinary comic open requested restoration");
            ScrollView freshScroll = field(comic, "scroll");
            check(freshScroll.getScrollY() == 0, "Ordinary comic open did not start at the top");
        } finally {
            if (comic != null && !comic.isDestroyed()) {
                ComicActivity current = comic;
                instrumentation.runOnMainSync(current::finish);
            }
            if (main != null && !main.isDestroyed()) {
                MainActivity current = main;
                instrumentation.runOnMainSync(current::finish);
            }
            ComicCatalog.useGroups(originalGroups);
            restore(reading, readingBackup);
            restore(catalog, catalogBackup);
        }
    }

    private static void settleAnchor(Instrumentation instrumentation, ComicActivity activity) throws Exception {
        ComicReadingStore.Position position = field(activity, "pendingPosition");
        if (position == null) return;
        ArrayList<Object> panels = field(activity, "panelViews");
        Object anchor = panels.get(position.panel - 1);
        ImageView image = field(anchor, "view");
        instrumentation.runOnMainSync(() -> {
            image.setImageDrawable(new ColorDrawable(0xff555555));
            image.requestLayout();
        });
        instrumentation.waitForIdleSync();
    }

    private static void awaitRestored(Instrumentation instrumentation, ComicActivity activity) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            instrumentation.waitForIdleSync();
            if (field(activity, "pendingPosition") == null) return;
            SystemClock.sleep(50);
        }
        throw new AssertionError("Comic restoration did not settle");
    }

    private static void assertRestoredOffset(ComicActivity activity,
            ComicReadingStore.Position position) throws Exception {
        ArrayList<Object> panels = field(activity, "panelViews");
        Object anchor = panels.get(position.panel - 1);
        ImageView image = field(anchor, "view");
        ScrollView scroll = field(activity, "scroll");
        int expected = image.getTop() + Math.round(position.offset
                * (image.getHeight() / (float) position.panelHeight));
        check(scroll.getScrollY() == expected, "Comic restored " + scroll.getScrollY()
                + " instead of exact panel offset " + expected);
    }

    private static void prepareWallets(Context context, SharedPreferences preferences) {
        String phantom = address(101);
        String pump = address(102);
        String extra = address(103);
        check(preferences.edit().clear()
                .putString(WalletBalances.PHANTOM_ADDRESS, phantom)
                .putString(WalletBalances.PUMP_ADDRESS, pump).commit(), "Could not prepare wallets");
        WalletBalances.saveExtraAddresses(preferences, new ArrayList<>(Collections.singletonList(extra)));
        WalletBalances.save(preferences, phantom, new SolanaRpc.Balances(BigDecimal.ZERO, new BigDecimal("12")));
        preferences.edit().remove("balance-sol-" + phantom).commit();
        WalletBalances.save(preferences, pump, new SolanaRpc.Balances(
                new BigDecimal("2"), new BigDecimal("3")));
        WalletBalances.save(preferences, extra, new SolanaRpc.Balances(
                new BigDecimal("4"), new BigDecimal("5")));
    }

    private static String address(int marker) {
        byte[] value = new byte[32];
        value[31] = (byte) marker;
        return Base58.encode(value);
    }

    private static LinearLayout continueColumn(Instrumentation instrumentation, MainActivity activity,
            List<ComicCatalog.Group> groups) {
        LinearLayout column = new LinearLayout(activity);
        instrumentation.runOnMainSync(() -> {
            try {
                java.lang.reflect.Method method = MainActivity.class.getDeclaredMethod(
                        "renderContinueReading", LinearLayout.class, List.class);
                method.setAccessible(true);
                method.invoke(activity, column, groups);
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        });
        return column;
    }

    private static View findTag(View root, String tag) {
        if (tag.equals(root.getTag())) return root;
        if (!(root instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) root;
        for (int index = 0; index < group.getChildCount(); index++) {
            View match = findTag(group.getChildAt(index), tag);
            if (match != null) return match;
        }
        return null;
    }

    private static boolean[] lockState() {
        return new boolean[]{BiometricLockStore.isUnlocked(BiometricLockStore.APP),
                BiometricLockStore.isUnlocked(BiometricLockStore.BILLING),
                BiometricLockStore.isUnlocked(BiometricLockStore.PDF),
                BiometricLockStore.isUnlocked(BiometricLockStore.WALLET)};
    }

    private static void restoreLockState(boolean[] state) {
        BiometricLockStore.lockAll();
        int[] scopes = {BiometricLockStore.APP, BiometricLockStore.BILLING,
                BiometricLockStore.PDF, BiometricLockStore.WALLET};
        for (int index = 0; index < scopes.length; index++) {
            if (state[index]) BiometricLockStore.unlock(scopes[index]);
        }
    }

    private static Map<String, ?> backup(SharedPreferences preferences) {
        return new HashMap<>(preferences.getAll());
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(entry.getKey(), (String) value);
            else if (value instanceof Integer) editor.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) editor.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) editor.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked") Set<String> strings = (Set<String>) value;
                editor.putStringSet(entry.getKey(), strings);
            }
        }
        editor.commit();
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

    private static void setField(Object target, String name, Object value) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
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

    private static void invoke(Object target, String name, Class<?> argumentType, Object argument) {
        try {
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(name, argumentType);
            method.setAccessible(true);
            method.invoke(target, argument);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static final class NoOpExecutorService extends java.util.concurrent.AbstractExecutorService {
        @Override public void shutdown() {}

        @Override public List<Runnable> shutdownNow() {
            return Collections.emptyList();
        }

        @Override public boolean isShutdown() {
            return false;
        }

        @Override public boolean isTerminated() {
            return false;
        }

        @Override public boolean awaitTermination(long timeout, TimeUnit unit) {
            return true;
        }

        @Override public void execute(Runnable command) {}
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
