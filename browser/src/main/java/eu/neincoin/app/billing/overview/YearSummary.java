package eu.neincoin.app.billing.overview;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

public final class YearSummary {
    private final int elapsedMonths;
    private final BigDecimal invoiced;
    private final BigDecimal receipts;
    private final BigDecimal social;
    private final BigDecimal health;
    private final BigDecimal custom;
    private final BigDecimal contributions;
    private final BigDecimal totalExpenses;
    private final BigDecimal profit;

    private YearSummary(int elapsedMonths, BigDecimal invoiced, BigDecimal receipts,
                        BigDecimal social, BigDecimal health, BigDecimal custom) {
        this.elapsedMonths = elapsedMonths;
        this.invoiced = value(invoiced);
        this.receipts = value(receipts);
        this.social = value(social);
        this.health = value(health);
        this.custom = value(custom);
        this.contributions = this.social.add(this.health).add(this.custom);
        this.totalExpenses = this.receipts.add(this.contributions);
        this.profit = this.invoiced.subtract(this.totalExpenses);
    }

    public static YearSummary calculate(int year, int currentYear, int currentMonth,
                                        BigDecimal invoiced, BigDecimal receipts,
                                        BigDecimal socialDefault, BigDecimal healthDefault,
                                        Map<Integer, BigDecimal> socialOverrides,
                                        Map<Integer, BigDecimal> healthOverrides,
                                        List<BigDecimal> customMonthlyItems) {
        int months = elapsedMonths(year, currentYear, currentMonth);
        BigDecimal social = monthlyTotal(months, socialDefault, socialOverrides);
        BigDecimal health = monthlyTotal(months, healthDefault, healthOverrides);
        BigDecimal custom = BigDecimal.ZERO;
        if (customMonthlyItems != null) {
            for (BigDecimal item : customMonthlyItems) custom = custom.add(value(item));
        }
        custom = custom.multiply(BigDecimal.valueOf(months));
        return new YearSummary(months, invoiced, receipts, social, health, custom);
    }

    public static int elapsedMonths(int year, int currentYear, int currentMonth) {
        if (year < currentYear) return 12;
        if (year > currentYear) return 0;
        if (currentMonth < 1) return 0;
        return Math.min(currentMonth, 12);
    }

    public static BigDecimal percentage(BigDecimal amount, BigDecimal total) {
        if (total == null || total.signum() == 0) return BigDecimal.ZERO;
        return value(amount).multiply(BigDecimal.valueOf(100))
                .divide(total, 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal monthlyTotal(int months, BigDecimal defaultAmount,
                                           Map<Integer, BigDecimal> overrides) {
        BigDecimal result = BigDecimal.ZERO;
        for (int month = 1; month <= months; month++) {
            BigDecimal override = overrides == null ? null : overrides.get(month);
            result = result.add(override == null ? value(defaultAmount) : override);
        }
        return result;
    }

    private static BigDecimal value(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public int elapsedMonths() { return elapsedMonths; }
    public BigDecimal invoiced() { return invoiced; }
    public BigDecimal receipts() { return receipts; }
    public BigDecimal social() { return social; }
    public BigDecimal health() { return health; }
    public BigDecimal custom() { return custom; }
    public BigDecimal contributions() { return contributions; }
    public BigDecimal totalExpenses() { return totalExpenses; }
    public BigDecimal profit() { return profit; }
}
