package eu.neincoin.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import eu.neincoin.app.billing.io.BillingShare;

final class NftActions {
    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_SHARE_DIMENSION = 2048;
    private static final ExecutorService SHARE_EXECUTOR = Executors.newSingleThreadExecutor();

    private NftActions() {}

    static void share(Activity activity, String name, String assetId) {
        ArrayList<SolanaNfts.NftAsset> assets = new ArrayList<>();
        assets.add(new SolanaNfts.NftAsset(assetId, name, "", "", "", "", "", false,
                new ArrayList<>()));
        share(activity, assets);
    }

    static void share(Activity activity, SolanaNfts.NftAsset asset) {
        ArrayList<SolanaNfts.NftAsset> assets = new ArrayList<>();
        assets.add(asset);
        share(activity, assets);
    }

    static void share(Activity activity, Iterable<SolanaNfts.NftAsset> assets) {
        ArrayList<SolanaNfts.NftAsset> unique = uniqueAssets(assets);
        String text = shareText(activity, unique);
        if (text.isEmpty()) return;
        Context application = activity.getApplicationContext();
        SHARE_EXECUTOR.execute(() -> {
            ArrayList<SharedImage> images = new ArrayList<>();
            for (SolanaNfts.NftAsset asset : unique) {
                SharedImage image = prepareImage(application, asset);
                if (image != null) images.add(image);
            }
            activity.runOnUiThread(() -> launchShare(activity, text, images));
        });
    }

    private static void launchShare(Activity activity, String text, ArrayList<SharedImage> images) {
        if (activity.isDestroyed()) return;
        Intent share = createShareIntent(activity, text, images);
        try {
            activity.startActivity(Intent.createChooser(share,
                    LanguageStore.text(activity, LanguageStore.NFT_SHARE))
                    .addFlags(images.isEmpty() ? 0 : Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException error) {
            if (images.isEmpty()) return;
            Intent fallback = createShareIntent(activity, text, new ArrayList<>());
            try {
                activity.startActivity(Intent.createChooser(fallback,
                        LanguageStore.text(activity, LanguageStore.NFT_SHARE)));
            } catch (ActivityNotFoundException ignored) {
            }
        }
    }

    static Intent createShareIntent(Context context, String text, ArrayList<SharedImage> images) {
        Intent share = new Intent(images.size() > 1 ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND)
                .putExtra(Intent.EXTRA_SUBJECT, LanguageStore.text(context, LanguageStore.NFT_SHARE))
                .putExtra(Intent.EXTRA_TEXT, text);
        if (images.isEmpty()) return share.setType("text/plain");
        if (images.size() == 1) {
            SharedImage image = images.get(0);
            share.setType(image.mimeType).putExtra(Intent.EXTRA_STREAM, image.uri);
        } else {
            ArrayList<Uri> uris = new ArrayList<>();
            for (SharedImage image : images) uris.add(image.uri);
            share.setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        ClipData clip = ClipData.newUri(context.getContentResolver(), "NFT", images.get(0).uri);
        for (int index = 1; index < images.size(); index++) {
            clip.addItem(new ClipData.Item(images.get(index).uri));
        }
        share.setClipData(clip);
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return share;
    }

    static SharedImage prepareImage(Context context, SolanaNfts.NftAsset asset) {
        if (asset == null || asset.imageUrl == null || asset.imageUrl.isEmpty()
                || asset.videoUrl == null || !asset.videoUrl.isEmpty()) return null;
        Bitmap bitmap = null;
        File shared = null;
        try {
            byte[] data = NftImageCache.read(context, asset.imageUrl);
            if (data == null) {
                data = Http.bytes(asset.imageUrl, MAX_IMAGE_BYTES);
                try {
                    NftImageCache.write(context, asset.imageUrl, data);
                } catch (IOException ignored) {
                }
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (bitmap == null) return null;
            File directory = new File(context.getCacheDir(), "nft-share");
            if (!directory.isDirectory() && !directory.mkdirs()) return null;
            shared = File.createTempFile("nft-", ".png", directory);
            try (FileOutputStream output = new FileOutputStream(shared)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) return null;
                output.getFD().sync();
            }
            return new SharedImage(BillingShare.uriForFile(context, shared), "image/png");
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            return null;
        } finally {
            if (bitmap != null) bitmap.recycle();
            if (shared != null) shared.delete();
        }
    }

    private static int sampleSize(int width, int height) {
        int sample = 1;
        while (Math.max(width, height) / (sample * 2) >= MAX_SHARE_DIMENSION) sample *= 2;
        return sample;
    }

    static String shareText(Context context, Iterable<SolanaNfts.NftAsset> assets) {
        StringBuilder text = new StringBuilder();
        for (SolanaNfts.NftAsset asset : uniqueAssets(assets)) {
            if (text.length() > 0) text.append("\n\n");
            String name = asset.name == null || asset.name.isEmpty()
                    ? LanguageStore.text(context, LanguageStore.NFT_UNNAMED) : asset.name;
            text.append(name).append('\n').append(asset.id).append('\n').append(shareUrl(asset.id));
        }
        return text.toString();
    }

    private static ArrayList<SolanaNfts.NftAsset> uniqueAssets(Iterable<SolanaNfts.NftAsset> assets) {
        ArrayList<SolanaNfts.NftAsset> unique = new ArrayList<>();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        if (assets == null) return unique;
        for (SolanaNfts.NftAsset asset : assets) {
            if (asset == null || asset.id == null || asset.id.isEmpty() || !seen.add(asset.id)) continue;
            unique.add(asset);
        }
        return unique;
    }

    static String shareUrl(String assetId) {
        return "https://neincoin.eu/nft/?id=" + assetId;
    }

    static void copyWallet(Activity activity, String address) {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Solana", address));
    }

    static final class SharedImage {
        final Uri uri;
        final String mimeType;

        SharedImage(Uri uri, String mimeType) {
            this.uri = uri;
            this.mimeType = mimeType;
        }
    }
}
