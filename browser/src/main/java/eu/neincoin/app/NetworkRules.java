package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

final class NetworkRules {
    private static final String PREFERENCES = "nein-network";
    private static final String WIFI_ONLY = "wifi-only";
    private static final Object LOCK = new Object();

    private NetworkRules() {}

    static boolean isWifiOnly(Context context) {
        synchronized (LOCK) {
            return preferences(context).getBoolean(WIFI_ONLY, false);
        }
    }

    static void setWifiOnly(Context context, boolean enabled) {
        synchronized (LOCK) {
            preferences(context).edit().putBoolean(WIFI_ONLY, enabled).commit();
        }
    }

    static boolean canAutoRefresh(Context context) {
        synchronized (LOCK) {
            if (!preferences(context).getBoolean(WIFI_ONLY, false)) return true;
            ConnectivityManager connectivity = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivity == null) return false;
            Network network = connectivity.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);
            return capabilities != null
                    && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
