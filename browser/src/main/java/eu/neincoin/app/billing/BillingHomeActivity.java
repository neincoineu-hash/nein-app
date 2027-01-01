package eu.neincoin.app.billing;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import eu.neincoin.app.AppBackupActivity;
import eu.neincoin.app.AppUi;
import eu.neincoin.app.R;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.backup.BillingBackup;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.io.BillingShare;
import eu.neincoin.app.billing.document.DocumentsActivity;
import eu.neincoin.app.billing.employer.EmployersActivity;
import eu.neincoin.app.billing.expense.ExpensesActivity;
import eu.neincoin.app.billing.invoice.InvoiceListActivity;
import eu.neincoin.app.billing.overview.OverviewActivity;
import eu.neincoin.app.billing.settings.BillingSettingsActivity;
import eu.neincoin.app.billing.ui.BillingActivity;
import eu.neincoin.app.billing.ui.BillingText;
import eu.neincoin.app.billing.work.WorkLogActivity;

public final class BillingHomeActivity extends BillingActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            BillingBackup.recoverRestore(this);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Cannot recover billing restore", error);
        }
        BillingFiles.cleanupPlaintextCache(this);
        BillingShare.clear(this);
        setScreen(BillingText.t(this, "billing_title"));
        content.addView(tileRow(
                tile(R.drawable.invoice_ic_pdf, "nav_invoices", InvoiceListActivity.class),
                tile(R.drawable.ic_business, "nav_employers", EmployersActivity.class)));
        content.addView(tileRow(
                tile(R.drawable.ic_camera, "ex_title", ExpensesActivity.class),
                tile(R.drawable.ic_chart, "overview_title", OverviewActivity.class)));
        content.addView(tileRow(
                tile(R.drawable.invoice_ic_pdf, "doc_title", DocumentsActivity.class),
                tile(R.drawable.invoice_ic_calendar, "work_log_title", WorkLogActivity.class)));
        content.addView(tileRow(
                tile(R.drawable.ic_cloud_sync, "backup_title", AppBackupActivity.class),
                tile(R.drawable.ic_settings, "billing_settings_title", BillingSettingsActivity.class)));
    }

    private LinearLayout tileRow(View first, View second) {
        LinearLayout row = AppUi.horizontal(this);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.setMargins(AppUi.dp(this, 5), AppUi.dp(this, 5), AppUi.dp(this, 5), AppUi.dp(this, 5));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
        right.setMargins(AppUi.dp(this, 5), AppUi.dp(this, 5), AppUi.dp(this, 5), AppUi.dp(this, 5));
        row.addView(first, left);
        row.addView(second, right);
        return row;
    }

    private View tile(int icon, String label, Class<?> destination) {
        LinearLayout tile = AppUi.vertical(this);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(AppUi.dp(this, 12), AppUi.dp(this, 18), AppUi.dp(this, 12), AppUi.dp(this, 18));
        tile.setMinimumHeight(AppUi.dp(this, 112));
        tile.setTag(eu.neincoin.app.billing.ui.BillingStyle.CARD_TAG);
        tile.setBackground(AppUi.roundRect(ThemeStore.panel(this), ThemeStore.panel(this), this));
        ImageView image = new ImageView(this);
        image.setImageResource(icon);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        tile.addView(image, new LinearLayout.LayoutParams(AppUi.dp(this, 48), AppUi.dp(this, 48)));
        TextView title = AppUi.text(this, BillingText.t(this, label), 16, ThemeStore.text(this));
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        title.setPadding(0, AppUi.dp(this, 10), 0, 0);
        tile.addView(title);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setForeground(getDrawable(android.R.drawable.list_selector_background));
        tile.setOnClickListener(view -> startActivity(new Intent(this, destination)));
        return tile;
    }
}
