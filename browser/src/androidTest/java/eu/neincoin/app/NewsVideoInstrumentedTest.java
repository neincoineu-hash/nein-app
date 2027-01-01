package eu.neincoin.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

public final class NewsVideoInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            String id = "a1b2c3d4e5f60718293a4b5c";
            JSONObject item = new JSONObject()
                    .put("id", id)
                    .put("type", "video")
                    .put("publishedAt", "2026-12-31T01:44:47Z")
                    .put("translations", new JSONObject().put("en", new JSONObject()
                            .put("title", "N€IN has outpaced its rival")
                            .put("text", "Decentralized N€IN already has working payments.")));
            Method parsePost = NewsData.class.getDeclaredMethod("parsePost", JSONObject.class);
            parsePost.setAccessible(true);
            NewsData.Post post = (NewsData.Post) parsePost.invoke(null, item);
            check(id.equals(post.id), "Wrong native video feed ID");
            check((BuildConfig.NEIN_NEWS_ROOT + "video.html?id=" + id).equals(post.videoUrl),
                    "Wrong native video URL");
            check((BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-en-poster.webp?v=" + NewsData.MEDIA_VERSION).equals(post.thumbnailUrl),
                    "Wrong native video poster");
            check("N€IN has outpaced its rival".equals(post.title("en")), "Wrong English title");
            verifyPersistentFeed(context, item);
            verifyMediaCache(context);
            verifyMediaPlayback(this, context, BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-en.mp4?v=" + NewsData.MEDIA_VERSION);
            verifyPaymentClipboard(context);
            verifyNewsShare(context, post);
            verifySecondNativeVideo(context);
            result.putString("result", "Native video, persistent feed, cache management, playback, clipboard and sharing tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private static void verifySecondNativeVideo(Context context) throws Exception {
        String id = "b1b2c3d4e5f60718293a4b5c";
        JSONObject item = new JSONObject()
                .put("id", id)
                .put("type", "video")
                .put("publishedAt", "2027-01-01T00:00:00Z")
                .put("translations", new JSONObject().put("en", new JSONObject()
                        .put("title", "Second video").put("text", "Different media")))
                .put("media", new JSONObject()
                        .put("video", new JSONObject()
                                .put("en", "media/other-en.mp4?v=7")
                                .put("sk", "media/other-sk.mp4?v=7"))
                        .put("poster", new JSONObject()
                                .put("en", "media/other-en-poster.webp?v=7")
                                .put("sk", "media/other-sk-poster.webp?v=7")));
        Method parsePost = NewsData.class.getDeclaredMethod("parsePost", JSONObject.class);
        parsePost.setAccessible(true);
        NewsData.Post post = (NewsData.Post) parsePost.invoke(null, item);
        check(!"a1b2c3d4e5f60718293a4b5c".equals(post.id), "Second video kept the old ID");
        check((BuildConfig.NEIN_NEWS_ROOT + "media/other-sk.mp4?v=7").equals(post.mediaUrl("sk")),
                "Second video did not use its Slovak media");
        check((BuildConfig.NEIN_NEWS_ROOT + "media/other-en.mp4?v=7").equals(post.mediaUrl("de")),
                "Second video did not use its English fallback");
        check((BuildConfig.NEIN_NEWS_ROOT + "media/other-sk-poster.webp?v=7").equals(post.posterUrl("sk")),
                "Second video did not use its poster");
        Intent permalink = AppLinkActivity.route(context,
                android.net.Uri.parse("https://neincoin.eu/news/p/" + id + "/?lang=sk"),
                java.util.Collections.emptyList());
        check(permalink != null && id.equals(permalink.getStringExtra(MainActivity.EXTRA_NEWS_ID)),
                "Static permalink did not route to the correct post");

        item.getJSONObject("media").getJSONObject("video").put("sk", "../secret.mp4");
        NewsData.Post unsafe = (NewsData.Post) parsePost.invoke(null, item);
        check((BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-sk.mp4?v=" + NewsData.MEDIA_VERSION)
                        .equals(unsafe.mediaUrl("sk")),
                "Unsafe media path did not fall back to the approved video");
    }

    private static void verifyNewsShare(Context context, NewsData.Post post) {
        Intent share = NewsShare.createIntent(context, post, "en");
        String url = "https://neincoin.eu/news/p/" + post.id + "/?lang=en";
        check(Intent.ACTION_SEND.equals(share.getAction()), "News share is not ACTION_SEND");
        check("text/plain".equals(share.getType()), "News share has the wrong MIME type");
        check("N€IN has outpaced its rival".equals(share.getStringExtra(Intent.EXTRA_SUBJECT)),
                "News share changed the localized title");
        check(("N€IN has outpaced its rival\n\n" + url).equals(share.getStringExtra(Intent.EXTRA_TEXT)),
                "News share has the wrong canonical link");
        NewsData.Post invalid = new NewsData.Post("", post.titles, post.texts, post.publishedAt,
                post.sources, post.videoUrl, post.thumbnailUrl);
        boolean rejected = false;
        try {
            NewsShare.createIntent(context, invalid, "en");
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "News share accepted an invalid post ID");
    }

    static void runOffline(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        NewsData.clearMemoryCache();
        check(!NewsData.load(context).isEmpty(), "Offline persistent feed is unavailable");
        String url = BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-en.mp4?v=" + NewsData.MEDIA_VERSION;
        check(NewsMediaCache.videoFile(context, url) != null, "Offline video is not cached");
        verifyMediaPlayback(instrumentation, context, url);
    }

    private static void verifyMediaPlayback(Instrumentation instrumentation, Context context, String url)
            throws Exception {
        MediaActivity activity = null;
        try {
            activity = (MediaActivity) instrumentation.startActivitySync(new Intent(context, MediaActivity.class)
                    .putExtra(MediaActivity.EXTRA_URL, url)
                    .putExtra(MediaActivity.EXTRA_VIDEO, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            MediaActivity current = activity;
            boolean prepared = false;
            for (int attempt = 0; attempt < 150; attempt++) {
                if ((boolean) field(current, "prepared")) {
                    prepared = true;
                    break;
                }
                android.os.SystemClock.sleep(100);
            }
            check(prepared, "Native video was not prepared");
            Thread.sleep(750);
            check(current.getCurrentPosition() > 0, "Native video did not play");
            instrumentation.runOnMainSync(current::pause);
            int pausedAt = current.getCurrentPosition();
            Thread.sleep(750);
            check(current.getCurrentPosition() == pausedAt, "Video advanced while paused");
            instrumentation.runOnMainSync(() -> {
                instrumentation.callActivityOnPause(current);
                instrumentation.callActivityOnResume(current);
            });
            check(!current.isPlaying(), "Paused video restarted after returning to the app");
            check(Math.abs(current.getCurrentPosition() - pausedAt) < 100,
                    "Video position changed after returning to the app");
            instrumentation.runOnMainSync(current::start);
            Thread.sleep(750);
            check(current.getCurrentPosition() > pausedAt, "Video did not resume after explicit play");
        } finally {
            if (activity != null) {
                MediaActivity current = activity;
                instrumentation.runOnMainSync(current::finish);
            }
        }
    }

    private static void verifyPersistentFeed(Context context, JSONObject item) throws Exception {
        File file = new File(new File(context.getFilesDir(), "news-v1"), "feed.json");
        byte[] previous = file.isFile() ? read(file) : null;
        try {
            String json = new JSONObject().put("schemaVersion", 1)
                    .put("posts", new JSONArray().put(item)).toString();
            NewsData.writePersistent(context, json);
            NewsData.clearMemoryCache();
            List<NewsData.Post> restored = NewsData.readPersistent(context);
            check(restored.size() == 1 && "N€IN has outpaced its rival".equals(restored.get(0).title("en")),
                    "Persistent feed did not survive a memory cache reset");
            boolean rejected = false;
            try {
                NewsData.writePersistent(context, "{\"schemaVersion\":2,\"posts\":[]}");
            } catch (Exception expected) {
                rejected = true;
            }
            check(rejected, "Invalid feed replaced validation");
            check(NewsData.readPersistent(context).size() == 1,
                    "Invalid feed replaced the last valid persistent copy");
            NewsData.clearMemoryCache();
            check(!NewsData.load(context).isEmpty(), "Live news feed could not be loaded");
            check(!NewsData.readPersistent(context).isEmpty(), "Live feed was not persisted");
            check(NewsData.persistentSize(context) > 0, "Persistent feed size was not reported");
            NewsData.clearPersistent(context);
            check(NewsData.persistentSize(context) == 0, "Persistent feed size did not reset");
            boolean missing = false;
            try {
                NewsData.readPersistent(context);
            } catch (IOException expected) {
                missing = true;
            }
            check(missing, "Cleared persistent feed is still available");
        } finally {
            if (previous == null) {
                file.delete();
            } else {
                File parent = file.getParentFile();
                if (!parent.isDirectory()) parent.mkdirs();
                try (FileOutputStream output = new FileOutputStream(file)) {
                    output.write(previous);
                    output.getFD().sync();
                }
            }
            NewsData.clearMemoryCache();
        }
    }

    private static void verifyMediaCache(Context context) throws Exception {
        String imageUrl = BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-en-poster.webp?v=" + NewsData.MEDIA_VERSION;
        byte[] image = Http.bytes(imageUrl, NewsMediaCache.MAX_IMAGE_BYTES);
        NewsMediaCache.writeImage(context, imageUrl, image);
        check(Arrays.equals(image, NewsMediaCache.readImage(context, imageUrl)),
                "Persistent news poster differs from the downloaded poster");
        boolean rejected = false;
        try {
            NewsMediaCache.writeImage(context, imageUrl, new byte[]{1, 2, 3});
        } catch (Exception expected) {
            rejected = true;
        }
        check(rejected && Arrays.equals(image, NewsMediaCache.readImage(context, imageUrl)),
                "Invalid poster replaced the valid cached image");

        String videoUrl = BuildConfig.NEIN_NEWS_ROOT + "media/nein-3d-en.mp4?v=" + NewsData.MEDIA_VERSION;
        byte[] video = Http.bytes(videoUrl, NewsMediaCache.MAX_VIDEO_BYTES);
        File stored = NewsMediaCache.writeVideo(context, videoUrl, video);
        check(stored.isFile() && stored.length() == video.length, "News video was not fully cached");
        File restored = NewsMediaCache.videoFile(context, videoUrl);
        check(restored != null && restored.equals(stored), "Cached news video failed media validation");
        check(NewsMediaCache.videoFile(context, "https://example.com/video.mp4") == null,
                "News media cache accepted an unrelated host");
    }

    private void verifyPaymentClipboard(Context context) throws Exception {
        byte[] testKey = new byte[32];
        testKey[31] = 94;
        String address = Base58.encode(testKey);
        android.content.SharedPreferences preferences = WalletBalances.preferences(context);
        String previousAddress = preferences.getString(WalletBalances.PHANTOM_ADDRESS, "");
        boolean previousWalletLock = BiometricLockStore.isEnabled(context, BiometricLockStore.WALLET);
        boolean previousAppLock = BiometricLockStore.isEnabled(context, BiometricLockStore.APP);
        ReceivePaymentActivity activity = null;
        ClipboardManager clipboard = null;
        ClipData previousClip = null;
        ActivityMonitor rotationMonitor = null;
        try {
            check(preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, address).commit(),
                    "Could not prepare the payment test wallet");
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, false);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, false);
            BiometricLockStore.lockAll();
            activity = (ReceivePaymentActivity) startActivitySync(ReceivePaymentActivity.intent(context, address)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            previousClip = clipboard.getPrimaryClip();
            ReceivePaymentActivity current = activity;
            runOnMainSync(() -> {
                ((Spinner) field(current, "assetInput")).setSelection(1);
                ((EditText) field(current, "amountInput")).setText("1.25");
                ((EditText) field(current, "labelInput")).setText("Test invoice");
                ((EditText) field(current, "messageInput")).setText("Rotation message");
                Button copy = findButton(current.getWindow().getDecorView(),
                        LanguageStore.text(current, LanguageStore.COPY_PAYMENT_LINK));
                check(copy != null, "Copy payment link button is missing");
                check(copy.performClick(), "Copy payment link button did not respond");
            });
            String uri = ((TextView) field(activity, "uriView")).getText().toString();
            ClipData clip = clipboard.getPrimaryClip();
            check(clip != null && clip.getItemCount() == 1
                            && uri.contentEquals(clip.getItemAt(0).getText()),
                    "Payment URI was not copied to the system clipboard");
            SolanaPay.Transfer transfer = SolanaPay.parseTransferUri(uri);
            check(address.equals(transfer.address) && transfer.asset == SolanaPay.Asset.NEIN
                            && "1.25".equals(transfer.amount),
                    "Copied payment URI changed the address, asset or amount");
            check(LanguageStore.text(activity, LanguageStore.PAYMENT_LINK_COPIED)
                            .contentEquals(((TextView) field(activity, "status")).getText()),
                    "Copy payment success status is missing");
            check(Base58.isSolanaAddress(transfer.reference), "Receive URI has no valid payment reference");
            check(transfer.reference.equals(field(activity, "paymentReference")),
                    "Receive URI and stored payment reference differ");

            rotationMonitor = addMonitor(ReceivePaymentActivity.class.getName(), null, false);
            ReceivePaymentActivity original = activity;
            runOnMainSync(original::recreate);
            activity = (ReceivePaymentActivity) waitForMonitorWithTimeout(rotationMonitor, 10000);
            check(activity != null && activity != original, "Receive activity was not recreated");
            check(uri.equals(field(activity, "paymentUri")), "Rotation changed the payment URI");
            check(transfer.reference.equals(field(activity, "paymentReference")),
                    "Rotation changed the payment reference");
            check("1.25".contentEquals(((EditText) field(activity, "amountInput")).getText()),
                    "Rotation changed the amount");
            check("Test invoice".contentEquals(((EditText) field(activity, "labelInput")).getText()),
                    "Rotation changed the label");
            check("Rotation message".contentEquals(((EditText) field(activity, "messageInput")).getText()),
                    "Rotation changed the message");
            check(((Spinner) field(activity, "assetInput")).getSelectedItemPosition() == 1,
                    "Rotation changed the asset");
            int selectedAddress = ((Spinner) field(activity, "addressInput")).getSelectedItemPosition();
            check(selectedAddress >= 0 && address.equals(WalletBalances.allAddresses(preferences)
                    .get(selectedAddress)), "Rotation changed the wallet address");
        } finally {
            if (rotationMonitor != null) removeMonitor(rotationMonitor);
            if (activity != null) {
                ReceivePaymentActivity current = activity;
                runOnMainSync(current::finish);
            }
            if (clipboard != null) {
                if (previousClip != null) clipboard.setPrimaryClip(previousClip);
                else clipboard.clearPrimaryClip();
            }
            preferences.edit().putString(WalletBalances.PHANTOM_ADDRESS, previousAddress).commit();
            BiometricLockStore.setEnabled(context, BiometricLockStore.WALLET, previousWalletLock);
            BiometricLockStore.setEnabled(context, BiometricLockStore.APP, previousAppLock);
            BiometricLockStore.lockAll();
        }
    }

    private static Button findButton(View view, String label) {
        if (view instanceof Button && label.contentEquals(((Button) view).getText())) return (Button) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                Button result = findButton(group.getChildAt(index), label);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static Object field(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static byte[] read(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream((int) file.length())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
