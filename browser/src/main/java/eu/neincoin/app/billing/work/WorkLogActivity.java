package eu.neincoin.app.billing.work;

import android.app.AlertDialog;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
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
import eu.neincoin.app.billing.settings.BillingFormat;
import eu.neincoin.app.billing.ui.BillingActivity;
import eu.neincoin.app.billing.ui.BillingText;

public final class WorkLogActivity extends BillingActivity {
    private int year;
    private int month;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LocalDate today = LocalDate.now();
        year = savedInstanceState == null ? today.getYear() : savedInstanceState.getInt("year", today.getYear());
        month = savedInstanceState == null ? today.getMonthValue() : savedInstanceState.getInt("month", today.getMonthValue());
        setScreen(t("work_log_title"));
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("year", year);
        outState.putInt("month", month);
        super.onSaveInstanceState(outState);
    }

    private void render() {
        SQLiteDatabase db = BillingDb.get(this).db();
        Map<String, BigDecimal> days = WorkStore.year(db, year);
        BigDecimal defaultHours = WorkStore.defaultHours(db);
        content.removeAllViews();
        content.addView(navigation());
        content.addView(calendarCard(db, days, defaultHours));
        content.addView(totalsCard(days, defaultHours));
    }

    private LinearLayout navigation() {
        LinearLayout row = row();
        row.setGravity(Gravity.CENTER);
        Button previous = new Button(this);
        previous.setText("‹");
        previous.setTextSize(26);
        previous.setContentDescription(t("previous_month"));
        previous.setOnClickListener(view -> shift(-1));
        row.addView(previous, new LinearLayout.LayoutParams(AppUi.dp(this, 60), AppUi.dp(this, 52)));
        String[] months = t("month_names").split(",");
        TextView title = text(format("month_year", months[month - 1], String.valueOf(year)), 21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(title, new LinearLayout.LayoutParams(0, AppUi.dp(this, 52), 1));
        Button next = new Button(this);
        next.setText("›");
        next.setTextSize(26);
        next.setContentDescription(t("next_month"));
        next.setOnClickListener(view -> shift(1));
        row.addView(next, new LinearLayout.LayoutParams(AppUi.dp(this, 60), AppUi.dp(this, 52)));
        return row;
    }

    private LinearLayout calendarCard(SQLiteDatabase db, Map<String, BigDecimal> days,
                                      BigDecimal defaultHours) {
        LinearLayout card = card();
        GridLayout weekdays = new GridLayout(this);
        weekdays.setColumnCount(7);
        String[] labels = t("weekdays").split(",");
        for (int index = 0; index < 7; index++) {
            TextView label = muted(labels[index]);
            label.setGravity(Gravity.CENTER);
            label.setTextSize(12);
            if (index >= 5) label.setTextColor(Color.rgb(218, 74, 74));
            GridLayout.LayoutParams params = cellParams(AppUi.dp(this, 30));
            weekdays.addView(label, params);
        }
        card.addView(weekdays, new LinearLayout.LayoutParams(-1, -2));

        LocalDate first = LocalDate.of(year, month, 1);
        LocalDate today = LocalDate.now();
        int offset = WorkTotals.mondayFirstOffset(first);
        int daysInMonth = first.lengthOfMonth();
        GridLayout calendar = new GridLayout(this);
        calendar.setColumnCount(7);
        for (int index = 0; index < offset + daysInMonth; index++) {
            if (index < offset) {
                calendar.addView(new TextView(this), cellParams(AppUi.dp(this, 58)));
                continue;
            }
            int day = index - offset + 1;
            String key = WorkTotals.dateKey(year, month, day);
            BigDecimal hours = days.get(key);
            boolean selected = hours != null;
            boolean isToday = today.equals(LocalDate.of(year, month, day));
            boolean weekend = index % 7 >= 5;
            TextView cell = new TextView(this);
            cell.setGravity(Gravity.CENTER);
            cell.setTextSize(12);
            String value = String.valueOf(day);
            if (selected) value += "\n" + BillingFormat.hours(this, hours) + " h";
            cell.setText(value);
            cell.setTextColor(selected ? ThemeStore.buttonText(this)
                    : weekend ? Color.rgb(218, 74, 74) : ThemeStore.text(this));
            cell.setBackground(dayBackground(selected, isToday));
            cell.setOnClickListener(view -> {
                if (days.containsKey(key)) WorkStore.deleteDay(db, key);
                else WorkStore.setDay(db, key, defaultHours);
                render();
            });
            cell.setOnLongClickListener(view -> {
                editHours(db, day, key, hours, defaultHours);
                return true;
            });
            calendar.addView(cell, cellParams(AppUi.dp(this, 58)));
        }
        card.addView(calendar, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    private GridLayout.LayoutParams cellParams(int height) {
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = height;
        params.setMargins(AppUi.dp(this, 2), AppUi.dp(this, 2), AppUi.dp(this, 2), AppUi.dp(this, 2));
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1, 1f);
        return params;
    }

    private GradientDrawable dayBackground(boolean selected, boolean today) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected ? ThemeStore.buttonBackground(this) : ThemeStore.background(this));
        background.setCornerRadius(AppUi.dp(this, 8));
        background.setStroke(AppUi.dp(this, today ? 2 : 1),
                today ? ThemeStore.accent(this) : ThemeStore.panel(this));
        return background;
    }

    private LinearLayout totalsCard(Map<String, BigDecimal> days, BigDecimal defaultHours) {
        LinearLayout card = card();
        card.addView(totalRow(t("month_hours"), WorkTotals.forMonth(days, year, month)));
        card.addView(totalRow(format("year_hours", String.valueOf(year)), WorkTotals.forYear(days, year)));
        TextView hint = muted(format("work_log_hint", BillingFormat.hours(this, defaultHours)));
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, AppUi.dp(this, 10), 0, 0);
        card.addView(hint);
        return card;
    }

    private LinearLayout totalRow(String label, BigDecimal hours) {
        LinearLayout row = row();
        row.addView(text(label, 15), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(BillingFormat.hours(this, hours) + " h", 18);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(value);
        row.setPadding(0, AppUi.dp(this, 4), 0, AppUi.dp(this, 4));
        return row;
    }

    private void editHours(SQLiteDatabase db, int day, String key, BigDecimal current,
                           BigDecimal defaultHours) {
        EditText input = field(t("work_hours"));
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setSingleLine(true);
        input.setText((current == null ? defaultHours : current).toPlainString());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(format("hours_for_date", format("short_date", String.valueOf(day),
                        String.valueOf(month), String.valueOf(year))))
                .setView(input)
                .setNeutralButton(t("remove_day"), null)
                .setNegativeButton(t("cancel"), null)
                .setPositiveButton(t("save"), null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                BigDecimal value = BillingFormat.parseDecimal(input.getText().toString(), null);
                if (value == null || value.signum() < 0) {
                    input.setError(t("invalid_hours"));
                    return;
                }
                WorkStore.setDay(db, key, value);
                dialog.dismiss();
                render();
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                WorkStore.deleteDay(db, key);
                dialog.dismiss();
                render();
            });
        });
        dialog.show();
    }

    private void shift(int delta) {
        month += delta;
        if (month < 1) { month = 12; year--; }
        if (month > 12) { month = 1; year++; }
        render();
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
