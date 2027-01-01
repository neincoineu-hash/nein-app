package eu.neincoin.app.billing.data;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

public final class BillingFiles {
    public static final String[] FOLDERS = {"faktury", "vydaje", "dokumenty", "expenses", "documents"};
    private static final int MAX_IMPORT_BYTES = 50 * 1024 * 1024;

    private BillingFiles() {}

    public static final class Plaintext implements Closeable {
        private final File file;
        private final boolean owned;

        private Plaintext(File file, boolean owned) {
            this.file = file;
            this.owned = owned;
        }

        public File file() {
            return file;
        }

        @Override public void close() {
            if (owned && file.exists()) file.delete();
        }
    }

    public static File root(Context context) {
        File root = new File(context.getFilesDir(), "billing");
        if (!root.isDirectory() && !root.mkdirs()) throw new IllegalStateException("Billing storage unavailable");
        return root;
    }

    public static String copyImport(Context context, Uri uri, String folder) throws IOException {
        String extension = extension(context, uri);
        File directory = new File(root(context), safePart(folder));
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create folder");
        String name = System.currentTimeMillis() + "-" + UUID.randomUUID() + extension;
        File destination = new File(directory, name);
        InputStream selected = context.getContentResolver().openInputStream(uri);
        if (selected == null) throw new IOException("Cannot open import");
        try (InputStream input = new LimitedInputStream(selected, MAX_IMPORT_BYTES)) {
            writeEncrypted(context, input, destination);
        }
        return relative(context, destination);
    }

    public static void writeEncrypted(Context context, InputStream input, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Cannot create billing folder");
        }
        File temporary = new File(parent, destination.getName() + "." + UUID.randomUUID() + ".tmp");
        boolean complete = false;
        try {
            encryptStream(context, input, temporary);
            syncDirectory(parent);
            Os.rename(temporary.getAbsolutePath(), destination.getAbsolutePath());
            complete = true;
            syncDirectory(parent);
        } catch (ErrnoException error) {
            throw new IOException("Cannot replace encrypted billing attachment", error);
        } finally {
            if (!complete) temporary.delete();
        }
    }

    public static synchronized void migrateAll(Context context) throws IOException {
        File root = root(context);
        File[] children = root.listFiles();
        if (children == null) throw new IOException("Cannot read billing attachments");
        for (File child : children) migrateTree(context, child);
    }

    public static synchronized void migrateFile(Context context, File file) throws IOException {
        if (!file.isFile()) throw new IOException("Missing billing attachment");
        if (Files.isSymbolicLink(file.toPath())) throw new IOException("Symbolic links are not supported");
        File directory = new File(context.getNoBackupFilesDir(), "billing-attachment-migration");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create migration storage");
        String id = UUID.randomUUID().toString();
        File encrypted = new File(directory, id + ".encrypted");
        File verified = new File(directory, id + ".verified");
        try {
            if (isEncrypted(file)) {
                decryptTo(file, verified, attachmentSecret(context));
                return;
            }
            try (InputStream input = new FileInputStream(file)) {
                encryptStream(context, input, encrypted);
            }
            decryptTo(encrypted, verified, attachmentSecret(context));
            if (!sameContent(file, verified)) throw new IOException("Attachment migration verification failed");
            syncDirectory(file.getParentFile());
            try {
                Os.rename(encrypted.getAbsolutePath(), file.getAbsolutePath());
            } catch (ErrnoException error) {
                throw new IOException("Cannot replace migrated billing attachment", error);
            }
            syncDirectory(file.getParentFile());
        } finally {
            encrypted.delete();
            verified.delete();
        }
    }

    public static boolean isEncrypted(File file) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            return AttachmentCipher.isEncrypted(input);
        }
    }

    public static void encryptFile(Context context, File source, File destination) throws IOException {
        try (InputStream input = new FileInputStream(source)) {
            encryptStream(context, input, destination);
        }
    }

    public static void decryptFile(Context context, File source, File destination) throws IOException {
        migrateFile(context, source);
        decryptTo(source, destination, attachmentSecret(context));
    }

    public static void encryptTree(Context context, File source, File destination) throws IOException {
        if (Files.isSymbolicLink(source.toPath())) throw new IOException("Symbolic links are not supported");
        if (source.isDirectory()) {
            if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot create staging folder");
            File[] children = source.listFiles();
            if (children == null) throw new IOException("Cannot read billing folder");
            Arrays.sort(children, (left, right) -> left.getName().compareTo(right.getName()));
            for (File child : children) encryptTree(context, child, new File(destination, child.getName()));
        } else if (source.isFile()) {
            File parent = destination.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create staging folder");
            encryptFile(context, source, destination);
        }
    }

    public static void decryptTree(Context context, File source, File destination) throws IOException {
        if (Files.isSymbolicLink(source.toPath())) throw new IOException("Symbolic links are not supported");
        if (source.isDirectory()) {
            if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot create staging folder");
            File[] children = source.listFiles();
            if (children == null) throw new IOException("Cannot read billing folder");
            Arrays.sort(children, (left, right) -> left.getName().compareTo(right.getName()));
            for (File child : children) decryptTree(context, child, new File(destination, child.getName()));
        } else if (source.isFile()) {
            File parent = destination.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create staging folder");
            decryptFile(context, source, destination);
        }
    }

    public static Plaintext materializePlaintext(Context context, String stored) throws IOException {
        return materializePlaintext(context, resolve(context, stored));
    }

    public static Plaintext materializePlaintext(Context context, File source) throws IOException {
        if (!isInsideRoot(context, source)) return new Plaintext(source, false);
        migrateFile(context, source);
        cleanupStalePlaintext(context);
        File directory = new File(context.getCacheDir(), "billing-plaintext");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Plaintext cache unavailable");
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        String extension = dot >= 0 ? name.substring(dot) : "";
        File destination = new File(directory, UUID.randomUUID() + extension);
        try {
            decryptTo(source, destination, attachmentSecret(context));
            return new Plaintext(destination, true);
        } catch (IOException | RuntimeException error) {
            destination.delete();
            throw error;
        }
    }

    public static void cleanupPlaintextCache(Context context) {
        deleteRecursively(new File(context.getCacheDir(), "billing-plaintext"));
    }

    public static File resolve(Context context, String stored) throws IOException {
        if (stored == null || stored.isEmpty()) throw new IOException("Missing file");
        if (stored.contains("\0")) throw new IOException("Invalid path");
        File candidate = new File(stored);
        if (!candidate.isAbsolute()) {
            String normalized = stored.replace('\\', '/');
            if (normalized.startsWith("/") || normalized.contains("../") || normalized.equals("..")) {
                throw new IOException("Unsafe path");
            }
            candidate = new File(root(context), normalized);
        }
        String root = root(context).getCanonicalPath() + File.separator;
        String path = candidate.getCanonicalPath();
        if (!path.startsWith(root)) throw new IOException("File is outside billing storage");
        return candidate;
    }

    public static String relative(Context context, File file) throws IOException {
        String root = root(context).getCanonicalPath() + File.separator;
        String path = file.getCanonicalPath();
        if (!path.startsWith(root)) throw new IOException("File is outside billing storage");
        return path.substring(root.length()).replace(File.separatorChar, '/');
    }

    public static void delete(Context context, String stored) {
        if (stored == null || stored.isEmpty()) return;
        try {
            File file = resolve(context, stored);
            if (file.isFile()) file.delete();
        } catch (IOException ignored) {
        }
    }

    private static void migrateTree(Context context, File file) throws IOException {
        if (Files.isSymbolicLink(file.toPath())) throw new IOException("Symbolic links are not supported");
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("Cannot read billing folder");
            for (File child : children) migrateTree(context, child);
        } else if (file.isFile()) {
            migrateFile(context, file);
        }
    }

    private static void encryptStream(Context context, InputStream input, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create encrypted output folder");
        byte[] secret = attachmentSecret(context);
        try (InputStream source = new BufferedInputStream(input);
             FileOutputStream fileOutput = new FileOutputStream(destination, false);
             OutputStream output = new BufferedOutputStream(fileOutput)) {
            AttachmentCipher.encrypt(source, output, secret);
            output.flush();
            fileOutput.getFD().sync();
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
    }

    private static void decryptTo(File source, File destination, byte[] secret) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create plaintext output folder");
        boolean complete = false;
        try (InputStream input = new BufferedInputStream(new FileInputStream(source));
             FileOutputStream fileOutput = new FileOutputStream(destination, false);
             OutputStream output = new BufferedOutputStream(fileOutput)) {
            AttachmentCipher.decrypt(input, output, secret);
            output.flush();
            fileOutput.getFD().sync();
            complete = true;
        } finally {
            if (!complete) destination.delete();
            Arrays.fill(secret, (byte) 0);
        }
    }

    private static byte[] attachmentSecret(Context context) {
        BillingKeys.Secrets secrets = BillingKeys.load(context, false);
        try {
            return secrets.attachmentSecret();
        } finally {
            secrets.clear();
        }
    }

    private static boolean isInsideRoot(Context context, File file) throws IOException {
        String root = root(context).getCanonicalPath() + File.separator;
        return file.getCanonicalPath().startsWith(root);
    }

    private static boolean sameContent(File first, File second) throws IOException {
        if (first.length() != second.length()) return false;
        try (InputStream left = new BufferedInputStream(new FileInputStream(first));
             InputStream right = new BufferedInputStream(new FileInputStream(second))) {
            byte[] leftBuffer = new byte[32768];
            byte[] rightBuffer = new byte[32768];
            while (true) {
                int leftRead = left.read(leftBuffer);
                int rightRead = right.read(rightBuffer);
                if (leftRead != rightRead) return false;
                if (leftRead < 0) return true;
                for (int index = 0; index < leftRead; index++) {
                    if (leftBuffer[index] != rightBuffer[index]) return false;
                }
            }
        }
    }

    private static void cleanupStalePlaintext(Context context) {
        File[] files = new File(context.getCacheDir(), "billing-plaintext").listFiles();
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
        for (File file : files) if (file.isFile() && file.lastModified() < cutoff) file.delete();
    }

    private static void syncDirectory(File directory) throws IOException {
        FileDescriptor descriptor;
        try {
            descriptor = Os.open(directory.getAbsolutePath(), OsConstants.O_RDONLY, 0);
        } catch (ErrnoException error) {
            throw new IOException("Cannot open billing attachment directory", error);
        }
        try {
            Os.fsync(descriptor);
        } catch (ErrnoException error) {
            throw new IOException("Cannot sync billing attachment directory", error);
        } finally {
            try {
                Os.close(descriptor);
            } catch (ErrnoException ignored) {
            }
        }
    }

    private static void deleteRecursively(File file) {
        if (!file.exists()) return;
        File[] children = file.isDirectory() ? file.listFiles() : null;
        if (children != null) for (File child : children) deleteRecursively(child);
        file.delete();
    }

    private static String extension(Context context, Uri uri) {
        String name = null;
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException ignored) {
        }
        if (name == null) name = uri.getLastPathSegment();
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0) return "";
        String extension = name.substring(dot).toLowerCase(Locale.ROOT);
        return extension.matches("\\.(pdf|jpg|jpeg|png)") ? extension : "";
    }

    private static String safePart(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Invalid folder");
        return value;
    }

    private static final class LimitedInputStream extends FilterInputStream {
        private final long maximum;
        private long total;

        LimitedInputStream(InputStream input, long maximum) {
            super(input);
            this.maximum = maximum;
        }

        @Override public int read() throws IOException {
            int value = super.read();
            if (value >= 0) count(1);
            return value;
        }

        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) count(read);
            return read;
        }

        private void count(int amount) throws IOException {
            total += amount;
            if (total > maximum) throw new IOException("File too large");
        }
    }
}
