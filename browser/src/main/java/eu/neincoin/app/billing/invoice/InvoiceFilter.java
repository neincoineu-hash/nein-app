package eu.neincoin.app.billing.invoice;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class InvoiceFilter {
    private InvoiceFilter() {}

    public static List<Invoice> filter(List<Invoice> invoices, Map<Long, String> employerNames,
                                       int year, String query, PaymentStatus status, LocalDate today,
                                       LocalDate dateFrom, LocalDate dateTo) {
        List<Invoice> result = new ArrayList<>();
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) return result;
        String normalizedQuery = normalize(query);
        for (Invoice invoice : invoices) {
            if (invoice == null || invoice.year != year) continue;
            if (status != null && PaymentStatus.of(invoice, today) != status) continue;
            if (!matchesQuery(invoice, employerNames, normalizedQuery)) continue;
            if (!matchesDate(invoice, dateFrom, dateTo)) continue;
            result.add(invoice);
        }
        return result;
    }

    private static boolean matchesQuery(Invoice invoice, Map<Long, String> employerNames, String query) {
        if (query.isEmpty()) return true;
        String employer = employerNames == null ? "" : employerNames.get(invoice.employerId);
        return normalize(invoice.number).contains(query)
                || normalize(invoice.project).contains(query)
                || normalize(invoice.description).contains(query)
                || normalize(employer).contains(query);
    }

    private static boolean matchesDate(Invoice invoice, LocalDate dateFrom, LocalDate dateTo) {
        if (dateFrom == null && dateTo == null) return true;
        try {
            LocalDate issueDate = InvoiceStore.parseDate(invoice.issueDate);
            return (dateFrom == null || !issueDate.isBefore(dateFrom))
                    && (dateTo == null || !issueDate.isAfter(dateTo));
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
