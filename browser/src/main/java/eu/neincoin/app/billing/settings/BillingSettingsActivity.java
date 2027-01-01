package eu.neincoin.app.billing.settings;

import android.content.ContentValues;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import android.os.Bundle;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.ui.BillingActivity;
import eu.neincoin.app.billing.ui.BillingText;

public final class BillingSettingsActivity extends BillingActivity {
    private static final String[] FIELD_KEYS = {
            "name", "ico", "dic", "tel", "email", "street", "psc", "city", "country", "ucet", "stNr"
    };
    private static final String[] FIELD_LABELS = {
            "supplier_name", "supplier_ico", "supplier_dic", "supplier_phone", "supplier_email",
            "supplier_street", "supplier_zip", "supplier_city", "supplier_country", "supplier_iban", "german_tax_number"
    };
    private final Map<String, EditText> fields = new LinkedHashMap<>();
    private EditText dailyHours;
    private Spinner currency;
    private Map<String, String> stored;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SQLiteDatabase db = BillingDb.get(this).db();
        stored = settings(db);
        setScreen(t("billing_settings_title"));
        buildForm(db);
    }

    private void buildForm(SQLiteDatabase db) {
        content.addView(label(t("display_currency")));
        String[] currencies = new String[BillingFormat.CURRENCIES.length];
        for (int index = 0; index < currencies.length; index++) {
            currencies[index] = BillingFormat.CURRENCIES[index] + " (" +
                    BillingFormat.symbol(BillingFormat.CURRENCIES[index]) + ")";
        }
        currency = spinner(currencies);
        currency.setSelection(currencyIndex(BillingFormat.currencyCode(stored.get("cur"))));
        content.addView(currency, new LinearLayout.LayoutParams(-1, -2));
        TextView currencyNote = muted(t("currency_formatting_note"));
        currencyNote.setPadding(0, AppUi.dp(this, 6), 0, AppUi.dp(this, 12));
        content.addView(currencyNote);

        content.addView(heading(t("supplier_details")));
        for (int index = 0; index < FIELD_KEYS.length; index++) {
            String key = FIELD_KEYS[index];
            content.addView(label(t(FIELD_LABELS[index])));
            EditText input = field(t(FIELD_LABELS[index]));
            input.setSingleLine(true);
            String value = stored.getOrDefault("sup_" + key, "");
            if ("country".equals(key) && value.isEmpty()) value = "SK";
            input.setText(value);
            if ("country".equals(key)) input.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            if ("email".equals(key)) input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
            if ("tel".equals(key)) input.setInputType(InputType.TYPE_CLASS_PHONE);
            if ("name".equals(key) || "street".equals(key) || "city".equals(key)) {
                input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            }
            fields.put(key, input);
            content.addView(input, new LinearLayout.LayoutParams(-1, -2));
        }

        content.addView(heading(t("work_defaults")));
        content.addView(label(t("default_daily_hours")));
        dailyHours = field(t("default_daily_hours"));
        dailyHours.setSingleLine(true);
        dailyHours.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        dailyHours.setText(BillingFormat.plain(BillingFormat.parseDecimal(
                stored.getOrDefault("daily_hours", "8"), BigDecimal.valueOf(8))));
        content.addView(dailyHours, new LinearLayout.LayoutParams(-1, -2));
        android.widget.Button save = button(t("save"), view -> save());
        save.setCompoundDrawablesWithIntrinsicBounds(eu.neincoin.app.R.drawable.invoice_ic_save, 0, 0, 0);
        save.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ThemeStore.buttonText(this)));
        content.addView(save);
    }

    private void save() {
        BigDecimal hours = BillingFormat.parseDecimal(dailyHours.getText().toString(), null);
        if (hours == null || hours.signum() <= 0) {
            dailyHours.setError(t("invalid_default_hours"));
            dailyHours.requestFocus();
            return;
        }
        EditText countryField = fields.get("country");
        String country = countryField.getText().toString().trim();
        if (!country.matches("[A-Za-z]{2}")) {
            countryField.setError(t("ubl_supplier_country_invalid"));
            countryField.requestFocus();
            return;
        }
        country = country.toUpperCase(java.util.Locale.ROOT);
        SQLiteDatabase db = BillingDb.get(this).db();
        String selectedCurrency = BillingFormat.CURRENCIES[currency.getSelectedItemPosition()];
        db.beginTransaction();
        try {
            for (Map.Entry<String, EditText> entry : fields.entrySet()) {
                String value = "country".equals(entry.getKey()) ? country
                        : entry.getValue().getText().toString().trim();
                setSetting(db, "sup_" + entry.getKey(), value);
            }
            setSetting(db, "daily_hours", BillingFormat.plain(hours));
            setSetting(db, "cur", selectedCurrency);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        Toast.makeText(this, t("settings_saved"), Toast.LENGTH_SHORT).show();
        recreate();
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ThemeStore.accent(this)));
        spinner.setPadding(0, 0, 0, AppUi.dp(this, 8));
        return spinner;
    }

    private TextView label(String value) {
        TextView label = muted(value);
        label.setPadding(0, AppUi.dp(this, 8), 0, 0);
        return label;
    }

    private static int currencyIndex(String value) {
        for (int index = 0; index < BillingFormat.CURRENCIES.length; index++) {
            if (BillingFormat.CURRENCIES[index].equals(value)) return index;
        }
        return 0;
    }

    private static Map<String, String> settings(SQLiteDatabase db) {
        Map<String, String> values = new HashMap<>();
        try (Cursor cursor = db.query("settings", new String[]{"key", "value"},
                null, null, null, null, null)) {
            while (cursor.moveToNext()) values.put(cursor.getString(0), cursor.getString(1));
        }
        return values;
    }

    private static void setSetting(SQLiteDatabase db, String key, String value) {
        ContentValues values = new ContentValues();
        values.put("key", key);
        values.put("value", value);
        db.insertWithOnConflict("settings", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private String t(String key) {
        return BillingText.t(this, key);
    }
}
