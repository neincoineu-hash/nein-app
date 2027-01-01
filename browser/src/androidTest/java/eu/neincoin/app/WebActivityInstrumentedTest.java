package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

public final class WebActivityInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(this);
            result.putString("result", "Secure browser domain and scheme navigation passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        WebActivity activity = (WebActivity) instrumentation.startActivitySync(
                new Intent(context, WebActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(WebActivity.EXTRA_URL, "https://neincoin.eu/robots.txt"));
        try {
            boolean domainVisible = false;
            for (int attempt = 0; attempt < 50; attempt++) {
                if (visibleText(activity).contains("neincoin.eu")) {
                    domainVisible = true;
                    break;
                }
                Thread.sleep(100);
            }
            check(domainVisible, "Browser does not show the current domain");
            check((boolean) invoke(activity, "openInternal", "http://example.com"),
                    "Plain HTTP was not blocked");
            check((boolean) invoke(activity, "openInternal", "mailto:user@example.com"),
                    "External scheme was not handed off with confirmation");
            check(!(boolean) invoke(activity, "openInternal", "https://neincoin.eu/news/"),
                    "Safe HTTPS navigation was incorrectly overridden");
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private static Object invoke(WebActivity activity, String method, String value) throws Exception {
        final Object[] result = new Object[1];
        final Throwable[] failure = new Throwable[1];
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        activity.runOnUiThread(() -> {
            try {
                java.lang.reflect.Method target = WebActivity.class.getDeclaredMethod(method, String.class);
                target.setAccessible(true);
                result[0] = target.invoke(activity, value);
            } catch (Throwable error) {
                failure[0] = error;
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(5, java.util.concurrent.TimeUnit.SECONDS) || failure[0] != null) {
            throw new AssertionError("Browser invocation failed", failure[0]);
        }
        return result[0];
    }

    private static String visibleText(Activity activity) {
        return visibleText(activity.findViewById(android.R.id.content));
    }

    private static String visibleText(View view) {
        StringBuilder result = new StringBuilder();
        if (view instanceof TextView) result.append(((TextView) view).getText()).append('\n');
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                result.append(visibleText(group.getChildAt(index)));
            }
        }
        return result.toString();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
