package eu.neincoin.app.billing.expense;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public final class ExpenseParserTest {
    @Test public void emptyInputReturnsSafeDefaults() {
        assertDefaults(ExpenseParser.parse(null));
        assertDefaults(ExpenseParser.parse(" \n"));
    }

    @Test public void parsesNayReceipt() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "NAY a.s.\nDátum: 7.1.2025\nCelková suma s DPH 11,20 EUR");

        assertEquals("NAY a.s.", result.supplier);
        assertEquals("2025-01-07", result.date);
        assertAmount(11.20, result);
    }

    @Test public void parsesAlzaAmountOnFollowingLine() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Alza.cz a.s.\nDate of purchase: 2025/02/03\nCelkom k úhrade\n21,75 EUR");

        assertEquals("Alza.cz a.s.", result.supplier);
        assertEquals("2025-02-03", result.date);
        assertAmount(21.75, result);
    }

    @Test public void parsesHighwayPayableAmount() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Národná diaľničná spoločnosť, a.s.\nNA ZAPLATENIE 17,10 EUR");

        assertEquals("Národná diaľničná spoločnosť, a.s.", result.supplier);
        assertAmount(17.10, result);
    }

    @Test public void ardonUsesRightmostEuroTotalInsteadOfCzkColumn() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "ARDON s.r.o.\nCelkovo 1 504,00 CZK 60,32 EUR\n"
                        + "jiný účet určený Českou spořitelnou, a.s.\n");

        assertEquals("ARDON s.r.o.", result.supplier);
        assertAmount(60.32, result);
    }

    @Test public void parsesGermanSupplierMonthAndAmount() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Beispiel Handel GmbH\nBelegdatum: 5. März 2025\nGesamtbetrag 12,40 €");

        assertEquals("Beispiel Handel GmbH", result.supplier);
        assertEquals("2025-03-05", result.date);
        assertAmount(12.40, result);
    }

    @Test public void parsesShoptetOrderTotal() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Shoptet s.r.o.\nObjednávka celkom\n18,10 EUR");

        assertEquals("Shoptet s.r.o.", result.supplier);
        assertAmount(18.10, result);
    }

    @Test public void padsSingleDigitDatePartsAndValidatesDate() {
        assertEquals("2025-07-04", ExpenseParser.parse("Datum 4.7.2025").date);
        assertEquals("2025-07-04", ExpenseParser.parse("Date 2025-7-4").date);
        assertEquals("2025-07-04", ExpenseParser.parse("Date 4/7/2025").date);
        assertEquals("", ExpenseParser.parse("Datum 31.2.2025").date);
    }

    @Test public void doesNotGuessArbitraryMaximumAmount() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Merchant s.r.o.\nPoložka 99,99 EUR\nDPH 20,00 EUR\nRecycling fee 3,00 EUR");

        assertNull(result.amount);
    }

    @Test public void ignoresBuyerAndBankWhenSupplierIsLabeledOnNextLine() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Odberateľ: Buyer s.r.o.\nTatra banka, a.s.\nDodávateľ:\nACME s.r.o.\nTotal 10,00 EUR");

        assertEquals("ACME s.r.o.", result.supplier);
        assertAmount(10.00, result);
    }

    @Test public void temuOrderTotalSkipsProductQuantityLine() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Temu\nOrder summary\n3 items\nOrder total\n3\n18,10 EUR");

        assertEquals("Temu", result.supplier);
        assertAmount(18.10, result);
        assertNull(ExpenseParser.parse("Temu\nOrder total (3 items)").amount);
    }

    @Test public void acceptsTaxInclusiveTotalAndSkipsReceiptHeading() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Receipt #123\nACME\nTotal\n12,40 EUR incl. VAT");

        assertEquals("ACME", result.supplier);
        assertAmount(12.40, result);
    }

    @Test public void choosesTotalFromBaseVatAndTotalColumns() {
        ExpenseSuggestion sameLine = ExpenseParser.parse("Total 50,00 10,00 60,00 EUR");
        ExpenseSuggestion followingLines = ExpenseParser.parse(
                "Celkovo\nZáklad DPH Spolu\n1 000,00 200,00 1 200,00 EUR");

        assertAmount(60.00, sameLine);
        assertAmount(1200.00, followingLines);
    }

    @Test public void strongPayableLabelWinsOverItemTaxAndRecyclingAmounts() {
        ExpenseSuggestion result = ExpenseParser.parse(
                "Item total 99,00 EUR\nDPH 20,00 EUR\nRecycling fee 2,00 EUR\nAmount due 121,00 EUR");

        assertAmount(121.00, result);
        assertNull(ExpenseParser.parse("Item total 99,00 EUR").amount);
        assertNull(ExpenseParser.parse("VAT total 20,00 EUR").amount);
    }

    @Test public void parsesThousandsAndDecimalSeparators() {
        assertAmount(1234.56, ExpenseParser.parse("Gesamt Brutto 1 234,56 €"));
        assertAmount(1234.56, ExpenseParser.parse("Total 1,234.56 EUR"));
        assertAmount(1234.56, ExpenseParser.parse("Zu zahlen 1.234,56 EUR"));
        assertAmount(1234.56, ExpenseParser.parse("Total 1 234.56 EUR"));
    }

    @Test public void parsesEnglishSlovakAndGermanMonthNames() {
        assertEquals("2025-03-05", ExpenseParser.parse("Date: March 5, 2025").date);
        assertEquals("2025-01-07", ExpenseParser.parse("Dátum: 7. januára 2025").date);
        assertEquals("2025-12-09", ExpenseParser.parse("Kaufdatum: 9. Dezember 2025").date);
    }

    @Test public void acceptsSupplierLabelAndCommonBusinessSuffixes() {
        assertEquals("Example Ltd", ExpenseParser.parse("Seller:\nExample Ltd").supplier);
        assertEquals("Example Inc.", ExpenseParser.parse("Supplier: Example Inc.").supplier);
        assertEquals("Beispiel GmbH", ExpenseParser.parse("Verkäufer: Beispiel GmbH").supplier);
    }

    @Test public void assignsOnlyClearExpenseCategories() {
        assertEquals("telefon", ExpenseParser.parse("Mobile phone internet").category);
        assertEquals("phm", ExpenseParser.parse("PHM fuel").category);
        assertEquals("", ExpenseParser.parse("Doprava").category);
        assertEquals("vypis", ExpenseParser.parse("Bank statement").category);
        assertEquals("vypis", ExpenseParser.parse("Výpis z účtu").category);
        assertEquals("", ExpenseParser.parse("NAY a.s.").category);
    }

    @Test public void parsesTwoColumnNaySupplierAndPayableTotal() {
        ExpenseSuggestion result = ExpenseParser.parse("KÓPIA DOKLADU 383650007251\n"
                + "Dodávateľ: Odberateľ:\nNAY a.s.\nOdberateľ\n"
                + "7.6.2025Dátum vystavenia:\n"
                + "EURCelkovo k úhrade s\nDPH:\n11,20\n");
        assertEquals("NAY a.s.", result.supplier);
        assertEquals("2025-06-07", result.date);
        assertAmount(11.20, result);
    }

    @Test public void parsesGenericCelkomButSkipsVatBreakdown() {
        ExpenseSuggestion result = ExpenseParser.parse("Celkom bez DPH 17,68 EUR\n"
                + "Celkom: 21,75 EUR\nZáklad DPHSadzba\n23 % 17,68 4,07\n");
        assertAmount(21.75, result);
    }

    @Test public void doesNotUseAddressOrShippingAsMerchantOrFuelCategory() {
        ExpenseSuggestion result = ExpenseParser.parse("Testovacia 1\nDoprava - AlzaBox\n");
        assertEquals("", result.supplier);
        assertEquals("", result.category);
    }

    @Test public void parsesTemuSummaryBeforeProductQuantities() {
        ExpenseSuggestion result = ExpenseParser.parse("2025/10/16 19:17\nTEMO TEMU\n"
                + "ID objednávky:\nObjednávka colkom:\nVrátane VAT 31,58 e\n"
                + "Zaplatené diha 15. máj 2025\nPO-180-18614218596473595\n"
                + "168,90 €\nZadarmo\n168,90 €\n168,90 €\n159,56 €\n1/2\n"
                + "25 kúpelov\n21 mmx 25 ks\n");
        assertEquals("Temu", result.supplier);
        assertEquals("2025-05-15", result.date);
        assertAmount(168.90, result);
    }

    @Test public void selectsTotalInsteadOfSubtotalAndSectionHeading() {
        ExpenseSuggestion result = ExpenseParser.parse("Supplier company information INVOICE\n"
                + "HONG KONG TAI LONG LIMITED Order Information\n"
                + "Date: 2026-09-12\nPrice 475,26 EUR\n"
                + "Sub-Total:396,05\nEU Priority Shipping:0,00\nPrepravná služba:7,93\n"
                + "VAT:80,80\nTotal:484,78\n");
        assertEquals("HONG KONG TAI LONG LIMITED", result.supplier);
        assertAmount(484.78, result);
    }

    @Test public void parsesCzechCelkemAndSkipsBankMetadata() {
        ExpenseSuggestion result = ExpenseParser.parse("Conrad Electronic\nČeská republika, s.r.o.\n"
                + "Datum vystavení 17.6.2026\nEURCelkem 50,97\n"
                + "Conrad Electronic Ceská republika, s.r.o.\n"
                + "Banka\nRepublic and Slovakia, a.s.\n");
        assertEquals("Conrad Electronic Ceská republika, s.r.o.", result.supplier);
        assertEquals("2026-06-17", result.date);
        assertAmount(50.97, result);
    }

    @Test public void parsesO2PayableLabelsInsteadOfReturningZero() {
        for (String label : new String[]{"Celková suma na úhradu:", "Suma na úhradu:",
                "Celkom s DPH", "Celková fakturovaná suma"}) {
            ExpenseSuggestion result = ExpenseParser.parse("O2 s.r.o.\n" + label + " 20,00 EUR");
            assertEquals("O2 s.r.o.", result.supplier);
            assertAmount(20.00, result);
        }
    }

    @Test public void parsesO2InvoiceTotalsWithoutConfusingThemWithVatBase() {
        ExpenseSuggestion invoice = ExpenseParser.parse("O2 Slovakia, s.r.o.\n"
                + "Dodávateľ: O2 Slovakia, s.r.o.\n"
                + "Celková suma faktúry 475,26 EUR\n"
                + "Základ DPH 396,05 EUR\nDPH 79,21 EUR");
        assertEquals("O2 Slovakia, s.r.o.", invoice.supplier);
        assertAmount(475.26, invoice);

        ExpenseSuggestion total = ExpenseParser.parse("O2 s.r.o.\nCelková suma 475,26 EUR\n"
                + "Základ DPH 396,05 EUR");
        assertAmount(475.26, total);

        ExpenseSuggestion followingLine = ExpenseParser.parse("O2 s.r.o.\nCelková čiastka\n475,26 EUR");
        assertAmount(475.26, followingLine);

        ExpenseSuggestion invoiceLabel = ExpenseParser.parse("O2 s.r.o.\nSuma faktúry 475,26 EUR");
        assertAmount(475.26, invoiceLabel);
    }

    @Test public void normalizesOcrZeroInO2Supplier() {
        ExpenseSuggestion result = ExpenseParser.parse("02 Slovakia, s.r.o.\nCelková suma 475,26 EUR");
        assertEquals("O2 Slovakia, s.r.o.", result.supplier);
        assertAmount(475.26, result);
    }

    private static void assertDefaults(ExpenseSuggestion result) {
        assertNotNull(result);
        assertEquals("", result.supplier);
        assertEquals("", result.date);
        assertEquals("", result.category);
        assertNull(result.amount);
    }

    private static void assertAmount(double expected, ExpenseSuggestion result) {
        assertNotNull(result.amount);
        assertEquals(expected, result.amount, 0.000001);
    }
}
