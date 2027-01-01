package eu.neincoin.app;

import android.content.Context;
import android.net.Uri;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

final class AppUpdate {
    private static final String MANIFEST_URL = "https://neincoin.eu/downloads/app-version.json";
    private static final int MAX_APK_BYTES = 50 * 1024 * 1024;

    private AppUpdate() {}

    static Release load() throws IOException {
        return parse(Http.text(MANIFEST_URL, 16 * 1024));
    }

    static Release parse(String value) throws IOException {
        try {
            JSONObject manifest = new JSONObject(value);
            if (manifest.optInt("schemaVersion") != 1) throw new IOException("Unknown update manifest");
            int versionCode = manifest.optInt("versionCode", 0);
            String versionName = manifest.optString("versionName", "").trim();
            String apkUrl = manifest.optString("apkUrl", "").trim();
            String sha256 = manifest.optString("sha256", "").trim();
            if (versionCode <= 0 || !versionName.matches("[0-9]+(\\.[0-9]+){1,3}")) {
                throw new IOException("Invalid update version");
            }
            if (!sha256.matches("[0-9a-fA-F]{64}")) throw new IOException("Invalid APK SHA-256");
            URI uri = URI.create(apkUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !"neincoin.eu".equalsIgnoreCase(uri.getHost())
                    || uri.getPath() == null || !uri.getPath().endsWith(".apk")) {
                throw new IOException("Unsafe APK URL");
            }
            return new Release(versionCode, versionName, apkUrl, sha256.toLowerCase(Locale.ROOT));
        } catch (JSONException | IllegalArgumentException error) {
            throw new IOException("Invalid update manifest", error);
        }
    }

    static File download(Context context, Release release) throws IOException {
        return download(new File(context.getCacheDir(), "updates"), release);
    }

    static File download(File directory, Release release) throws IOException {
        byte[] data = Http.bytes(release.apkUrl, MAX_APK_BYTES);
        if (data.length < 4 || data[0] != 'P' || data[1] != 'K' || data[2] != 3 || data[3] != 4) {
            throw new IOException("Invalid APK");
        }
        if (!release.sha256.equals(sha256(data))) throw new IOException("APK SHA-256 mismatch");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Update storage unavailable");
        File apk = new File(directory, "nein-update.apk");
        try (FileOutputStream output = new FileOutputStream(apk)) {
            output.write(data);
            output.getFD().sync();
        }
        return apk;
    }

    private static String sha256(byte[] data) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder value = new StringBuilder(64);
            for (byte item : digest) value.append(String.format(Locale.ROOT, "%02x", item & 0xff));
            return value.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IOException("SHA-256 unavailable", error);
        }
    }

    static Uri contentUri() {
        return UpdateProvider.apkUri();
    }

    static final class Release {
        final int versionCode;
        final String versionName;
        final String apkUrl;
        final String sha256;

        Release(int versionCode, String versionName, String apkUrl, String sha256) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.sha256 = sha256;
        }

        boolean isNewerThanCurrent() {
            return versionCode > BuildConfig.VERSION_CODE;
        }
    }
}
