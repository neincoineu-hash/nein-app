package eu.neincoin.app.billing.invoice;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;

import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.settings.BillingFormat;

public final class InvoiceUblExport {
    private InvoiceUblExport() {}

    public static File create(Context context, Invoice invoice, Employer employer)
            throws InvoiceUbl.ValidationException, IOException {
        byte[] xml = InvoiceUbl.generate(invoice, employer, InvoiceStore.supplier(context),
                BillingFormat.currencyCode(invoice.currency));
        int year = InvoiceStore.parseDate(invoice.issueDate).getYear();
        File directory = new File(BillingFiles.root(context), "faktury/" + year);
        File output = new File(directory, "faktura_" + safeName(invoice.number) + ".xml");
        try (ByteArrayInputStream input = new ByteArrayInputStream(xml)) {
            BillingFiles.writeEncrypted(context, input, output);
        }
        return output;
    }

    private static String safeName(String value) {
        String safe = value.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isEmpty() ? "invoice" : safe;
    }
}
