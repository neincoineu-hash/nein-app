package eu.neincoin.app.billing.overview;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.invoice.Invoice;
import eu.neincoin.app.billing.invoice.InvoiceListActivity;
import eu.neincoin.app.billing.invoice.InvoiceStore;
import eu.neincoin.app.billing.invoice.PaymentStatus;
import eu.neincoin.app.billing.settings.BillingFormat;

public final class OverviewInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(this);
            result.putString("result", "Shared payment statuses, business overview and invoice navigation passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Instrumentation instrumentation) throws Exception {
        Context context = instrumentation.getTargetContext();
        int year = LocalDate.now().getYear();
        android.content.SharedPreferences lockPreferences = context.getSharedPreferences(
                "nein-biometric-lock", Context.MODE_PRIVATE);
        java.util.Map<String, ?> lockBackup = new java.util.HashMap<>(lockPreferences.getAll());
        lockPreferences.edit().putBoolean("scope-0", false).putBoolean("scope-1", false).apply();
        Employer employer = new Employer();
        employer.name = "Overview payment fixture";
        employer.country = "SK";
        List<Invoice> invoices = new ArrayList<>();
        Activity overview = null;
        Activity list = null;
        Instrumentation.ActivityMonitor monitor = null;
        try {
            InvoiceStore.saveEmployer(context, employer);
            invoices.add(saveInvoice(context, employer, year, 0, "100.10", false));
            invoices.add(saveInvoice(context, employer, year, 1, "200.20", false));
            invoices.add(saveInvoice(context, employer, year, 2, "300.30", true));
            invoices.add(saveInvoice(context, employer, year, 3, "400.40", true));
            invoices.add(saveInvoice(context, employer, year, 4, "500.50", false));
            ContentValues verified = new ContentValues();
            verified.put("paid", 1);
            verified.put("paymentSignature", "overview-verified-" + System.nanoTime());
            verified.put("paidAt", System.currentTimeMillis());
            BillingDb.get(context).db().update("invoices", verified, "id=?",
                    new String[]{String.valueOf(invoices.get(0).id)});
            invoices.set(1, InvoiceStore.markManualPaid(context, invoices.get(1).id));

            OverviewStore.Snapshot snapshot = OverviewStore.load(BillingDb.get(context).db(), year,
                    LocalDate.now());
            check(new BigDecimal("1501.50").compareTo(snapshot.summary.invoiced()) == 0,
                    "Overview changed the original invoiced total");
            check(new BigDecimal("300.30").compareTo(snapshot.payments.received()) == 0,
                    "Wrong verified and manual received total");
            check(new BigDecimal("1201.20").compareTo(snapshot.payments.outstanding()) == 0,
                    "Wrong outstanding total");
            for (PaymentStatus status : PaymentStatus.values()) {
                check(snapshot.payments.count(status) == 1, "Wrong status count for " + status);
            }

            overview = instrumentation.startActivitySync(new Intent(context, OverviewActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            instrumentation.waitForIdleSync();
            check(overview != null, "Overview did not open");
            View received = findByTag(overview, "payment-received");
            View outstanding = findByTag(overview, "payment-outstanding");
            check(received != null && visibleText(received).contains(
                            BillingFormat.money(overview, new BigDecimal("300.30"), snapshot.currency)),
                    "Overview does not show received total");
            check(outstanding != null && visibleText(outstanding).contains(
                            BillingFormat.money(overview, new BigDecimal("1201.20"), snapshot.currency)),
                    "Overview does not show outstanding total");

            View summary = findByTag(overview, "payment-summary");
            check(summary != null && summary.isClickable(), "Payment summary is not linked to invoices");
            monitor = instrumentation.addMonitor(InvoiceListActivity.class.getName(), null, false);
            View clickable = summary;
            instrumentation.runOnMainSync(clickable::performClick);
            list = instrumentation.waitForMonitorWithTimeout(monitor, 5000);
            check(list != null, "Payment summary did not open the existing invoice list");
        } finally {
            if (list != null) instrumentation.runOnMainSync(list::finish);
            if (monitor != null) instrumentation.removeMonitor(monitor);
            if (overview != null) instrumentation.runOnMainSync(overview::finish);
            for (Invoice invoice : invoices) {
                if (invoice.id != 0) InvoiceStore.deleteInvoice(context, invoice);
            }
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

    private static Invoice saveInvoice(Context context, Employer employer, int year, int index,
                                       String amount, boolean crypto) throws Exception {
        Invoice invoice = new Invoice();
        invoice.number = "OV-" + System.nanoTime() + "-" + index + "/" + year;
        invoice.issueDate = "1.1." + year;
        invoice.dueDate = index == 2 ? "1.1.2020" : "31.12.2099";
        invoice.employerId = employer.id;
        invoice.project = "Overview fixture " + index;
        invoice.amount = new BigDecimal(amount);
        if (crypto) {
            invoice.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            invoice.cryptoAmount = "1";
        }
        InvoiceStore.saveInvoice(context, invoice, false);
        return invoice;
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

    private static String visibleText(View view) {
        StringBuilder result = new StringBuilder();
        if (view instanceof TextView) result.append(((TextView) view).getText()).append('\n');
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                result.append(visibleText(group.getChildAt(index)));
            }
        }
        return result.toString();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
