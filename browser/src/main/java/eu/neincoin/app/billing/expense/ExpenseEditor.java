package eu.neincoin.app.billing.expense;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.billing.ui.BillingText;

final class ExpenseEditor {
    static final String[] CATEGORIES = {"", "telefon", "phm", "vypis"};

    private ExpenseEditor() {}

    static void show(Activity activity, Expense expense, boolean isNew, Callback callback) {
        show(activity, expense, isNew, null, callback);
    }

    static AlertDialog showImported(Activity activity, Expense expense, ExpenseSuggestion suggestion,
                                    Callback callback) {
        return show(activity, expense, true, suggestion, callback);
    }

    private static AlertDialog show(Activity activity, Expense expense, boolean isNew,
                                    ExpenseSuggestion suggestion, Callback callback) {
        LinearLayout fields = AppUi.vertical(activity);
        int padding = AppUi.dp(activity, 20);
        fields.setPadding(padding, 0, padding, 0);
        addReviewWarning(activity, fields, suggestion);
        EditText title = field(activity, t(activity, "name"), InputType.TYPE_CLASS_TEXT);
        title.setText(expense.title);
        fields.addView(title);
        EditText date = field(activity, t(activity, "date"), InputType.TYPE_CLASS_DATETIME);
        date.setText(expense.date);
        fields.addView(date);
        EditText amount = field(activity, t(activity, "amount"),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        if (expense.amount != null) amount.setText(String.format(java.util.Locale.ROOT, "%.2f", expense.amount));
        fields.addView(amount);
        String[] currencies = eu.neincoin.app.FiatCurrencies.values();
        android.widget.Spinner currency = new android.widget.Spinner(activity);
        android.widget.ArrayAdapter<String> currencyAdapter = new android.widget.ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, currencies);
        currencyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        currency.setAdapter(currencyAdapter);
        currency.setContentDescription(BillingText.t(activity, "display_currency"));
        int selectedCurrency = java.util.Arrays.asList(currencies).indexOf(expense.currency);
        currency.setSelection(Math.max(0, selectedCurrency));
        fields.addView(currency);

        TextView excludedLabel = new TextView(activity);
        excludedLabel.setText(t(activity, "excluded"));
        excludedLabel.setPadding(0, AppUi.dp(activity, 12), 0, 0);
        fields.addView(excludedLabel);
        LinearLayout exclusions = AppUi.vertical(activity);
        fields.addView(exclusions);
        List<EditText> exclusionFields = new ArrayList<>();
        Runnable addRow = () -> addExclusionRow(activity, exclusions, exclusionFields, "");
        addRow.run();
        if (expense.excluded > 0) exclusionFields.get(0).setText(String.format(java.util.Locale.ROOT, "%.2f", expense.excluded));
        Button addExclusion = new Button(activity);
        addExclusion.setText(t(activity, "add_exclusion"));
        addExclusion.setOnClickListener(view -> addRow.run());
        fields.addView(addExclusion);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(fields);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(t(activity, suggestion == null ? "new_expense" : "review_title"))
                .setView(scroll)
                .setNegativeButton(t(activity, "cancel"), null)
                .setPositiveButton(t(activity, "save"), null)
                .create();
        final boolean[] saved = {false};
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                String expenseDate = date.getText().toString().trim();
                LocalDate.parse(expenseDate);
                Double expenseAmount = ExpenseMath.parseOptional(amount.getText().toString());
                double excluded = 0;
                for (EditText exclusion : exclusionFields) {
                    String value = exclusion.getText().toString().trim();
                    if (!value.isEmpty()) excluded += ExpenseMath.parse(value);
                }
                String expenseTitle = title.getText().toString().trim();
                expense.title = expenseTitle.isEmpty() ? t(activity, "expense") : expenseTitle;
                expense.date = expenseDate;
                expense.amount = expenseAmount;
                expense.currency = currencies[currency.getSelectedItemPosition()];
                expense.excluded = excluded;
                ExpenseStore store = new ExpenseStore(activity);
                if (isNew) store.insert(expense);
                else store.update(expense);
                saved[0] = true;
                dialog.dismiss();
                callback.saved(expense);
            } catch (DateTimeParseException error) {
                date.setError(t(activity, "invalid_date"));
            } catch (NumberFormatException error) {
                amount.setError(t(activity, "invalid_amount"));
            } catch (RuntimeException error) {
                android.widget.Toast.makeText(activity, t(activity, "save_failed"), android.widget.Toast.LENGTH_LONG).show();
            }
        }));
        dialog.setOnDismissListener(ignored -> {
            if (!saved[0]) callback.discarded();
        });
        dialog.show();
        return dialog;
    }

    private static void addReviewWarning(Activity activity, LinearLayout fields,
                                         ExpenseSuggestion suggestion) {
        if (suggestion == null) return;
        java.util.List<ExpenseReview.Field> missing = ExpenseReview.missing(suggestion);
        if (missing.isEmpty()) return;
        java.util.List<String> labels = new ArrayList<>();
        for (ExpenseReview.Field field : missing) labels.add(t(activity, field.labelKey));
        TextView warning = new TextView(activity);
        warning.setText(String.format(t(activity, "review_missing"), android.text.TextUtils.join(", ", labels)));
        warning.setTextColor(eu.neincoin.app.ThemeStore.accent(activity));
        warning.setPadding(0, 0, 0, AppUi.dp(activity, 12));
        fields.addView(warning);
    }

    static String category(Context context, String category) {
        if ("telefon".equals(category)) return t(context, "phone");
        if ("phm".equals(category)) return t(context, "fuel");
        if ("vypis".equals(category)) return t(context, "bank");
        return t(context, "other");
    }

    static String t(Context context, String key) {
        return BillingText.t(context, "ex_" + key);
    }

    private static EditText field(Context context, String hint, int inputType) {
        EditText field = new EditText(context);
        field.setHint(hint);
        field.setInputType(inputType);
        field.setSingleLine(true);
        return field;
    }

    private static void addExclusionRow(Activity activity, LinearLayout container,
                                        List<EditText> fields, String value) {
        LinearLayout row = AppUi.horizontal(activity);
        EditText field = field(activity, t(activity, "excluded_hint"),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        field.setText(value);
        fields.add(field);
        row.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        Button remove = new Button(activity);
        remove.setText("−");
        remove.setContentDescription(t(activity, "remove_exclusion"));
        remove.setOnClickListener(view -> {
            fields.remove(field);
            container.removeView(row);
        });
        row.addView(remove);
        container.addView(row);
    }

    interface Callback {
        void saved(Expense expense);
        void discarded();
    }
}
