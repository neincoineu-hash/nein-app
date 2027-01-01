package eu.neincoin.app.billing.data;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class AttachmentCipher {
    private static final byte[] MAGIC = {'N', 'E', 'I', 'N', 'A', 'T', 'T', 0};
    private static final int VERSION = 1;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int HEADER_BYTES = MAGIC.length + 1 + NONCE_BYTES;

    private AttachmentCipher() {}

    static boolean hasMagic(InputStream input) throws IOException {
        byte[] magic = new byte[MAGIC.length];
        int read = readAtMost(input, magic);
        return read == magic.length && Arrays.equals(MAGIC, magic);
    }

    static boolean isEncrypted(InputStream input) throws IOException {
        byte[] header = new byte[HEADER_BYTES];
        int read = readAtMost(input, header);
        if (read < MAGIC.length || !Arrays.equals(MAGIC, Arrays.copyOf(header, MAGIC.length))) return false;
        if (read < HEADER_BYTES || header[MAGIC.length] != VERSION) {
            throw new IOException("Unsupported encrypted attachment version");
        }
        return true;
    }

    static void encrypt(InputStream input, OutputStream output, byte[] secret) throws IOException {
        byte[] nonce = new byte[NONCE_BYTES];
        new SecureRandom().nextBytes(nonce);
        byte[] header = new byte[HEADER_BYTES];
        System.arraycopy(MAGIC, 0, header, 0, MAGIC.length);
        header[MAGIC.length] = VERSION;
        System.arraycopy(nonce, 0, header, MAGIC.length + 1, NONCE_BYTES);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(secret, "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(header);
            output.write(header);
            byte[] buffer = new byte[32768];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read > 0) {
                    byte[] transformed = cipher.update(buffer, 0, read);
                    if (transformed != null) output.write(transformed);
                }
            }
            output.write(cipher.doFinal());
        } catch (GeneralSecurityException error) {
            throw new IOException("Cannot encrypt billing attachment", error);
        }
    }

    static void decrypt(InputStream input, OutputStream output, byte[] secret) throws IOException {
        byte[] header = new byte[HEADER_BYTES];
        readFully(input, header);
        if (!Arrays.equals(MAGIC, Arrays.copyOf(header, MAGIC.length)) || header[MAGIC.length] != VERSION) {
            throw new IOException("Invalid encrypted attachment header");
        }
        byte[] nonce = Arrays.copyOfRange(header, MAGIC.length + 1, HEADER_BYTES);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(secret, "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(header);
            byte[] buffer = new byte[32768];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read > 0) {
                    byte[] transformed = cipher.update(buffer, 0, read);
                    if (transformed != null) output.write(transformed);
                }
            }
            output.write(cipher.doFinal());
        } catch (GeneralSecurityException error) {
            throw new IOException("Cannot authenticate billing attachment", error);
        }
    }

    private static void readFully(InputStream input, byte[] output) throws IOException {
        int offset = 0;
        while (offset < output.length) {
            int read = input.read(output, offset, output.length - offset);
            if (read < 0) throw new EOFException("Truncated encrypted attachment");
            if (read > 0) offset += read;
        }
    }

    private static int readAtMost(InputStream input, byte[] output) throws IOException {
        int offset = 0;
        while (offset < output.length) {
            int read = input.read(output, offset, output.length - offset);
            if (read < 0) break;
            if (read > 0) offset += read;
        }
        return offset;
    }
}
