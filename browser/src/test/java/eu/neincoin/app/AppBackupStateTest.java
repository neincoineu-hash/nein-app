package eu.neincoin.app;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;

public final class AppBackupStateTest {
    @Test public void fullSnapshotExportsTryCzkAndEverySupportedFiatCurrency() throws Exception {
        String[] currencies = FiatCurrencies.values();
        assertEquals(33, currencies.length);
        for (String currency : currencies) {
            InMemoryContext context = new InMemoryContext();
            context.getSharedPreferences("nein-display-currency", 0)
                    .edit().putString("currency", currency).commit();

            JSONObject exported = AppBackupState.createSnapshot(context);
            assertEquals(currency, exported.getJSONObject("preferences")
                    .getJSONObject("nein-display-currency").getString("currency"));
            JSONObject restored = AppBackupState.parseSnapshot(exported.toString());
            assertEquals(currency, restored.getJSONObject("preferences")
                    .getJSONObject("nein-display-currency").getString("currency"));
        }
    }

    @Test(expected = IOException.class) public void fullSnapshotRejectsUnsupportedCurrency() throws Exception {
        InMemoryContext context = new InMemoryContext();
        context.getSharedPreferences("nein-display-currency", 0)
                .edit().putString("currency", "XXX").commit();
        AppBackupState.createSnapshot(context);
    }
}
