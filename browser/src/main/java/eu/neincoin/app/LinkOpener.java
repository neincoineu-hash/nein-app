package eu.neincoin.app;

import android.app.Activity;
import android.content.Intent;

final class LinkOpener {
    private LinkOpener() {}

    static void open(Activity activity, String url) {
        if (BrowserPolicy.isPdf(url)) {
            activity.startActivity(new Intent(activity, PdfActivity.class).putExtra(PdfActivity.EXTRA_URL, url));
        } else if (BrowserPolicy.isVideo(url) || BrowserPolicy.isAudio(url)) {
            activity.startActivity(new Intent(activity, MediaActivity.class)
                    .putExtra(MediaActivity.EXTRA_URL, url)
                    .putExtra(MediaActivity.EXTRA_VIDEO, BrowserPolicy.isVideo(url)));
        } else if (BrowserPolicy.isSafeHttpUrl(url)) {
            activity.startActivity(new Intent(activity, WebActivity.class).putExtra(WebActivity.EXTRA_URL, url));
        }
    }

    static boolean opensDedicatedActivity(String url) {
        return BrowserPolicy.isPdf(url) || BrowserPolicy.isVideo(url) || BrowserPolicy.isAudio(url);
    }
}
