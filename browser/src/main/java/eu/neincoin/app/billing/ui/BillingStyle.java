package eu.neincoin.app.billing.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Spinner;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.ThemeStore;

public final class BillingStyle {
    public static final String CARD_TAG = "billing-card";
    private static final Set<String> COMPACT_ACTIONS = new HashSet<>(Arrays.asList("‹", "›", "…", "↑", "↓", "↻", "×"));

    private BillingStyle() {}

    public static void applyTree(View view) {
        apply(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) applyTree(group.getChildAt(index));
        }
    }

    private static void apply(View view) {
        Context context = view.getContext();
        if (CARD_TAG.equals(view.getTag())) {
            view.setBackground(AppUi.roundRect(ThemeStore.panel(context), subtleBorder(context), context));
            view.setElevation(AppUi.dp(context, 3));
        }
        if (view instanceof EditText) {
            styleField((EditText) view);
        } else if (view instanceof Spinner) {
            styleSpinner((Spinner) view);
        }
        if (view instanceof Button) {
            styleButton((Button) view);
        }
        if (view instanceof CheckBox) {
            CheckBox choice = (CheckBox) view;
            choice.setTextColor(ThemeStore.text(context));
            choice.setButtonTintList(ColorStateList.valueOf(ThemeStore.accent(context)));
        } else if (view instanceof RadioButton) {
            RadioButton choice = (RadioButton) view;
            choice.setTextColor(ThemeStore.text(context));
            choice.setButtonTintList(ColorStateList.valueOf(ThemeStore.accent(context)));
        }
    }

    private static void styleSpinner(Spinner spinner) {
        Context context = spinner.getContext();
        spinner.setBackgroundTintList(null);
        spinner.setBackground(outline(context));
        spinner.setPadding(AppUi.dp(context, 8), 0, AppUi.dp(context, 8), 0);
        spinner.setMinimumHeight(AppUi.dp(context, 52));
        for (int index = 0; index < spinner.getChildCount(); index++) {
            View child = spinner.getChildAt(index);
            if (child instanceof android.widget.TextView) {
                ((android.widget.TextView) child).setTextColor(ThemeStore.text(context));
            }
        }
        spinner.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) {
                if (child instanceof android.widget.TextView) {
                    ((android.widget.TextView) child).setTextColor(ThemeStore.text(context));
                }
            }

            @Override public void onChildViewRemoved(View parent, View child) {
            }
        });
    }

    private static void styleButton(Button button) {
        Context context = button.getContext();
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setMinHeight(AppUi.dp(context, 48));
        String action = button.getText().toString().trim();
        if (COMPACT_ACTIONS.contains(action)) {
            button.setBackgroundColor(Color.TRANSPARENT);
            button.setTextColor(ThemeStore.accent(context));
            button.setPadding(0, 0, 0, 0);
            return;
        }
        GradientDrawable background = new GradientDrawable();
        background.setColor(ThemeStore.buttonBackground(context));
        background.setCornerRadius(AppUi.dp(context, 24));
        button.setBackground(background);
        button.setTextColor(ThemeStore.buttonText(context));
        button.setPadding(AppUi.dp(context, 12), AppUi.dp(context, 4),
                AppUi.dp(context, 12), AppUi.dp(context, 4));
        button.setElevation(AppUi.dp(context, 1));
    }

    private static void styleField(EditText field) {
        Context context = field.getContext();
        field.setBackgroundTintList(null);
        field.setBackground(outline(context));
        field.setTextColor(ThemeStore.text(context));
        field.setHintTextColor(ThemeStore.muted(context));
        field.setPadding(AppUi.dp(context, 12), AppUi.dp(context, 8),
                AppUi.dp(context, 12), AppUi.dp(context, 8));
        field.setMinHeight(AppUi.dp(context, 52));
    }

    private static GradientDrawable outline(Context context) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(ThemeStore.panel(context));
        background.setCornerRadius(AppUi.dp(context, 12));
        background.setStroke(AppUi.dp(context, 1), ThemeStore.accent(context));
        return background;
    }

    private static int subtleBorder(Context context) {
        int muted = ThemeStore.muted(context);
        return Color.argb(48, Color.red(muted), Color.green(muted), Color.blue(muted));
    }
}
