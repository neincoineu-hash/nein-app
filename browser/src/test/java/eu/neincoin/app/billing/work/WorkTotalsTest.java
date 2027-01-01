package eu.neincoin.app.billing.work;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class WorkTotalsTest {
    @Test public void monthlyAndYearlyTotalsUseOnlyMatchingIsoDates() {
        Map<String, BigDecimal> days = new LinkedHashMap<>();
        days.put("2026-01-05", decimal("8.50"));
        days.put("2026-01-31", decimal("7.25"));
        days.put("2026-02-01", decimal("4"));
        days.put("2025-12-31", decimal("10"));
        days.put("2027-01-01", decimal("10"));
        days.put("2026-02-30", decimal("100"));
        days.put("2026-1-05", decimal("100"));

        assertEquals(decimal("15.75"), WorkTotals.forMonth(days, 2026, 1));
        assertEquals(decimal("4"), WorkTotals.forMonth(days, 2026, 2));
        assertEquals(decimal("19.75"), WorkTotals.forYear(days, 2026));
        assertEquals(decimal("0"), WorkTotals.forMonth(days, 2026, 3));
    }

    @Test public void calendarOffsetIsMondayFirstForEveryWeekday() {
        assertEquals(0, WorkTotals.mondayFirstOffset(LocalDate.of(2026, 6, 1)));
        assertEquals(6, WorkTotals.mondayFirstOffset(LocalDate.of(2026, 2, 1)));
        assertEquals(2, WorkTotals.mondayFirstOffset(LocalDate.of(2026, 4, 1)));
    }

    @Test public void dateKeysAreValidatedAndPaddedByLocalDate() {
        assertEquals("2028-02-29", WorkTotals.dateKey(2028, 2, 29));
        assertTrue(WorkTotals.isDateKey("2028-02-29"));
        assertFalse(WorkTotals.isDateKey("2027-02-29"));
        assertFalse(WorkTotals.isDateKey("not-a-date"));
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
