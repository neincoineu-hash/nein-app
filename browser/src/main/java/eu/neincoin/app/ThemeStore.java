package eu.neincoin.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;

public final class ThemeStore {
    public static final int DARK = 0;
    public static final int LIGHT = 1;
    public static final int NEIN = 2;

    private static final String PREFS = "nein-theme";
    private static final String KEY = "theme";

    private ThemeStore() {}

    public static int get(Context context) {
        return preferences(context).getInt(KEY, DARK);
    }

    public static void set(Context context, int theme) {
        if (theme != DARK && theme != LIGHT && theme != NEIN) throw new IllegalArgumentException("Unknown theme");
        preferences(context).edit().putInt(KEY, theme).apply();
    }

    public static int background(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.WHITE;
        if (theme == NEIN) return Color.rgb(4, 15, 65);
        return Color.BLACK;
    }

    public static int panel(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.rgb(239, 243, 252);
        if (theme == NEIN) return Color.rgb(13, 29, 91);
        return Color.rgb(18, 18, 18);
    }

    public static int outline(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.rgb(207, 214, 230);
        if (theme == NEIN) return Color.rgb(45, 65, 125);
        return Color.rgb(52, 52, 52);
    }

    public static int text(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.rgb(20, 24, 34);
        if (theme == NEIN) return Color.rgb(247, 249, 255);
        return Color.rgb(245, 245, 245);
    }

    public static int muted(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.rgb(82, 91, 112);
        if (theme == NEIN) return Color.rgb(174, 186, 219);
        return Color.rgb(176, 176, 176);
    }

    public static int accent(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.rgb(7, 22, 143);
        if (theme == NEIN) return Color.rgb(255, 217, 26);
        return Color.rgb(169, 199, 255);
    }

    public static int buttonBackground(Context context) {
        int theme = get(context);
        if (theme == LIGHT) return Color.rgb(228, 233, 245);
        if (theme == NEIN) return Color.rgb(255, 217, 26);
        return Color.rgb(59, 74, 97);
    }

    public static int buttonText(Context context) {
        int theme = get(context);
        if (theme == LIGHT || theme == NEIN) return theme == LIGHT ? accent(context) : Color.rgb(15, 25, 70);
        return Color.rgb(245, 245, 245);
    }

    public static void applyWindow(Activity activity) {
        int background = background(activity);
        activity.getWindow().setStatusBarColor(background);
        activity.getWindow().setNavigationBarColor(background);
        boolean lightIcons = get(activity) == LIGHT;
        int flags = activity.getWindow().getDecorView().getSystemUiVisibility();
        activity.getWindow().getDecorView().setSystemUiVisibility(lightIcons
                ? flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                : flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
