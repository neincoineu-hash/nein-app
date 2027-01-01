package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;

public final class NewsNavigationInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(this);
            result.putString("result", "News expansion and static permalink navigation passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        MainActivity activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            String id = "77967d79fa49249d96b4c1f2";
            String body = "First paragraph.\n\n" + "Second paragraph. ".repeat(50);
            NewsData.Post post = new NewsData.Post(id,
                    new String[]{"Title", "Title", "Title", "Title"},
                    new String[]{body, body, body, body},
                    "2027-01-01T00:00:00Z", Collections.emptyList(), "", "");
            setField(activity, "posts", Collections.singletonList(post));
            activity.runOnUiThread(() -> activity.onNewIntent(
                    new Intent().putExtra(MainActivity.EXTRA_NEWS_ID, id)));
            instrumentation.waitForIdleSync();
            LinearLayout column = AppUi.vertical(activity);
            setField(activity, "newsColumn", column);
            invoke(activity, "renderPosts", column);
            instrumentation.waitForIdleSync();
            View expanded = findByTag(column, "news-expand-" + id);
            check(expanded != null && expanded.getVisibility() == View.VISIBLE,
                    "Directly linked article is not expanded");
            check(LanguageStore.text(activity, LanguageStore.CLOSE_ARTICLE)
                            .contentEquals(((TextView) expanded).getText()),
                    "Expanded article does not offer collapse");
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(WebActivity.class.getName(), null, false);
            try {
                setField(activity, "newsId", id);
                invoke(activity, "openPermalink", null);
                WebActivity permalink = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 5000);
                check(permalink != null, "Static permalink did not open");
                String expectedUrl = NewsData.permalinkUrl(id);
                check(expectedUrl.equals(permalink.getIntent().getStringExtra(WebActivity.EXTRA_URL)),
                        "Static permalink URL is incorrect");
                instrumentation.runOnMainSync(permalink::finish);
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private static void setField(MainActivity activity, String name, Object value) throws Exception {
        java.lang.reflect.Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(activity, value);
    }

    private static void invoke(MainActivity activity, String method, Object argument) throws Exception {
        activity.runOnUiThread(() -> {
            try {
                if (argument instanceof LinearLayout) {
                    java.lang.reflect.Method target = MainActivity.class.getDeclaredMethod(method, LinearLayout.class);
                    target.setAccessible(true);
                    target.invoke(activity, argument);
                } else {
                    java.lang.reflect.Method target = MainActivity.class.getDeclaredMethod(method);
                    target.setAccessible(true);
                    target.invoke(activity);
                }
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        });
    }

    private static View findByTag(View view, String tag) {
        if (tag.equals(view.getTag())) return view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                View found = findByTag(group.getChildAt(index), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
