package eu.neincoin.app.billing.invoice;

import java.time.LocalDate;

public final class InvoiceRecurrence {
    private InvoiceRecurrence() {}

    public static Invoice duplicate(Invoice source, LocalDate issueDate, int dueDays) {
        Invoice duplicate = new Invoice();
        duplicate.number = "";
        duplicate.year = issueDate.getYear();
        duplicate.issueDate = InvoiceStore.formatDate(issueDate);
        duplicate.dueDate = InvoiceStore.formatDate(issueDate.plusDays(dueDays));
        duplicate.employerId = source.employerId;
        duplicate.project = source.project;
        duplicate.description = source.description;
        duplicate.place = source.place;
        duplicate.dateFrom = source.dateFrom;
        duplicate.dateTo = source.dateTo;
        duplicate.amount = source.amount;
        duplicate.currency = source.currency;
        duplicate.vatRate = source.vatRate;
        duplicate.vatCategory = source.vatCategory;
        duplicate.cryptoRecipient = source.cryptoRecipient;
        duplicate.cryptoAsset = source.cryptoAsset;
        duplicate.cryptoAmount = source.cryptoAmount;
        return duplicate;
    }

    public static boolean isOverdue(Invoice invoice, LocalDate today) {
        if (invoice == null || invoice.paid) return false;
        try {
            return InvoiceStore.parseDate(invoice.dueDate).isBefore(today);
        } catch (RuntimeException error) {
            return false;
        }
    }
}
