package eu.neincoin.app.billing.employer;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.R;
import eu.neincoin.app.billing.invoice.InvoiceStore;
import eu.neincoin.app.billing.invoice.InvoiceText;
import eu.neincoin.app.billing.ui.BillingActivity;

public final class EmployersActivity extends BillingActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setScreen(InvoiceText.t(this, "nav_employers"));
        addTopAction(R.drawable.invoice_ic_add, InvoiceText.t(this, "emp_add"),
                () -> startActivity(new Intent(this, EmployerEditActivity.class)));
    }

    @Override protected void onResume() {
        super.onResume();
        rebuild();
    }

    private void rebuild() {
        content.removeAllViews();
        List<Employer> employers = InvoiceStore.employers(this);
        List<Employer> archived = InvoiceStore.archivedEmployers(this);
        if (employers.isEmpty() && archived.isEmpty()) {
            TextView empty = muted(InvoiceText.t(this, "emp_none"));
            empty.setPadding(0, AppUi.dp(this, 24), 0, 0);
            content.addView(empty);
            return;
        }
        for (Employer employer : employers) addEmployer(employer, false);
        if (!archived.isEmpty()) {
            TextView heading = heading(InvoiceText.t(this, "emp_archived"));
            heading.setTag("employer-archived-heading");
            content.addView(heading);
            for (Employer employer : archived) addEmployer(employer, true);
        }
    }

    private void addEmployer(Employer employer, boolean archived) {
        LinearLayout row = row();
        row.setTag("employer-row");
        row.setPadding(0, AppUi.dp(this, 8), 0, AppUi.dp(this, 8));
        LinearLayout labels = AppUi.vertical(this);
        labels.setPadding(AppUi.dp(this, 8), 0, AppUi.dp(this, 8), 0);
        TextView name = text(employer.name, 18);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        labels.addView(name);
        labels.addView(muted(InvoiceText.f(this, "emp_line", employer.street, employer.city, employer.ico)));
        if (!employer.email.isEmpty()) labels.addView(muted(employer.email));
        labels.addView(muted(InvoiceText.f(this, "emp_due_value", employer.dueDays)));
        if (employer.reverseCharge) labels.addView(muted(InvoiceText.t(this, "emp_rc")));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageButton action = AppUi.iconButton(this, archived
                        ? R.drawable.invoice_ic_add : R.drawable.invoice_ic_delete,
                InvoiceText.t(this, archived ? "emp_restore" : "emp_archive"));
        action.setTag(archived ? "employer-restore" : "employer-archive");
        action.setOnClickListener(view -> {
            if (archived) restore(employer);
            else confirmArchive(employer);
        });
        row.addView(action);
        if (!archived) row.setOnClickListener(view -> edit(employer.id));
        content.addView(row);
    }

    private void edit(long id) {
        startActivity(new Intent(this, EmployerEditActivity.class)
                .putExtra(EmployerEditActivity.EXTRA_EMPLOYER_ID, id));
    }

    private void confirmArchive(Employer employer) {
        int count = InvoiceStore.invoiceCount(this, employer.id);
        confirm(InvoiceText.f(this, "emp_archive_q", employer.name),
                InvoiceText.f(this, "emp_archive_msg", count), () -> {
                    InvoiceStore.archiveEmployer(this, employer.id);
                    rebuild();
                });
    }

    private void restore(Employer employer) {
        InvoiceStore.restoreEmployer(this, employer.id);
        rebuild();
    }
}
