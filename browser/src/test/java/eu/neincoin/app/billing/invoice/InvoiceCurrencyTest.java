package eu.neincoin.app.billing.invoice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class InvoiceCurrencyTest {
    @Test public void invoiceDefaultsToEurAndCurrencyInputIsValidated() {
        assertEquals("EUR", new Invoice().currency);
        assertEquals("USD", InvoiceStore.normalizeCurrency(" usd "));
        assertEquals("EUR", InvoiceStore.normalizeCurrency("€"));
        assertEquals("USD", InvoiceStore.normalizeCurrency("$"));
        assertEquals("EUR", InvoiceStore.normalizeCurrency(""));
        assertEquals("EUR", InvoiceStore.normalizeCurrency(null));
        assertEquals("EUR", InvoiceStore.normalizeCurrency("not-a-currency"));
    }

    @Test public void totalsAreCalculatedOnlyWithinOneCurrency() {
        List<Invoice> invoices = Arrays.asList(
                invoice("100.10", "EUR"), invoice("20.20", "usd"),
                invoice("2.30", "EUR"), invoice("7.00", "PLN"));

        assertEquals(new BigDecimal("102.40"), InvoiceStore.yearlyTotal(invoices, "EUR"));
        assertEquals(new BigDecimal("20.20"), InvoiceStore.yearlyTotal(invoices, "USD"));
        assertEquals(new BigDecimal("7.00"), InvoiceStore.yearlyTotal(invoices, "PLN"));
        assertEquals(new BigDecimal("0.00"), InvoiceStore.yearlyTotal(invoices, "CZK"));
        assertThrows(IllegalArgumentException.class, () -> InvoiceStore.yearlyTotal(invoices));
    }

    @Test public void groupedTotalsNeverMergeCurrenciesAndNormalizeCodes() {
        Map<String, BigDecimal> totals = InvoiceStore.yearlyTotals(Arrays.asList(
                invoice("1.10", "EUR"), invoice("2.20", "usd"), invoice("3.30", "EUR")));

        assertEquals(2, totals.size());
        assertEquals(new BigDecimal("4.40"), totals.get("EUR"));
        assertEquals(new BigDecimal("2.20"), totals.get("USD"));
    }

    @Test public void filteringUsesInvoiceCurrencyWithSafeFallback() {
        Invoice legacy = invoice("10.00", null);
        Invoice usd = invoice("20.00", "USD");

        assertEquals(Arrays.asList(legacy), InvoiceStore.invoicesForCurrency(
                Arrays.asList(legacy, usd), "EUR"));
        assertEquals(Arrays.asList(usd), InvoiceStore.invoicesForCurrency(
                Arrays.asList(legacy, usd), "usd"));
    }

    @Test public void duplicateKeepsSourceInvoiceCurrency() {
        Invoice source = invoice("42.00", "CZK");
        Invoice duplicate = InvoiceRecurrence.duplicate(source, LocalDate.of(2027, 2, 3), 14);

        assertEquals("CZK", duplicate.currency);
        assertEquals(source.amount, duplicate.amount);
    }

    private static Invoice invoice(String amount, String currency) {
        Invoice invoice = new Invoice();
        invoice.amount = new BigDecimal(amount);
        invoice.currency = currency;
        return invoice;
    }
}
