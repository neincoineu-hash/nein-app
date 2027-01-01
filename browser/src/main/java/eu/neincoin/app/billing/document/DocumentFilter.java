package eu.neincoin.app.billing.document;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class DocumentFilter {
    private DocumentFilter() {}

    static List<DocumentItem> filter(List<DocumentItem> documents, String query,
                                     LocalDate dateFrom, LocalDate dateTo) {
        List<DocumentItem> result = new ArrayList<>();
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) return result;
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (DocumentItem item : documents) {
            if (item == null) continue;
            String title = item.title == null ? "" : item.title.toLowerCase(Locale.ROOT);
            String date = item.date == null ? "" : item.date.toLowerCase(Locale.ROOT);
            if (!normalizedQuery.isEmpty()
                    && !title.contains(normalizedQuery) && !date.contains(normalizedQuery)) continue;
            if (!matchesDate(item.date, dateFrom, dateTo)) continue;
            result.add(item);
        }
        return result;
    }

    private static boolean matchesDate(String value, LocalDate dateFrom, LocalDate dateTo) {
        if (dateFrom == null && dateTo == null) return true;
        try {
            LocalDate date = LocalDate.parse(value == null ? "" : value.trim());
            return (dateFrom == null || !date.isBefore(dateFrom))
                    && (dateTo == null || !date.isAfter(dateTo));
        } catch (RuntimeException error) {
            return false;
        }
    }
}
