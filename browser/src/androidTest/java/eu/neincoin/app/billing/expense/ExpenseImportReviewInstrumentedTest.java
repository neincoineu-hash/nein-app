package eu.neincoin.app.billing.expense;

import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

public final class ExpenseImportReviewInstrumentedTest {
    private ExpenseImportReviewInstrumentedTest() {}

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        ExpensesActivity activity = (ExpensesActivity) instrumentation.startActivitySync(
                new Intent(context, ExpensesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            AlertDialog incomplete = show(instrumentation, activity, new ExpenseSuggestion());
            String incompleteText = visibleText(incomplete.getWindow().getDecorView());
            check(incompleteText.contains(ExpenseEditor.t(activity, "review_title")),
                    "Import review title is missing");
            for (ExpenseReview.Field field : ExpenseReview.Field.values()) {
                check(incompleteText.contains(ExpenseEditor.t(activity, field.labelKey)),
                        "Missing field is not shown: " + field);
            }
            dismiss(instrumentation, incomplete);

            ExpenseSuggestion complete = new ExpenseSuggestion();
            complete.supplier = "O2 s.r.o.";
            complete.date = "2026-12-01";
            complete.amount = 20.0;
            complete.currency = "USD";
            AlertDialog reviewed = show(instrumentation, activity, complete);
            String completeText = visibleText(reviewed.getWindow().getDecorView());
            check(!completeText.contains(String.format(ExpenseEditor.t(activity, "review_missing"), "")),
                    "Complete import shows an unnecessary warning");
            check("USD".equals(selectedCurrency(reviewed.getWindow().getDecorView())),
                    "Detected currency is not selected in the import review");
            dismiss(instrumentation, reviewed);
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private static AlertDialog show(Instrumentation instrumentation, ExpensesActivity activity,
                                    ExpenseSuggestion suggestion) {
        final AlertDialog[] holder = new AlertDialog[1];
        instrumentation.runOnMainSync(() -> holder[0] = ExpenseEditor.showImported(activity,
                ExpensesActivity.importedExpense(suggestion, "", "", "receipt.pdf"), suggestion,
                new ExpenseEditor.Callback() {
                    @Override public void saved(Expense expense) {}
                    @Override public void discarded() {}
                }));
        return holder[0];
    }

    private static void dismiss(Instrumentation instrumentation, AlertDialog dialog) {
        instrumentation.runOnMainSync(dialog::dismiss);
    }

    private static String visibleText(View view) {
        StringBuilder result = new StringBuilder();
        if (view instanceof TextView) result.append(((TextView) view).getText());
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                if (result.length() > 0) result.append('\n');
                result.append(visibleText(group.getChildAt(index)));
            }
        }
        return result.toString();
    }

    private static String selectedCurrency(View view) {
        if (view instanceof android.widget.Spinner) {
            Object selected = ((android.widget.Spinner) view).getSelectedItem();
            return selected == null ? null : selected.toString();
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                String selected = selectedCurrency(group.getChildAt(index));
                if (selected != null) return selected;
            }
        }
        return null;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
