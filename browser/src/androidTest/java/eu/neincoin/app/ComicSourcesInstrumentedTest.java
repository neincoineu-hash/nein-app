package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class ComicSourcesInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(this);
            result.putString("result", "Comic sources, translations, native cards and offline fallback tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        List<ComicCatalog.Group> groups = ComicCatalogLoader.parse(asset(context, "comics/catalog.json"));
        List<ComicCatalog.Episode> episodes = new ArrayList<>();
        int futureWithoutSources = 0;
        for (ComicCatalog.Group group : groups) {
            for (ComicCatalog.Episode episode : group.episodes) {
                if (episode.hasSources()) episodes.add(episode);
                else futureWithoutSources++;
            }
        }
        check(episodes.size() == 8, "Expected eight episodes with sources");
        check(futureWithoutSources == 5, "Second series must not have sources cards");
        int[] expectedDocuments = {3, 2, 2, 6, 6, 10, 19, 0};
        int total = 0;
        for (int index = 0; index < episodes.size(); index++) {
            ComicCatalog.Episode episode = episodes.get(index);
            ComicSourcesCatalog.Result result = ComicSourcesCatalog.load(context, episode);
            JSONObject data = result.data;
            int documents = data.getJSONArray("documents").length();
            total += documents;
            check(documents == expectedDocuments[index], "Wrong document count for " + episode.path);
            check(data.getString("path").equals(episode.path), "Source path mismatch");
            for (String language : new String[]{"sk", "en", "de", "ru"}) {
                check(!ComicSourcesCatalog.localized(data.getJSONObject("episodeTitles"), language).isEmpty(),
                        "Missing episode translation");
                check(ComicSourcesCatalog.localizedArray(data.getJSONObject("notices"), language).length() > 0,
                        "Missing notice translation for " + episode.path);
                if (documents > 0) {
                    JSONObject first = data.getJSONArray("documents").getJSONObject(0);
                    check(!ComicSourcesCatalog.localized(first.getJSONObject("titles"), language).isEmpty(),
                            "Missing document title translation");
                    check(!ComicSourcesCatalog.localized(first.getJSONObject("descriptions"), language).isEmpty(),
                            "Missing document description translation");
                }
            }
            check(!data.has("artwork"), "Sources must not contain artwork, AI or license notes");
        }
        check(total == 48, "Expected all 48 documents");
        ComicCatalog.Episode america = episodes.get(0);
        String previousLanguage = LanguageStore.get(context);
        boolean previousAppLock = BiometricLockStore.isEnabled(context, BiometricLockStore.APP);
        try {
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            BiometricLockStore.lockAll();
            for (String language : new String[]{"sk", "en", "de", "ru"}) {
                LanguageStore.set(context, language);
                Activity activity = instrumentation.startActivitySync(ComicSourcesActivity.intent(context, america)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                String heading = language.equals("sk") ? "Dôkazy a zdroje" : language.equals("de")
                        ? "Belege und Quellen" : language.equals("ru") ? "Доказательства и источники" : "Evidence and sources";
                check(awaitText(activity, heading), "Native sources heading did not use " + language);
                check(awaitText(activity, "6102"), "Native document preview did not load");
                activity.finish();
            }
            LanguageStore.set(context, "sk");
            Activity bonus = instrumentation.startActivitySync(ComicSourcesActivity.intent(context, episodes.get(7))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(awaitText(bonus, "Poznámky k fikcii"), "Bonus sources card is missing");
            check(awaitText(bonus, "Bonusová epizóda"), "Bonus notice is not Slovak");
            bonus.finish();
            Activity comic = instrumentation.startActivitySync(new android.content.Intent(context, ComicActivity.class)
                    .putExtra(ComicActivity.EXTRA_GROUP, 0)
                    .putExtra(ComicActivity.EXTRA_EPISODE, 0)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(awaitText(comic, "Dôkazy a zdroje"), "Comic end card is missing");
            comic.finish();
            Activity future = instrumentation.startActivitySync(new android.content.Intent(context, ComicActivity.class)
                    .putExtra(ComicActivity.EXTRA_GROUP, 1)
                    .putExtra(ComicActivity.EXTRA_EPISODE, 0)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            check(!containsText(future.getWindow().getDecorView(), "Dôkazy a zdroje"),
                    "Second series must not have an evidence card");
            check(!containsText(future.getWindow().getDecorView(), "Poznámky k fikcii a licencie"),
                    "Second series must not have a fiction card");
            future.finish();
        } finally {
            LanguageStore.set(context, previousLanguage);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, previousAppLock);
            BiometricLockStore.lockAll();
        }
        expectInvalid(america, "{}", "Empty source object was accepted");
        expectInvalid(america, "{\"schemaVersion\":1}", "Incomplete source object was accepted");
    }

    private static boolean awaitText(Activity activity, String value) {
        for (int attempt = 0; attempt < 80; attempt++) {
            if (containsText(activity.getWindow().getDecorView(), value)) return true;
            SystemClock.sleep(100);
        }
        android.util.Log.e("ComicSourcesTest", "Missing '" + value + "' in "
                + activity.getClass().getSimpleName() + ": " + visibleText(activity.getWindow().getDecorView()));
        return false;
    }

    private static boolean containsText(View view, String value) {
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(value)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                if (containsText(group.getChildAt(index), value)) return true;
            }
        }
        return false;
    }

    private static String visibleText(View view) {
        StringBuilder result = new StringBuilder();
        appendVisibleText(view, result);
        return result.toString();
    }

    private static void appendVisibleText(View view, StringBuilder result) {
        if (view instanceof TextView) {
            if (result.length() > 0) result.append(" | ");
            result.append(((TextView) view).getText());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                appendVisibleText(group.getChildAt(index), result);
            }
        }
    }

    private static void expectInvalid(ComicCatalog.Episode episode, String json, String message) throws Exception {
        try {
            ComicSourcesCatalog.parse(episode, json);
            throw new AssertionError(message);
        } catch (org.json.JSONException | java.io.IOException expected) {
        }
    }

    private static String asset(Context context, String path) throws Exception {
        try (InputStream input = context.getAssets().open(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
