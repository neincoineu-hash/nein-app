package eu.neincoin.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppLinkActivity extends BaseActivity {
    private ExecutorService executor;
    private boolean destroyed;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri uri = getIntent().getData();
        if (!isNeinLink(uri)) {
            finish();
            return;
        }
        String path = uri.getPath();
        if (path != null && path.startsWith("/nft/")) {
            open(NftGalleryActivity.intentForAsset(this, uri.getQueryParameter("id")));
            return;
        }
        if (path != null && path.startsWith("/news/")) {
            open(route(this, uri, Collections.emptyList()));
            return;
        }
        if (path != null && (path.startsWith("/comic/") || path.startsWith("/comics/"))) {
            executor = Executors.newSingleThreadExecutor();
            executor.execute(() -> {
                List<ComicCatalog.Group> groups = ComicCatalogLoader.load(getApplicationContext());
                runOnUiThread(() -> {
                    if (destroyed || isFinishing()) return;
                    open(route(this, uri, groups));
                });
            });
            return;
        }
        finish();
    }

    static Intent route(Context context, Uri uri, List<ComicCatalog.Group> groups) {
        if (!isNeinLink(uri)) return null;
        String path = uri.getPath();
        if (path == null) return null;
        if (path.startsWith("/nft/")) {
            return NftGalleryActivity.intentForAsset(context, uri.getQueryParameter("id"));
        }
        if (path.startsWith("/news/")) {
            Intent intent = new Intent(context, MainActivity.class)
                    .putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_NEWS)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            String id = uri.getFragment();
            if (path.startsWith("/news/p/")) {
                String remainder = path.substring("/news/p/".length());
                int slash = remainder.indexOf('/');
                String permalinkId = slash < 0 ? remainder : remainder.substring(0, slash);
                if (permalinkId.matches("[a-f0-9]{24}")) id = permalinkId;
            }
            if (id != null && id.matches("[a-f0-9]{24}")) {
                intent.putExtra(MainActivity.EXTRA_NEWS_ID, id);
            }
            return intent;
        }
        if (path.startsWith("/comic/") || path.startsWith("/comics/")) {
            ComicLinkResolver.Target target = ComicLinkResolver.resolve(path, groups);
            if (target != null) {
                return new Intent(context, ComicActivity.class)
                        .putExtra(ComicActivity.EXTRA_PATH, path);
            }
            return new Intent(context, MainActivity.class)
                    .putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_COMICS)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        return null;
    }

    private static boolean isNeinLink(Uri uri) {
        return uri != null && "https".equals(uri.getScheme())
                && "neincoin.eu".equals(uri.getHost())
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    private void open(Intent intent) {
        if (intent != null) startActivity(intent);
        finish();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (executor != null) executor.shutdownNow();
        super.onDestroy();
    }
}
