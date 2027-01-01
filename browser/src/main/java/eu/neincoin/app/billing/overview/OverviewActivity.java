package eu.neincoin.app.billing.overview;

import android.app.AlertDialog;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.invoice.InvoiceListActivity;
import eu.neincoin.app.billing.invoice.PaymentStatus;
import eu.neincoin.app.billing.invoice.PaymentStatusStyle;
import eu.neincoin.app.billing.settings.BillingFormat;
import eu.neincoin.app.billing.ui.BillingActivity;
import eu.neincoin.app.billing.ui.BillingText;

public final class OverviewActivity extends BillingActivity {
    private static final int GREEN = Color.rgb(46, 160, 85);
    private static final int ORANGE = Color.rgb(239, 149, 35);
    private static final int RED = Color.rgb(218, 74, 74);
    private final java.util.Set<String> expanded = new java.util.HashSet<>();
    private int year;
    private String reportCurrency = "";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        year = savedInstanceState == null ? LocalDate.now().getYear()
                : savedInstanceState.getInt("year", LocalDate.now().getYear());
        if (savedInstanceState != null) {
            java.util.ArrayList<String> open = savedInstanceState.getStringArrayList("expanded");
            if (open != null) expanded.addAll(open);
            reportCurrency = savedInstanceState.getString("reportCurrency", "");
        }
        setScreen(t("overview_title"));
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("year", year);
        outState.putString("reportCurrency", reportCurrency);
        outState.putStringArrayList("expanded", new java.util.ArrayList<>(expanded));
        super.onSaveInstanceState(outState);
    }

    private void render() {
        SQLiteDatabase db = BillingDb.get(this).db();
        reportCurrency = BillingFormat.currency(db);
        OverviewStore.Snapshot snapshot = OverviewStore.load(db, year, LocalDate.now(), reportCurrency);
        YearSummary summary = snapshot.summary;
        content.removeAllViews();
        content.addView(yearNavigation());
        for (String currency : snapshot.currencies) {
            content.addView(paymentSection(snapshot, currency));
        }
        content.addView(totalCard(t("net_receipts"), money(summary.receipts(), snapshot.currency),
                ThemeStore.text(this)));

        content.addView(heading(t("contributions_monthly")));
        TextView hint = muted(t("contributions_hint"));
        hint.setPadding(0, 0, 0, AppUi.dp(this, 6));
        content.addView(hint);
        content.addView(insuranceCard(db, snapshot, "soc", t("social_insurance"),
                snapshot.socialDefault, snapshot.social, summary.social()));
        content.addView(insuranceCard(db, snapshot, "zdrav", t("health_insurance"),
                snapshot.healthDefault, snapshot.health, summary.health()));
        content.addView(customSection(db, snapshot));

        content.addView(heading(t("year_summary")));
        content.addView(totalCard(t("contributions_total"), money(summary.contributions(), snapshot.currency), ORANGE));
        content.addView(totalCard(t("total_expenses"), money(summary.totalExpenses(), snapshot.currency), ThemeStore.text(this)));
        content.addView(totalCard(t("net_profit"), money(summary.profit(), snapshot.currency),
                summary.profit().signum() < 0 ? RED : GREEN));
        content.addView(barChart(snapshot));
        content.addView(donutChart(snapshot));
    }

    private View yearNavigation() {
        LinearLayout row = row();
        row.setGravity(Gravity.CENTER);
        Button previous = new Button(this);
        previous.setText("‹");
        previous.setTextSize(26);
        previous.setContentDescription(t("previous_year"));
        previous.setOnClickListener(view -> { year--; render(); });
        row.addView(previous, new LinearLayout.LayoutParams(AppUi.dp(this, 64), AppUi.dp(this, 52)));
        TextView label = text(String.valueOf(year), 25);
        label.setGravity(Gravity.CENTER);
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(label, new LinearLayout.LayoutParams(0, AppUi.dp(this, 52), 1));
        Button next = new Button(this);
        next.setText("›");
        next.setTextSize(26);
        next.setContentDescription(t("next_year"));
        next.setOnClickListener(view -> { year++; render(); });
        row.addView(next, new LinearLayout.LayoutParams(AppUi.dp(this, 64), AppUi.dp(this, 52)));
        return row;
    }

    private LinearLayout totalCard(String label, String amount, int color) {
        LinearLayout card = card();
        LinearLayout row = row();
        TextView title = text(label, 15);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(amount, 18);
        value.setTextColor(color);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(value);
        card.addView(row);
        return card;
    }

    private LinearLayout paymentSection(OverviewStore.Snapshot snapshot, String currency) {
        PaymentSummary payments = snapshot.paymentsByCurrency.get(currency);
        String suffix = snapshot.currency.equals(currency) ? "" : "-" + currency;
        LinearLayout section = AppUi.vertical(this);
        section.setTag("payment-summary" + suffix);
        section.setClickable(true);
        section.setFocusable(true);
        section.setContentDescription(t("payments_open"));
        section.setOnClickListener(view -> openInvoices(null, currency));

        LinearLayout card = card();
        TextView heading = text(t("payments_title") + " · " + currency, 17);
        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(heading);
        card.addView(paymentLine(t("invoiced_total"),
                money(snapshot.invoicedByCurrency.get(currency), currency), GREEN, ""));
        card.addView(paymentLine(t("payments_received"), money(payments.received(), currency), GREEN,
                "payment-received" + suffix));
        card.addView(paymentLine(t("payments_outstanding"), money(payments.outstanding(), currency), ORANGE,
                "payment-outstanding" + suffix));
        section.addView(card);
        return section;
    }

    private LinearLayout paymentLine(String label, String amount, int color, String tag) {
        LinearLayout row = row();
        row.setTag(tag);
        row.setPadding(0, AppUi.dp(this, 10), 0, 0);
        TextView title = text(label, 15);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(amount, 18);
        value.setTextColor(color);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(value);
        return row;
    }

    private void openInvoices(PaymentStatus status, String currency) {
        android.content.Intent intent = new android.content.Intent(this, InvoiceListActivity.class)
                .putExtra(InvoiceListActivity.EXTRA_YEAR, year)
                .putExtra(InvoiceListActivity.EXTRA_CURRENCY, currency);
        if (status != null) intent.putExtra(InvoiceListActivity.EXTRA_PAYMENT_STATUS, status.name());
        startActivity(intent);
    }

    private LinearLayout insuranceCard(SQLiteDatabase db, OverviewStore.Snapshot snapshot,
                                       String type, String label, BigDecimal defaultAmount,
                                       Map<Integer, BigDecimal> overrides, BigDecimal total) {
        LinearLayout card = card();
        LinearLayout header = row();
        header.setPadding(0, 0, 0, AppUi.dp(this, 6));
        TextView arrow = text(expanded.contains(type) ? "▾" : "▸", 20);
        arrow.setContentDescription(label);
        header.addView(arrow, new LinearLayout.LayoutParams(AppUi.dp(this, 36), AppUi.dp(this, 48)));
        LinearLayout labels = AppUi.vertical(this);
        TextView title = text(label, 17);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        labels.addView(title);
        labels.addView(muted(format("paid_total", money(total, snapshot.currency))));
        header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(header);

        LinearLayout details = AppUi.vertical(this);
        details.setVisibility(expanded.contains(type) ? View.VISIBLE : View.GONE);
        details.addView(button(format("default_monthly_value", money(defaultAmount, snapshot.currency)),
                view -> editDefault(db, type, label, defaultAmount)));
        GridLayout months = new GridLayout(this);
        months.setColumnCount(3);
        for (int month = 1; month <= 12; month++) {
            boolean active = month <= snapshot.summary.elapsedMonths();
            BigDecimal value = overrides.containsKey(month) ? overrides.get(month) : defaultAmount;
            Button monthButton = new Button(this);
            monthButton.setAllCaps(false);
            monthButton.setTextSize(10);
            monthButton.setText(month + ".\n" + money(active ? value : BigDecimal.ZERO, snapshot.currency));
            monthButton.setEnabled(active);
            if (overrides.containsKey(month)) monthButton.setTextColor(ThemeStore.accent(this));
            int selectedMonth = month;
            monthButton.setOnClickListener(view -> editMonth(db, type, selectedMonth, value,
                    overrides.containsKey(selectedMonth), snapshot.currency));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = AppUi.dp(this, 66);
            params.setMargins(AppUi.dp(this, 2), AppUi.dp(this, 2), AppUi.dp(this, 2), AppUi.dp(this, 2));
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1, 1f);
            months.addView(monthButton, params);
        }
        details.addView(months, new LinearLayout.LayoutParams(-1, -2));
        card.addView(details);
        header.setOnClickListener(view -> {
            if (expanded.contains(type)) expanded.remove(type);
            else expanded.add(type);
            details.setVisibility(expanded.contains(type) ? View.VISIBLE : View.GONE);
            arrow.setText(expanded.contains(type) ? "▾" : "▸");
        });
        return card;
    }

    private LinearLayout customSection(SQLiteDatabase db, OverviewStore.Snapshot snapshot) {
        LinearLayout section = AppUi.vertical(this);
        section.addView(button(t("add_custom_item"), view -> editCustom(db, null, snapshot.currency)));
        for (OverviewStore.CustomItem item : snapshot.custom) {
            LinearLayout card = card();
            TextView name = text(item.name, 16);
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            card.addView(name);
            BigDecimal total = item.amount.multiply(BigDecimal.valueOf(snapshot.summary.elapsedMonths()));
            card.addView(muted(format("monthly_times", money(item.amount, snapshot.currency),
                    String.valueOf(snapshot.summary.elapsedMonths()), money(total, snapshot.currency))));
            LinearLayout actions = row();
            actions.addView(button(t("edit"), view -> editCustom(db, item, snapshot.currency)),
                    new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
            actions.addView(button(t("delete"), view -> confirm(t("delete_custom_title"),
                    format("delete_custom_message", item.name),
                    () -> { OverviewStore.deleteCustom(db, item.id); render(); })),
                    new LinearLayout.LayoutParams(0, AppUi.dp(this, 48), 1));
            card.addView(actions);
            section.addView(card);
        }
        return section;
    }

    private LinearLayout barChart(OverviewStore.Snapshot snapshot) {
        YearSummary summary = snapshot.summary;
        LinearLayout card = card();
        TextView title = text(t("year_chart"), 17);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(title);
        YearBarChartView chart = new YearBarChartView(this);
        String[] labels = {t("income"), t("contributions"), t("receipts")};
        String[] amounts = {money(summary.invoiced(), snapshot.currency),
                money(summary.contributions(), snapshot.currency), money(summary.receipts(), snapshot.currency)};
        chart.setData(new BigDecimal[]{summary.invoiced(), summary.contributions(), summary.receipts()},
                amounts, labels, t("year_chart") + ": " + String.join(", ", amounts));
        card.addView(chart, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 230)));
        return card;
    }

    private LinearLayout donutChart(OverviewStore.Snapshot snapshot) {
        YearSummary summary = snapshot.summary;
        LinearLayout card = card();
        TextView title = text(format("income_value", money(summary.invoiced(), snapshot.currency)), 17);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(title);
        YearDonutChartView chart = new YearDonutChartView(this);
        chart.setData(summary.profit(), summary.receipts(), summary.contributions(),
                t("profit_center"), money(summary.profit(), snapshot.currency),
                t("net_profit") + ": " + money(summary.profit(), snapshot.currency));
        card.addView(chart, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 220)));
        BigDecimal visibleProfit = summary.profit().max(BigDecimal.ZERO);
        card.addView(donutLegend(GREEN, t("profit"), visibleProfit, summary.invoiced(), snapshot.currency));
        card.addView(donutLegend(RED, t("receipts"), summary.receipts(), summary.invoiced(), snapshot.currency));
        card.addView(donutLegend(ORANGE, t("contributions"), summary.contributions(), summary.invoiced(), snapshot.currency));
        return card;
    }

    private View donutLegend(int color, String label, BigDecimal amount, BigDecimal income, String currency) {
        LinearLayout row = row();
        View swatch = new View(this);
        swatch.setBackgroundColor(color);
        LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(AppUi.dp(this, 14), AppUi.dp(this, 14));
        swatchParams.setMargins(0, 0, AppUi.dp(this, 10), 0);
        row.addView(swatch, swatchParams);
        row.addView(text(label, 13), new LinearLayout.LayoutParams(0, -2, 1));
        String percentage = BillingFormat.percent(this, YearSummary.percentage(amount, income));
        TextView value = text(money(amount, currency) + " (" + percentage + " %)", 12);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(value);
        row.setPadding(0, AppUi.dp(this, 4), 0, AppUi.dp(this, 4));
        return row;
    }

    private void editDefault(SQLiteDatabase db, String type, String label, BigDecimal current) {
        EditText input = amountField(BillingFormat.currency(db));
        input.setText(current.toPlainString());
        input.setHint(t("default_monthly_amount"));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(label)
                .setMessage(t("default_monthly_hint"))
                .setView(input)
                .setNegativeButton(t("cancel"), null)
                .setPositiveButton(t("save"), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            BigDecimal value = validAmount(input);
            if (value == null) return;
            OverviewStore.setSetting(db, "soc".equals(type) ? "soc_monthly" : "zdrav_monthly", value);
            dialog.dismiss();
            render();
        }));
        dialog.show();
    }

    private void editMonth(SQLiteDatabase db, String type, int month, BigDecimal current,
                           boolean overridden, String currency) {
        EditText input = amountField(currency);
        input.setText(current.toPlainString());
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(format("amount_for_month", String.valueOf(month), String.valueOf(year)))
                .setView(input)
                .setNegativeButton(t("cancel"), null)
                .setPositiveButton(t("save"), null);
        if (overridden) builder.setNeutralButton(t("restore_default"), null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                BigDecimal value = validAmount(input);
                if (value == null) return;
                OverviewStore.setInsurance(db, type, year, month, value);
                dialog.dismiss();
                render();
            });
            if (overridden) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                OverviewStore.deleteInsurance(db, type, year, month);
                dialog.dismiss();
                render();
            });
        });
        dialog.show();
    }

    private void editCustom(SQLiteDatabase db, OverviewStore.CustomItem item, String currency) {
        LinearLayout fields = AppUi.vertical(this);
        int padding = AppUi.dp(this, 20);
        fields.setPadding(padding, 0, padding, 0);
        EditText name = field(t("custom_item_name"));
        name.setSingleLine(true);
        if (item != null) name.setText(item.name);
        EditText amount = amountField(currency);
        amount.setHint(format("monthly_amount", BillingFormat.symbol(currency)));
        if (item != null) amount.setText(item.amount.toPlainString());
        fields.addView(name);
        fields.addView(amount);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(t(item == null ? "new_custom_item" : "edit_custom_item"))
                .setView(fields)
                .setNegativeButton(t("cancel"), null)
                .setPositiveButton(t("save"), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String cleanName = name.getText().toString().trim();
            if (cleanName.isEmpty()) {
                name.setError(t("required_name"));
                return;
            }
            BigDecimal value = validAmount(amount);
            if (value == null) return;
            OverviewStore.saveCustom(db, item == null ? null : item.id, cleanName, value);
            dialog.dismiss();
            render();
        }));
        dialog.show();
    }

    private EditText amountField(String currency) {
        EditText input = field(format("amount_currency", currency));
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setSingleLine(true);
        return input;
    }

    private BigDecimal validAmount(EditText input) {
        BigDecimal value = BillingFormat.parseDecimal(input.getText().toString(), null);
        if (value == null || value.signum() < 0) {
            input.setError(t("invalid_amount"));
            return null;
        }
        return value;
    }

    private String money(BigDecimal value, String currency) {
        return BillingFormat.money(this, value, currency);
    }

    private String t(String key) {
        return BillingText.t(this, key);
    }

    private String format(String key, String... arguments) {
        String value = t(key);
        for (int index = 0; index < arguments.length; index++) {
            value = value.replace("{" + index + "}", arguments[index]);
        }
        return value;
    }
}
