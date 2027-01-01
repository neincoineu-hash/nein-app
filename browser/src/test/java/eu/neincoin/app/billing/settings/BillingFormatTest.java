package eu.neincoin.app.billing.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class BillingFormatTest {
    @Test public void invoicesUseTheSameAdditionalCurrenciesAndSymbols() {
        assertTrue(BillingFormat.CURRENCIES.length >= 30);
        assertEquals("TRY", BillingFormat.currencyCode("₺"));
        assertEquals("₺", BillingFormat.symbol("TRY"));
        assertEquals("Kč", BillingFormat.symbol("CZK"));
        assertEquals("zł", BillingFormat.symbol("PLN"));
        assertEquals("£", BillingFormat.symbol("GBP"));
        assertEquals("CHF", BillingFormat.symbol("CHF"));
    }
}
