package eu.neincoin.app.billing.invoice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class InvoiceRecurrenceTest {
    @Test public void duplicateResetsPaymentAndDocumentButKeepsBusinessData() {
        Invoice source = new Invoice();
        source.id = 42;
        source.number = "5/2026";
        source.year = 2026;
        source.employerId = 7;
        source.project = "Project";
        source.description = "Work";
        source.place = "Bratislava";
        source.dateFrom = "1.1.2026";
        source.dateTo = "5.1.2026";
        source.amount = new BigDecimal("123.45");
        source.vatRate = BigDecimal.ZERO;
        source.vatCategory = "E";
        source.pdfPath = "faktury/old.pdf";
        source.cryptoRecipient = "recipient";
        source.cryptoAsset = "NEIN";
        source.cryptoAmount = "12.5";
        source.cryptoRate = "0.02";
        source.cryptoRateCurrency = "EUR";
        source.cryptoRateSource = "source";
        source.cryptoRateAt = 100;
        source.paymentReference = "old-reference";
        source.paid = true;
        source.paymentSignature = "signature";
        source.paidAt = 99;

        Invoice duplicate = InvoiceRecurrence.duplicate(source, LocalDate.of(2027, 1, 15), 21);

        assertEquals(0, duplicate.id);
        assertEquals("", duplicate.number);
        assertEquals(2027, duplicate.year);
        assertEquals("15.1.2027", duplicate.issueDate);
        assertEquals("5.2.2027", duplicate.dueDate);
        assertEquals(7, duplicate.employerId);
        assertEquals("Project", duplicate.project);
        assertEquals("Work", duplicate.description);
        assertEquals("Bratislava", duplicate.place);
        assertEquals("1.1.2026", duplicate.dateFrom);
        assertEquals("5.1.2026", duplicate.dateTo);
        assertEquals(source.amount, duplicate.amount);
        assertEquals(source.vatRate, duplicate.vatRate);
        assertEquals(source.vatCategory, duplicate.vatCategory);
        assertEquals("recipient", duplicate.cryptoRecipient);
        assertEquals("NEIN", duplicate.cryptoAsset);
        assertEquals("12.5", duplicate.cryptoAmount);
        assertEquals("", duplicate.pdfPath);
        assertEquals("", duplicate.cryptoRate);
        assertEquals("", duplicate.cryptoRateCurrency);
        assertEquals("", duplicate.cryptoRateSource);
        assertEquals(0, duplicate.cryptoRateAt);
        assertEquals("", duplicate.paymentReference);
        assertFalse(duplicate.paid);
        assertEquals("", duplicate.paymentSignature);
        assertEquals(0, duplicate.paidAt);
    }

    @Test public void overdueOnlyUnpaidInvoiceBeforeToday() {
        Invoice invoice = new Invoice();
        invoice.dueDate = "31.12.2026";
        assertTrue(InvoiceRecurrence.isOverdue(invoice, LocalDate.of(2027, 1, 1)));
        assertFalse(InvoiceRecurrence.isOverdue(invoice, LocalDate.of(2026, 12, 31)));
        invoice.paid = true;
        assertFalse(InvoiceRecurrence.isOverdue(invoice, LocalDate.of(2027, 1, 1)));
    }

    @Test public void overdueRejectsInvalidDate() {
        Invoice invoice = new Invoice();
        invoice.dueDate = "not-a-date";
        assertFalse(InvoiceRecurrence.isOverdue(invoice, LocalDate.of(2027, 1, 1)));
    }
}
