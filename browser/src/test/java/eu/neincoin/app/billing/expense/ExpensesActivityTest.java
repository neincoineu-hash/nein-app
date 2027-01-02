package eu.neincoin.app.billing.expense;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class ExpensesActivityTest {
    @Test public void importsKeepCategoriesDetectedByParser() {
        String[][] examples = {
                {"Mobile phone internet", "telefon"},
                {"PHM fuel", "phm"},
                {"Bank statement", "vypis"},
                {"NAY a.s.", ""}
        };
        for (String[] example : examples) {
            ExpenseSuggestion suggestion = ExpenseParser.parse(example[0]);
            Expense expense = ExpensesActivity.importedExpense(
                    suggestion, "Receipt", "2025-01-02", "receipt.pdf");
            assertEquals(example[1], expense.category);
            assertEquals("Receipt", expense.title);
            assertEquals("2025-01-02", expense.date);
            assertEquals("receipt.pdf", expense.imagePath);
        }
    }

    @Test public void importKeepsExistingCustomCategory() {
        ExpenseSuggestion suggestion = new ExpenseSuggestion();
        suggestion.category = "custom-user-category";
        Expense expense = ExpensesActivity.importedExpense(suggestion, "Receipt", "2025-01-02", "receipt.pdf");
        assertEquals("custom-user-category", expense.category);
    }

    @Test public void importKeepsDetectedCurrency() {
        ExpenseSuggestion suggestion = ExpenseParser.parse("ACME Ltd\nTotal\n20.00 USD");
        Expense expense = ExpensesActivity.importedExpense(
                suggestion, "ACME Ltd", "2026-12-01", "receipt.pdf");
        assertEquals("USD", expense.currency);
    }

    @Test public void categoryFilterDistinguishesAllFromOtherAndKnownCategories() {
        assertNull(ExpensesActivity.filteredCategory(0));
        assertEquals("", ExpensesActivity.filteredCategory(1));
        assertEquals("telefon", ExpensesActivity.filteredCategory(2));
        assertEquals("phm", ExpensesActivity.filteredCategory(3));
        assertEquals("vypis", ExpensesActivity.filteredCategory(4));
        assertNull(ExpensesActivity.filteredCategory(-1));
        assertNull(ExpensesActivity.filteredCategory(5));
    }
}
