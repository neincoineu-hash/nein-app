package eu.neincoin.app.billing.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class BillingKeys {
    static final String PREFS = "nein-billing-secure";
    static final String BLOB_KEY = "wrapped-secrets";

    private static final String KEY_ALIAS = "eu.neincoin.app.billing.aes.v1";
    private static final String BLOB_VERSION = "v1";
    private static final byte[] AAD = "nein-billing-secrets-v1".getBytes(StandardCharsets.US_ASCII);
    private static final int SECRET_BYTES = 32;
    private static final int PAYLOAD_BYTES = SECRET_BYTES * 2;
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private BillingKeys() {}

    public static final class Secrets {
        private final byte[] database;
        private final byte[] attachment;

        private Secrets(byte[] database, byte[] attachment) {
            this.database = database;
            this.attachment = attachment;
        }

        public String databasePassphrase() {
            StringBuilder value = new StringBuilder(SECRET_BYTES * 2);
            for (byte item : database) value.append(String.format(java.util.Locale.US, "%02x", item & 0xff));
            return value.toString();
        }

        public byte[] attachmentSecret() {
            return attachment.clone();
        }

        void clear() {
            Arrays.fill(database, (byte) 0);
            Arrays.fill(attachment, (byte) 0);
        }
    }

    static synchronized Secrets load(Context context, boolean allowCreate) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String stored = preferences.getString(BLOB_KEY, null);
        try {
            if (stored != null) return unwrap(loadWrappingKey(false), stored);
            if (!allowCreate) {
                throw new GeneralSecurityException("Billing data exists but its wrapped key is missing");
            }
            SecretKey wrappingKey = loadWrappingKey(true);
            byte[] payload = new byte[PAYLOAD_BYTES];
            new SecureRandom().nextBytes(payload);
            String encrypted = wrap(wrappingKey, payload);
            if (!preferences.edit().putString(BLOB_KEY, encrypted).commit()) {
                throw new GeneralSecurityException("Cannot store wrapped billing keys");
            }
            Secrets verified = unwrap(loadWrappingKey(false),
                    preferences.getString(BLOB_KEY, null));
            byte[] verifiedPayload = join(verified);
            try {
                if (!Arrays.equals(payload, verifiedPayload)) {
                    throw new GeneralSecurityException("Wrapped billing keys failed verification");
                }
                return verified;
            } finally {
                Arrays.fill(payload, (byte) 0);
                Arrays.fill(verifiedPayload, (byte) 0);
            }
        } catch (GeneralSecurityException | IOException | IllegalArgumentException error) {
            throw new IllegalStateException("Secure billing keys are unavailable", error);
        }
    }

    private static byte[] join(Secrets secrets) {
        byte[] result = new byte[PAYLOAD_BYTES];
        System.arraycopy(secrets.database, 0, result, 0, SECRET_BYTES);
        System.arraycopy(secrets.attachment, 0, result, SECRET_BYTES, SECRET_BYTES);
        return result;
    }

    private static String wrap(SecretKey key, byte[] payload) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        cipher.updateAAD(AAD);
        byte[] iv = cipher.getIV();
        if (iv.length != IV_BYTES) throw new GeneralSecurityException("Invalid billing key IV");
        byte[] encrypted = cipher.doFinal(payload);
        return BLOB_VERSION + ":" + Base64.encodeToString(iv, Base64.NO_WRAP)
                + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    private static Secrets unwrap(SecretKey key, String stored) throws GeneralSecurityException {
        if (stored == null) throw new GeneralSecurityException("Missing wrapped billing keys");
        String[] parts = stored.split(":", -1);
        if (parts.length != 3 || !BLOB_VERSION.equals(parts[0])) {
            throw new GeneralSecurityException("Unsupported wrapped billing key format");
        }
        byte[] iv;
        byte[] encrypted;
        try {
            iv = Base64.decode(parts[1], Base64.NO_WRAP);
            encrypted = Base64.decode(parts[2], Base64.NO_WRAP);
        } catch (IllegalArgumentException error) {
            throw new GeneralSecurityException("Malformed wrapped billing keys", error);
        }
        if (iv.length != IV_BYTES || encrypted.length != PAYLOAD_BYTES + GCM_TAG_BITS / 8) {
            throw new GeneralSecurityException("Invalid wrapped billing key size");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        cipher.updateAAD(AAD);
        byte[] payload = cipher.doFinal(encrypted);
        if (payload.length != PAYLOAD_BYTES) throw new GeneralSecurityException("Invalid billing secrets");
        Secrets result = new Secrets(Arrays.copyOfRange(payload, 0, SECRET_BYTES),
                Arrays.copyOfRange(payload, SECRET_BYTES, PAYLOAD_BYTES));
        Arrays.fill(payload, (byte) 0);
        return result;
    }

    private static SecretKey loadWrappingKey(boolean allowCreate) throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        Key existing = keyStore.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        if (existing != null) throw new GeneralSecurityException("Billing wrapping key has the wrong type");
        if (!allowCreate) throw new GeneralSecurityException("Billing wrapping key is missing");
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

}
