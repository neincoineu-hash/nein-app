package eu.neincoin.app;

import android.content.Context;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public final class ComicOfflineDownloader {
    public interface Fetcher {
        byte[] fetch(String url) throws IOException;
    }

    public interface Listener {
        void onState(int completed, int total, boolean running, String error);
    }

    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Object lock = new Object();
    private Fetcher fetcher = url -> Http.bytes(url, ComicImageCache.MAX_IMAGE_BYTES);
    private long generation;
    private boolean running;
    private boolean destroyed;

    public ComicOfflineDownloader(Context context) {
        Context application = context.getApplicationContext();
        this.context = application == null ? context : application;
    }

    public void download(List<String> urls, Listener listener) {
        final ArrayList<String> panels;
        try {
            if (urls == null) throw new IllegalArgumentException("Missing comic URL list");
            panels = new ArrayList<>(urls);
            ComicOfflineStore.key(panels);
        } catch (IllegalArgumentException error) {
            synchronized (lock) {
                if (!destroyed) notify(listener, 0, size(urls), false, message(error));
            }
            return;
        }

        final long taskGeneration;
        synchronized (lock) {
            if (destroyed) return;
            taskGeneration = ++generation;
            running = true;
            try {
                executor.execute(() -> run(taskGeneration, panels, listener));
            } catch (RejectedExecutionException error) {
                running = false;
                notify(listener, 0, panels.size(), false, message(error));
            }
        }
    }

    public void shutdown() {
        synchronized (lock) {
            destroyed = true;
            generation++;
            running = false;
        }
        executor.shutdownNow();
    }

    public boolean isRunning() {
        synchronized (lock) {
            return running;
        }
    }

    public void setFetcherForTesting(Fetcher fetcher) {
        if (fetcher == null) throw new IllegalArgumentException("Missing comic fetcher");
        synchronized (lock) {
            this.fetcher = fetcher;
        }
    }

    private void run(long taskGeneration, ArrayList<String> panels, Listener listener) {
        int completed = 0;
        try {
            synchronized (lock) {
                if (!isCurrent(taskGeneration)) return;
                ComicOfflineStore.markComplete(context, panels, false);
            }
            for (String url : panels) {
                Fetcher currentFetcher;
                synchronized (lock) {
                    if (!isCurrent(taskGeneration)) return;
                    currentFetcher = fetcher;
                }
                if (!ComicImageCache.contains(context, url)) {
                    byte[] data = currentFetcher.fetch(url);
                    synchronized (lock) {
                        if (!isCurrent(taskGeneration)) return;
                    }
                    ComicImageCache.write(context, url, data);
                }
                synchronized (lock) {
                    if (!isCurrent(taskGeneration)) return;
                }
                completed++;
                notifyIfCurrent(taskGeneration, listener, completed, panels.size(), true, null);
            }
            for (String url : panels) {
                if (!ComicImageCache.contains(context, url)) {
                    throw new IOException("Comic image is no longer cached: " + url);
                }
            }
            synchronized (lock) {
                if (!isCurrent(taskGeneration)) return;
                ComicOfflineStore.markComplete(context, panels, true);
                running = false;
                notify(listener, completed, panels.size(), false, null);
            }
        } catch (IOException | RuntimeException error) {
            synchronized (lock) {
                if (!isCurrent(taskGeneration)) return;
                ComicOfflineStore.markComplete(context, panels, false);
                running = false;
                notify(listener, completed, panels.size(), false, message(error));
            }
        }
    }

    private void notifyIfCurrent(long taskGeneration, Listener listener, int completed, int total,
            boolean isRunning, String error) {
        synchronized (lock) {
            if (!isCurrent(taskGeneration)) return;
            notify(listener, completed, total, isRunning, error);
        }
    }

    private boolean isCurrent(long taskGeneration) {
        return !destroyed && generation == taskGeneration;
    }

    private static void notify(Listener listener, int completed, int total, boolean running,
            String error) {
        if (listener == null) return;
        try {
            listener.onState(completed, total, running, error);
        } catch (RuntimeException ignored) {
        }
    }

    private static int size(List<String> urls) {
        return urls == null ? 0 : urls.size();
    }

    private static String message(Exception error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
