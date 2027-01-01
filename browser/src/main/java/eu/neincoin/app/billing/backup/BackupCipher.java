package eu.neincoin.app.billing.backup;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public final class BackupCipher {
    public static final int ITERATIONS = 600000;
    private static final byte[] MAGIC = {'N', 'E', 'I', 'N', 'B', 'A', 'K', 0};
    private static final int VERSION = 1;
    private static final int SALT_BYTES = 16;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int HEADER_BYTES = MAGIC.length + 1 + 4 + SALT_BYTES + NONCE_BYTES;

    private BackupCipher() {}

    public static boolean isEncrypted(InputStream input) throws IOException {
        byte[] header = new byte[HEADER_BYTES];
        int read = readAtMost(input, header);
        if (read < MAGIC.length || !Arrays.equals(MAGIC, Arrays.copyOf(header, MAGIC.length))) return false;
        if (read < HEADER_BYTES || header[MAGIC.length] != VERSION) {
            throw new IOException("Unsupported encrypted backup version");
        }
        return true;
    }

    public static void encrypt(File source, File destination, char[] password) throws IOException {
        byte[] salt = new byte[SALT_BYTES];
        byte[] nonce = new byte[NONCE_BYTES];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(nonce);
        byte[] header = header(salt, nonce);
        byte[] key;
        try {
            key = derive(password, salt);
        } catch (GeneralSecurityException error) {
            throw new IOException("Cannot derive backup key", error);
        }
        try (InputStream input = new BufferedInputStream(new FileInputStream(source));
             FileOutputStream fileOutput = new FileOutputStream(destination, false);
             OutputStream output = new BufferedOutputStream(fileOutput)) {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(header);
            output.write(header);
            transform(input, output, cipher);
            output.write(cipher.doFinal());
            output.flush();
            fileOutput.getFD().sync();
        } catch (GeneralSecurityException error) {
            throw new IOException("Cannot encrypt backup", error);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public static void decrypt(File source, File destination, char[] password) throws IOException {
        byte[] header = new byte[HEADER_BYTES];
        byte[] key = null;
        boolean complete = false;
        try (InputStream input = new BufferedInputStream(new FileInputStream(source));
             FileOutputStream fileOutput = new FileOutputStream(destination, false);
             OutputStream output = new BufferedOutputStream(fileOutput)) {
            readFully(input, header);
            if (!Arrays.equals(MAGIC, Arrays.copyOf(header, MAGIC.length)) || header[MAGIC.length] != VERSION) {
                throw new IOException("Invalid encrypted backup header");
            }
            int iterations = ByteBuffer.wrap(header, MAGIC.length + 1, 4).getInt();
            if (iterations != ITERATIONS) throw new IOException("Unsupported backup KDF parameters");
            byte[] salt = Arrays.copyOfRange(header, MAGIC.length + 5, MAGIC.length + 5 + SALT_BYTES);
            byte[] nonce = Arrays.copyOfRange(header, HEADER_BYTES - NONCE_BYTES, HEADER_BYTES);
            key = derive(password, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(header);
            transform(input, output, cipher);
            output.write(cipher.doFinal());
            output.flush();
            fileOutput.getFD().sync();
            complete = true;
        } catch (GeneralSecurityException error) {
            throw new IOException("Wrong backup password or damaged authentication tag", error);
        } finally {
            if (key != null) Arrays.fill(key, (byte) 0);
            if (!complete) destination.delete();
        }
    }

    private static byte[] header(byte[] salt, byte[] nonce) {
        return ByteBuffer.allocate(HEADER_BYTES)
                .put(MAGIC)
                .put((byte) VERSION)
                .putInt(ITERATIONS)
                .put(salt)
                .put(nonce)
                .array();
    }

    private static byte[] derive(char[] password, byte[] salt) throws GeneralSecurityException {
        if (password == null) throw new GeneralSecurityException("Backup password is required");
        PBEKeySpec specification = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(specification).getEncoded();
        } finally {
            specification.clearPassword();
        }
    }

    private static void transform(InputStream input, OutputStream output, Cipher cipher) throws IOException {
        byte[] buffer = new byte[32768];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (read > 0) {
                byte[] transformed = cipher.update(buffer, 0, read);
                if (transformed != null) output.write(transformed);
            }
        }
    }

    private static void readFully(InputStream input, byte[] output) throws IOException {
        int offset = 0;
        while (offset < output.length) {
            int read = input.read(output, offset, output.length - offset);
            if (read < 0) throw new EOFException("Truncated encrypted backup");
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
