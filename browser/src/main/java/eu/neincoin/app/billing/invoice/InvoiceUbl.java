package eu.neincoin.app.billing.invoice;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import eu.neincoin.app.billing.employer.Employer;

public final class InvoiceUbl {
    public static final String UBL_NS = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    public static final String CAC_NS = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    public static final String CBC_NS = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private InvoiceUbl() {}

    public static final class ValidationException extends Exception {
        public final String translationKey;

        public ValidationException(String translationKey) {
            super(translationKey);
            this.translationKey = translationKey;
        }
    }

    public static byte[] generate(Invoice invoice, Employer employer, Map<String, String> supplier,
                                  String currency) throws ValidationException, IOException {
        Validated input = validate(invoice, employer, supplier, currency);
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().newDocument();
            Element root = document.createElementNS(UBL_NS, "Invoice");
            root.setAttribute("xmlns:cac", CAC_NS);
            root.setAttribute("xmlns:cbc", CBC_NS);
            document.appendChild(root);
            basic(document, root, "UBLVersionID", "2.1");
            basic(document, root, "ID", invoice.number.trim());
            basic(document, root, "IssueDate", input.issue.toString());
            basic(document, root, "DueDate", input.due.toString());
            basic(document, root, "InvoiceTypeCode", "380");
            basic(document, root, "DocumentCurrencyCode", input.currency);

            Element supplierParty = aggregate(document, root, "AccountingSupplierParty");
            party(document, aggregate(document, supplierParty, "Party"), input.supplierName,
                    value(supplier, "street"), value(supplier, "city"), value(supplier, "psc"),
                    input.supplierCountry, value(supplier, "icDph"), value(supplier, "dic"),
                    value(supplier, "ico"), value(supplier, "email"));
            Element buyerParty = aggregate(document, root, "AccountingCustomerParty");
            party(document, aggregate(document, buyerParty, "Party"), employer.name.trim(),
                    employer.street, employer.city, "", input.buyerCountry, employer.icDph,
                    employer.dic, employer.ico, employer.email);

            String account = value(supplier, "ucet");
            if (!account.isEmpty()) {
                Element means = aggregate(document, root, "PaymentMeans");
                basic(document, means, "PaymentMeansCode", "30");
                Element financialAccount = aggregate(document, means, "PayeeFinancialAccount");
                basic(document, financialAccount, "ID", account);
            }

            Element taxTotal = aggregate(document, root, "TaxTotal");
            money(document, taxTotal, "TaxAmount", input.tax, input.currency);
            Element subtotal = aggregate(document, taxTotal, "TaxSubtotal");
            money(document, subtotal, "TaxableAmount", input.base, input.currency);
            money(document, subtotal, "TaxAmount", input.tax, input.currency);
            taxCategory(document, aggregate(document, subtotal, "TaxCategory"),
                    input.taxCategory, input.effectiveRate);

            Element totals = aggregate(document, root, "LegalMonetaryTotal");
            money(document, totals, "LineExtensionAmount", input.base, input.currency);
            money(document, totals, "TaxExclusiveAmount", input.base, input.currency);
            money(document, totals, "TaxInclusiveAmount", input.gross, input.currency);
            money(document, totals, "PayableAmount", input.gross, input.currency);

            Element line = aggregate(document, root, "InvoiceLine");
            basic(document, line, "ID", "1");
            Element quantity = basic(document, line, "InvoicedQuantity", "1");
            quantity.setAttribute("unitCode", "C62");
            money(document, line, "LineExtensionAmount", input.base, input.currency);
            Element item = aggregate(document, line, "Item");
            String description = trim(invoice.description);
            if (!description.isEmpty() && !description.equals(input.itemName)) {
                basic(document, item, "Description", description);
            }
            basic(document, item, "Name", input.itemName);
            taxCategory(document, aggregate(document, item, "ClassifiedTaxCategory"),
                    input.taxCategory, input.effectiveRate);
            Element price = aggregate(document, line, "Price");
            money(document, price, "PriceAmount", input.base, input.currency);

            byte[] xml = serialize(document);
            DocumentBuilderFactory verification = DocumentBuilderFactory.newInstance();
            verification.setNamespaceAware(true);
            Document reparsed = verification.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            if (!UBL_NS.equals(reparsed.getDocumentElement().getNamespaceURI())
                    || !"Invoice".equals(reparsed.getDocumentElement().getLocalName())) {
                throw new IOException("Generated UBL document has an invalid root");
            }
            return xml;
        } catch (ParserConfigurationException | TransformerException | SAXException error) {
            throw new IOException("Cannot generate UBL XML", error);
        }
    }

    private static Validated validate(Invoice invoice, Employer employer, Map<String, String> supplier,
                                      String currency) throws ValidationException {
        if (invoice == null || invoice.number == null || invoice.number.trim().isEmpty()) {
            throw new ValidationException("ubl_number_required");
        }
        LocalDate issue;
        LocalDate due;
        try {
            issue = InvoiceStore.parseDate(invoice.issueDate);
        } catch (RuntimeException error) {
            throw new ValidationException("if_invalid_issue");
        }
        try {
            due = InvoiceStore.parseDate(invoice.dueDate);
        } catch (RuntimeException error) {
            throw new ValidationException("if_invalid_due");
        }
        if (due.isBefore(issue)) throw new ValidationException("ubl_due_before_issue");
        String supplierName = value(supplier, "name");
        if (supplierName.isEmpty()) throw new ValidationException("ubl_supplier_required");
        if (employer == null || employer.name == null || employer.name.trim().isEmpty()) {
            throw new ValidationException("ubl_buyer_required");
        }
        String supplierCountry = country(value(supplier, "country"), "SK");
        if (!supplierCountry.matches("[A-Z]{2}")) {
            throw new ValidationException("ubl_supplier_country_invalid");
        }
        String buyerCountry = country(employer.country, "");
        if (!buyerCountry.matches("[A-Z]{2}")) throw new ValidationException("emp_country_invalid");
        String currencyCode = currency == null ? "" : currency.trim().toUpperCase(Locale.ROOT);
        if (!currencyCode.matches("[A-Z]{3}")) throw new ValidationException("ubl_currency_invalid");
        if (invoice.amount == null || invoice.amount.signum() <= 0) {
            throw new ValidationException("ubl_amount_positive");
        }
        if (invoice.vatRate == null || invoice.vatRate.signum() < 0
                || invoice.vatRate.compareTo(ONE_HUNDRED) > 0) {
            throw new ValidationException("if_invalid_vat_rate");
        }
        String vatCategory = invoice.vatCategory == null ? "S"
                : invoice.vatCategory.trim().toUpperCase(Locale.ROOT);
        if (!vatCategory.matches("S|Z|E|O")) throw new ValidationException("if_invalid_vat_category");
        String itemName = invoice.project == null ? "" : invoice.project.trim();
        if (itemName.isEmpty() && invoice.description != null) itemName = invoice.description.trim();
        if (itemName.isEmpty()) throw new ValidationException("ubl_item_required");

        BigDecimal gross = invoice.amount.setScale(2, RoundingMode.HALF_UP);
        if (gross.signum() <= 0) throw new ValidationException("ubl_amount_positive");
        BigDecimal rate = invoice.vatRate.setScale(2, RoundingMode.HALF_UP);
        boolean reverseCharge = employer.reverseCharge;
        if (!reverseCharge && !"S".equals(vatCategory) && rate.signum() != 0) {
            throw new ValidationException("if_invalid_vat_category_rate");
        }
        BigDecimal effectiveRate = reverseCharge ? BigDecimal.ZERO.setScale(2) : rate;
        BigDecimal base;
        if (effectiveRate.signum() == 0) {
            base = gross;
        } else {
            BigDecimal divisor = BigDecimal.ONE.add(effectiveRate.divide(ONE_HUNDRED));
            base = gross.divide(divisor, 2, RoundingMode.HALF_UP);
        }
        BigDecimal tax = gross.subtract(base).setScale(2, RoundingMode.HALF_UP);
        return new Validated(issue, due, supplierName, supplierCountry, buyerCountry, currencyCode,
                itemName, gross, base, tax, effectiveRate, reverseCharge ? "AE" : vatCategory);
    }

    private static void party(Document document, Element party, String name, String street, String city,
                              String postalZone, String country, String vatId, String taxId,
                              String companyId, String email) {
        Element address = aggregate(document, party, "PostalAddress");
        if (!trim(street).isEmpty()) basic(document, address, "StreetName", street.trim());
        if (!trim(city).isEmpty()) basic(document, address, "CityName", city.trim());
        if (!trim(postalZone).isEmpty()) basic(document, address, "PostalZone", postalZone.trim());
        Element countryElement = aggregate(document, address, "Country");
        basic(document, countryElement, "IdentificationCode", country);
        String taxIdentifier = !trim(vatId).isEmpty() ? vatId.trim() : trim(taxId);
        if (!taxIdentifier.isEmpty()) {
            Element partyTax = aggregate(document, party, "PartyTaxScheme");
            basic(document, partyTax, "CompanyID", taxIdentifier);
            Element scheme = aggregate(document, partyTax, "TaxScheme");
            basic(document, scheme, "ID", "VAT");
        }
        Element legal = aggregate(document, party, "PartyLegalEntity");
        basic(document, legal, "RegistrationName", name.trim());
        if (!trim(companyId).isEmpty()) basic(document, legal, "CompanyID", companyId.trim());
        if (!trim(email).isEmpty()) {
            Element contact = aggregate(document, party, "Contact");
            basic(document, contact, "ElectronicMail", email.trim());
        }
    }

    private static void taxCategory(Document document, Element category, String id, BigDecimal rate) {
        basic(document, category, "ID", id);
        basic(document, category, "Percent", decimal(rate));
        Element scheme = aggregate(document, category, "TaxScheme");
        basic(document, scheme, "ID", "VAT");
    }

    private static byte[] serialize(Document document) throws TransformerException {
        TransformerFactory factory = TransformerFactory.newInstance();
        Transformer transformer = factory.newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        transformer.transform(new DOMSource(document), new StreamResult(output));
        return output.toByteArray();
    }

    private static Element aggregate(Document document, Element parent, String name) {
        Element child = document.createElementNS(CAC_NS, "cac:" + name);
        parent.appendChild(child);
        return child;
    }

    private static Element basic(Document document, Element parent, String name, String value) {
        Element child = document.createElementNS(CBC_NS, "cbc:" + name);
        child.setTextContent(value);
        parent.appendChild(child);
        return child;
    }

    private static void money(Document document, Element parent, String name, BigDecimal value,
                              String currency) {
        Element child = basic(document, parent, name, value.setScale(2, RoundingMode.HALF_UP).toPlainString());
        child.setAttribute("currencyID", currency);
    }

    private static String value(Map<String, String> values, String key) {
        if (values == null) return "";
        return trim(values.get(key));
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String country(String value, String fallback) {
        String result = trim(value);
        if (result.isEmpty()) result = fallback;
        return result.toUpperCase(Locale.ROOT);
    }

    private static String decimal(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.signum() == 0 ? "0" : stripped.toPlainString();
    }

    private static final class Validated {
        final LocalDate issue;
        final LocalDate due;
        final String supplierName;
        final String supplierCountry;
        final String buyerCountry;
        final String currency;
        final String itemName;
        final BigDecimal gross;
        final BigDecimal base;
        final BigDecimal tax;
        final BigDecimal effectiveRate;
        final String taxCategory;

        Validated(LocalDate issue, LocalDate due, String supplierName, String supplierCountry,
                  String buyerCountry, String currency, String itemName, BigDecimal gross,
                  BigDecimal base, BigDecimal tax, BigDecimal effectiveRate, String taxCategory) {
            this.issue = issue;
            this.due = due;
            this.supplierName = supplierName;
            this.supplierCountry = supplierCountry;
            this.buyerCountry = buyerCountry;
            this.currency = currency;
            this.itemName = itemName;
            this.gross = gross;
            this.base = base;
            this.tax = tax;
            this.effectiveRate = effectiveRate;
            this.taxCategory = taxCategory;
        }
    }
}
