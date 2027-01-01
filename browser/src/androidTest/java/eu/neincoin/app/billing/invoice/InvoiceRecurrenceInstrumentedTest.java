package eu.neincoin.app.billing.invoice;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;

import java.math.BigDecimal;
import java.time.LocalDate;

import eu.neincoin.app.billing.employer.Employer;

public final class InvoiceRecurrenceInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            result.putString("result", "Invoice recurrence preserves original and renews payment reference");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        Employer employer = new Employer();
        employer.name = "Recurrence fixture";
        employer.dueDays = 21;
        InvoiceStore.saveEmployer(context, employer);
        Invoice source = new Invoice();
        Invoice duplicate = null;
        try {
            source.number = "2500/2500";
            source.year = 2500;
            source.issueDate = "1.1.2500";
            source.dueDate = "1.1.2020";
            source.employerId = employer.id;
            source.description = "Repeated work";
            source.amount = new BigDecimal("99.95");
            source.pdfPath = "faktury/original.pdf";
            source.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            source.cryptoAsset = "SOL";
            source.cryptoAmount = "1.25";
            InvoiceStore.saveInvoice(context, source, false);
            String originalReference = source.paymentReference;
            check(!originalReference.isEmpty(), "Original payment reference was not created");

            duplicate = InvoiceRecurrence.duplicate(source, LocalDate.now(), employer.dueDays);
            InvoiceStore.saveInvoice(context, duplicate, false);
            Invoice original = InvoiceStore.invoice(context, source.id);
            check(original != null && original.number.equals(source.number)
                            && original.pdfPath.equals(source.pdfPath),
                    "Duplication changed the original invoice");
            check(!duplicate.paymentReference.equals(originalReference),
                    "Duplicate reused the original payment reference");
            check(!duplicate.paid && duplicate.paymentSignature.isEmpty() && duplicate.paidAt == 0
                            && duplicate.pdfPath.isEmpty(),
                    "Duplicate did not reset paid state and PDF");
            check(InvoiceRecurrence.isOverdue(original, LocalDate.now()), "Overdue invoice was not detected");
            check(!InvoiceRecurrence.isOverdue(duplicate, LocalDate.now()),
                    "Future invoice was incorrectly overdue");
        } finally {
            if (duplicate != null && duplicate.id != 0) InvoiceStore.deleteInvoice(context, duplicate);
            if (source.id != 0) InvoiceStore.deleteInvoice(context, source);
            if (InvoiceStore.invoiceCount(context, employer.id) == 0) InvoiceStore.deleteEmployer(context, employer.id);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
