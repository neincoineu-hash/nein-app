package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

final class NftPriceHistoryStore {
    static final int MAX_SAMPLES = 500;
    private static final String PREFERENCES = "nein-nft-price-history";
    private static final String COLLECTION_PREFIX = "collection:";
    private static final Object LOCK = new Object();

    static final class Sample {
        final long timestamp;
        final long floorLamports;

        Sample(long timestamp, long floorLamports) {
            this.timestamp = timestamp;
            this.floorLamports = floorLamports;
        }
    }

    private NftPriceHistoryStore() {}

    static void record(Context context, String symbol, long floorLamports) {
        recordAt(context, symbol, floorLamports, System.currentTimeMillis());
    }

    static void recordAt(Context context, String symbol, long floorLamports, long timestamp) {
        String key = key(symbol);
        if (key.isEmpty() || floorLamports < 0 || timestamp < 0) return;
        synchronized (LOCK) {
            ArrayList<Sample> samples = read(preferences(context), key);
            boolean replaced = false;
            for (int index = 0; index < samples.size(); index++) {
                if (samples.get(index).timestamp == timestamp) {
                    samples.set(index, new Sample(timestamp, floorLamports));
                    replaced = true;
                    break;
                }
            }
            if (!replaced) samples.add(new Sample(timestamp, floorLamports));
            samples.sort((left, right) -> Long.compare(left.timestamp, right.timestamp));
            if (samples.size() > MAX_SAMPLES) {
                samples = new ArrayList<>(samples.subList(samples.size() - MAX_SAMPLES, samples.size()));
            }
            JSONArray values = new JSONArray();
            try {
                for (Sample sample : samples) {
                    values.put(new JSONObject().put("timestamp", sample.timestamp)
                            .put("floorLamports", sample.floorLamports));
                }
                preferences(context).edit().putString(key, values.toString()).commit();
            } catch (JSONException ignored) {
            }
        }
    }

    static ArrayList<Sample> samples(Context context, String symbol) {
        String key = key(symbol);
        if (key.isEmpty()) return new ArrayList<>();
        synchronized (LOCK) {
            return read(preferences(context), key);
        }
    }

    static void clear(Context context, String symbol) {
        String key = key(symbol);
        if (key.isEmpty()) return;
        synchronized (LOCK) {
            preferences(context).edit().remove(key).commit();
        }
    }

    private static ArrayList<Sample> read(SharedPreferences preferences, String key) {
        ArrayList<Sample> result = new ArrayList<>();
        try {
            JSONArray values = new JSONArray(preferences.getString(key, "[]"));
            for (int index = 0; index < values.length(); index++) {
                JSONObject value = values.optJSONObject(index);
                if (value == null) continue;
                long timestamp = value.optLong("timestamp", -1);
                long floor = value.optLong("floorLamports", -1);
                if (timestamp >= 0 && floor >= 0) result.add(new Sample(timestamp, floor));
            }
        } catch (JSONException | RuntimeException ignored) {
        }
        result.sort((left, right) -> Long.compare(left.timestamp, right.timestamp));
        return result;
    }

    private static String key(String symbol) {
        if (symbol == null || symbol.trim().isEmpty()) return "";
        return COLLECTION_PREFIX + symbol.trim().toLowerCase(Locale.ROOT);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
