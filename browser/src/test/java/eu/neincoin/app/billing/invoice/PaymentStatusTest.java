package eu.neincoin.app.billing.invoice;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class PaymentStatusTest {
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 15);

    @Test public void verifiedPaymentHasHighestPrecedence() {
        Invoice invoice = invoice("1.1.2020", true);
        invoice.paid = true;
        invoice.paymentSignature = "finalized-signature";
        assertEquals(PaymentStatus.VERIFIED, PaymentStatus.of(invoice, TODAY));
    }

    @Test public void manualPaymentPrecedesOverdueAndCryptoRequest() {
        Invoice invoice = invoice("1.1.2020", true);
        invoice.paid = true;
        invoice.paymentSignature = "";
        assertEquals(PaymentStatus.MANUAL, PaymentStatus.of(invoice, TODAY));
    }

    @Test public void overduePrecedesPendingCryptoRequest() {
        Invoice invoice = invoice("1.1.2020", true);
        assertEquals(PaymentStatus.OVERDUE, PaymentStatus.of(invoice, TODAY));
    }

    @Test public void configuredCryptoRequestIsPendingUntilDueDate() {
        Invoice invoice = invoice("31.1.2027", true);
        assertEquals(PaymentStatus.PENDING, PaymentStatus.of(invoice, TODAY));
    }

    @Test public void invoiceWithoutPaymentRequestIsUnpaid() {
        Invoice invoice = invoice("31.1.2027", false);
        assertEquals(PaymentStatus.UNPAID, PaymentStatus.of(invoice, TODAY));
        assertEquals(PaymentStatus.UNPAID, PaymentStatus.of(null, TODAY));
    }

    private static Invoice invoice(String dueDate, boolean crypto) {
        Invoice invoice = new Invoice();
        invoice.amount = new BigDecimal("10.00");
        invoice.dueDate = dueDate;
        if (crypto) {
            invoice.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            invoice.cryptoAmount = "1.25";
            invoice.paymentReference = "11111111111111111111111111111111";
        }
        return invoice;
    }
}
