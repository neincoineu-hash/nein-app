package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;

final class WalletBalances {
    static final String PREFS = SecureWalletPreferences.PREFS;
    static final String PHANTOM_ADDRESS = "address";
    static final String PUMP_ADDRESS = "pump-address";
    private static final String EXTRA_ADDRESSES = "extra-addresses";
    private static final String NAME_PREFIX = "wallet-name-";
    private static final String SOL_PREFIX = "balance-sol-";
    private static final String NEIN_PREFIX = "balance-nein-";
    private static SharedPreferences securePreferences;

    private WalletBalances() {}

    static synchronized SharedPreferences preferences(Context context) {
        if (securePreferences == null) securePreferences = new SecureWalletPreferences(context);
        return securePreferences;
    }

    static ArrayList<String> extraAddresses(SharedPreferences preferences) {
        ArrayList<String> addresses = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(preferences.getString(EXTRA_ADDRESSES, "[]"));
            for (int index = 0; index < saved.length(); index++) {
                String address = saved.optString(index, "").trim();
                if (Base58.isSolanaAddress(address) && !addresses.contains(address)) addresses.add(address);
            }
        } catch (JSONException ignored) {
        }
        return addresses;
    }

    static void saveExtraAddresses(SharedPreferences preferences, ArrayList<String> addresses) {
        JSONArray saved = new JSONArray();
        for (String address : addresses) saved.put(address);
        preferences.edit().putString(EXTRA_ADDRESSES, saved.toString()).apply();
    }

    static ArrayList<String> allAddresses(SharedPreferences preferences) {
        LinkedHashSet<String> addresses = new LinkedHashSet<>();
        String phantom = preferences.getString(PHANTOM_ADDRESS, "").trim();
        String pump = preferences.getString(PUMP_ADDRESS, "").trim();
        if (!phantom.isEmpty()) addresses.add(phantom);
        if (!pump.isEmpty()) addresses.add(pump);
        addresses.addAll(extraAddresses(preferences));
        return new ArrayList<>(addresses);
    }

    static boolean contains(SharedPreferences preferences, String address) {
        return allAddresses(preferences).contains(address);
    }

    static String name(SharedPreferences preferences, String address, String fallback) {
        if (address == null || address.isEmpty()) return fallback;
        String saved = preferences.getString(NAME_PREFIX + address, "").trim();
        return saved.isEmpty() ? fallback : saved;
    }

    static void setName(SharedPreferences preferences, String address, String name) {
        if (address == null || !Base58.isSolanaAddress(address)) return;
        String normalized = name == null ? "" : name.trim();
        if (normalized.isEmpty()) preferences.edit().remove(NAME_PREFIX + address).apply();
        else preferences.edit().putString(NAME_PREFIX + address, normalized).apply();
    }

    static String displayName(SharedPreferences preferences, String address, String fallback) {
        String custom = preferences.getString(NAME_PREFIX + address, "").trim();
        return custom.isEmpty() ? fallback : custom + " · " + fallback;
    }

    static void save(SharedPreferences preferences, String address, SolanaRpc.Balances balances) {
        preferences.edit()
                .putString(SOL_PREFIX + address, balances.sol.toPlainString())
                .putString(NEIN_PREFIX + address, balances.nein.toPlainString())
                .apply();
    }

    static String sol(SharedPreferences preferences, String address) {
        return preferences.getString(SOL_PREFIX + address, "");
    }

    static String nein(SharedPreferences preferences, String address) {
        return preferences.getString(NEIN_PREFIX + address, "");
    }

    static BigDecimal totalNein(SharedPreferences preferences) {
        BigDecimal total = BigDecimal.ZERO;
        ArrayList<String> addresses = allAddresses(preferences);
        if (addresses.isEmpty()) return null;
        for (String address : addresses) {
            String saved = nein(preferences, address);
            if (saved.isEmpty()) return null;
            try {
                total = total.add(new BigDecimal(saved));
            } catch (NumberFormatException error) {
                return null;
            }
        }
        return total;
    }

    static void clear(SharedPreferences preferences, String address) {
        preferences.edit().remove(NAME_PREFIX + address)
                .remove(SOL_PREFIX + address).remove(NEIN_PREFIX + address).apply();
    }

    static void removeExtra(SharedPreferences preferences, String address) {
        ArrayList<String> addresses = extraAddresses(preferences);
        addresses.remove(address);
        saveExtraAddresses(preferences, addresses);
        clear(preferences, address);
    }
}
