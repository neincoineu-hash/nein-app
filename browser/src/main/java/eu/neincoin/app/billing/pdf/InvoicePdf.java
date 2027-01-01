package eu.neincoin.app.billing.pdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.font.PDFont;
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.neincoin.app.InvoicePaymentSupport;
import eu.neincoin.app.billing.data.BillingFiles;
import eu.neincoin.app.billing.employer.Employer;
import eu.neincoin.app.billing.invoice.Invoice;
import eu.neincoin.app.billing.invoice.InvoiceStore;
import eu.neincoin.app.billing.invoice.InvoiceText;

public final class InvoicePdf {
    private static final float MARGIN = 40;
    private static final float BODY = 10;
    private static final float LINE = 13;
    private static boolean initialized;

    private InvoicePdf() {}

    public static File generate(Context context, Invoice invoice, Employer employer) throws IOException {
        File directory = new File(BillingFiles.root(context), "faktury/" + invoice.year);
        File output = new File(directory, "faktura_" + safeName(invoice.number) + ".pdf");
        write(context, output, Collections.singletonList(invoice), Collections.singletonList(employer),
                InvoiceStore.supplier(context));
        return output;
    }

    public static File generatePreview(Context context, Invoice invoice, Employer employer) throws IOException {
        File directory = new File(BillingFiles.root(context), "faktury/previews");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create preview folder");
        File[] old = directory.listFiles();
        if (old != null) {
            long cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
            for (File file : old) if (file.isFile() && file.lastModified() < cutoff) file.delete();
        }
        File output = new File(directory, UUID.randomUUID() + ".pdf");
        write(context, output, Collections.singletonList(invoice), Collections.singletonList(employer),
                InvoiceStore.supplier(context));
        return output;
    }

    public static File generateBundle(Context context, int year, List<Invoice> invoices) throws IOException {
        List<Employer> employers = new ArrayList<>();
        for (Invoice invoice : invoices) {
            Employer employer = InvoiceStore.employer(context, invoice.employerId);
            if (employer == null) throw new IOException(InvoiceText.t(context, "inv_no_emp"));
            employers.add(employer);
        }
        File directory = new File(BillingFiles.root(context), "faktury/" + year);
        File output = new File(directory, "faktury_" + year + ".pdf");
        write(context, output, invoices, employers, InvoiceStore.supplier(context));
        return output;
    }

    public static byte[] build(Context context, Invoice invoice, Employer employer,
                               Map<String, String> supplier, String currency) throws IOException {
        return build(context, Collections.singletonList(invoice), Collections.singletonList(employer), supplier, currency);
    }

    public static byte[] build(Context context, List<Invoice> invoices, List<Employer> employers,
                               Map<String, String> supplier) throws IOException {
        return buildInternal(context, invoices, employers, supplier, null);
    }

    public static byte[] build(Context context, List<Invoice> invoices, List<Employer> employers,
                               Map<String, String> supplier, String currency) throws IOException {
        return buildInternal(context, invoices, employers, supplier, currency);
    }

    private static byte[] buildInternal(Context context, List<Invoice> invoices, List<Employer> employers,
                                        Map<String, String> supplier, String currency) throws IOException {
        if (invoices.size() != employers.size()) throw new IllegalArgumentException("Invoice/client count differs");
        initialize(context);
        try (PDDocument document = new PDDocument();
             InputStream regularInput = context.getAssets().open("billing/fonts/DejaVuSans.ttf");
             InputStream boldInput = context.getAssets().open("billing/fonts/DejaVuSans-Bold.ttf")) {
            PDType0Font regular = PDType0Font.load(document, regularInput);
            PDType0Font bold = PDType0Font.load(document, boldInput);
            for (int index = 0; index < invoices.size(); index++) {
                Invoice invoice = invoices.get(index);
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                drawInvoice(context, document, page, regular, bold, invoice, employers.get(index),
                        supplier, currency == null ? InvoiceStore.normalizeCurrency(invoice.currency) : currency);
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }

    private static void write(Context context, File output, List<Invoice> invoices, List<Employer> employers,
                              Map<String, String> supplier) throws IOException {
        File parent = output.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Cannot create invoice folder");
        }
        byte[] bytes = build(context, invoices, employers, supplier);
        if (bytes.length == 0) throw new IOException(InvoiceText.t(context, "pdf_empty"));
        try (InputStream input = new java.io.ByteArrayInputStream(bytes)) {
            BillingFiles.writeEncrypted(context, input, output);
        }
    }

    private static synchronized void initialize(Context context) {
        if (!initialized) {
            PDFBoxResourceLoader.init(context.getApplicationContext());
            initialized = true;
        }
    }

    private static void drawInvoice(Context context, PDDocument document, PDPage page,
                                    PDType0Font regular, PDType0Font bold, Invoice invoice, Employer employer,
                                    Map<String, String> supplier, String currency) throws IOException {
        float width = page.getMediaBox().getWidth();
        float usable = width - 2 * MARGIN;
        float y = page.getMediaBox().getHeight() - MARGIN - 16;
        try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
            drawRight(stream, bold, 16, InvoiceText.f(context, "inv_no", invoice.number), width - MARGIN, y);
            y -= 30;
            y = draw(stream, bold, 13, value(supplier, "name"), MARGIN, y, usable);
            y -= 4;
            y = draw(stream, regular, BODY, value(supplier, "street"), MARGIN, y, usable);
            String postal = (value(supplier, "psc") + " " + value(supplier, "city")).trim();
            y = draw(stream, regular, BODY, postal, MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_tel", value(supplier, "tel")), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_email", value(supplier, "email")), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_ico", value(supplier, "ico")), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_dic", value(supplier, "dic")), MARGIN, y, usable);
            y -= 16;
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_issued", invoice.issueDate), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_due", invoice.dueDate), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.t(context, "pdf_paym"), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_account", value(supplier, "ucet")), MARGIN, y, usable);
            y -= 24;
            y = draw(stream, bold, 12, InvoiceText.t(context, "pdf_billaddr"), MARGIN, y, usable);
            y -= 6;
            y = draw(stream, bold, BODY, employer.name, MARGIN, y, usable);
            y = draw(stream, regular, BODY, employer.street, MARGIN, y, usable);
            y = draw(stream, regular, BODY, employer.city, MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_ico", employer.ico), MARGIN, y, usable);
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_dic", employer.dic), MARGIN, y, usable);
            if (!employer.icDph.isEmpty()) {
                y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_icdph", employer.icDph), MARGIN, y, usable);
            }
            y -= 18;

            List<String> projectLines = wrap(bold, BODY, invoice.project, usable * 0.75f - 12);
            float tableHeight = Math.max(25, projectLines.size() * LINE + 12);
            float split = MARGIN + usable * 0.75f;
            stream.setLineWidth(0.7f);
            stream.addRect(MARGIN, y - tableHeight + 10, usable, tableHeight);
            stream.moveTo(split, y + 10);
            stream.lineTo(split, y - tableHeight + 10);
            stream.stroke();
            float projectY = y;
            for (String line : projectLines) {
                drawLine(stream, bold, BODY, line, MARGIN + 6, projectY);
                projectY -= LINE;
            }
            drawRight(stream, bold, BODY, plainMoney(invoice.amount), width - MARGIN - 6, y);
            y = y - tableHeight - 2;

            y = draw(stream, regular, BODY, invoice.description, MARGIN, y, usable);
            y = draw(stream, regular, BODY, invoice.place, MARGIN, y, usable);
            y -= 4;
            y = draw(stream, regular, BODY, InvoiceText.f(context, "pdf_oddo", invoice.dateFrom, invoice.dateTo),
                    MARGIN, y, usable);
            y -= 16;
            if (employer.reverseCharge) {
                y = draw(stream, bold, BODY, InvoiceText.t(context, "pdf_rc1"), MARGIN, y, usable);
                y = draw(stream, regular, BODY, InvoiceText.t(context, "pdf_rc2"), MARGIN, y, usable);
                y -= 6;
                if (!value(supplier, "stNr").isEmpty()) {
                    y = draw(stream, regular, BODY, "St.Nr. " + value(supplier, "name") + ": "
                            + value(supplier, "stNr"), MARGIN, y, usable);
                }
                if (!employer.stNrDe.isEmpty()) {
                    y = draw(stream, regular, BODY, "ST.Nr.-DE " + employer.name + ": " + employer.stNrDe,
                            MARGIN, y, usable);
                }
                y -= 24;
            } else {
                y -= 16;
            }

            float totalsY = Math.max(y, 128);
            drawRight(stream, regular, BODY, InvoiceText.f(context, "pdf_subtotal",
                    plainMoney(invoice.amount), currency), width - MARGIN, totalsY);
            drawRight(stream, regular, BODY, InvoiceText.t(context, "pdf_tax0"), width - MARGIN, totalsY - LINE);
            drawRight(stream, bold, 14, InvoiceText.f(context, "pdf_total",
                    InvoiceText.money(context, invoice.amount, currency)), width - MARGIN, totalsY - 36);
            drawPayment(context, document, stream, regular, bold, invoice);
            drawLine(stream, regular, BODY, InvoiceText.t(context, "pdf_issuedby"), MARGIN, 76);
            drawLine(stream, regular, BODY, value(supplier, "name"), MARGIN, 40);
        }
    }

    private static void drawPayment(Context context, PDDocument document, PDPageContentStream stream,
                                    PDType0Font regular, PDType0Font bold, Invoice invoice) throws IOException {
        if (!invoice.paid && !invoice.hasCryptoPayment()) return;
        if (invoice.hasCryptoPayment()) {
            drawLine(stream, bold, BODY, InvoiceText.t(context, "pdf_scan_payment"), MARGIN, 224);
            drawLine(stream, bold, 12, invoice.cryptoAmount + " " + invoice.cryptoAsset, MARGIN, 208);
        }
        if (invoice.paid) {
            if (invoice.isCryptoPaid()) stream.setNonStrokingColor(0, 125, 75);
            else stream.setNonStrokingColor(190, 100, 0);
            drawLine(stream, bold, 13, InvoiceText.t(context,
                    invoice.isCryptoPaid() ? "pdf_paid_crypto" : "pdf_paid_manual"),
                    MARGIN, invoice.hasCryptoPayment() ? 184 : 142);
            stream.setNonStrokingColor(0, 0, 0);
        } else {
            String uri = InvoiceStore.paymentUri(invoice, InvoiceText.f(context, "inv_no", invoice.number),
                    InvoiceText.f(context, "if_subject", invoice.number));
            Bitmap bitmap;
            try {
                bitmap = InvoicePaymentSupport.paymentQr(uri, 512);
            } catch (com.google.zxing.WriterException error) {
                throw new IOException("Cannot create invoice payment QR", error);
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            try {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)) {
                    throw new IOException("Cannot encode invoice payment QR");
                }
                PDImageXObject image = PDImageXObject.createFromByteArray(
                        document, png.toByteArray(), "solana-payment-qr");
                stream.drawImage(image, MARGIN, 93, 104, 104);
            } finally {
                bitmap.recycle();
                png.close();
            }
        }
        if (invoice.hasCryptoPayment()) {
            drawLine(stream, regular, 6, InvoiceText.f(context, "pdf_payment_reference",
                    invoice.paymentReference), MARGIN, invoice.paid ? 168 : 84);
        }
        if (invoice.hasCryptoPayment() && invoice.hasCryptoRateProvenance()) {
            String time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT,
                    eu.neincoin.app.billing.settings.BillingFormat.locale(context))
                    .format(new Date(invoice.cryptoRateAt));
            String provenance = InvoiceText.f(context, "pdf_rate_provenance", invoice.cryptoAsset,
                    invoice.cryptoRate, invoice.cryptoRateCurrency, invoice.cryptoRateSource, time);
            draw(stream, regular, 6, provenance, invoice.paid ? MARGIN : 160,
                    invoice.paid ? 156 : 126, invoice.paid ? 515 : 395);
        }
    }

    private static float draw(PDPageContentStream stream, PDFont font, float size, String text,
                              float x, float y, float width) throws IOException {
        List<String> lines = wrap(font, size, text == null ? "" : text, width);
        for (String line : lines) {
            drawLine(stream, font, size, line, x, y);
            y -= LINE;
        }
        return y;
    }

    private static void drawLine(PDPageContentStream stream, PDFont font, float size, String text,
                                 float x, float y) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.newLineAtOffset(x, y);
        stream.showText(text == null ? "" : text.replace("\t", " ").replace("\r", " ").replace("\n", " "));
        stream.endText();
    }

    private static void drawRight(PDPageContentStream stream, PDFont font, float size, String text,
                                  float right, float baseline) throws IOException {
        float x = right - textWidth(font, size, text);
        drawLine(stream, font, size, text, Math.max(MARGIN, x), baseline);
    }

    private static List<String> wrap(PDFont font, float size, String text, float width) throws IOException {
        List<String> result = new ArrayList<>();
        String[] paragraphs = (text == null ? "" : text).replace("\r", "").split("\n", -1);
        for (String paragraph : paragraphs) {
            if (paragraph.isEmpty()) {
                result.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                if (word.isEmpty()) continue;
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (textWidth(font, size, candidate) <= width) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (line.length() > 0) {
                    result.add(line.toString());
                    line.setLength(0);
                }
                while (textWidth(font, size, word) > width && word.length() > 1) {
                    int end = word.length() - 1;
                    while (end > 1 && textWidth(font, size, word.substring(0, end)) > width) end--;
                    result.add(word.substring(0, end));
                    word = word.substring(end);
                }
                line.append(word);
            }
            if (line.length() > 0) result.add(line.toString());
        }
        if (result.isEmpty()) result.add("");
        return result;
    }

    private static float textWidth(PDFont font, float size, String text) throws IOException {
        return font.getStringWidth(text) / 1000f * size;
    }

    private static String plainMoney(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String safeName(String number) {
        String safe = number == null ? "invoice" : number.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isEmpty() ? "invoice" : safe;
    }

    private static String value(Map<String, String> values, String key) {
        String value = values.get(key);
        return value == null ? "" : value;
    }
}
