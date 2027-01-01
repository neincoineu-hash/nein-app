package eu.neincoin.app.billing.work;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

public final class WorkTotals {
    private WorkTotals() {}

    public static BigDecimal forMonth(Map<String, BigDecimal> days, int year, int month) {
        String prefix = String.format(Locale.ROOT, "%04d-%02d-", year, month);
        return matching(days, prefix);
    }

    public static BigDecimal forYear(Map<String, BigDecimal> days, int year) {
        String prefix = String.format(Locale.ROOT, "%04d-", year);
        return matching(days, prefix);
    }

    public static int mondayFirstOffset(LocalDate firstOfMonth) {
        return firstOfMonth.getDayOfWeek().getValue() - 1;
    }

    public static String dateKey(int year, int month, int day) {
        return LocalDate.of(year, month, day).toString();
    }

    public static boolean isDateKey(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
        try {
            LocalDate.parse(value);
            return true;
        } catch (DateTimeException error) {
            return false;
        }
    }

    private static BigDecimal matching(Map<String, BigDecimal> days, String prefix) {
        BigDecimal total = BigDecimal.ZERO;
        if (days == null) return total;
        for (Map.Entry<String, BigDecimal> entry : days.entrySet()) {
            if (entry.getKey() != null && entry.getKey().startsWith(prefix)
                    && isDateKey(entry.getKey()) && entry.getValue() != null) {
                total = total.add(entry.getValue());
            }
        }
        return total;
    }
}
