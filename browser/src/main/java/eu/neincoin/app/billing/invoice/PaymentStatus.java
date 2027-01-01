package eu.neincoin.app.billing.invoice;

import java.time.LocalDate;

public enum PaymentStatus {
    VERIFIED("inv_paid_crypto", "invoice-paid-status", ColorRole.SUCCESS),
    MANUAL("inv_paid_manual", "invoice-paid-status", ColorRole.WARNING),
    OVERDUE("inv_overdue", "invoice-overdue-status", ColorRole.ERROR),
    PENDING("inv_pending", "invoice-pending-status", ColorRole.ACCENT),
    UNPAID("inv_unpaid", "invoice-unpaid-status", ColorRole.MUTED);

    public enum ColorRole { SUCCESS, WARNING, ERROR, ACCENT, MUTED }

    private final String translationKey;
    private final String tag;
    private final ColorRole colorRole;

    PaymentStatus(String translationKey, String tag, ColorRole colorRole) {
        this.translationKey = translationKey;
        this.tag = tag;
        this.colorRole = colorRole;
    }

    public String translationKey() {
        return translationKey;
    }

    public String tag() {
        return tag;
    }

    public ColorRole colorRole() {
        return colorRole;
    }

    public static PaymentStatus of(Invoice invoice, LocalDate today) {
        if (invoice != null && invoice.isCryptoPaid()) return VERIFIED;
        if (invoice != null && invoice.paid) return MANUAL;
        if (InvoiceRecurrence.isOverdue(invoice, today)) return OVERDUE;
        if (invoice != null && invoice.hasCryptoPayment()) return PENDING;
        return UNPAID;
    }
}
