package eu.neincoin.app;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ComicOfflineInstrumentedTest {
    private ComicOfflineInstrumentedTest() {}

    public static void runAll(Context context) throws Exception {
        FixtureContext fixture = new FixtureContext(context);
        String suffix = UUID.randomUUID().toString();
        byte[] image = png();
        try {
            verifyCacheRoundtripAndCorruption(fixture, suffix, image);
            verifyKeysAndCompletion(fixture, suffix, image);
            verifySequentialDownload(fixture, suffix, image);
            verifyFailureAndResume(fixture, suffix, image);
            verifyLateCallbackIgnored(fixture, suffix, image);
        } finally {
            fixture.close();
        }
    }

    private static void verifyCacheRoundtripAndCorruption(Context context, String suffix,
            byte[] image) throws Exception {
        ComicImageCache.clearAll(context);
        String url = "https://offline-comic.test/" + suffix + "/cache.png?lang=en&v=1";
        String otherUrl = url + "&other=1";
        ComicImageCache.write(context, url, image);
        check(ComicImageCache.contains(context, url), "Cached comic image is missing");
        check(!ComicImageCache.contains(context, otherUrl), "Comic cache keys are not URL isolated");
        check(Arrays.equals(image, ComicImageCache.read(context, url)),
                "Comic cache roundtrip changed image bytes");
        check(ComicImageCache.size(context) == image.length, "Comic cache size is incorrect");
        check(noTemporaryFiles(context), "Atomic comic cache write left a temporary file");

        expectInvalidWrite(context, url, new byte[0]);
        expectInvalidWrite(context, url, new byte[]{1, 2, 3, 4, 5});
        expectInvalidWrite(context, url, new byte[ComicImageCache.MAX_IMAGE_BYTES + 1]);
        check(Arrays.equals(image, ComicImageCache.read(context, url)),
                "Rejected image data replaced a valid cached panel");

        File cached = onlyCachedFile(context);
        try (FileOutputStream output = new FileOutputStream(cached)) {
            output.write(new byte[]{9, 8, 7, 6});
            output.getFD().sync();
        }
        check(ComicImageCache.read(context, url) == null, "Corrupt comic image was returned");
        check(!ComicImageCache.contains(context, url), "Corrupt comic image is still considered valid");
        check(!cached.exists(), "Corrupt comic image was not removed safely");
        ComicImageCache.clearAll(context);
        check(ComicImageCache.size(context) == 0, "Comic cache clear left image data behind");
    }

    private static void verifyKeysAndCompletion(Context context, String suffix,
            byte[] image) throws Exception {
        String root = "https://offline-comic.test/" + suffix + "/store/";
        List<String> englishV1 = Arrays.asList(
                root + "1.png?lang=en&v=1", root + "2.png?lang=en&v=1");
        List<String> slovakV1 = Arrays.asList(
                root + "1.png?lang=sk&v=1", root + "2.png?lang=sk&v=1");
        List<String> englishV2 = Arrays.asList(
                root + "1.png?lang=en&v=2", root + "2.png?lang=en&v=2");
        check(ComicOfflineStore.key(englishV1).equals(ComicOfflineStore.key(
                        new ArrayList<>(englishV1))), "Comic key is not stable");
        check(!ComicOfflineStore.key(englishV1).equals(ComicOfflineStore.key(slovakV1)),
                "Comic key did not change with language");
        check(!ComicOfflineStore.key(englishV1).equals(ComicOfflineStore.key(englishV2)),
                "Comic key did not change with version");
        check(!ComicOfflineStore.key(englishV1).equals(ComicOfflineStore.key(
                        Arrays.asList(englishV1.get(1), englishV1.get(0)))),
                "Comic key ignored URL order");
        check(!ComicOfflineStore.key(englishV1).equals(ComicOfflineStore.key(
                        Collections.singletonList(englishV1.get(0)))),
                "Comic key ignored the URL list contents");
        boolean rejected = false;
        try {
            ComicOfflineStore.key(Collections.emptyList());
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "Empty comic URL list was not rejected");

        ComicImageCache.clearAll(context);
        ComicOfflineStore.clearAll(context);
        ComicOfflineStore.markComplete(context, englishV1, true);
        check(!ComicOfflineStore.isComplete(context, englishV1),
                "Completion marker accepted missing panels");
        ComicImageCache.write(context, englishV1.get(0), image);
        check(!ComicOfflineStore.isComplete(context, englishV1),
                "Completion marker accepted a partial comic");
        ComicImageCache.write(context, englishV1.get(1), image);
        check(ComicOfflineStore.isComplete(context, englishV1),
                "Complete comic was not recognized");
        ComicImageCache.clearAll(context);
        check(!ComicOfflineStore.isComplete(context, englishV1),
                "Cache clear did not invalidate comic completion");

        for (String url : englishV1) ComicImageCache.write(context, url, image);
        check(ComicOfflineStore.isComplete(context, englishV1),
                "Valid cached panels did not restore completion");
        ComicOfflineStore.clearAll(context);
        check(!ComicOfflineStore.isComplete(context, englishV1),
                "Store clear did not remove completion markers");
        check(ComicImageCache.contains(context, englishV1.get(0))
                        && ComicImageCache.contains(context, englishV1.get(1)),
                "Store clear unexpectedly removed cached panels");
        ComicImageCache.clearAll(context);
    }

    private static void verifySequentialDownload(Context context, String suffix,
            byte[] image) throws Exception {
        List<String> urls = urls(context, suffix, "sequential", 3);
        ComicOfflineDownloader downloader = new ComicOfflineDownloader(context);
        try {
            FakeFetcher fetcher = new FakeFetcher(image);
            RecordingListener listener = new RecordingListener();
            downloader.setFetcherForTesting(fetcher);
            downloader.download(urls, listener);
            listener.awaitTerminal();
            check(fetcher.calls().equals(urls), "Comic panels were not fetched sequentially in order");
            List<State> states = listener.states();
            check(states.size() == 4, "Comic download did not report every panel and completion");
            for (int index = 0; index < urls.size(); index++) {
                State state = states.get(index);
                check(state.completed == index + 1 && state.total == urls.size()
                                && state.running && state.error == null,
                        "Comic panel progress was incorrect at index " + index);
            }
            State terminal = states.get(states.size() - 1);
            check(terminal.completed == urls.size() && terminal.total == urls.size()
                            && !terminal.running && terminal.error == null,
                    "Comic download success callback was incorrect");
            check(!downloader.isRunning(), "Comic downloader remained running after success");
            check(ComicOfflineStore.isComplete(context, urls),
                    "Successful comic download was not marked complete");
        } finally {
            downloader.shutdown();
        }
    }

    private static void verifyFailureAndResume(Context context, String suffix,
            byte[] image) throws Exception {
        List<String> urls = urls(context, suffix, "resume", 3);
        ComicOfflineDownloader downloader = new ComicOfflineDownloader(context);
        try {
            FakeFetcher fetcher = new FakeFetcher(image);
            fetcher.failures.add(urls.get(1));
            RecordingListener failedListener = new RecordingListener();
            downloader.setFetcherForTesting(fetcher);
            downloader.download(urls, failedListener);
            failedListener.awaitTerminal();
            State failure = failedListener.states().get(failedListener.states().size() - 1);
            check(!failure.running && failure.error != null && failure.completed == 1,
                    "Comic download failure did not preserve accurate progress");
            check(fetcher.calls().equals(Arrays.asList(urls.get(0), urls.get(1))),
                    "Comic download continued after a failed panel");
            check(ComicImageCache.contains(context, urls.get(0)),
                    "Comic failure removed an already cached panel");
            check(!ComicOfflineStore.isComplete(context, urls),
                    "Failed comic download was marked complete");

            fetcher.failures.clear();
            RecordingListener resumedListener = new RecordingListener();
            downloader.download(urls, resumedListener);
            resumedListener.awaitTerminal();
            State resumed = resumedListener.states().get(resumedListener.states().size() - 1);
            check(!resumed.running && resumed.error == null && resumed.completed == urls.size(),
                    "Resumed comic download did not succeed");
            check(fetcher.calls().equals(Arrays.asList(
                            urls.get(0), urls.get(1), urls.get(1), urls.get(2))),
                    "Resume redownloaded a cached panel or fetched out of order");
            check(Collections.frequency(fetcher.calls(), urls.get(0)) == 1,
                    "Resume redownloaded the first cached panel");
            check(ComicOfflineStore.isComplete(context, urls),
                    "Resumed comic download was not marked complete");
        } finally {
            downloader.shutdown();
        }
    }

    private static void verifyLateCallbackIgnored(Context context, String suffix,
            byte[] image) throws Exception {
        List<String> urls = urls(context, suffix, "shutdown", 1);
        ComicOfflineDownloader downloader = new ComicOfflineDownloader(context);
        BlockingFetcher fetcher = new BlockingFetcher(image);
        AtomicInteger callbacks = new AtomicInteger();
        CountDownLatch terminal = new CountDownLatch(1);
        try {
            downloader.setFetcherForTesting(fetcher);
            downloader.download(urls, (completed, total, running, error) -> {
                callbacks.incrementAndGet();
                if (!running) terminal.countDown();
            });
            check(fetcher.entered.await(5, TimeUnit.SECONDS), "Blocking fake fetch was not entered");
            downloader.shutdown();
            check(!downloader.isRunning(), "Shutdown left comic downloader running");
            fetcher.release.countDown();
            check(!terminal.await(300, TimeUnit.MILLISECONDS),
                    "Shutdown allowed a late terminal callback");
            check(callbacks.get() == 0, "Shutdown allowed a late comic progress callback");
            check(!ComicImageCache.contains(context, urls.get(0)),
                    "Shutdown allowed a stale fetch to populate the cache");
        } finally {
            fetcher.release.countDown();
            downloader.shutdown();
        }
    }

    private static List<String> urls(Context context, String suffix, String group, int count) {
        ComicImageCache.clearAll(context);
        ComicOfflineStore.clearAll(context);
        List<String> urls = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            urls.add("https://offline-comic.test/" + suffix + "/" + group + "/" + index
                    + ".png?lang=en&v=1");
        }
        return urls;
    }

    private static byte[] png() throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.rgb(20, 40, 60));
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                throw new IOException("Could not create comic test image");
            }
            return output.toByteArray();
        } finally {
            bitmap.recycle();
        }
    }

    private static void expectInvalidWrite(Context context, String url, byte[] data)
            throws Exception {
        boolean rejected = false;
        try {
            ComicImageCache.write(context, url, data);
        } catch (IOException expected) {
            rejected = true;
        }
        check(rejected, "Invalid comic image data was accepted");
    }

    private static File onlyCachedFile(Context context) {
        File[] files = new File(context.getCacheDir(), "comic-offline-images-v1")
                .listFiles((parent, name) -> name.endsWith(".bin"));
        check(files != null && files.length == 1, "Expected exactly one cached comic image");
        return files[0];
    }

    private static boolean noTemporaryFiles(Context context) {
        File[] files = new File(context.getCacheDir(), "comic-offline-images-v1")
                .listFiles((parent, name) -> name.endsWith(".tmp"));
        return files == null || files.length == 0;
    }

    private static final class FakeFetcher implements ComicOfflineDownloader.Fetcher {
        private final byte[] image;
        private final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        private final Set<String> failures = Collections.synchronizedSet(new HashSet<>());

        private FakeFetcher(byte[] image) {
            this.image = image;
        }

        @Override
        public byte[] fetch(String url) throws IOException {
            calls.add(url);
            if (failures.contains(url)) throw new IOException("Fake comic fetch failure");
            return image;
        }

        private List<String> calls() {
            synchronized (calls) {
                return new ArrayList<>(calls);
            }
        }
    }

    private static final class BlockingFetcher implements ComicOfflineDownloader.Fetcher {
        private final byte[] image;
        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        private BlockingFetcher(byte[] image) {
            this.image = image;
        }

        @Override
        public byte[] fetch(String url) throws IOException {
            entered.countDown();
            boolean released = false;
            while (!released) {
                try {
                    release.await();
                    released = true;
                } catch (InterruptedException ignored) {
                }
            }
            return image;
        }
    }

    private static final class RecordingListener implements ComicOfflineDownloader.Listener {
        private final List<State> states = Collections.synchronizedList(new ArrayList<>());
        private final CountDownLatch terminal = new CountDownLatch(1);

        @Override
        public void onState(int completed, int total, boolean running, String error) {
            states.add(new State(completed, total, running, error));
            if (!running) terminal.countDown();
        }

        private void awaitTerminal() throws InterruptedException {
            check(terminal.await(5, TimeUnit.SECONDS), "Comic download callback timed out");
        }

        private List<State> states() {
            synchronized (states) {
                return new ArrayList<>(states);
            }
        }
    }

    private static final class State {
        private final int completed;
        private final int total;
        private final boolean running;
        private final String error;

        private State(int completed, int total, boolean running, String error) {
            this.completed = completed;
            this.total = total;
            this.running = running;
            this.error = error;
        }
    }

    private static final class FixtureContext extends ContextWrapper {
        private final File root;
        private final File cache;
        private final String preferencePrefix;
        private final Set<String> preferenceNames = Collections.synchronizedSet(new HashSet<>());

        private FixtureContext(Context context) throws IOException {
            super(context);
            root = new File(context.getCacheDir(), "comic-offline-test-" + UUID.randomUUID());
            cache = new File(root, "cache");
            preferencePrefix = root.getName() + "-";
            if (!cache.isDirectory() && !cache.mkdirs()) {
                throw new IOException("Could not create isolated comic test cache");
            }
        }

        @Override
        public Context getApplicationContext() {
            return this;
        }

        @Override
        public File getCacheDir() {
            return cache;
        }

        @Override
        public SharedPreferences getSharedPreferences(String name, int mode) {
            String isolatedName = preferencePrefix + name;
            preferenceNames.add(isolatedName);
            return super.getSharedPreferences(isolatedName, mode);
        }

        private void close() {
            ComicImageCache.clearAll(this);
            ComicOfflineStore.clearAll(this);
            synchronized (preferenceNames) {
                for (String name : preferenceNames) getBaseContext().deleteSharedPreferences(name);
                preferenceNames.clear();
            }
            deleteRecursively(root);
        }
    }

    private static void deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) deleteRecursively(child);
                else child.delete();
            }
        }
        file.delete();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
