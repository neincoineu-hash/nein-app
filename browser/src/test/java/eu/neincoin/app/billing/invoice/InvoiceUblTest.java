package eu.neincoin.app.billing.invoice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import eu.neincoin.app.billing.employer.Employer;

public final class InvoiceUblTest {
    @Test public void standardVatCreatesWellFormedDocumentWithConsistentTotals() throws Exception {
        Invoice invoice = invoice();
        invoice.number = "1/2027 & <draft>";
        invoice.project = "Research & <development>";
        Employer employer = employer();
        employer.name = "Buyer & Co";
        Map<String, String> supplier = supplier();
        supplier.put("name", "Supplier & Co");

        byte[] xml = InvoiceUbl.generate(invoice, employer, supplier, "eur");
        Document document = parse(xml);
        Element root = document.getDocumentElement();

        assertEquals(InvoiceUbl.UBL_NS, root.getNamespaceURI());
        assertEquals("2.1", text(root, "UBLVersionID"));
        assertEquals("1/2027 & <draft>", text(root, "ID"));
        assertEquals("2027-01-01", text(root, "IssueDate"));
        assertEquals("2027-01-15", text(root, "DueDate"));
        assertEquals("EUR", text(root, "DocumentCurrencyCode"));
        assertParty(child(root, "AccountingSupplierParty"), "Supplier & Co", "SK");
        assertParty(child(root, "AccountingCustomerParty"), "Buyer & Co", "SK");
        assertMoney(child(root, "TaxTotal"), "TaxAmount", "23.00", "EUR");
        Element subtotal = child(child(root, "TaxTotal"), "TaxSubtotal");
        assertMoney(subtotal, "TaxableAmount", "100.00", "EUR");
        assertMoney(subtotal, "TaxAmount", "23.00", "EUR");
        assertCategory(child(subtotal, "TaxCategory"), "S", "23");
        Element totals = child(root, "LegalMonetaryTotal");
        assertMoney(totals, "LineExtensionAmount", "100.00", "EUR");
        assertMoney(totals, "TaxExclusiveAmount", "100.00", "EUR");
        assertMoney(totals, "TaxInclusiveAmount", "123.00", "EUR");
        assertMoney(totals, "PayableAmount", "123.00", "EUR");
        Element line = child(root, "InvoiceLine");
        assertMoney(line, "LineExtensionAmount", "100.00", "EUR");
        assertEquals("Research & <development>", text(child(line, "Item"), "Name"));
        assertCategory(child(child(line, "Item"), "ClassifiedTaxCategory"), "S", "23");
        assertMoney(child(line, "Price"), "PriceAmount", "100.00", "EUR");
        assertEquals("SK01 0200 0000 0012 3456 7890",
                text(child(root, "PaymentMeans"), "ID"));

        String source = new String(xml, StandardCharsets.UTF_8);
        assertTrue(source.contains("Research &amp; &lt;development&gt;"));
        assertFalse(source.contains("Research & <development>"));
    }

    @Test public void invoiceCurrencyIsUsedForDocumentAndEveryMoneyElement() throws Exception {
        Invoice invoice = invoice();
        invoice.currency = "USD";

        Document document = parse(InvoiceUbl.generate(invoice, employer(), supplier(), invoice.currency));
        Element root = document.getDocumentElement();

        assertEquals("USD", text(root, "DocumentCurrencyCode"));
        assertMoney(child(root, "LegalMonetaryTotal"), "PayableAmount", "123.00", "USD");
        assertMoney(child(child(root, "TaxTotal"), "TaxSubtotal"), "TaxAmount", "23.00", "USD");
        assertMoney(child(child(root, "InvoiceLine"), "Price"), "PriceAmount", "100.00", "USD");
    }

    @Test public void zeroVatAcceptsDecimalCommaAndKeepsWholeAmountAsBase() throws Exception {
        Invoice invoice = invoice();
        invoice.amount = InvoiceStore.parseAmount("475,26");
        assertEquals(BigDecimal.ZERO, new Invoice().vatRate);
        invoice.vatRate = new Invoice().vatRate;

        Document document = parse(InvoiceUbl.generate(invoice, employer(), supplier(), "EUR"));
        Element subtotal = child(child(document.getDocumentElement(), "TaxTotal"), "TaxSubtotal");
        assertMoney(subtotal, "TaxableAmount", "475.26", "EUR");
        assertMoney(subtotal, "TaxAmount", "0.00", "EUR");
        assertCategory(child(subtotal, "TaxCategory"), "S", "0");
        assertMoney(child(document.getDocumentElement(), "LegalMonetaryTotal"),
                "PayableAmount", "475.26", "EUR");
    }

    @Test public void explicitZeroVatCategoriesAreUsedAtSubtotalAndLine() throws Exception {
        for (String category : new String[]{"Z", "E", "O"}) {
            Invoice invoice = invoice();
            invoice.vatRate = BigDecimal.ZERO;
            invoice.vatCategory = category;
            Document document = parse(InvoiceUbl.generate(invoice, employer(), supplier(), "EUR"));
            Element subtotal = child(child(document.getDocumentElement(), "TaxTotal"), "TaxSubtotal");
            assertCategory(child(subtotal, "TaxCategory"), category, "0");
            assertMoney(subtotal, "TaxAmount", "0.00", "EUR");
            assertCategory(child(child(child(document.getDocumentElement(), "InvoiceLine"), "Item"),
                    "ClassifiedTaxCategory"), category, "0");
        }
    }

    @Test public void supplierCountryIsNormalizedWithoutGuessingBuyerTaxRules() throws Exception {
        Map<String, String> supplier = supplier();
        supplier.put("country", "de");
        Document document = parse(InvoiceUbl.generate(invoice(), employer(), supplier, "EUR"));
        Element supplierParty = child(document.getDocumentElement(), "AccountingSupplierParty");
        assertEquals("DE", text(child(child(supplierParty, "PostalAddress"), "Country"),
                "IdentificationCode"));
        Element buyerParty = child(document.getDocumentElement(), "AccountingCustomerParty");
        assertEquals("SK", text(child(child(buyerParty, "PostalAddress"), "Country"),
                "IdentificationCode"));
    }

    @Test public void invalidVatCategoryAndPositiveRateCombinationAreRejected() throws Exception {
        Invoice invalidCategory = invoice();
        invalidCategory.vatCategory = "X";
        assertValidation("if_invalid_vat_category", invalidCategory, employer(), supplier(), "EUR");
        Invoice invalidCombination = invoice();
        invalidCombination.vatCategory = "Z";
        assertValidation("if_invalid_vat_category_rate", invalidCombination, employer(), supplier(), "EUR");
    }

    @Test public void reverseChargeUsesAeAndZeroTax() throws Exception {
        Invoice invoice = invoice();
        invoice.amount = new BigDecimal("100.00");
        Employer employer = employer();
        employer.reverseCharge = true;

        Document document = parse(InvoiceUbl.generate(invoice, employer, supplier(), "EUR"));
        Element subtotal = child(child(document.getDocumentElement(), "TaxTotal"), "TaxSubtotal");
        assertMoney(subtotal, "TaxableAmount", "100.00", "EUR");
        assertMoney(subtotal, "TaxAmount", "0.00", "EUR");
        assertCategory(child(subtotal, "TaxCategory"), "AE", "0");
        assertCategory(child(child(child(document.getDocumentElement(), "InvoiceLine"), "Item"),
                "ClassifiedTaxCategory"), "AE", "0");
    }

    @Test public void roundingPreservesPayableAmount() throws Exception {
        Invoice invoice = invoice();
        invoice.amount = new BigDecimal("100.01");

        Document document = parse(InvoiceUbl.generate(invoice, employer(), supplier(), "EUR"));
        Element subtotal = child(child(document.getDocumentElement(), "TaxTotal"), "TaxSubtotal");
        assertMoney(subtotal, "TaxableAmount", "81.31", "EUR");
        assertMoney(subtotal, "TaxAmount", "18.70", "EUR");
        Element totals = child(document.getDocumentElement(), "LegalMonetaryTotal");
        BigDecimal base = new BigDecimal(text(totals, "TaxExclusiveAmount"));
        BigDecimal tax = new BigDecimal(text(subtotal, "TaxAmount"));
        assertEquals(new BigDecimal("100.01"), base.add(tax));
        assertMoney(totals, "TaxInclusiveAmount", "100.01", "EUR");
        assertMoney(totals, "PayableAmount", "100.01", "EUR");
    }

    @Test public void optionalIdentifiersAndContactAreIncludedOnlyWhenPresent() throws Exception {
        Document complete = parse(InvoiceUbl.generate(invoice(), employer(), supplier(), "EUR"));
        Element supplierParty = child(complete.getDocumentElement(), "AccountingSupplierParty");
        assertEquals("SK2023456789", text(child(supplierParty, "PartyTaxScheme"), "CompanyID"));
        assertEquals("12345678", text(child(supplierParty, "PartyLegalEntity"), "CompanyID"));
        assertEquals("supplier@example.com", text(child(supplierParty, "Contact"), "ElectronicMail"));

        Invoice invoice = invoice();
        Employer employer = employer();
        employer.icDph = "";
        employer.dic = "";
        employer.ico = "";
        employer.email = "";
        Map<String, String> supplier = supplier();
        supplier.put("icDph", "");
        supplier.put("dic", "");
        supplier.put("ico", "");
        supplier.put("email", "");
        supplier.put("ucet", "");
        Document minimal = parse(InvoiceUbl.generate(invoice, employer, supplier, "EUR"));
        assertEquals(0, minimal.getElementsByTagNameNS(InvoiceUbl.CAC_NS, "PartyTaxScheme").getLength());
        assertEquals(0, minimal.getElementsByTagNameNS(InvoiceUbl.CAC_NS, "Contact").getLength());
        assertEquals(0, minimal.getElementsByTagNameNS(InvoiceUbl.CAC_NS, "PaymentMeans").getLength());
    }

    @Test public void missingRequiredFieldsAreRejected() throws Exception {
        Invoice invoice = invoice();
        invoice.number = " ";
        assertValidation("ubl_number_required", invoice, employer(), supplier(), "EUR");
        assertValidation("ubl_supplier_required", invoice(), employer(), new HashMap<>(), "EUR");
        Employer unnamed = employer();
        unnamed.name = "";
        assertValidation("ubl_buyer_required", invoice(), unnamed, supplier(), "EUR");
        Employer invalidCountry = employer();
        invalidCountry.country = "Slovakia";
        assertValidation("emp_country_invalid", invoice(), invalidCountry, supplier(), "EUR");
        Map<String, String> invalidSupplierCountry = supplier();
        invalidSupplierCountry.put("country", "S");
        assertValidation("ubl_supplier_country_invalid", invoice(), employer(), invalidSupplierCountry, "EUR");
        Invoice unnamedItem = invoice();
        unnamedItem.project = "";
        unnamedItem.description = "";
        assertValidation("ubl_item_required", unnamedItem, employer(), supplier(), "EUR");
        assertValidation("ubl_currency_invalid", invoice(), employer(), supplier(), "euro");
    }

    @Test public void invalidDatesAmountsAndVatRatesAreRejected() throws Exception {
        Invoice invalidIssue = invoice();
        invalidIssue.issueDate = "31.2.2027";
        assertValidation("if_invalid_issue", invalidIssue, employer(), supplier(), "EUR");
        Invoice invalidDue = invoice();
        invalidDue.dueDate = "not-a-date";
        assertValidation("if_invalid_due", invalidDue, employer(), supplier(), "EUR");
        Invoice dueBeforeIssue = invoice();
        dueBeforeIssue.dueDate = "31.12.2026";
        assertValidation("ubl_due_before_issue", dueBeforeIssue, employer(), supplier(), "EUR");
        Invoice zero = invoice();
        zero.amount = BigDecimal.ZERO;
        assertValidation("ubl_amount_positive", zero, employer(), supplier(), "EUR");
        Invoice negativeVat = invoice();
        negativeVat.vatRate = new BigDecimal("-0.01");
        assertValidation("if_invalid_vat_rate", negativeVat, employer(), supplier(), "EUR");
        Invoice excessiveVat = invoice();
        excessiveVat.vatRate = new BigDecimal("100.01");
        assertValidation("if_invalid_vat_rate", excessiveVat, employer(), supplier(), "EUR");
    }

    private static void assertValidation(String key, Invoice invoice, Employer employer,
                                         Map<String, String> supplier, String currency) {
        InvoiceUbl.ValidationException error = assertThrows(InvoiceUbl.ValidationException.class,
                () -> InvoiceUbl.generate(invoice, employer, supplier, currency));
        assertEquals(key, error.translationKey);
    }

    private static Invoice invoice() {
        Invoice invoice = new Invoice();
        invoice.number = "1/2027";
        invoice.issueDate = "1.1.2027";
        invoice.dueDate = "15.1.2027";
        invoice.project = "Consulting";
        invoice.description = "Technical advisory";
        invoice.amount = new BigDecimal("123.00");
        invoice.vatRate = new BigDecimal("23");
        return invoice;
    }

    private static Employer employer() {
        Employer employer = new Employer();
        employer.name = "Buyer Ltd";
        employer.street = "Buyer Street 2";
        employer.city = "010 01 Bratislava";
        employer.country = "sk";
        employer.ico = "87654321";
        employer.dic = "1098765432";
        employer.icDph = "SK1098765432";
        employer.email = "buyer@example.com";
        return employer;
    }

    private static Map<String, String> supplier() {
        Map<String, String> supplier = new HashMap<>();
        supplier.put("name", "Supplier Ltd");
        supplier.put("street", "Supplier Street 1");
        supplier.put("psc", "811 01");
        supplier.put("city", "Bratislava");
        supplier.put("country", "SK");
        supplier.put("ico", "12345678");
        supplier.put("dic", "2023456789");
        supplier.put("icDph", "SK2023456789");
        supplier.put("email", "supplier@example.com");
        supplier.put("ucet", "SK01 0200 0000 0012 3456 7890");
        return supplier;
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }

    private static Element child(Element parent, String name) {
        return (Element) parent.getElementsByTagNameNS(InvoiceUbl.CAC_NS, name).item(0);
    }

    private static String text(Element parent, String name) {
        Element child = (Element) parent.getElementsByTagNameNS(InvoiceUbl.CBC_NS, name).item(0);
        return child == null ? "" : child.getTextContent();
    }

    private static void assertParty(Element wrapper, String name, String country) {
        assertEquals(name, text(child(wrapper, "PartyLegalEntity"), "RegistrationName"));
        assertEquals(country, text(child(child(wrapper, "PostalAddress"), "Country"), "IdentificationCode"));
    }

    private static void assertMoney(Element parent, String name, String amount, String currency) {
        Element value = (Element) parent.getElementsByTagNameNS(InvoiceUbl.CBC_NS, name).item(0);
        assertEquals(amount, value.getTextContent());
        assertEquals(currency, value.getAttribute("currencyID"));
    }

    private static void assertCategory(Element category, String id, String percent) {
        assertEquals(id, text(category, "ID"));
        assertEquals(percent, text(category, "Percent"));
        assertEquals("VAT", text(child(category, "TaxScheme"), "ID"));
    }
}
