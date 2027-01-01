package eu.neincoin.app.billing.overview;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

import eu.neincoin.app.billing.invoice.Invoice;
import eu.neincoin.app.billing.invoice.InvoiceStore;
import eu.neincoin.app.billing.invoice.PaymentStatus;

public final class PaymentSummary {
    private final Map<PaymentStatus, BigDecimal> amounts = new EnumMap<>(PaymentStatus.class);
    private final Map<PaymentStatus, Integer> counts = new EnumMap<>(PaymentStatus.class);

    private PaymentSummary() {
        for (PaymentStatus status : PaymentStatus.values()) {
            amounts.put(status, BigDecimal.ZERO);
            counts.put(status, 0);
        }
    }

    public static PaymentSummary from(Iterable<Invoice> invoices, LocalDate today) {
        return from(invoices, today, null);
    }

    public static PaymentSummary from(Iterable<Invoice> invoices, LocalDate today, String currency) {
        PaymentSummary summary = new PaymentSummary();
        if (invoices == null) return summary;
        String selected = currency == null ? null : InvoiceStore.normalizeCurrency(currency);
        for (Invoice invoice : invoices) {
            String invoiceCurrency = InvoiceStore.normalizeCurrency(invoice.currency);
            if (selected == null) selected = invoiceCurrency;
            if (!selected.equals(invoiceCurrency)) {
                if (currency == null) throw new IllegalArgumentException("Cannot total different invoice currencies");
                continue;
            }
            PaymentStatus status = PaymentStatus.of(invoice, today);
            BigDecimal amount = invoice.amount == null ? BigDecimal.ZERO : invoice.amount;
            summary.amounts.put(status, summary.amounts.get(status).add(amount));
            summary.counts.put(status, summary.counts.get(status) + 1);
        }
        return summary;
    }

    public BigDecimal amount(PaymentStatus status) {
        return amounts.get(status);
    }

    public int count(PaymentStatus status) {
        return counts.get(status);
    }

    public BigDecimal received() {
        return amount(PaymentStatus.VERIFIED).add(amount(PaymentStatus.MANUAL));
    }

    public BigDecimal outstanding() {
        return amount(PaymentStatus.OVERDUE).add(amount(PaymentStatus.PENDING))
                .add(amount(PaymentStatus.UNPAID));
    }
}
