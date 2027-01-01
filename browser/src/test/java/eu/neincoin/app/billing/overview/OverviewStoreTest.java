package eu.neincoin.app.billing.overview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import eu.neincoin.app.billing.invoice.Invoice;
import eu.neincoin.app.billing.invoice.InvoiceStore;
import eu.neincoin.app.billing.invoice.PaymentStatus;

public final class OverviewStoreTest {
    @Test public void reportCurrenciesContainEveryInvoiceCurrencyWithBaseFirst() {
        List<Invoice> invoices = Arrays.asList(invoice("10", "USD"), invoice("20", "EUR"),
                invoice("30", "usd"), invoice("40", "CZK"));

        assertEquals(Arrays.asList("EUR", "USD", "CZK"), OverviewStore.currencies(invoices, "EUR"));
        assertEquals(Arrays.asList("USD", "EUR", "CZK"), OverviewStore.currencies(invoices, "USD"));
    }

    @Test public void emptyAndInvalidStoredCurrenciesUseSafeEurFallback() {
        List<Invoice> invoices = Arrays.asList(invoice("10", ""), invoice("20", "invalid"));

        assertEquals(Arrays.asList("EUR"), OverviewStore.currencies(invoices, "EUR"));
        assertEquals(2, InvoiceStore.invoicesForCurrency(invoices, "EUR").size());
    }

    @Test public void selectedCurrencyDrivesBothInvoicedAndPaymentTotals() {
        Invoice eur = invoice("100.00", "EUR");
        eur.paid = true;
        Invoice usd = invoice("25.00", "USD");
        List<Invoice> all = Arrays.asList(eur, usd);
        List<Invoice> selected = InvoiceStore.invoicesForCurrency(all, "USD");
        LocalDate today = LocalDate.of(2027, 1, 1);

        assertEquals(new BigDecimal("25.00"), InvoiceStore.yearlyTotal(selected));
        PaymentSummary payments = PaymentSummary.from(selected, today, "USD");
        assertEquals(new BigDecimal("25.00"), payments.amount(PaymentStatus.UNPAID));
        assertEquals(BigDecimal.ZERO, payments.received());
        assertEquals(0, payments.count(PaymentStatus.MANUAL));
    }

    @Test public void everyCurrencyHasItsOwnTotalsAndPaymentsAtOnce() {
        Invoice eur = invoice("800.00", "EUR");
        eur.paid = true;
        Invoice usd = invoice("500.00", "USD");
        Invoice tryInvoice = invoice("300.00", "TRY");
        LocalDate today = LocalDate.of(2027, 1, 1);

        Map<String, BigDecimal> totals = OverviewStore.invoicedTotals(
                Arrays.asList(eur, usd, tryInvoice), "EUR");
        Map<String, PaymentSummary> payments = OverviewStore.paymentSummaries(
                Arrays.asList(eur, usd, tryInvoice), today, "EUR");

        assertEquals(new BigDecimal("800.00"), totals.get("EUR"));
        assertEquals(new BigDecimal("500.00"), totals.get("USD"));
        assertEquals(new BigDecimal("300.00"), totals.get("TRY"));
        assertEquals(new BigDecimal("800.00"), payments.get("EUR").received());
        assertEquals(new BigDecimal("500.00"), payments.get("USD").outstanding());
        assertEquals(new BigDecimal("300.00"), payments.get("TRY").outstanding());
    }

    @Test public void currenciesWithoutInvoicesAreNotShown() {
        Invoice tryInvoice = invoice("300.00", "TRY");
        Map<String, BigDecimal> totals = OverviewStore.invoicedTotals(
                Arrays.asList(tryInvoice), "EUR");
        Map<String, PaymentSummary> payments = OverviewStore.paymentSummaries(
                Arrays.asList(tryInvoice), LocalDate.of(2027, 1, 1), "EUR");

        assertFalse(totals.containsKey("EUR"));
        assertFalse(payments.containsKey("EUR"));
        assertFalse(OverviewStore.invoicedTotals(null, "EUR").containsKey("EUR"));
        assertFalse(OverviewStore.paymentSummaries(null, LocalDate.now(), "EUR").containsKey("EUR"));
    }

    private static Invoice invoice(String amount, String currency) {
        Invoice invoice = new Invoice();
        invoice.amount = new BigDecimal(amount);
        invoice.currency = currency;
        invoice.dueDate = "31.12.2099";
        return invoice;
    }
}
