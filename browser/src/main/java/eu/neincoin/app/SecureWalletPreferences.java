package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.Key;
import java.security.KeyStore;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SecureWalletPreferences implements SharedPreferences {
    static final String PREFS = "nein-wallet-secure";
    static final String LEGACY_PREFS = "nein-wallet";

    private static final String KEY_ALIAS = "eu.neincoin.app.wallet.aes.v1";
    private static final String VALUE_PREFIX = "v1";
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final Object REMOVE = new Object();

    private final SharedPreferences delegate;
    private final SharedPreferences legacy;
    private final SecretKey key;
    private final Set<OnSharedPreferenceChangeListener> listeners = new CopyOnWriteArraySet<>();

    SecureWalletPreferences(Context context) {
        Context application = context.getApplicationContext();
        delegate = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        legacy = application.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE);
        try {
            key = loadOrCreateKey();
            migrateLegacyStrings();
        } catch (GeneralSecurityException | IOException error) {
            throw new IllegalStateException("Secure wallet storage is unavailable", error);
        }
        delegate.registerOnSharedPreferenceChangeListener((preferences, changedKey) -> {
            for (OnSharedPreferenceChangeListener listener : listeners) {
                listener.onSharedPreferenceChanged(this, changedKey);
            }
        });
    }

    @Override public Map<String, ?> getAll() {
        Map<String, Object> values = new HashMap<>();
        for (Map.Entry<String, ?> entry : delegate.getAll().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) {
                DecryptedValue decrypted = decrypt((String) value);
                values.put(decrypted.name, decrypted.value);
            } else {
                values.put(entry.getKey(), value);
            }
        }
        return values;
    }

    @Override public String getString(String key, String defaultValue) {
        String storedKey = storageKey(key);
        if (!delegate.contains(storedKey)) return defaultValue;
        String value = delegate.getString(storedKey, null);
        if (value == null) return defaultValue;
        DecryptedValue decrypted = decrypt(value);
        if (!key.equals(decrypted.name)) throw new IllegalStateException("Wallet key verification failed");
        return decrypted.value;
    }

    @Override public Set<String> getStringSet(String key, Set<String> defaultValues) {
        return delegate.getStringSet(key, defaultValues);
    }

    @Override public int getInt(String key, int defaultValue) {
        return delegate.getInt(key, defaultValue);
    }

    @Override public long getLong(String key, long defaultValue) {
        return delegate.getLong(key, defaultValue);
    }

    @Override public float getFloat(String key, float defaultValue) {
        return delegate.getFloat(key, defaultValue);
    }

    @Override public boolean getBoolean(String key, boolean defaultValue) {
        return delegate.getBoolean(key, defaultValue);
    }

    @Override public boolean contains(String key) {
        return delegate.contains(storageKey(key)) || delegate.contains(key);
    }

    @Override public Editor edit() {
        return new SecureEditor();
    }

    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        if (listener != null) listeners.add(listener);
    }

    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        listeners.remove(listener);
    }

    private void migrateLegacyStrings() throws GeneralSecurityException {
        Map<String, ?> oldValues = legacy.getAll();
        for (Map.Entry<String, ?> entry : oldValues.entrySet()) {
            if (!(entry.getValue() instanceof String)) continue;
            String name = entry.getKey();
            String storedName = storageKey(name);
            String plaintext = (String) entry.getValue();
            String encrypted;
            if (delegate.contains(storedName)) {
                encrypted = delegate.getString(storedName, null);
            } else {
                encrypted = encrypt(name, plaintext);
                if (!delegate.edit().putString(storedName, encrypted).commit()) {
                    throw new GeneralSecurityException("Cannot write migrated wallet value");
                }
            }
            DecryptedValue verified = decrypt(encrypted);
            if (!name.equals(verified.name) || !plaintext.equals(verified.value)) {
                throw new GeneralSecurityException("Migrated wallet value failed verification");
            }
            if (!legacy.edit().remove(name).commit()) {
                throw new GeneralSecurityException("Cannot remove migrated plaintext wallet value");
            }
        }
    }

    static String storageKey(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return "k1-" + Base64.encodeToString(digest,
                    Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Cannot hash wallet key", error);
        }
    }

    private String encrypt(String name, String value) {
        try {
            byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
            byte[] valueBytes = value.getBytes(StandardCharsets.UTF_8);
            byte[] plaintext = ByteBuffer.allocate(Integer.BYTES + nameBytes.length + valueBytes.length)
                    .putInt(nameBytes.length)
                    .put(nameBytes)
                    .put(valueBytes)
                    .array();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ciphertext = cipher.doFinal(plaintext);
            return VALUE_PREFIX + ":" + Base64.encodeToString(iv, Base64.NO_WRAP)
                    + ":" + Base64.encodeToString(ciphertext, Base64.NO_WRAP);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Cannot encrypt wallet value", error);
        }
    }

    private DecryptedValue decrypt(String value) {
        try {
            if (value == null) throw new GeneralSecurityException("Missing encrypted wallet value");
            String[] parts = value.split(":", -1);
            if (parts.length != 3 || !VALUE_PREFIX.equals(parts[0])) {
                throw new GeneralSecurityException("Unsupported wallet value format");
            }
            byte[] iv = Base64.decode(parts[1], Base64.NO_WRAP);
            byte[] ciphertext = Base64.decode(parts[2], Base64.NO_WRAP);
            if (iv.length != IV_BYTES) throw new GeneralSecurityException("Invalid wallet IV");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            ByteBuffer plaintext = ByteBuffer.wrap(cipher.doFinal(ciphertext));
            if (plaintext.remaining() < Integer.BYTES) {
                throw new GeneralSecurityException("Invalid encrypted wallet payload");
            }
            int nameLength = plaintext.getInt();
            if (nameLength < 0 || nameLength > plaintext.remaining()) {
                throw new GeneralSecurityException("Invalid encrypted wallet key");
            }
            byte[] nameBytes = new byte[nameLength];
            byte[] valueBytes = new byte[plaintext.remaining() - nameLength];
            plaintext.get(nameBytes);
            plaintext.get(valueBytes);
            return new DecryptedValue(new String(nameBytes, StandardCharsets.UTF_8),
                    new String(valueBytes, StandardCharsets.UTF_8));
        } catch (GeneralSecurityException | IllegalArgumentException error) {
            throw new IllegalStateException("Cannot decrypt wallet value", error);
        }
    }

    private static final class DecryptedValue {
        final String name;
        final String value;

        DecryptedValue(String name, String value) {
            this.name = name;
            this.value = value;
        }
    }

    private static SecretKey loadOrCreateKey() throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        Key existing = keyStore.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        if (existing != null) throw new GeneralSecurityException("Wallet key has the wrong type");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }

    private final class SecureEditor implements Editor {
        private final Map<String, Object> changes = new LinkedHashMap<>();
        private boolean clear;

        @Override public Editor putString(String key, String value) {
            changes.put(key, value == null ? REMOVE : value);
            return this;
        }

        @Override public Editor putStringSet(String key, Set<String> values) {
            changes.put(key, values == null ? REMOVE : values);
            return this;
        }

        @Override public Editor putInt(String key, int value) {
            changes.put(key, value);
            return this;
        }

        @Override public Editor putLong(String key, long value) {
            changes.put(key, value);
            return this;
        }

        @Override public Editor putFloat(String key, float value) {
            changes.put(key, value);
            return this;
        }

        @Override public Editor putBoolean(String key, boolean value) {
            changes.put(key, value);
            return this;
        }

        @Override public Editor remove(String key) {
            changes.put(key, REMOVE);
            return this;
        }

        @Override public Editor clear() {
            clear = true;
            return this;
        }

        @Override public boolean commit() {
            return write(true);
        }

        @Override public void apply() {
            write(false);
        }

        private boolean write(boolean synchronous) {
            synchronized (SecureWalletPreferences.this) {
                SharedPreferences.Editor editor = delegate.edit();
                if (clear) editor.clear();
                for (Map.Entry<String, Object> change : changes.entrySet()) {
                    String name = change.getKey();
                    Object value = change.getValue();
                    if (value == REMOVE) {
                        editor.remove(name).remove(storageKey(name));
                    } else if (value instanceof String) {
                        editor.remove(name).putString(storageKey(name), encrypt(name, (String) value));
                    } else {
                        editor.remove(storageKey(name));
                        if (value instanceof Set) {
                            @SuppressWarnings("unchecked")
                            Set<String> strings = (Set<String>) value;
                            editor.putStringSet(name, strings);
                        } else if (value instanceof Integer) editor.putInt(name, (Integer) value);
                        else if (value instanceof Long) editor.putLong(name, (Long) value);
                        else if (value instanceof Float) editor.putFloat(name, (Float) value);
                        else if (value instanceof Boolean) editor.putBoolean(name, (Boolean) value);
                    }
                }
                if (synchronous) return editor.commit();
                editor.apply();
                return true;
            }
        }
    }
}
