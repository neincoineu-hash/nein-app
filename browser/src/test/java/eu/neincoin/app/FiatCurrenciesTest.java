package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class FiatCurrenciesTest {
    @Test public void providesRequestedAndAdditionalCurrencies() {
        String[] values = FiatCurrencies.values();
        assertTrue(values.length >= 30);
        for (String currency : new String[]{"CZK", "PLN", "GBP", "TRY", "RUB", "UAH", "JPY", "CAD", "AUD"}) {
            assertTrue(currency, FiatCurrencies.isSupported(currency));
        }
        assertFalse(FiatCurrencies.isSupported("XXX"));
        assertFalse(FiatCurrencies.isSupported(""));
    }

    @Test public void formatsSymbolsWithoutFallingBackToEuro() {
        assertEquals("₺", FiatCurrencies.symbol("TRY"));
        assertEquals("Kč", FiatCurrencies.symbol("CZK"));
        assertEquals("zł", FiatCurrencies.symbol("PLN"));
        assertEquals("£", FiatCurrencies.symbol("GBP"));
        assertEquals("CHF", FiatCurrencies.symbol("CHF"));
        assertEquals("TRY (₺)", FiatCurrencies.label("TRY"));
        assertEquals("CHF", FiatCurrencies.label("CHF"));
    }
}
