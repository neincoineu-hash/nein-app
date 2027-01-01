package eu.neincoin.app.billing.overview;

import org.junit.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public final class YearSummaryTest {
    @Test public void pastYearUsesTwelveMonthsAndIncludesCustomItems() {
        YearSummary summary = YearSummary.calculate(2024, 2026, 5,
                decimal("1000"), decimal("100"), decimal("10"), decimal("20"),
                Collections.emptyMap(), Collections.emptyMap(),
                Collections.singletonList(decimal("5")));

        assertEquals(12, summary.elapsedMonths());
        assertEquals(decimal("120"), summary.social());
        assertEquals(decimal("240"), summary.health());
        assertEquals(decimal("60"), summary.custom());
        assertEquals(decimal("420"), summary.contributions());
        assertEquals(decimal("520"), summary.totalExpenses());
        assertEquals(decimal("480"), summary.profit());
    }

    @Test public void currentYearUsesElapsedMonthsAndLatestOverrideValues() {
        Map<Integer, BigDecimal> social = new HashMap<>();
        social.put(2, decimal("12"));
        social.put(4, BigDecimal.ZERO);
        YearSummary summary = YearSummary.calculate(2026, 2026, 4,
                decimal("500.10"), decimal("50.20"), decimal("10"), decimal("5"),
                social, Collections.emptyMap(), Arrays.asList(decimal("2.50"), decimal("1.25")));

        assertEquals(4, summary.elapsedMonths());
        assertEquals(decimal("32"), summary.social());
        assertEquals(decimal("20"), summary.health());
        assertEquals(decimal("15.00"), summary.custom());
        assertEquals(decimal("67.00"), summary.contributions());
        assertEquals(decimal("382.90"), summary.profit());
    }

    @Test public void futureYearHasNoDefaultOrCustomContributions() {
        YearSummary summary = YearSummary.calculate(2027, 2026, 12,
                decimal("100"), decimal("20"), decimal("10"), decimal("15"),
                Collections.singletonMap(1, decimal("99")),
                Collections.singletonMap(1, decimal("88")),
                Collections.singletonList(decimal("7")));

        assertEquals(0, summary.elapsedMonths());
        assertEquals(decimal("0"), summary.social());
        assertEquals(decimal("0"), summary.health());
        assertEquals(decimal("0"), summary.custom());
        assertEquals(decimal("20"), summary.totalExpenses());
        assertEquals(decimal("80"), summary.profit());
    }

    @Test public void percentagesUseInvoicedAmountWithoutConversion() {
        assertEquals(decimal("25.000000"), YearSummary.percentage(decimal("25"), decimal("100")));
        assertEquals(decimal("0"), YearSummary.percentage(decimal("25"), BigDecimal.ZERO));
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
