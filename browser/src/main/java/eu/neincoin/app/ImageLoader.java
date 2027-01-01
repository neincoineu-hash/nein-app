package eu.neincoin.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class ImageLoader {
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(20 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {
            return bitmap.getByteCount() / 1024;
        }
    };

    private ImageLoader() {}

    static void load(ImageView view, String url) {
        load(view, url, 20 * 1024 * 1024, false, false, null);
    }

    static void load(ImageView view, String url, View.OnClickListener listener) {
        load(view, url, 20 * 1024 * 1024, false, false, listener);
    }

    static void loadNft(ImageView view, String url) {
        load(view, url, 8 * 1024 * 1024, true, false, null);
    }

    static void loadComic(ImageView view, String url) {
        load(view, url, 20 * 1024 * 1024, false, true, null);
    }

    private static void load(ImageView view, String url, int maximumBytes, boolean nft, boolean comic,
                             View.OnClickListener listener) {
        view.setTag(url);
        view.setOnClickListener(listener);
        view.setClickable(listener != null);
        view.setTooltipText(null);
        view.clearColorFilter();
        view.setImageDrawable(null);
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        int targetWidth = nft ? 1024 : Math.max(480, view.getResources().getDisplayMetrics().widthPixels);
        android.content.Context application = view.getContext().getApplicationContext();
        boolean news = NewsMediaCache.handles(url);
        EXECUTOR.execute(() -> {
            try {
                byte[] data = nft ? NftImageCache.read(application, url)
                        : comic ? ComicImageCache.read(application, url)
                        : news ? NewsMediaCache.readImage(application, url) : null;
                if (data == null) {
                    if ((nft || comic || news) && !NetworkRules.canAutoRefresh(application)) {
                        throw new IOException("Offline image download disabled");
                    }
                    data = Http.bytes(url, maximumBytes);
                    if (nft || comic || news) {
                        try {
                            if (nft) NftImageCache.write(application, url, data);
                            else if (comic) ComicImageCache.write(application, url, data);
                            else NewsMediaCache.writeImage(application, url, data);
                        } catch (IOException ignored) {
                        }
                    }
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetWidth, nft);
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
                if (bitmap == null) throw new IOException("Invalid image");
                CACHE.put(url, bitmap);
                MAIN.post(() -> {
                    if (!url.equals(view.getTag())) return;
                    view.clearColorFilter();
                    view.setOnClickListener(listener);
                    view.setClickable(listener != null);
                    view.setTooltipText(null);
                    view.setImageBitmap(bitmap);
                });
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                MAIN.post(() -> {
                    if (!url.equals(view.getTag())) return;
                    view.setImageResource(android.R.drawable.ic_dialog_alert);
                    view.setColorFilter(ThemeStore.accent(view.getContext()));
                    view.setTooltipText(LanguageStore.text(view.getContext(), LanguageStore.RETRY));
                    view.setOnClickListener(listener == null
                            ? clicked -> load(view, url, maximumBytes, nft, comic, null) : listener);
                });
            }
        });
    }

    static void clearMemoryCache() {
        CACHE.evictAll();
    }

    private static int sampleSize(int width, int height, int targetWidth, boolean bounded) {
        int sample = 1;
        if (bounded) {
            while (Math.max(width, height) / (sample * 2) >= targetWidth) sample *= 2;
        } else {
            while (width / (sample * 2) >= targetWidth && sample < 8) sample *= 2;
        }
        return sample;
    }
}
