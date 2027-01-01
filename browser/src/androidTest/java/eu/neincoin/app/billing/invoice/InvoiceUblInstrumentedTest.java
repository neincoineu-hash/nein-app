package eu.neincoin.app.billing.invoice;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import net.zetetic.database.sqlcipher.SQLiteDatabase;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import eu.neincoin.app.billing.data.BillingDb;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.io.BillingShare;

public final class InvoiceUblInstrumentedTest extends Instrumentation {
    private static final String[] SUPPLIER_KEYS = {
            "name", "ico", "dic", "tel", "email", "street", "psc", "city", "country", "ucet", "stNr"
    };

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            result.putString("result", "UBL XML validation, encrypted export and sharing tests passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        Map<String, String> originalSupplier = InvoiceStore.supplier(context);
        Employer employer = new Employer();
        employer.name = "UBL Test Buyer & Co";
        employer.street = "Test Street 2";
        employer.city = "010 01 Test City";
        employer.country = "de";
        employer.ico = "87654321";
        employer.dic = "1098765432";
        employer.icDph = "DE1098765432";
        employer.email = "buyer@example.invalid";
        Invoice invoice = new Invoice();
        File exported = null;
        File shared = null;
        try {
            seedSupplier(context);
            check("DE".equals(InvoiceStore.supplier(context).get("country")),
                    "Supplier country was not loaded from shared settings");
            InvoiceStore.saveEmployer(context, employer);
            Employer storedEmployer = InvoiceStore.employer(context, employer.id);
            check(storedEmployer != null && "DE".equals(storedEmployer.country),
                    "Client country did not survive database storage");

            invoice.number = "UBL-" + System.nanoTime() + "/2501";
            invoice.issueDate = "1.1.2501";
            invoice.dueDate = "15.1.2501";
            invoice.employerId = employer.id;
            invoice.project = "Research & <development>";
            invoice.description = "Fictional UBL instrumented test";
            invoice.amount = new BigDecimal("123.45");
            invoice.currency = "USD";
            invoice.vatRate = new BigDecimal("23");
            InvoiceStore.saveInvoice(context, invoice, false);
            Invoice before = InvoiceStore.invoice(context, invoice.id);
            check(before != null && before.vatRate.compareTo(new BigDecimal("23.00")) == 0,
                    "VAT rate did not survive database storage");
            String originalState = state(before);

            exported = InvoiceUblExport.create(context, before, storedEmployer);
            check(exported.isFile() && exported.getName().endsWith(".xml"), "UBL export was not created");
            check(BillingFiles.isEncrypted(exported), "UBL XML is not encrypted at rest");
            byte[] xml;
            try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, exported);
                 InputStream input = new FileInputStream(plaintext.file())) {
                xml = read(input);
            }
            Document document = parse(xml);
            Element root = document.getDocumentElement();
            check(InvoiceUbl.UBL_NS.equals(root.getNamespaceURI()), "Wrong UBL root namespace");
            check(before.number.equals(text(root, "ID")), "UBL invoice number differs");
            check("2501-01-01".equals(text(root, "IssueDate")), "UBL issue date differs");
            check("2501-01-15".equals(text(root, "DueDate")), "UBL due date differs");
            check("USD".equals(text(root, "DocumentCurrencyCode")), "UBL invoice currency differs");
            check("UBL Test Buyer & Co".equals(text(child(child(root, "AccountingCustomerParty"),
                    "PartyLegalEntity"), "RegistrationName")), "UBL buyer differs");
            check("DE".equals(text(child(child(child(root, "AccountingCustomerParty"), "PostalAddress"),
                    "Country"), "IdentificationCode")), "UBL buyer country differs");
            check("DE".equals(text(child(child(child(root, "AccountingSupplierParty"), "PostalAddress"),
                    "Country"), "IdentificationCode")), "UBL supplier country differs");
            Element totals = child(root, "LegalMonetaryTotal");
            check("100.37".equals(text(totals, "TaxExclusiveAmount")), "UBL net amount differs");
            check("123.45".equals(text(totals, "TaxInclusiveAmount")), "UBL gross amount differs");
            check("123.45".equals(text(totals, "PayableAmount")), "UBL payable amount differs");
            Element subtotal = child(child(root, "TaxTotal"), "TaxSubtotal");
            check("23.08".equals(text(subtotal, "TaxAmount")), "UBL tax amount differs");
            check("S".equals(text(child(subtotal, "TaxCategory"), "ID")), "UBL tax category differs");
            check("23".equals(text(child(subtotal, "TaxCategory"), "Percent")), "UBL VAT rate differs");
            check(new String(xml, StandardCharsets.UTF_8).contains("Research &amp; &lt;development&gt;"),
                    "UBL item name is not escaped");

            Uri uri = BillingShare.uriForFile(context, exported);
            check("content".equals(uri.getScheme()), "UBL share URI is not a content URI");
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                check(input != null && Arrays.equals(xml, read(input)), "Shared UBL bytes differ");
            }
            shared = new File(new File(context.getCacheDir(), "billing-share"), uri.getLastPathSegment());
            check(originalState.equals(state(InvoiceStore.invoice(context, invoice.id))),
                    "UBL export changed the stored invoice");
            check(originalState.equals(state(before)), "UBL export changed the source invoice object");

            Invoice invalid = new Invoice();
            invalid.number = "invalid-ubl-" + System.nanoTime();
            invalid.issueDate = before.issueDate;
            invalid.dueDate = before.dueDate;
            invalid.employerId = employer.id;
            invalid.project = "Invalid export";
            invalid.amount = BigDecimal.ZERO;
            invalid.vatRate = new BigDecimal("23");
            boolean rejected = false;
            try {
                InvoiceUblExport.create(context, invalid, storedEmployer);
            } catch (InvoiceUbl.ValidationException expected) {
                rejected = "ubl_amount_positive".equals(expected.translationKey);
            }
            File invalidOutput = new File(BillingFiles.root(context),
                    "faktury/2501/faktura_" + invalid.number + ".xml");
            check(rejected && !invalidOutput.exists(), "Invalid UBL invoice created an output file");
        } finally {
            if (shared != null) shared.delete();
            if (exported != null) BillingFiles.delete(context, BillingFiles.relative(context, exported));
            if (invoice.id != 0) InvoiceStore.deleteInvoice(context, invoice);
            if (employer.id != 0 && InvoiceStore.invoiceCount(context, employer.id) == 0) {
                InvoiceStore.deleteEmployer(context, employer.id);
            }
            restoreSupplier(context, originalSupplier);
        }
    }

    private static void seedSupplier(Context context) {
        putSupplier(context, "name", "UBL Test Supplier");
        putSupplier(context, "street", "Supplier Street 1");
        putSupplier(context, "psc", "811 01");
        putSupplier(context, "city", "Bratislava");
        putSupplier(context, "country", "DE");
        putSupplier(context, "ico", "12345678");
        putSupplier(context, "dic", "2023456789");
        putSupplier(context, "email", "supplier@example.invalid");
        putSupplier(context, "ucet", "SK01 0200 0000 0012 3456 7890");
    }

    private static void restoreSupplier(Context context, Map<String, String> original) {
        SQLiteDatabase db = BillingDb.get(context).db();
        for (String key : SUPPLIER_KEYS) {
            String setting = "sup_" + key;
            db.delete("settings", "key=?", new String[]{setting});
            String value = original.get(key);
            if (value != null && !value.isEmpty()) {
                ContentValues row = new ContentValues();
                row.put("key", setting);
                row.put("value", value);
                db.insertOrThrow("settings", null, row);
            }
        }
    }

    private static void putSupplier(Context context, String key, String value) {
        SQLiteDatabase db = BillingDb.get(context).db();
        ContentValues row = new ContentValues();
        row.put("value", value);
        int updated = db.update("settings", row, "key=?", new String[]{"sup_" + key});
        if (updated == 0) {
            row.put("key", "sup_" + key);
            db.insertOrThrow("settings", null, row);
        }
    }

    private static String state(Invoice invoice) {
        return invoice.number + "|" + invoice.issueDate + "|" + invoice.dueDate + "|"
                + invoice.employerId + "|" + invoice.project + "|" + invoice.description + "|"
                + invoice.amount.toPlainString() + "|" + invoice.vatRate.toPlainString() + "|"
                + invoice.vatCategory + "|" + invoice.pdfPath + "|" + invoice.paid + "|" + invoice.paymentSignature + "|" + invoice.paidAt;
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(xml));
    }

    private static Element child(Element parent, String name) {
        return (Element) parent.getElementsByTagNameNS(InvoiceUbl.CAC_NS, name).item(0);
    }

    private static String text(Element parent, String name) {
        Element child = (Element) parent.getElementsByTagNameNS(InvoiceUbl.CBC_NS, name).item(0);
        return child == null ? "" : child.getTextContent();
    }

    private static byte[] read(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
