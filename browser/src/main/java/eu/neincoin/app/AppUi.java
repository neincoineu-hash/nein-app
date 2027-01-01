package eu.neincoin.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class AppUi {
    private AppUi() {}

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context context, CharSequence value, float size, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(context, 2), 1);
        return view;
    }

    public static TextView heading(Context context, String value) {
        TextView view = text(context, value, 20, ThemeStore.accent(context));
        view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    public static ImageButton iconButton(Context context, int icon, String description) {
        ImageButton button = new ImageButton(context);
        button.setImageResource(icon);
        button.setImageTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(context)));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setContentDescription(description);
        button.setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12));
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        return button;
    }

    public static LinearLayout navigationItem(Context context, int icon, String title) {
        LinearLayout item = horizontal(context);
        item.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        item.setMinimumHeight(dp(context, 48));
        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(context)));
        item.addView(image, new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));
        TextView label = text(context, title, 16, ThemeStore.text(context));
        label.setPadding(dp(context, 16), 0, 0, 0);
        item.addView(label);
        item.setClickable(true);
        item.setFocusable(true);
        item.setForeground(context.getDrawable(android.R.drawable.list_selector_background));
        return item;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = vertical(context);
        card.setPadding(dp(context, 18), dp(context, 18), dp(context, 18), dp(context, 18));
        GradientDrawable background = roundRect(ThemeStore.panel(context), ThemeStore.outline(context), context);
        background.setCornerRadius(dp(context, 20));
        card.setBackground(background);
        card.setElevation(dp(context, 2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(context, 8), 0, dp(context, 8));
        card.setLayoutParams(params);
        return card;
    }

    public static android.widget.Button actionButton(Context context, int label, boolean primary) {
        android.widget.Button button = new android.widget.Button(context);
        button.setText(LanguageStore.text(context, label));
        button.setTextSize(13);
        button.setTextColor(primary ? ThemeStore.buttonText(context) : ThemeStore.text(context));
        button.setAllCaps(false);
        button.setMinHeight(dp(context, 48));
        button.setMinimumHeight(dp(context, 48));
        button.setMaxLines(2);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        button.setElevation(0);
        button.setStateListAnimator(null);
        GradientDrawable background = roundRect(
                primary ? ThemeStore.buttonBackground(context) : ThemeStore.panel(context),
                primary ? ThemeStore.buttonBackground(context) : ThemeStore.outline(context), context);
        background.setCornerRadius(dp(context, 12));
        button.setBackgroundTintList(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ThemeStore.outline(context)), background, null));
        int icon = actionIcon(label);
        if (icon != 0) {
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
            button.setCompoundDrawablePadding(dp(context, 7));
            button.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(
                    primary ? ThemeStore.buttonText(context) : ThemeStore.accent(context)));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(context, 6), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    private static int actionIcon(int label) {
        if (label == LanguageStore.CONNECT || label == LanguageStore.DISCONNECT
                || label == LanguageStore.ADD_WALLET) return R.drawable.ic_wallet;
        if (label == LanguageStore.RENAME_WALLET || label == LanguageStore.EDIT_ADDRESS) {
            return R.drawable.ic_pen;
        }
        if (label == LanguageStore.REFRESH || label == LanguageStore.CHECK_UPDATES
                || label == LanguageStore.RETRY) return R.drawable.ic_refresh;
        if (label == LanguageStore.DOWNLOAD_UPDATE) return R.drawable.ic_receive;
        if (label == LanguageStore.OPEN_SECURITY_SETTINGS) return R.drawable.ic_settings;
        if (label == LanguageStore.CACHE_CLEAR_NFT || label == LanguageStore.CACHE_CLEAR_MARKETPLACE) {
            return R.drawable.ic_clear;
        }
        if (label == LanguageStore.WALLET_HISTORY) return R.drawable.ic_chart;
        if (label == LanguageStore.SEND_PAYMENT || label == LanguageStore.SEND_CONFIRM
                || label == LanguageStore.CONTINUE_PHANTOM) return R.drawable.ic_send;
        if (label == LanguageStore.VIEW_SOLSCAN) return R.drawable.ic_export;
        if (label == LanguageStore.SETTINGS_BACKUP) return R.drawable.ic_cloud_sync;
        if (label == LanguageStore.RECEIVE_PAYMENT) return R.drawable.ic_receive;
        if (label == LanguageStore.NFT_GALLERY || label == LanguageStore.NFT_ALL_WALLETS
                || label == LanguageStore.SELECT_NFT || label == LanguageStore.SELECT_ALL) {
            return R.drawable.ic_gallery;
        }
        if (label == LanguageStore.SHARE_SELECTED) return R.drawable.ic_share;
        if (label == LanguageStore.SAVE_ADDRESS || label == LanguageStore.SAVE_NAME) {
            return R.drawable.ic_save;
        }
        if (label == LanguageStore.CANCEL) return R.drawable.ic_undo;
        if (label == LanguageStore.SCAN_SOLANA_PAY) return R.drawable.ic_camera;
        if (label == LanguageStore.REMOVE_ADDRESS) return R.drawable.ic_clear;
        return 0;
    }

    public static LinearLayout languageSelector(Context context, Runnable onChanged) {
        LinearLayout selector = horizontal(context);
        selector.setPadding(dp(context, 12), 0, dp(context, 12), dp(context, 8));
        String selected = LanguageStore.get(context);
        for (String language : LanguageStore.languages()) {
            android.widget.Button button = choiceButton(context, languageName(language), language.equals(selected));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMargins(dp(context, 3), 0, dp(context, 3), 0);
            selector.addView(button, params);
            button.setOnClickListener(view -> {
                LanguageStore.set(context, language);
                onChanged.run();
            });
        }
        return selector;
    }

    private static String languageName(String language) {
        switch (language) {
            case "sk": return "Slovenčina";
            case "de": return "Deutsch";
            case "ru": return "Русский";
            default: return "English";
        }
    }

    public static LinearLayout currencySelector(Context context, Runnable onChanged) {
        LinearLayout selector = vertical(context);
        selector.setPadding(dp(context, 12), 0, dp(context, 12), dp(context, 8));
        String[] currencies = DisplayCurrencyStore.values();
        String[] labels = new String[currencies.length];
        int selectedIndex = 0;
        String selected = DisplayCurrencyStore.get(context);
        for (int index = 0; index < currencies.length; index++) {
            labels[index] = FiatCurrencies.label(currencies[index]);
            if (currencies[index].equals(selected)) selectedIndex = index;
        }
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(context,
                android.R.layout.simple_spinner_item, labels) {
            @Override public android.view.View getView(int position, android.view.View convertView,
                                                       android.view.ViewGroup parent) {
                android.view.View view = super.getView(position, convertView, parent);
                ((TextView) view.findViewById(android.R.id.text1)).setTextColor(ThemeStore.text(context));
                return view;
            }

            @Override public android.view.View getDropDownView(int position, android.view.View convertView,
                                                               android.view.ViewGroup parent) {
                android.view.View view = super.getDropDownView(position, convertView, parent);
                TextView text = view.findViewById(android.R.id.text1);
                text.setTextColor(ThemeStore.text(context));
                text.setBackgroundColor(ThemeStore.panel(context));
                text.setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16));
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        android.widget.Spinner spinner = new android.widget.Spinner(context);
        spinner.setAdapter(adapter);
        spinner.setSelection(selectedIndex);
        spinner.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(context)));
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view,
                                                 int position, long id) {
                String currency = currencies[position];
                if (!currency.equals(DisplayCurrencyStore.get(context))) {
                    DisplayCurrencyStore.set(context, currency);
                    onChanged.run();
                }
            }

            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        selector.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
        return selector;
    }

    private static android.widget.Button choiceButton(Context context, String value, boolean active) {
        android.widget.Button button = new android.widget.Button(context);
        button.setText(value);
        button.setTextSize(13);
        button.setTextColor(active ? ThemeStore.buttonText(context) : ThemeStore.muted(context));
        button.setAllCaps(false);
        button.setMinHeight(dp(context, 48));
        button.setMinimumHeight(dp(context, 48));
        button.setMaxLines(2);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
        button.setElevation(0);
        button.setStateListAnimator(null);
        GradientDrawable background = roundRect(
                active ? ThemeStore.buttonBackground(context) : ThemeStore.panel(context),
                active ? ThemeStore.buttonBackground(context) : ThemeStore.outline(context), context);
        background.setCornerRadius(dp(context, 12));
        button.setBackgroundTintList(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ThemeStore.outline(context)), background, null));
        return button;
    }

    public static TextView sectionHeading(Context context, String value) {
        TextView view = text(context, value, 13, ThemeStore.accent(context));
        view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        view.setPadding(dp(context, 12), dp(context, 16), dp(context, 12), dp(context, 6));
        return view;
    }

    public static TextView screenTitle(Context context, String value) {
        TextView view = text(context, value, 28, ThemeStore.text(context));
        view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        view.setPadding(0, dp(context, 12), 0, dp(context, 6));
        return view;
    }

    public static GradientDrawable roundRect(int color, int stroke, Context context) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(context, 14));
        background.setStroke(dp(context, 1), stroke);
        return background;
    }

    public static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static LinearLayout horizontal(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
}
