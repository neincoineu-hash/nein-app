package eu.neincoin.app;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class InMemoryContext extends ContextWrapper {
    private final Map<String, InMemoryPreferences> stores = new HashMap<>();

    InMemoryContext() {
        super(null);
    }

    @Override public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
        return stores.computeIfAbsent(name, ignored -> new InMemoryPreferences());
    }

    @Override public Object getSystemService(String name) {
        return null;
    }

    private static final class InMemoryPreferences implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        @Override public synchronized Map<String, ?> getAll() {
            return new HashMap<>(values);
        }

        @Override public synchronized String getString(String key, String fallback) {
            Object value = values.get(key);
            return value instanceof String ? (String) value : fallback;
        }

        @SuppressWarnings("unchecked")
        @Override public synchronized Set<String> getStringSet(String key, Set<String> fallback) {
            Object value = values.get(key);
            return value instanceof Set ? new HashSet<>((Set<String>) value) : fallback;
        }

        @Override public synchronized int getInt(String key, int fallback) {
            Object value = values.get(key);
            return value instanceof Integer ? (Integer) value : fallback;
        }

        @Override public synchronized long getLong(String key, long fallback) {
            Object value = values.get(key);
            return value instanceof Long ? (Long) value : fallback;
        }

        @Override public synchronized float getFloat(String key, float fallback) {
            Object value = values.get(key);
            return value instanceof Float ? (Float) value : fallback;
        }

        @Override public synchronized boolean getBoolean(String key, boolean fallback) {
            Object value = values.get(key);
            return value instanceof Boolean ? (Boolean) value : fallback;
        }

        @Override public synchronized boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override public Editor edit() {
            return new MemoryEditor();
        }

        @Override public void registerOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener listener) {}

        @Override public void unregisterOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener listener) {}

        private final class MemoryEditor implements Editor {
            private final Map<String, Object> changes = new HashMap<>();
            private final Set<String> removals = new HashSet<>();
            private boolean clear;

            @Override public Editor putString(String key, String value) {
                return put(key, value);
            }

            @Override public Editor putStringSet(String key, Set<String> value) {
                return put(key, value == null ? null : new HashSet<>(value));
            }

            @Override public Editor putInt(String key, int value) {
                return put(key, value);
            }

            @Override public Editor putLong(String key, long value) {
                return put(key, value);
            }

            @Override public Editor putFloat(String key, float value) {
                return put(key, value);
            }

            @Override public Editor putBoolean(String key, boolean value) {
                return put(key, value);
            }

            private Editor put(String key, Object value) {
                changes.put(key, value);
                removals.remove(key);
                return this;
            }

            @Override public Editor remove(String key) {
                changes.remove(key);
                removals.add(key);
                return this;
            }

            @Override public Editor clear() {
                clear = true;
                return this;
            }

            @Override public boolean commit() {
                synchronized (InMemoryPreferences.this) {
                    if (clear) values.clear();
                    for (String key : removals) values.remove(key);
                    for (Map.Entry<String, Object> entry : changes.entrySet()) {
                        if (entry.getValue() == null) values.remove(entry.getKey());
                        else values.put(entry.getKey(), entry.getValue());
                    }
                }
                return true;
            }

            @Override public void apply() {
                commit();
            }
        }
    }
}
