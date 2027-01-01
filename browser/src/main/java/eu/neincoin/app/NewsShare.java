package eu.neincoin.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;

final class NewsShare {
    private NewsShare() {}

    static Intent createIntent(Context context, NewsData.Post post, String language) {
        if (post == null || !post.id.matches("[a-f0-9]{24}")) {
            throw new IllegalArgumentException("Invalid news post");
        }
        String title = post.title(language);
        String url = "https://neincoin.eu/news/p/" + post.id + "/?lang=" + language;
        return new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, title)
                .putExtra(Intent.EXTRA_TEXT, title + "\n\n" + url);
    }

    static void share(Activity activity, NewsData.Post post, String language) {
        try {
            activity.startActivity(Intent.createChooser(createIntent(activity, post, language),
                    LanguageStore.text(activity, LanguageStore.SHARE)));
        } catch (ActivityNotFoundException ignored) {
        }
    }
}
