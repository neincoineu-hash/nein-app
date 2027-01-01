package eu.neincoin.app;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

public final class AppUpdateTest {
    private static final byte[] APK_BYTES = {'P', 'K', 3, 4, 1, 2, 3, 4};
    private static final String APK_SHA256 = "5702eec1ac8168696925fa05d9c3c0d9cc46153618daebfdad8a551907968dea";

    @Rule public final TemporaryFolder temporaryFolder = new TemporaryFolder();
    private final AtomicInteger requests = new AtomicInteger();
    private ServerSocket server;

    @After public void tearDown() throws IOException {
        if (server != null) server.close();
    }

    @Test public void parsesAndNormalizesValidSha256() throws Exception {
        AppUpdate.Release release = AppUpdate.parse(manifest(APK_SHA256.toUpperCase(Locale.ROOT)));
        assertEquals(55, release.versionCode);
        assertEquals("3.9.2", release.versionName);
        assertEquals(APK_SHA256, release.sha256);
    }

    @Test public void rejectsMissingOrMalformedSha256() {
        assertThrows(IOException.class, () -> AppUpdate.parse(manifest(null)));
        assertThrows(IOException.class, () -> AppUpdate.parse(manifest(APK_SHA256.substring(1))));
        assertThrows(IOException.class, () -> AppUpdate.parse(manifest("g" + APK_SHA256.substring(1))));
    }

    @Test public void downloadsVerifiedApkFromMockHttpServer() throws Exception {
        String url = serveApk(APK_BYTES);
        AppUpdate.Release release = new AppUpdate.Release(55, "3.9.2", url, APK_SHA256);
        File directory = new File(temporaryFolder.getRoot(), "updates");

        File apk = AppUpdate.download(directory, release);

        assertEquals(1, requests.get());
        assertEquals(new File(directory, "nein-update.apk"), apk);
        assertArrayEquals(APK_BYTES, Files.readAllBytes(apk.toPath()));
    }

    @Test public void rejectsWrongDownloadedHashBeforeWritingCache() throws Exception {
        String url = serveApk(APK_BYTES);
        AppUpdate.Release release = new AppUpdate.Release(55, "3.9.2", url,
                "0000000000000000000000000000000000000000000000000000000000000000");
        File directory = new File(temporaryFolder.getRoot(), "updates");

        IOException error = assertThrows(IOException.class, () -> AppUpdate.download(directory, release));

        assertEquals("APK SHA-256 mismatch", error.getMessage());
        assertEquals(1, requests.get());
        assertFalse(directory.exists());
    }

    private String serveApk(byte[] data) throws IOException {
        requests.set(0);
        server = new ServerSocket();
        server.bind(new InetSocketAddress("127.0.0.1", 8765));
        Thread worker = new Thread(() -> {
            try (Socket socket = server.accept()) {
                requests.incrementAndGet();
                readHeaders(socket.getInputStream());
                OutputStream output = socket.getOutputStream();
                output.write(("HTTP/1.1 200 OK\r\nContent-Length: " + data.length
                        + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                output.write(data);
                output.flush();
            } catch (IOException ignored) {
            }
        });
        worker.setDaemon(true);
        worker.start();
        return "http://127.0.0.1:8765/nein-android.apk";
    }

    private static void readHeaders(InputStream input) throws IOException {
        int matched = 0;
        while (matched < 4) {
            int value = input.read();
            if (value < 0) throw new IOException("Incomplete HTTP request");
            if ((matched == 0 || matched == 2) && value == '\r') matched++;
            else if ((matched == 1 || matched == 3) && value == '\n') matched++;
            else matched = value == '\r' ? 1 : 0;
        }
    }

    private static String manifest(String sha256) {
        return "{\"schemaVersion\":1,\"versionCode\":55,\"versionName\":\"3.9.2\","
                + "\"apkUrl\":\"https://neincoin.eu/downloads/nein-android.apk\""
                + (sha256 == null ? "" : ",\"sha256\":\"" + sha256 + "\"") + "}";
    }
}
