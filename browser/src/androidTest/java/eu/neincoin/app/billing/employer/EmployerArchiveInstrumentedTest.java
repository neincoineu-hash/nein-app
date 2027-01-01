package eu.neincoin.app.billing.employer;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import java.math.BigDecimal;

import eu.neincoin.app.billing.invoice.Invoice;
import eu.neincoin.app.billing.invoice.InvoiceStore;

public final class EmployerArchiveInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(this);
            result.putString("result", "Client archive, history preservation and restore tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        android.content.SharedPreferences lockPreferences = context.getSharedPreferences(
                "nein-biometric-lock", Context.MODE_PRIVATE);
        java.util.Map<String, ?> lockBackup = new java.util.HashMap<>(lockPreferences.getAll());
        lockPreferences.edit().putBoolean("scope-0", false).putBoolean("scope-1", false).apply();
        Employer employer = new Employer();
        employer.name = "Archive fixture client";
        employer.country = "SK";
        Invoice invoice = new Invoice();
        Activity activity = null;
        try {
            InvoiceStore.saveEmployer(context, employer);
            invoice.number = "ARCHIVE-" + System.nanoTime() + "/2502";
            invoice.issueDate = "1.1.2502";
            invoice.dueDate = "15.1.2502";
            invoice.employerId = employer.id;
            invoice.project = "History must remain";
            invoice.amount = new BigDecimal("25.00");
            InvoiceStore.saveInvoice(context, invoice, false);

            InvoiceStore.archiveEmployer(context, employer.id);
            check(!contains(InvoiceStore.employers(context), employer.id),
                    "Archived client remained in active clients and new invoice choices");
            check(contains(InvoiceStore.archivedEmployers(context), employer.id),
                    "Archived client is missing from archive");
            Employer archived = InvoiceStore.employer(context, employer.id);
            check(archived != null && archived.archived && employer.name.equals(archived.name),
                    "Archiving changed client data needed by old invoices");
            Invoice unchanged = InvoiceStore.invoice(context, invoice.id);
            check(unchanged != null && unchanged.employerId == employer.id
                            && unchanged.amount.compareTo(new BigDecimal("25.00")) == 0,
                    "Archiving changed the original invoice");

            activity = instrumentation.startActivitySync(new Intent(context, EmployersActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            instrumentation.waitForIdleSync();
            check(findByTag(activity, "employer-archived-heading") != null,
                    "Archived clients section is not visible");
            View restore = findByTag(activity, "employer-restore");
            check(restore != null, "Restore action is missing");
            instrumentation.runOnMainSync(restore::performClick);
            instrumentation.waitForIdleSync();
            check(contains(InvoiceStore.employers(context), employer.id),
                    "Restore did not return client to active list and new invoice choices");
            check(!contains(InvoiceStore.archivedEmployers(context), employer.id),
                    "Restored client remained archived");
            check(InvoiceStore.invoice(context, invoice.id) != null,
                    "Restore changed invoice history");
        } finally {
            if (activity != null) instrumentation.runOnMainSync(activity::finish);
            if (invoice.id != 0) InvoiceStore.deleteInvoice(context, invoice);
            if (employer.id != 0 && InvoiceStore.invoiceCount(context, employer.id) == 0) {
                InvoiceStore.deleteEmployer(context, employer.id);
            }
            lockPreferences.edit().clear().apply();
            android.content.SharedPreferences.Editor lockEditor = lockPreferences.edit();
            for (java.util.Map.Entry<String, ?> entry : lockBackup.entrySet()) {
                if (entry.getValue() instanceof Boolean) {
                    lockEditor.putBoolean(entry.getKey(), (Boolean) entry.getValue());
                }
            }
            lockEditor.apply();
        }
    }

    private static boolean contains(java.util.List<Employer> employers, long id) {
        for (Employer employer : employers) if (employer.id == id) return true;
        return false;
    }

    private static View findByTag(Activity activity, String tag) {
        return findByTag(activity.findViewById(android.R.id.content), tag);
    }

    private static View findByTag(View view, String tag) {
        if (tag.equals(view.getTag())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                View found = findByTag(group.getChildAt(index), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
