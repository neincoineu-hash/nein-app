package eu.neincoin.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class PdfDownloader {
    private static final int MAX_BYTES = 25 * 1024 * 1024;

    private PdfDownloader() {}

    static File download(String url, File directory) throws IOException {
        if (!BrowserPolicy.isPdf(url) || !BrowserPolicy.isSafeHttpUrl(url)) {
            throw new IOException("Unsafe PDF URL");
        }
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cache unavailable");
        String current = url;
        File temporary = null;
        try {
            for (int redirects = 0; redirects < 4; redirects++) {
                HttpURLConnection connection = (HttpURLConnection) new URL(current).openConnection();
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(20000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Accept", "application/pdf");
                connection.setRequestProperty("Accept-Encoding", "identity");
                try {
                    int status = connection.getResponseCode();
                    if (status >= 300 && status < 400) {
                        String location = connection.getHeaderField("Location");
                        if (location == null) throw new IOException("Redirect without location");
                        current = new URL(new URL(current), location).toString();
                        if (!BrowserPolicy.isSafeHttpUrl(current)) throw new IOException("Unsafe redirect");
                        continue;
                    }
                    if (status != 200) throw new IOException("HTTP " + status);
                    if (connection.getContentLengthLong() > MAX_BYTES) throw new IOException("PDF too large");
                    temporary = File.createTempFile("document-", ".part", directory);
                    try (InputStream input = connection.getInputStream();
                         FileOutputStream output = new FileOutputStream(temporary)) {
                        byte[] header = new byte[5];
                        int offset = 0;
                        while (offset < header.length) {
                            int read = input.read(header, offset, header.length - offset);
                            if (read < 0) throw new IOException("Invalid PDF");
                            offset += read;
                        }
                        if (!"%PDF-".equals(new String(header, java.nio.charset.StandardCharsets.US_ASCII))) {
                            throw new IOException("Invalid PDF");
                        }
                        output.write(header);
                        byte[] buffer = new byte[16384];
                        int total = header.length;
                        int read;
                        while ((read = input.read(buffer)) != -1) {
                            total += read;
                            if (total > MAX_BYTES) throw new IOException("PDF too large");
                            output.write(buffer, 0, read);
                        }
                        output.getFD().sync();
                    }
                    File destination = new File(directory, "document.pdf");
                    if (!temporary.renameTo(destination)) throw new IOException("Could not store PDF");
                    return destination;
                } finally {
                    connection.disconnect();
                }
            }
            throw new IOException("Too many redirects");
        } catch (IOException | RuntimeException error) {
            if (temporary != null) temporary.delete();
            throw error;
        }
    }
}
