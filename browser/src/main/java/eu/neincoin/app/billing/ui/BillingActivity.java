package eu.neincoin.app.billing.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.R;
import eu.neincoin.app.ThemeStore;

public abstract class BillingActivity extends eu.neincoin.app.BaseActivity {
    @Override protected int lockScope() {
        return eu.neincoin.app.BiometricLockStore.BILLING;
    }

    protected LinearLayout content;
    private LinearLayout topBar;
    private String screenLanguage;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screenLanguage = BillingText.language(this);
        ThemeStore.applyWindow(this);
    }

    @Override protected void onResume() {
        super.onResume();
        String language = BillingText.language(this);
        if (screenLanguage != null && !screenLanguage.equals(language)) {
            screenLanguage = language;
            recreate();
        }
    }

    protected void setScreen(String title) {
        LinearLayout root = AppUi.vertical(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout top = AppUi.horizontal(this);
        topBar = top;
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> finish());
        top.addView(back);
        TextView heading = AppUi.heading(this, title);
        heading.setSingleLine(true);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        ScrollView scroll = new ScrollView(this);
        content = AppUi.vertical(this);
        content.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 8), AppUi.dp(this, 16), AppUi.dp(this, 24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        content.setOnHierarchyChangeListener(new android.view.ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) {
                BillingStyle.applyTree(child);
            }

            @Override public void onChildViewRemoved(View parent, View child) {
            }
        });
        BillingStyle.applyTree(root);
    }

    protected void addTopAction(int icon, String description, Runnable action) {
        ImageButton button = AppUi.iconButton(this, icon, description);
        button.setOnClickListener(view -> action.run());
        topBar.addView(button);
    }

    protected LinearLayout card() {
        LinearLayout card = AppUi.card(this);
        card.setTag(BillingStyle.CARD_TAG);
        return card;
    }

    protected TextView text(String value, int size) {
        return AppUi.text(this, value, size, ThemeStore.text(this));
    }

    protected TextView muted(String value) {
        return AppUi.text(this, value, 14, ThemeStore.muted(this));
    }

    protected TextView heading(String value) {
        TextView view = AppUi.sectionHeading(this, value);
        return view;
    }

    protected Button button(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(ThemeStore.buttonText(this));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonBackground(this)));
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, AppUi.dp(this, 48));
        params.setMargins(0, AppUi.dp(this, 6), 0, AppUi.dp(this, 6));
        button.setLayoutParams(params);
        return button;
    }

    protected EditText field(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setTextColor(ThemeStore.text(this));
        field.setHintTextColor(ThemeStore.muted(this));
        field.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setSingleLine(false);
        field.setMinHeight(AppUi.dp(this, 48));
        return field;
    }

    protected LinearLayout row() {
        LinearLayout row = AppUi.horizontal(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    protected void confirm(String title, String message, Runnable action) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton(BillingText.t(this, "cancel"), null)
                .setPositiveButton(BillingText.t(this, "confirm"), (dialog, which) -> action.run())
                .show();
    }

    protected void message(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton(BillingText.t(this, "ok"), null).show();
    }
}
