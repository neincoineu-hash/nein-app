package eu.neincoin.app.billing.expense;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public final class ExpenseReviewTest {
    @Test public void completeSuggestionNeedsNoAdditionalReview() {
        ExpenseSuggestion suggestion = new ExpenseSuggestion();
        suggestion.supplier = "O2 s.r.o.";
        suggestion.date = "2026-12-01";
        suggestion.amount = 20.0;

        assertEquals(Collections.emptyList(), ExpenseReview.missing(suggestion));
    }

    @Test public void missingFieldsRemainExplicitAndAmountIsNotReplacedWithZero() {
        ExpenseSuggestion suggestion = new ExpenseSuggestion();

        assertEquals(Arrays.asList(ExpenseReview.Field.SUPPLIER, ExpenseReview.Field.DATE,
                ExpenseReview.Field.AMOUNT), ExpenseReview.missing(suggestion));
        assertEquals(null, suggestion.amount);
    }

    @Test public void zeroAmountIsAValueNotAMissingField() {
        ExpenseSuggestion suggestion = new ExpenseSuggestion();
        suggestion.supplier = "O2 s.r.o.";
        suggestion.date = "2026-12-01";
        suggestion.amount = 0.0;

        assertTrue(ExpenseReview.missing(suggestion).isEmpty());
    }
}
