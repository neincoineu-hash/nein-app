package eu.neincoin.app;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import eu.neincoin.app.billing.data.BillingFiles;

final class AppBackupArchive {
    static final String MANIFEST = "manifest.json";
    static final String SETTINGS = "settings.json";
    static final String APP_STATE = "app-state.json";
    static final String DATABASE = "faktury.db";

    private static final long MAX_EXTRACTED_BYTES = 1024L * 1024L * 1024L;
    private static final long MAX_FILE_BYTES = 256L * 1024L * 1024L;
    private static final long MAX_DATABASE_BYTES = 256L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_COMPRESSION_RATIO = 200;
    private static final Set<String> FOLDERS = new HashSet<>(Arrays.asList(BillingFiles.FOLDERS));

    private AppBackupArchive() {}

    static final class Payload {
        final File manifest;
        final File settings;
        final File appState;
        final File database;
        final File files;
        final int fileCount;

        Payload(File root, int fileCount) {
            manifest = new File(root, MANIFEST);
            settings = new File(root, SETTINGS);
            appState = new File(root, APP_STATE);
            database = new File(root, DATABASE);
            files = new File(root, "files");
            this.fileCount = fileCount;
        }
    }

    static boolean hasFullManifest(File archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive)) {
            return zip.getEntry(MANIFEST) != null;
        } catch (IllegalArgumentException error) {
            throw new IOException("Malformed backup ZIP", error);
        }
    }

    static void writeZip(File manifest, File settings, File appState, File database, File files, File output)
            throws IOException {
        try (FileOutputStream fileOutput = new FileOutputStream(output, false);
             BufferedOutputStream buffered = new BufferedOutputStream(fileOutput);
             ZipOutputStream zip = new ZipOutputStream(buffered)) {
            addFile(zip, manifest, MANIFEST);
            addFile(zip, settings, SETTINGS);
            addFile(zip, appState, APP_STATE);
            addFile(zip, database, DATABASE);
            for (String folder : BillingFiles.FOLDERS) {
                ZipEntry directory = new ZipEntry(folder + "/");
                directory.setTime(0);
                zip.putNextEntry(directory);
                zip.closeEntry();
            }
            List<File> entries = new ArrayList<>();
            for (String folder : BillingFiles.FOLDERS) collectFiles(new File(files, folder), entries);
            Collections.sort(entries, (left, right) -> left.getAbsolutePath().compareTo(right.getAbsolutePath()));
            for (File file : entries) {
                String name = relative(files, file);
                checkBillingPath(name);
                addFile(zip, file, name);
            }
            zip.finish();
            buffered.flush();
            fileOutput.getFD().sync();
        }
    }

    static Payload extractFull(File archive, File destination) throws IOException {
        int fileCount = 0;
        boolean databaseSeen = false;
        Set<String> requiredFiles = new HashSet<>();
        Set<String> requiredDirectories = new HashSet<>();
        Set<String> names = new HashSet<>();
        try (ZipFile zip = new ZipFile(archive)) {
            if (zip.size() > MAX_ENTRIES) throw new IOException("Backup has too many entries");
            long total = 0;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = safeEntryName(entry.getName(), entry.isDirectory());
                if (!names.add(name)) throw new IOException("Duplicate backup entry");
                long size = entry.getSize();
                long compressed = entry.getCompressedSize();
                if (size > MAX_FILE_BYTES || size > MAX_EXTRACTED_BYTES - total) {
                    throw new IOException("Backup entry is too large");
                }
                if (size >= 0) total += size;
                if (size > 1024 && compressed >= 0 && size > compressed * (long) MAX_COMPRESSION_RATIO) {
                    throw new IOException("Backup compression ratio is unsafe");
                }
                if (entry.isDirectory()) {
                    if (!FOLDERS.contains(name)) throw new IOException("Unexpected full-backup directory");
                    requiredDirectories.add(name);
                    continue;
                }
                if (MANIFEST.equals(name) || SETTINGS.equals(name) || APP_STATE.equals(name)) {
                    if (size > 1024 * 1024) throw new IOException("Full-backup metadata is too large");
                    requiredFiles.add(name);
                } else if (DATABASE.equals(name)) {
                    if (databaseSeen || size > MAX_DATABASE_BYTES) throw new IOException("Invalid backup database");
                    databaseSeen = true;
                    requiredFiles.add(name);
                } else {
                    checkBillingPath(name);
                    fileCount++;
                }
            }
            if (!requiredFiles.containsAll(new HashSet<>(Arrays.asList(MANIFEST, SETTINGS, APP_STATE, DATABASE)))) {
                throw new IOException("Full backup is incomplete");
            }
            if (!requiredDirectories.equals(FOLDERS)) throw new IOException("Full backup attachment tree is incomplete");

            Payload payload = new Payload(destination, fileCount);
            entries = zip.entries();
            long extractedTotal = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = safeEntryName(entry.getName(), false);
                File target;
                if (MANIFEST.equals(name) || SETTINGS.equals(name) || APP_STATE.equals(name) || DATABASE.equals(name)) {
                    target = new File(destination, name);
                } else {
                    target = new File(payload.files, name);
                }
                File parent = target.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot extract full backup");
                String canonicalParent = parent.getCanonicalPath();
                String allowedParent = target.getParentFile().equals(destination)
                        ? destination.getCanonicalPath() : payload.files.getCanonicalPath();
                if (!canonicalParent.startsWith(allowedParent + File.separator)
                        && !canonicalParent.equals(allowedParent)) {
                    throw new IOException("Unsafe backup destination");
                }
                long maximum = Math.min(DATABASE.equals(name) ? MAX_DATABASE_BYTES : MAX_FILE_BYTES,
                        MAX_EXTRACTED_BYTES - extractedTotal);
                try (InputStream input = new BufferedInputStream(zip.getInputStream(entry));
                     FileOutputStream output = new FileOutputStream(target, false)) {
                    long written = copy(input, output, maximum);
                    output.flush();
                    output.getFD().sync();
                    extractedTotal += written;
                    if (entry.getSize() >= 0 && written != entry.getSize()) {
                        throw new IOException("Truncated backup entry");
                    }
                }
            }
            return payload;
        } catch (IllegalArgumentException error) {
            throw new IOException("Malformed backup ZIP", error);
        }
    }

    static String readUtf8(File file, long maximum) throws IOException {
        if (!file.isFile() || file.length() == 0 || file.length() > maximum) {
            throw new IOException("Invalid backup metadata size");
        }
        byte[] bytes = Files.readAllBytes(file.toPath());
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException error) {
            throw new IOException("Backup metadata is not valid UTF-8", error);
        }
    }

    private static String safeEntryName(String name, boolean directory) throws IOException {
        if (name == null || name.isEmpty() || name.length() > 512 || name.indexOf('\0') >= 0
                || name.indexOf('\\') >= 0 || name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
            throw new IOException("Unsafe backup entry name");
        }
        String normalized = directory && name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        if (normalized.isEmpty()) throw new IOException("Unexpected backup entry");
        String[] parts = normalized.split("/", -1);
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new IOException("Unsafe backup entry path");
            }
        }
        if (!directory && !MANIFEST.equals(normalized) && !SETTINGS.equals(normalized)
                && !APP_STATE.equals(normalized) && !DATABASE.equals(normalized)) {
            checkBillingPath(normalized);
        }
        return normalized;
    }

    private static void checkBillingPath(String path) throws IOException {
        String[] parts = path.split("/", -1);
        if (parts.length < 2 || !FOLDERS.contains(parts[0])) {
            throw new IOException("Unexpected billing backup entry");
        }
    }

    private static void addFile(ZipOutputStream zip, File file, String name) throws IOException {
        if (!file.isFile() || Files.isSymbolicLink(file.toPath())) throw new IOException("Invalid backup source file");
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0);
        zip.putNextEntry(entry);
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            copy(input, zip, MAX_FILE_BYTES);
        }
        zip.closeEntry();
    }

    private static void collectFiles(File directory, List<File> output) throws IOException {
        if (!directory.exists()) return;
        if (Files.isSymbolicLink(directory.toPath())) throw new IOException("Symbolic links are not supported");
        File[] children = directory.listFiles();
        if (children == null) throw new IOException("Cannot read backup attachment staging");
        for (File child : children) {
            if (Files.isSymbolicLink(child.toPath())) throw new IOException("Symbolic links are not supported");
            if (child.isDirectory()) collectFiles(child, output);
            else if (child.isFile()) output.add(child);
        }
    }

    private static String relative(File root, File file) throws IOException {
        String base = root.getCanonicalPath() + File.separator;
        String path = file.getCanonicalPath();
        if (!path.startsWith(base)) throw new IOException("File is outside backup staging");
        return path.substring(base.length()).replace(File.separatorChar, '/');
    }

    private static long copy(InputStream input, OutputStream output, long maximum) throws IOException {
        byte[] buffer = new byte[16384];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maximum) throw new IOException("File exceeds the allowed size");
            output.write(buffer, 0, read);
        }
        return total;
    }
}
