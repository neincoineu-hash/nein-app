package eu.neincoin.app.billing.invoice;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.io.FileOutputStream;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.pdf.InvoicePdf;
import eu.neincoin.app.billing.ui.BillingText;

public final class InvoiceModuleInstrumentedTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        try {
            runAll(getTargetContext());
            result.putString("result", "Invoice numbering, due days, deletion safety, PDF text and bundle passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    public static void runAll(Context context) throws Exception {
        int year = 2500 + (int) Math.floorMod(System.nanoTime(), 200);
        Employer employer = new Employer();
        employer.name = "ŽĽŠČŤ ÄÖÜ Test s.r.o.";
        employer.street = "Špitálska 24";
        employer.city = "040 01 Košice";
        employer.ico = "51873269";
        employer.dic = "2123456789";
        employer.icDph = "SK2123456789";
        employer.stNrDe = "21462902465";
        employer.email = "ucet@example.com";
        employer.reverseCharge = true;
        employer.dueDays = 23;
        employer.defProject = "Pôvodný projekt";
        employer.defDescription = "Pôvodný popis";
        employer.defPlace = "Pôvodné miesto";
        InvoiceStore.saveEmployer(context, employer);
        Invoice first = null;
        Invoice second = null;
        Invoice saved = null;
        String language = context.getSharedPreferences("nein-billing", Context.MODE_PRIVATE)
                .getString("language", "");
        String appLanguage = context.getSharedPreferences("nein-language", Context.MODE_PRIVATE)
                .getString("language", "");
        try {
            int firstNumber = Math.max(1, InvoiceStore.numericPart(
                    InvoiceStore.nextInvoiceNumber(context, year)));
            first = invoice(year, firstNumber + "/" + year, employer.id, "100.10");
            second = invoice(year, (firstNumber + 8) + "/" + year, employer.id, "200.20");
            InvoiceStore.saveInvoice(context, first, false);
            InvoiceStore.saveInvoice(context, second, false);
            String expected = (firstNumber + 9) + "/" + year;
            check(expected.equals(InvoiceStore.nextInvoiceNumber(context, year)),
                    "Numbering did not use the highest numeric prefix");
            check(InvoiceStore.duplicateNumber(context, second.number, year, 0),
                    "Duplicate number was not detected");
            check(!InvoiceStore.duplicateNumber(context, second.number, year, second.id),
                    "Editing an invoice was incorrectly treated as a duplicate");
            List<Invoice> sorted = InvoiceStore.invoices(context, year);
            check(sorted.indexOf(first) < sorted.indexOf(second) ||
                            numericPosition(sorted, first.id) < numericPosition(sorted, second.id),
                    "Invoices were not sorted numerically");

            saved = invoice(1999, expected, employer.id, "1234.56");
            saved.issueDate = "31.12." + year;
            saved.dueDate = "23.1." + (year + 1);
            saved.project = "Nový projekt Žatec";
            saved.currency = "USD";
            saved.description = "Práce v Ťažkých Štítoch – číslo žľab №";
            saved.place = "Ľubotín – výrobná hala";
            saved.dateFrom = "1.12." + year;
            saved.dateTo = "20.12." + year;
            File pdf = InvoicePdf.generate(context, saved, employer);
            check(BillingFiles.isEncrypted(pdf), "Generated invoice PDF is not encrypted");
            try (BillingFiles.Plaintext plaintext = BillingFiles.materializePlaintext(context, pdf);
                 PDDocument document = PDDocument.load(plaintext.file())) {
                check(document.getNumberOfPages() == 1, "Encrypted generated PDF is unreadable");
            }
            saved.pdfPath = BillingFiles.relative(context, pdf);
            InvoiceStore.saveInvoice(context, saved, true);
            Invoice stored = InvoiceStore.invoice(context, saved.id);
            check(stored.year == year, "Invoice year was not derived from its issue date");
            check(new BigDecimal("1234.56").compareTo(stored.amount) == 0,
                    "BigDecimal amount changed while saving");
            check("USD".equals(stored.currency), "Invoice currency did not survive database storage");
            Employer unchanged = InvoiceStore.employer(context, employer.id);
            check(unchanged.dueDays == 23, "Client dueDays were reset");
            check(employer.name.equals(unchanged.name) && employer.street.equals(unchanged.street)
                            && employer.city.equals(unchanged.city) && employer.ico.equals(unchanged.ico)
                            && employer.dic.equals(unchanged.dic) && employer.icDph.equals(unchanged.icDph)
                            && employer.stNrDe.equals(unchanged.stNrDe) && employer.email.equals(unchanged.email)
                            && unchanged.reverseCharge,
                    "Updating invoice defaults changed other client fields");
            check(saved.project.equals(unchanged.defProject) && saved.description.equals(unchanged.defDescription)
                            && saved.place.equals(unchanged.defPlace),
                    "Invoice defaults were not updated");
            try {
                InvoiceStore.deleteEmployer(context, employer.id);
                throw new AssertionError("Client with invoice history could be deleted");
            } catch (InvoiceStore.EmployerInUseException expectedError) {
                check(expectedError.invoiceCount == 3, "Client invoice count was incorrect");
            }

            context.getSharedPreferences("nein-language", Context.MODE_PRIVATE)
                    .edit().putString("language", "sk").apply();
            Map<String, String> supplier = new HashMap<>();
            supplier.put("name", "Dodávateľ ŽĽ s.r.o.");
            supplier.put("street", "Široká 8");
            supplier.put("psc", "040 01");
            supplier.put("city", "Košice");
            supplier.put("tel", "+421 900 000 000");
            supplier.put("email", "faktury@example.com");
            supplier.put("ico", "12345678");
            supplier.put("dic", "2023456789");
            supplier.put("ucet", "SK31 1200 0000 1987 6543 2100");
            supplier.put("stNr", "123/456/789");
            byte[] bytes = InvoicePdf.build(context, stored, unchanged, supplier, "€");
            String text;
            try (PDDocument document = PDDocument.load(bytes)) {
                check(document.getNumberOfPages() == 1, "Single invoice did not produce one page");
                text = new PDFTextStripper().getText(document);
            }
            check(text.contains("ŽĽŠČŤ") && text.contains("Dodávateľ") && text.contains("Ťažkých")
                            && text.contains("Ľubotín"),
                    "PDF text extraction did not preserve diacritics");
            check(text.contains("§ 13b UStG") && text.contains("Prenos daňovej povinnosti"),
                    "Reverse-charge text is missing");
            check(text.contains("St.Nr.") && text.contains("ST.Nr.-DE")
                            && text.contains("21462902465"),
                    "Reverse-charge tax numbers are missing");
            check(text.contains("DAŇ 0,00%") && text.contains("CELKOM"),
                    "Zero tax or total is missing");

            stored.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
            stored.cryptoAsset = "SOL";
            stored.cryptoAmount = "1.234567891";
            stored.cryptoRate = "200";
            stored.cryptoRateCurrency = "EUR";
            stored.cryptoRateSource = "CoinGecko + Frankfurter";
            stored.cryptoRateAt = 1_700_000_000_000L;
            stored.paymentReference = "11111111111111111111111111111111";
            byte[] cryptoPdf = InvoicePdf.build(context, stored, unchanged, supplier, "€");
            try (PDDocument document = PDDocument.load(cryptoPdf)) {
                String cryptoText = new PDFTextStripper().getText(document);
                String expectedTime = java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT,
                        eu.neincoin.app.billing.settings.BillingFormat.locale(context))
                        .format(new java.util.Date(stored.cryptoRateAt));
                check(cryptoText.contains("CoinGecko + Frankfurter") && cryptoText.contains("200 EUR")
                                && cryptoText.contains(expectedTime),
                        "PDF rate mismatch. Expected time: " + expectedTime + "; PDF: " + cryptoText);
            }
            String expectedUri = InvoiceStore.paymentUri(stored,
                    InvoiceText.f(context, "inv_no", stored.number),
                    InvoiceText.f(context, "if_subject", stored.number));
            check(expectedUri.equals(decodePaymentQr(context, cryptoPdf)),
                    "QR decoded from the actual rendered PDF has the wrong Solana Pay URI");
            stored.paid = true;
            stored.paymentSignature = "";
            try (PDDocument document = PDDocument.load(InvoicePdf.build(
                    context, stored, unchanged, supplier, "€"))) {
                String paidText = new PDFTextStripper().getText(document);
                check(paidText.contains(InvoiceText.t(context, "pdf_paid_manual"))
                                && !paidText.contains(InvoiceText.t(context, "pdf_paid_crypto")),
                        "Manual paid status is not visually distinct in PDF");
            }
            stored.paymentSignature = "verified-fixture-signature";
            try (PDDocument document = PDDocument.load(InvoicePdf.build(
                    context, stored, unchanged, supplier, "€"))) {
                check(new PDFTextStripper().getText(document).contains(
                                InvoiceText.t(context, "pdf_paid_crypto")),
                        "Blockchain-verified paid status is missing in PDF");
            }
            stored.paid = false;
            stored.paymentSignature = "";
            verifyStorePaymentTransitions(context, first, second);

            byte[] bundle = InvoicePdf.build(context, Arrays.asList(first, second),
                    Arrays.asList(unchanged, unchanged), supplier, "€");
            try (PDDocument document = PDDocument.load(bundle)) {
                check(document.getNumberOfPages() == 2, "Invoice bundle did not contain both invoices");
            }
        } finally {
            context.getSharedPreferences("nein-billing", Context.MODE_PRIVATE).edit()
                    .putString("language", language).apply();
            context.getSharedPreferences("nein-language", Context.MODE_PRIVATE).edit()
                    .putString("language", appLanguage).apply();
            for (Invoice invoice : new Invoice[]{first, second, saved}) {
                if (invoice != null && invoice.id != 0) InvoiceStore.deleteInvoice(context, invoice);
            }
            if (InvoiceStore.invoiceCount(context, employer.id) == 0) {
                InvoiceStore.deleteEmployer(context, employer.id);
            }
        }
    }

    private static String decodePaymentQr(Context context, byte[] bytes) throws Exception {
        File file = new File(context.getCacheDir(), "invoice-payment-qr-test.pdf");
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(bytes);
        }
        ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        Bitmap rendered = null;
        Bitmap crop = null;
        try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
            PdfRenderer.Page page = renderer.openPage(0);
            try {
                int scale = 4;
                rendered = Bitmap.createBitmap(page.getWidth() * scale, page.getHeight() * scale,
                        Bitmap.Config.ARGB_8888);
                rendered.eraseColor(android.graphics.Color.WHITE);
                Matrix transform = new Matrix();
                transform.setScale(scale, scale);
                page.render(rendered, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                float unitX = rendered.getWidth() / (float) page.getWidth();
                float unitY = rendered.getHeight() / (float) page.getHeight();
                int left = Math.round(35 * unitX);
                int top = Math.round((page.getHeight() - 202) * unitY);
                int size = Math.round(114 * Math.min(unitX, unitY));
                crop = Bitmap.createBitmap(rendered, left, top, size, size);
                int[] pixels = new int[size * size];
                crop.getPixels(pixels, 0, size, 0, 0, size, size);
                RGBLuminanceSource source = new RGBLuminanceSource(size, size, pixels);
                return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
            } finally {
                page.close();
            }
        } finally {
            descriptor.close();
            if (crop != null) crop.recycle();
            if (rendered != null) rendered.recycle();
            file.delete();
        }
    }

    private static void verifyStorePaymentTransitions(Context context, Invoice first, Invoice second)
            throws Exception {
        first.cryptoRecipient = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";
        first.cryptoAsset = "SOL";
        first.cryptoAmount = "1.25";
        first.cryptoRate = "200";
        first.cryptoRateCurrency = "EUR";
        first.cryptoRateSource = "CoinGecko + Frankfurter";
        first.cryptoRateAt = 1_700_000_000_000L;
        first.paymentReference = "11111111111111111111111111111111";
        InvoiceStore.saveInvoice(context, first, false);
        Invoice unchangedManualSave = InvoiceStore.invoice(context, first.id);
        unchangedManualSave.cryptoRate = "";
        unchangedManualSave.cryptoRateCurrency = "";
        unchangedManualSave.cryptoRateSource = "";
        unchangedManualSave.cryptoRateAt = 0;
        InvoiceStore.saveInvoice(context, unchangedManualSave, false);
        Invoice preserved = InvoiceStore.invoice(context, first.id);
        check(preserved.hasCryptoRateProvenance() && "200".equals(preserved.cryptoRate)
                        && preserved.cryptoRateAt == 1_700_000_000_000L,
                "Unchanged manual save dropped existing rate provenance");
        preserved.cryptoAmount = "1.50";
        preserved.cryptoRate = "";
        preserved.cryptoRateCurrency = "";
        preserved.cryptoRateSource = "";
        preserved.cryptoRateAt = 0;
        InvoiceStore.saveInvoice(context, preserved, false);
        check(!InvoiceStore.invoice(context, first.id).hasCryptoRateProvenance(),
                "Manual crypto amount change retained obsolete rate provenance");
        second.cryptoRecipient = first.cryptoRecipient;
        second.cryptoAsset = "SOL";
        second.cryptoAmount = "2.50";
        second.paymentReference = first.cryptoRecipient;
        InvoiceStore.saveInvoice(context, second, false);

        String uniqueReference = second.paymentReference;
        second.paymentReference = first.paymentReference;
        try {
            InvoiceStore.saveInvoice(context, second, false);
            throw new AssertionError("Duplicate payment reference was accepted");
        } catch (InvoiceStore.ValidationException expected) {
            check("if_reference_used".equals(expected.translationKey), "Wrong duplicate-reference error");
        }
        second.paymentReference = uniqueReference;

        String signature = "shared-verified-payment-signature";
        InvoiceStore.completeVerifiedPayment(context, first.id, first.paymentReference,
                signature, 1_700_000_000_000L);
        InvoiceStore.completeVerifiedPayment(context, first.id, first.paymentReference,
                signature, 1_700_000_000_000L);
        Invoice paid = InvoiceStore.invoice(context, first.id);
        check(paid.isCryptoPaid() && paid.paidAt == 1_700_000_000_000L,
                "Verified payment completion is not idempotent");
        try {
            InvoiceStore.completeVerifiedPayment(context, second.id, second.paymentReference,
                    signature, 1_700_000_000_000L);
            throw new AssertionError("A signature was reused across invoices");
        } catch (InvoiceStore.PaymentException expected) {
            check("if_signature_used".equals(expected.translationKey), "Wrong duplicate-signature error");
        }
        check(!InvoiceStore.invoice(context, second.id).paid,
                "Rejected signature changed the second invoice to paid");
        try {
            InvoiceStore.saveInvoice(context, paid, false);
            throw new AssertionError("A paid invoice was edited without reset");
        } catch (InvoiceStore.ValidationException expected) {
            check("if_paid_locked".equals(expected.translationKey), "Wrong paid-lock error");
        }

        Invoice manual = InvoiceStore.markManualPaid(context, second.id);
        check(manual.paid && !manual.isCryptoPaid() && manual.paymentSignature.isEmpty()
                        && manual.paidAt > 0, "Manual paid status is not distinct");
        InvoiceStore.resetPaid(context, first.id);
        InvoiceStore.resetPaid(context, second.id);
        check(!InvoiceStore.invoice(context, first.id).paid
                        && !InvoiceStore.invoice(context, second.id).paid,
                "Reset did not leave both invoices unpaid");
    }

    private static Invoice invoice(int year, String number, long employerId, String amount) {
        Invoice invoice = new Invoice();
        invoice.year = year;
        invoice.number = number;
        invoice.issueDate = "15.6." + year;
        invoice.dueDate = "29.6." + year;
        invoice.employerId = employerId;
        invoice.project = "Stavba";
        invoice.description = "Montážne práce";
        invoice.place = "Hala";
        invoice.dateFrom = "1.6." + year;
        invoice.dateTo = "14.6." + year;
        invoice.amount = new BigDecimal(amount);
        return invoice;
    }

    private static int numericPosition(List<Invoice> invoices, long id) {
        for (int index = 0; index < invoices.size(); index++) if (invoices.get(index).id == id) return index;
        return -1;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
