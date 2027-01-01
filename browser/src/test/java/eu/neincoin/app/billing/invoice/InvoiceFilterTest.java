package eu.neincoin.app.billing.invoice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class InvoiceFilterTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private final List<Invoice> invoices = new ArrayList<>();
    private final Map<Long, String> employerNames = new HashMap<>();
    private Invoice first;
    private Invoice second;
    private Invoice previousYear;

    @Before public void setUp() {
        first = invoice(1, 2026, "FV-1/2026", "Alpha Web", "Consulting", 10,
                "15.1.2026", "31.12.2099");
        second = invoice(2, 2026, "FV-2/2026", "Beta Shop", "Development", 20,
                "20.2.2026", "28.2.2026");
        second.paid = true;
        previousYear = invoice(3, 2025, "FV-3/2025", "Alpha Archive", "Consulting", 10,
                "15.1.2025", "31.12.2099");
        invoices.add(first);
        invoices.add(second);
        invoices.add(previousYear);
        employerNames.put(10L, "Acme Slovakia");
        employerNames.put(20L, "Beta Client");
    }

    @Test public void searchMatchesNumberProjectDescriptionAndClientCaseInsensitively() {
        assertEquals(List.of(first), filter("fv-1/2026", null, null, null));
        assertEquals(List.of(first), filter("ALPHA WEB", null, null, null));
        assertEquals(List.of(first), filter("consult", null, null, null));
        assertEquals(List.of(first), filter("acme", null, null, null));
        assertEquals(List.of(second), filter("beta client", null, null, null));
    }

    @Test public void filteringAlwaysKeepsSelectedYearAndUsesPaymentStatus() {
        assertEquals(List.of(first, second), filter("", null, null, null));
        assertEquals(List.of(second), filter("", PaymentStatus.MANUAL, null, null));
        assertEquals(List.of(first), filter("", PaymentStatus.UNPAID, null, null));
        assertTrue(filter("archive", null, null, null).isEmpty());
    }

    @Test public void issueDateRangeIsInclusiveAndRejectsInvalidStoredDates() {
        Invoice invalid = invoice(4, 2026, "FV-4/2026", "Invalid", "Date", 10,
                "not-a-date", "31.12.2099");
        invoices.add(invalid);

        assertEquals(List.of(first, second), filter("", null,
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 20)));
        assertEquals(List.of(second), filter("", null,
                LocalDate.of(2026, 1, 16), null));
        assertEquals(List.of(first, second, invalid), filter("", null, null, null));
        assertTrue(filter("", null, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1)).isEmpty());
    }

    @Test public void combinesQueryStatusAndDateWithoutChangingSourceOrder() {
        List<Invoice> result = filter("BETA", PaymentStatus.MANUAL,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28));

        assertEquals(List.of(second), result);
        assertEquals(List.of(first, second, previousYear), invoices);
    }

    private List<Invoice> filter(String query, PaymentStatus status,
                                 LocalDate dateFrom, LocalDate dateTo) {
        return InvoiceFilter.filter(invoices, employerNames, 2026, query, status, TODAY, dateFrom, dateTo);
    }

    private static Invoice invoice(long id, int year, String number, String project, String description,
                                   long employerId, String issueDate, String dueDate) {
        Invoice invoice = new Invoice();
        invoice.id = id;
        invoice.year = year;
        invoice.number = number;
        invoice.project = project;
        invoice.description = description;
        invoice.employerId = employerId;
        invoice.issueDate = issueDate;
        invoice.dueDate = dueDate;
        return invoice;
    }
}
