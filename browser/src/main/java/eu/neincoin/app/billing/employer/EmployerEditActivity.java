package eu.neincoin.app.billing.employer;

import android.os.Bundle;
import android.text.InputType;
import android.widget.CheckBox;
import android.widget.EditText;

import java.util.LinkedHashMap;
import java.util.Map;

import eu.neincoin.app.AppUi;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.invoice.InvoiceStore;
import eu.neincoin.app.billing.invoice.InvoiceText;
import eu.neincoin.app.billing.ui.BillingActivity;

public final class EmployerEditActivity extends BillingActivity {
    public static final String EXTRA_EMPLOYER_ID = "employer-id";
    private final Map<String, EditText> fields = new LinkedHashMap<>();
    private Employer employer;
    private CheckBox reverseCharge;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long id = getIntent().getLongExtra(EXTRA_EMPLOYER_ID, 0);
        employer = id == 0 ? new Employer() : InvoiceStore.employer(this, id);
        if (employer == null) {
            finish();
            return;
        }
        setScreen(InvoiceText.t(this, id == 0 ? "emp_new" : "emp_edit"));
        addField("name", "emp_name", employer.name, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addField("street", "emp_street", employer.street, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addField("city", "emp_city", employer.city, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addField("country", "emp_country", employer.country, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField("ico", "set_ico", employer.ico, InputType.TYPE_CLASS_TEXT);
        addField("dic", "set_dic", employer.dic, InputType.TYPE_CLASS_TEXT);
        addField("icDph", "emp_icdph", employer.icDph, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField("stNrDe", "emp_stnr", employer.stNrDe, InputType.TYPE_CLASS_TEXT);
        addField("email", "emp_email", employer.email, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        addField("dueDays", "emp_due", String.valueOf(employer.dueDays), InputType.TYPE_CLASS_NUMBER);
        addField("defProject", "emp_defproj", employer.defProject, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addField("defDescription", "emp_defdesc", employer.defDescription, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        addField("defPlace", "emp_defplace", employer.defPlace, InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        reverseCharge = new CheckBox(this);
        reverseCharge.setText(InvoiceText.t(this, "emp_rc"));
        reverseCharge.setTextColor(ThemeStore.text(this));
        reverseCharge.setChecked(employer.reverseCharge);
        content.addView(reverseCharge);
        content.addView(muted(InvoiceText.t(this, "emp_rc_note")));
        content.addView(button(InvoiceText.t(this, "save"), view -> save()));
    }

    private void addField(String key, String label, String value, int inputType) {
        EditText field = field(InvoiceText.t(this, label));
        field.setInputType(inputType);
        field.setText(value);
        field.setPadding(0, 0, 0, AppUi.dp(this, 4));
        fields.put(key, field);
        content.addView(field);
    }

    private void save() {
        String name = value("name");
        if (name.isEmpty()) {
            message(InvoiceText.t(this, "emp_new"), InvoiceText.t(this, "emp_name_required"));
            return;
        }
        String country = value("country");
        if (!country.matches("[A-Za-z]{2}")) {
            message(InvoiceText.t(this, "emp_country"), InvoiceText.t(this, "emp_country_invalid"));
            return;
        }
        int dueDays;
        try {
            dueDays = Integer.parseInt(value("dueDays"));
            if (dueDays < 0 || dueDays > 3650) throw new NumberFormatException();
        } catch (NumberFormatException error) {
            message(InvoiceText.t(this, "emp_due"), InvoiceText.t(this, "emp_due_invalid"));
            return;
        }
        employer.name = name;
        employer.street = value("street");
        employer.city = value("city");
        employer.country = country.toUpperCase(java.util.Locale.ROOT);
        employer.ico = value("ico");
        employer.dic = value("dic");
        employer.icDph = value("icDph");
        employer.stNrDe = value("stNrDe");
        employer.email = value("email");
        employer.dueDays = dueDays;
        employer.defProject = value("defProject");
        employer.defDescription = value("defDescription");
        employer.defPlace = value("defPlace");
        employer.reverseCharge = reverseCharge.isChecked();
        try {
            InvoiceStore.saveEmployer(this, employer);
            setResult(RESULT_OK);
            finish();
        } catch (RuntimeException error) {
            message(InvoiceText.t(this, "save"), String.valueOf(error.getMessage()));
        }
    }

    private String value(String key) {
        return fields.get(key).getText().toString().trim();
    }
}
