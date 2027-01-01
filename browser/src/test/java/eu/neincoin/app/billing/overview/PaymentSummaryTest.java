package eu.neincoin.app.billing.overview;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;

import eu.neincoin.app.billing.invoice.Invoice;
import eu.neincoin.app.billing.invoice.PaymentStatus;

public final class PaymentSummaryTest {
    @Test public void aggregatesEveryStatusWithSameResolver() {
        LocalDate today = LocalDate.of(2027, 1, 15);
        Invoice verified = invoice("100.10", "1.1.2020", false);
        verified.paid = true;
        verified.paymentSignature = "verified";
        Invoice manual = invoice("200.20", "1.1.2020", false);
        manual.paid = true;
        Invoice overdue = invoice("300.30", "1.1.2020", true);
        Invoice pending = invoice("400.40", "31.1.2027", true);
        Invoice unpaid = invoice("500.50", "31.1.2027", false);

        PaymentSummary summary = PaymentSummary.from(
                Arrays.asList(verified, manual, overdue, pending, unpaid), today);

        assertEquals(new BigDecimal("300.30"), summary.received());
        assertEquals(new BigDecimal("1201.20"), summary.outstanding());
        assertEquals(1, summary.count(PaymentStatus.VERIFIED));
        assertEquals(1, summary.count(PaymentStatus.MANUAL));
        assertEquals(1, summary.count(PaymentStatus.OVERDUE));
        assertEquals(1, summary.count(PaymentStatus.PENDING));
        assertEquals(1, summary.count(PaymentStatus.UNPAID));
        assertEquals(new BigDecimal("100.10"), summary.amount(PaymentStatus.VERIFIED));
        assertEquals(new BigDecimal("200.20"), summary.amount(PaymentStatus.MANUAL));
        assertEquals(new BigDecimal("300.30"), summary.amount(PaymentStatus.OVERDUE));
        assertEquals(new BigDecimal("400.40"), summary.amount(PaymentStatus.PENDING));
        assertEquals(new BigDecimal("500.50"), summary.amount(PaymentStatus.UNPAID));
    }

    @Test public void selectedCurrencyIncludesOnlyMatchingInvoices() {
        LocalDate today = LocalDate.of(2027, 1, 15);
        Invoice eur = invoice("100.00", "31.1.2027", false);
        eur.currency = "EUR";
        Invoice usd = invoice("40.00", "31.1.2027", false);
        usd.currency = "USD";
        Invoice secondUsd = invoice("5.00", "31.1.2027", false);
        secondUsd.currency = "usd";

        PaymentSummary summary = PaymentSummary.from(Arrays.asList(eur, usd, secondUsd), today, "USD");

        assertEquals(new BigDecimal("45.00"), summary.outstanding());
        assertEquals(2, summary.count(PaymentStatus.UNPAID));
        assertEquals(0, summary.count(PaymentStatus.MANUAL));
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> PaymentSummary.from(Arrays.asList(eur, usd), today));
    }

    @Test public void emptyAndNullInputsProduceZeroSummary() {
        PaymentSummary summary = PaymentSummary.from(null, LocalDate.now());
        assertEquals(BigDecimal.ZERO, summary.received());
        assertEquals(BigDecimal.ZERO, summary.outstanding());
        for (PaymentStatus status : PaymentStatus.values()) {
            assertEquals(0, summary.count(status));
            assertEquals(BigDecimal.ZERO, summary.amount(status));
        }
    }

    private static Invoice invoice(String amount, String dueDate, boolean crypto) {
        Invoice invoice = new Invoice();
        invoice.amount = new BigDecimal(amount);
        invoice.dueDate = dueDate;
        if (crypto) {
            invoice.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            invoice.cryptoAmount = "1";
            invoice.paymentReference = "11111111111111111111111111111111";
        }
        return invoice;
    }
}
