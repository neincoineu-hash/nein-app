package eu.neincoin.app;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;

public final class MainActivityTest {
    @Test public void walletSummaryUsesSelectedFiatCurrency() {
        InvoiceRateService.Quote quote = new InvoiceRateService.Quote(
                "NEIN", "TRY", new BigDecimal("51.853303"), BigDecimal.ZERO, "test");
        assertEquals("≈ 103.71 TRY", MainActivity.formatFiatSummary(new BigDecimal("2"), quote));
    }
}
