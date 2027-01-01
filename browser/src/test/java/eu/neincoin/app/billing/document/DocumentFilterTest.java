package eu.neincoin.app.billing.document;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class DocumentFilterTest {
    private final List<DocumentItem> documents = new ArrayList<>();
    private DocumentItem first;
    private DocumentItem second;
    private DocumentItem invalidDate;

    @Before public void setUp() {
        first = document(1, "Daňový doklad", "2026-01-15");
        second = document(2, "Potvrdenie o platbe", "2026-02-20");
        invalidDate = document(3, "Starý doklad", "neplatný-dátum");
        documents.add(first);
        documents.add(second);
        documents.add(invalidDate);
    }

    @Test public void searchMatchesTitleAndStoredDateCaseInsensitively() {
        assertEquals(List.of(first, invalidDate), filter("DOKLAD", null, null));
        assertEquals(List.of(second), filter("2026-02", null, null));
        assertTrue(filter("missing", null, null).isEmpty());
    }

    @Test public void emptyQueryAndDatesKeepOriginalOrderAndInvalidStoredDate() {
        assertEquals(documents, filter("  ", null, null));
    }

    @Test public void dateRangeIsInclusiveAndRejectsInvalidStoredDates() {
        assertEquals(List.of(first, second), filter("",
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 20)));
        assertEquals(List.of(second), filter("",
                LocalDate.of(2026, 1, 16), null));
        assertEquals(List.of(first), filter("",
                null, LocalDate.of(2026, 1, 31)));
        assertTrue(filter("", LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1)).isEmpty());
    }

    @Test public void combinesTextAndDateFilters() {
        assertEquals(List.of(second), filter("platbe",
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)));
        assertTrue(filter("platbe", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)).isEmpty());
    }

    private List<DocumentItem> filter(String query, LocalDate dateFrom, LocalDate dateTo) {
        return DocumentFilter.filter(documents, query, dateFrom, dateTo);
    }

    private static DocumentItem document(long id, String title, String date) {
        DocumentItem item = new DocumentItem();
        item.id = id;
        item.title = title;
        item.date = date;
        return item;
    }
}
