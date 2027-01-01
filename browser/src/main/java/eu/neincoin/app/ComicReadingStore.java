package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

final class ComicReadingStore {
    static final String PREFERENCES = "comic-reading";
    static final String KEY_PATH = "path";
    static final String KEY_PANEL = "panel";
    static final String KEY_OFFSET = "offset";
    static final String KEY_PANEL_HEIGHT = "panelHeight";

    private ComicReadingStore() {}

    static Position load(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        String path = preferences.getString(KEY_PATH, "");
        int panel = preferences.getInt(KEY_PANEL, 0);
        int panelHeight = preferences.getInt(KEY_PANEL_HEIGHT, 0);
        if (path == null || path.isEmpty() || panel < 1 || panelHeight < 1) return null;
        return new Position(path, panel, preferences.getInt(KEY_OFFSET, 0), panelHeight);
    }

    static void save(Context context, Position position) {
        if (position == null || position.path == null || position.path.isEmpty()
                || position.panel < 1 || position.panelHeight < 1) return;
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
                .putString(KEY_PATH, position.path)
                .putInt(KEY_PANEL, position.panel)
                .putInt(KEY_OFFSET, position.offset)
                .putInt(KEY_PANEL_HEIGHT, position.panelHeight)
                .apply();
    }

    static void clear(Context context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
                .remove(KEY_PATH)
                .remove(KEY_PANEL)
                .remove(KEY_OFFSET)
                .remove(KEY_PANEL_HEIGHT)
                .apply();
    }

    static final class Position {
        final String path;
        final int panel;
        final int offset;
        final int panelHeight;

        Position(String path, int panel, int offset, int panelHeight) {
            this.path = path;
            this.panel = panel;
            this.offset = offset;
            this.panelHeight = panelHeight;
        }
    }
}
