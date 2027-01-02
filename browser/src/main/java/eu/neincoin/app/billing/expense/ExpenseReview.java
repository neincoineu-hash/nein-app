package eu.neincoin.app.billing.expense;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class ExpenseReview {
    enum Field {
        SUPPLIER("missing_supplier"),
        DATE("missing_date"),
        AMOUNT("missing_amount");

        final String labelKey;

        Field(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private ExpenseReview() {}

    static List<Field> missing(ExpenseSuggestion suggestion) {
        if (suggestion == null) return Collections.emptyList();
        List<Field> missing = new ArrayList<>();
        if (suggestion.supplier == null || suggestion.supplier.trim().isEmpty()) missing.add(Field.SUPPLIER);
        if (suggestion.date == null || suggestion.date.trim().isEmpty()) missing.add(Field.DATE);
        if (suggestion.amount == null) missing.add(Field.AMOUNT);
        return Collections.unmodifiableList(missing);
    }
}
