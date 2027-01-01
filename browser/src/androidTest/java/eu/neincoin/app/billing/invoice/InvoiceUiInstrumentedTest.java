package eu.neincoin.app.billing.invoice;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import eu.neincoin.app.InvoicePaymentSupport;
import eu.neincoin.app.InvoiceRateService;
import eu.neincoin.app.ThemeStore;
import eu.neincoin.app.billing.employer.Employer;

public final class InvoiceUiInstrumentedTest extends Instrumentation {
    private String capture;
    private Activity current;
    private Employer fixtureEmployer;
    private Invoice first;
    private Invoice second;
    private int year;
    private FakeRateProvider rates;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        capture = arguments.getString("capture", "");
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        rates = new FakeRateProvider();
        InvoiceEditActivity.setRateProviderForTesting(rates);
        try {
            createFixtures();
            if (!"form".equals(capture)) verifyList();
            if (!"list".equals(capture)) {
                verifyForm();
                verifyAutomaticConversion();
            }
            if (!capture.isEmpty()) android.os.SystemClock.sleep(15000);
            result.putString("result", "Invoice controls and fiat-to-crypto conversion match the native reference");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            InvoiceEditActivity.setRateProviderForTesting(null);
            if (current != null) runOnMainSync(() -> current.finish());
            cleanupFixtures();
        }
    }

    private void createFixtures() throws InvoiceStore.ValidationException {
        Context context = getTargetContext();
        year = 2300 + (int) Math.floorMod(System.nanoTime(), 200);
        fixtureEmployer = new Employer();
        fixtureEmployer.name = "Invoice UI fixture";
        fixtureEmployer.street = "Test Street 1";
        fixtureEmployer.city = "040 01 Košice";
        fixtureEmployer.ico = "12345678";
        fixtureEmployer.dueDays = 14;
        fixtureEmployer.defProject = "Native project";
        fixtureEmployer.defDescription = "Native work description";
        fixtureEmployer.defPlace = "Native place";
        InvoiceStore.saveEmployer(context, fixtureEmployer);
        first = fixture("1/" + year, "2160.00");
        first.vatRate = new BigDecimal("23");
        first.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
        first.cryptoAsset = "NEIN";
        first.cryptoAmount = "12.345678";
        first.cryptoRate = "0.02";
        first.cryptoRateCurrency = "EUR";
        first.cryptoRateSource = "Saved fixture source";
        first.cryptoRateAt = 1_700_000_000_000L;
        first.paymentReference = InvoicePaymentSupport.newPaymentReference();
        second = fixture("2/" + year, "3070.00");
        InvoiceStore.saveInvoice(context, first, false);
        InvoiceStore.saveInvoice(context, second, false);
    }

    private Invoice fixture(String number, String amount) {
        Invoice invoice = new Invoice();
        invoice.number = number;
        invoice.year = year;
        invoice.issueDate = "1.2." + year;
        invoice.dueDate = "28.2." + year;
        invoice.employerId = fixtureEmployer.id;
        invoice.project = "Native project";
        invoice.description = "Native work description";
        invoice.place = "Native place";
        invoice.dateFrom = "1.2." + year;
        invoice.dateTo = "20.2." + year;
        invoice.amount = new BigDecimal(amount);
        return invoice;
    }

    private void verifyList() {
        Intent intent = new Intent(getTargetContext(), InvoiceListActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(InvoiceListActivity.EXTRA_YEAR, year);
        current = startActivitySync(intent);
        waitForIdleSync();
        Activity activity = current;
        String add = InvoiceText.t(activity, "inv_new");
        String print = InvoiceText.t(activity, "print_all");
        check(findByDescription(activity, add) instanceof ImageButton, "New invoice is not a top icon");
        check(findByDescription(activity, print) instanceof ImageButton, "Batch print is not a top icon");
        check(findByText(activity, add, Button.class) == null, "Large New invoice button remains");
        check(findByText(activity, print, Button.class) == null, "Large batch print button remains");
        check(findByText(activity, InvoiceText.t(activity, "inv_batch_pdf"), Button.class) == null,
                "Large batch PDF button remains");
        List<View> rows = new ArrayList<>();
        findByTag(activity, "invoice-row", rows);
        check(rows.size() == 2, "Invoice rows are missing");
        for (View row : rows) {
            LinearLayout tile = (LinearLayout) row;
            check(tile.getChildCount() == 3, "Invoice row is not a compact three-part ListTile");
            check(tile.getChildAt(0) instanceof ImageButton, "Invoice row has no PDF icon");
            check(tile.getChildAt(1) instanceof LinearLayout, "Invoice text is not centered");
            check(tile.getChildAt(2) instanceof LinearLayout, "Amount/delete trailing control is missing");
        }
        String totalPrefix = InvoiceText.f(activity, "inv_year", year);
        TextView total = findByPrefix(activity, totalPrefix);
        check(total != null, "Bottom yearly total is missing");
        check(total.getWidth() == activity.getResources().getDisplayMetrics().widthPixels,
                "Yearly total is not a full-width bar");
    }

    private void verifyForm() {
        if (current != null) runOnMainSync(() -> current.finish());
        Intent intent = new Intent(getTargetContext(), InvoiceEditActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(InvoiceEditActivity.EXTRA_INVOICE_ID, first.id);
        current = startActivitySync(intent);
        waitForIdleSync();
        Activity activity = current;
        verifyDateRow(activity, "invoice-issue-due-row");
        verifyDateRow(activity, "invoice-work-dates-row");
        verifyAction(activity, "invoice-action-if_preview", true);
        verifyAction(activity, "invoice-action-if_save", false);
        verifyAction(activity, "invoice-action-if_save_email", true);
        verifyAction(activity, "invoice-action-if_export_ubl", true);
        EditText vatRate = (EditText) findByTag(activity, "invoice-vat-rate");
        check(vatRate != null && "23".contentEquals(vatRate.getText()), "VAT rate was not loaded");
        Spinner vatCategory = (Spinner) findByTag(activity, "invoice-vat-category");
        check(vatCategory != null && "S".equals(vatCategory.getSelectedItem().toString()),
                "UBL category was not loaded");
        android.content.SharedPreferences languagePreferences = activity.getSharedPreferences(
                "nein-language", Context.MODE_PRIVATE);
        String previousLanguage = languagePreferences.getString("language", "");
        languagePreferences.edit().putString("language", "en").commit();
        try {
            Context pickerContext = InvoiceEditActivity.datePickerContext(activity);
            check("en".equals(pickerContext.getResources().getConfiguration()
                            .getLocales().get(0).getLanguage()),
                    "Date picker does not follow English app language");
            android.app.DatePickerDialog[] dialog = new android.app.DatePickerDialog[1];
            String calendarText;
            Activity dialogActivity = activity;
            try {
                runOnMainSync(() -> {
                    dialog[0] = InvoiceEditActivity.createDatePicker(dialogActivity, null,
                            2027, 5, 15);
                    dialog[0].show();
                });
                waitForIdleSync();
                calendarText = visibleText(dialog[0].getWindow().getDecorView());
            } finally {
                if (dialog[0] != null) runOnMainSync(() -> dialog[0].dismiss());
            }
            check(calendarText.contains("Jun") && !calendarText.contains("jún"),
                    "Visible calendar month is not English: " + calendarText);
            check(calendarText.contains("Cancel") && !calendarText.contains("Zrušiť"),
                    "Visible calendar buttons are not English: " + calendarText);
        } finally {
            languagePreferences.edit().putString("language", previousLanguage).commit();
        }
        check(findByTag(activity, "invoice-action-if_print") == null,
                "Form still has an extra full-width print button");
        check(findByTag(activity, "invoice-recipient-selector") instanceof Spinner,
                "Saved-wallet/custom recipient selector is missing");
        check(findByTag(activity, "invoice-asset-selector") instanceof Spinner,
                "SOL/NEIN asset selector is missing");
        EditText cryptoAmount = (EditText) findByTag(activity, "invoice-crypto-amount");
        check(cryptoAmount != null && "12.345678".contentEquals(cryptoAmount.getText()),
                "Exact crypto amount was not loaded");
        TextView savedRate = (TextView) findByTag(activity, "invoice-rate-status");
        check(savedRate != null && savedRate.getText().toString().contains("Saved fixture source")
                        && savedRate.getText().toString().contains("0.02 EUR"),
                "Saved rate source, value or currency is missing from the editor");
        check(findByTag(activity, "invoice-action-if_verify_payment") instanceof Button
                        && findByTag(activity, "invoice-action-if_mark_paid") instanceof Button
                        && findByTag(activity, "invoice-action-if_share_payment") instanceof Button,
                "Payment verify, manual paid, or share action is missing");

        try {
            first = InvoiceStore.markManualPaid(getTargetContext(), first.id);
        } catch (InvoiceStore.PaymentException error) {
            throw new AssertionError(error);
        }
        Activity unpaidActivity = current;
        runOnMainSync(() -> unpaidActivity.finish());
        current = startActivitySync(intent);
        waitForIdleSync();
        activity = current;
        TextView paidStatus = (TextView) findByTag(activity, "invoice-payment-status");
        check(paidStatus != null && paidStatus.getText().toString().equals(
                        InvoiceText.t(activity, "inv_paid_manual")),
                "Manual paid status is not visually distinct in the editor");
        check(!((Spinner) findByTag(activity, "invoice-recipient-selector")).isEnabled()
                        && !((Spinner) findByTag(activity, "invoice-asset-selector")).isEnabled()
                        && !((EditText) findByTag(activity, "invoice-crypto-amount")).isEnabled()
                        && !((EditText) findByTag(activity, "invoice-vat-rate")).isEnabled()
                        && !((Spinner) findByTag(activity, "invoice-vat-category")).isEnabled()
                        && !((Button) findByTag(activity, "invoice-action-if_save")).isEnabled(),
                "Paid invoice payment fields or save action are not locked");
        check(findByTag(activity, "invoice-action-if_reset_paid") instanceof Button
                        && findByTag(activity, "invoice-action-if_verify_payment") == null,
                "Paid reset/verify actions are incorrect");
        first = InvoiceStore.resetPaid(getTargetContext(), first.id);
        check(rates.calls.get() == 0, "Saved or paid invoice unexpectedly requested a rate");
    }

    private void verifyAutomaticConversion() throws Exception {
        if (current != null) runOnMainSync(() -> current.finish());
        Intent intent = new Intent(getTargetContext(), InvoiceEditActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        current = startActivitySync(intent);
        waitForIdleSync();
        Activity activity = current;
        EditText defaultVat = (EditText) findByTag(activity, "invoice-vat-rate");
        check(defaultVat != null && "0".contentEquals(defaultVat.getText()),
                "New invoice does not default to zero VAT");
        Spinner recipientSelector = (Spinner) findByTag(activity, "invoice-recipient-selector");
        Spinner assetSelector = (Spinner) findByTag(activity, "invoice-asset-selector");
        EditText address = (EditText) findByTag(activity, "invoice-crypto-recipient");
        EditText fiat = (EditText) findByTag(activity, "invoice-fiat-amount");
        selectOnMain(recipientSelector, recipientSelector.getCount() - 1);
        setOnMain(address, InvoiceRateService.NEIN_MINT);
        setOnMain(fiat, "2");
        setOnMain(fiat, "20");
        setOnMain(fiat, "200");
        awaitCryptoAmount(activity, "1");
        check(rates.calls.get() == 1, "Debounced input caused duplicate rate requests");
        TextView rateStatus = (TextView) findByTag(activity, "invoice-rate-status");
        check(rateStatus.getText().toString().contains("Fake SOL"), "Rate source is not shown");

        selectOnMain(assetSelector, 1);
        waitForIdleSync();
        check(assetSelector.getSelectedItemPosition() == 1, "Asset selector did not change to NEIN");
        awaitCryptoAmount(activity, "10000");
        EditText crypto = (EditText) findByTag(activity, "invoice-crypto-amount");
        setOnMain(crypto, "7.25");
        setOnMain(fiat, "400");
        android.os.SystemClock.sleep(700);
        waitForIdleSync();
        check("7.25".contentEquals(crypto.getText()), "Manual crypto amount was overwritten");
        check(rates.calls.get() == 2, "Manual edit did not disable automatic conversion");

        selectOnMain(assetSelector, 0);
        awaitCryptoAmount(activity, "2");
        Bundle saved = new Bundle();
        runOnMainSync(() -> ((InvoiceEditActivity) current).onSaveInstanceState(saved));
        check(saved.getInt("cryptoPosition") == recipientSelector.getSelectedItemPosition()
                        && "2".equals(saved.getString("cryptoAmount"))
                        && "2".equals(saved.getString("lastAutomaticAmount"))
                        && saved.getBoolean("autoConversionEnabled")
                        && "200".equals(saved.getString("automaticRate"))
                        && "Fake SOL".equals(saved.getString("automaticRateSource"))
                        && saved.getLong("automaticRateAt") > 0
                        && saved.getString("rateStatus", "").contains("Fake SOL"),
                "Automatic state was not saved for rotation: " + saved);

        fiat = (EditText) findByTag(activity, "invoice-fiat-amount");
        assetSelector = (Spinner) findByTag(activity, "invoice-asset-selector");
        setOnMain(crypto, "9.5");
        setOnMain(fiat, "800");
        android.os.SystemClock.sleep(700);
        waitForIdleSync();
        check("9.5".contentEquals(crypto.getText()), "Manual crypto amount was overwritten");
        Bundle manualSaved = new Bundle();
        runOnMainSync(() -> ((InvoiceEditActivity) current).onSaveInstanceState(manualSaved));
        check(!manualSaved.getBoolean("autoConversionEnabled", true)
                        && manualSaved.getString("automaticRate", "").isEmpty()
                        && manualSaved.getLong("automaticRateAt") == 0,
                "Manual edit state retained automatic rate provenance");

        selectOnMain(assetSelector, 1);
        awaitCryptoAmount(activity, "40000");
        rates.failure = new IOException("offline");
        setOnMain(fiat, "500");
        awaitRateFailure(activity);
        crypto = (EditText) findByTag(activity, "invoice-crypto-amount");
        check("40000".contentEquals(crypto.getText()), "Failure destroyed the previous automatic amount");
        setOnMain(crypto, "11");
        check("11".contentEquals(crypto.getText()), "Manual amount is unusable after a network failure");

        rates.failure = null;
        selectOnMain(assetSelector, 0);
        awaitCryptoAmount(activity, "2.5");
        rates.blockRequests();
        setOnMain(fiat, "600");
        check(rates.started.await(4, TimeUnit.SECONDS), "Blocking fake request did not start");
        recipientSelector = (Spinner) findByTag(activity, "invoice-recipient-selector");
        selectOnMain(recipientSelector, 0);
        check(rates.cancelled.await(4, TimeUnit.SECONDS), "Disabling crypto did not cancel the request");
        waitForIdleSync();
        crypto = (EditText) findByTag(activity, "invoice-crypto-amount");
        check(crypto.getText().length() == 0, "Disabling crypto did not clear its amount");
    }

    private void selectOnMain(Spinner spinner, int position) {
        runOnMainSync(() -> {
            spinner.setSelection(position);
            if (spinner.getOnItemSelectedListener() != null) {
                spinner.getOnItemSelectedListener().onItemSelected(spinner, null, position, position);
            }
        });
    }

    private void setOnMain(EditText field, String value) {
        runOnMainSync(() -> field.setText(value));
    }

    private void awaitCryptoAmount(Activity activity, String expected) throws InterruptedException {
        EditText crypto = (EditText) findByTag(activity, "invoice-crypto-amount");
        long deadline = android.os.SystemClock.uptimeMillis() + 5000;
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            waitForIdleSync();
            if (expected.contentEquals(crypto.getText())) return;
            android.os.SystemClock.sleep(50);
        }
        TextView status = (TextView) findByTag(activity, "invoice-rate-status");
        throw new AssertionError("Expected crypto amount " + expected + " but was " + crypto.getText()
                + "; status=" + status.getText() + "; " + conversionState(activity));
    }

    private String conversionState(Activity activity) {
        try {
            java.lang.reflect.Field auto = InvoiceEditActivity.class.getDeclaredField("autoConversionEnabled");
            java.lang.reflect.Field last = InvoiceEditActivity.class.getDeclaredField("lastAutomaticAmount");
            java.lang.reflect.Field asset = InvoiceEditActivity.class.getDeclaredField("currentRateAsset");
            java.lang.reflect.Field pending = InvoiceEditActivity.class.getDeclaredField("pendingRateRequest");
            java.lang.reflect.Field future = InvoiceEditActivity.class.getDeclaredField("rateFuture");
            auto.setAccessible(true);
            last.setAccessible(true);
            asset.setAccessible(true);
            pending.setAccessible(true);
            future.setAccessible(true);
            Object futureValue = future.get(activity);
            return "auto=" + auto.get(activity) + ", last=" + last.get(activity)
                    + ", asset=" + asset.get(activity) + ", pending=" + (pending.get(activity) != null)
                    + ", futureDone=" + (futureValue == null || ((java.util.concurrent.Future<?>) futureValue).isDone())
                    + ", calls=" + rates.calls.get() + ", destroyed=" + activity.isDestroyed();
        } catch (ReflectiveOperationException error) {
            return "state unavailable";
        }
    }

    private void awaitRateFailure(Activity activity) throws InterruptedException {
        TextView status = (TextView) findByTag(activity, "invoice-rate-status");
        String expected = InvoiceText.t(activity, "if_rate_failed");
        long deadline = android.os.SystemClock.uptimeMillis() + 5000;
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            waitForIdleSync();
            if (expected.contentEquals(status.getText())) return;
            android.os.SystemClock.sleep(50);
        }
        throw new AssertionError("Network failure was not shown: " + status.getText());
    }

    private void verifyDateRow(Activity activity, String tag) {
        LinearLayout row = (LinearLayout) findByTag(activity, tag);
        check(row != null && row.getChildCount() == 2, "Date fields are not side by side: " + tag);
        EditText left = (EditText) row.getChildAt(0);
        EditText right = (EditText) row.getChildAt(1);
        check(left.getCompoundDrawables()[2] != null && right.getCompoundDrawables()[2] != null,
                "Calendar suffix icons are missing: " + tag);
        check(Math.abs(left.getWidth() - right.getWidth()) <= 2,
                "Date columns have different widths: " + tag);
    }

    private void verifyAction(Activity activity, String tag, boolean outlined) {
        Button button = (Button) findByTag(activity, tag);
        check(button != null, "Missing form action: " + tag);
        check(button.getCompoundDrawablesRelative()[0] != null, "Form action has no icon: " + tag);
        int expected = outlined ? ThemeStore.accent(activity) : ThemeStore.buttonText(activity);
        check(button.getCurrentTextColor() == expected, "Form action has wrong Material styling: " + tag);
    }

    private static final class FakeRateProvider implements InvoiceRateService.Provider {
        final AtomicInteger calls = new AtomicInteger();
        volatile IOException failure;
        volatile boolean blocking;
        volatile CountDownLatch started = new CountDownLatch(0);
        volatile CountDownLatch cancelled = new CountDownLatch(0);

        void blockRequests() {
            blocking = true;
            started = new CountDownLatch(1);
            cancelled = new CountDownLatch(1);
        }

        @Override public InvoiceRateService.Quote quote(String asset, String currency) throws IOException {
            calls.incrementAndGet();
            if (failure != null) throw failure;
            if (blocking) {
                started.countDown();
                try {
                    new CountDownLatch(1).await(10, TimeUnit.SECONDS);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    cancelled.countDown();
                    throw new IOException("cancelled", error);
                }
            }
            BigDecimal rate = new BigDecimal("SOL".equals(asset) ? "200" : "0.02");
            return new InvoiceRateService.Quote(asset, currency, rate, BigDecimal.ONE, "Fake " + asset);
        }
    }

    private void cleanupFixtures() {
        Context context = getTargetContext();
        for (Invoice invoice : new Invoice[]{first, second}) {
            if (invoice != null && invoice.id != 0) InvoiceStore.deleteInvoice(context, invoice);
        }
        if (fixtureEmployer != null && InvoiceStore.invoiceCount(context, fixtureEmployer.id) == 0) {
            try {
                InvoiceStore.deleteEmployer(context, fixtureEmployer.id);
            } catch (InvoiceStore.EmployerInUseException ignored) {
            }
        }
    }

    private static View findByTag(Activity activity, String tag) {
        return findByTag(activity, tag, null);
    }

    private static View findByTag(Activity activity, String tag, List<View> matches) {
        View root = activity.findViewById(android.R.id.content);
        return findTagRecursive(root, tag, matches);
    }

    private static View findTagRecursive(View view, String tag, List<View> matches) {
        if (tag.equals(view.getTag())) {
            if (matches != null) matches.add(view);
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                View found = findTagRecursive(group.getChildAt(index), tag, matches);
                if (found != null && matches == null) return found;
            }
        }
        return null;
    }

    private static View findByDescription(Activity activity, String description) {
        return findDescriptionRecursive(activity.findViewById(android.R.id.content), description);
    }

    private static View findDescriptionRecursive(View view, String description) {
        if (description.equals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                View found = findDescriptionRecursive(group.getChildAt(index), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T findByText(Activity activity, String text, Class<T> type) {
        return findTextRecursive(activity.findViewById(android.R.id.content), text, type);
    }

    private static <T extends View> T findTextRecursive(View view, String text, Class<T> type) {
        if (type.isInstance(view) && ((TextView) view).getText().toString().equals(text)) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                T found = findTextRecursive(group.getChildAt(index), text, type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findByPrefix(Activity activity, String prefix) {
        return findPrefixRecursive(activity.findViewById(android.R.id.content), prefix);
    }

    private static TextView findPrefixRecursive(View view, String prefix) {
        if (view instanceof TextView && ((TextView) view).getText().toString().startsWith(prefix)) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                TextView found = findPrefixRecursive(group.getChildAt(index), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String visibleText(View view) {
        StringBuilder text = new StringBuilder();
        if (view instanceof TextView) text.append(((TextView) view).getText()).append('\n');
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                text.append(visibleText(group.getChildAt(index)));
            }
        }
        return text.toString();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
