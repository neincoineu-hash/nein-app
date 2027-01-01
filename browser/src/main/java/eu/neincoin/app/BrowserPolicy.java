package eu.neincoin.app;

import java.net.URI;
import java.util.Locale;

final class BrowserPolicy {
    private BrowserPolicy() {}

    static boolean isSafeHttpUrl(String value) {
        if (value == null) return false;
        try {
            URI uri = URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) {
                return uri.getRawUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443);
            }
            return BuildConfig.DEBUG && "http".equalsIgnoreCase(uri.getScheme())
                    && "127.0.0.1".equals(uri.getHost()) && uri.getPort() == 8765;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    static String host(String value) {
        if (value == null) return "";
        try {
            String host = URI.create(value).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException error) {
            return "";
        }
    }

    static boolean isAllowedExternalScheme(String value) {
        if (value == null) return false;
        try {
            String scheme = URI.create(value).getScheme();
            if (scheme == null) return false;
            scheme = scheme.toLowerCase(Locale.ROOT);
            return !"http".equals(scheme) && !"https".equals(scheme)
                    && !"javascript".equals(scheme) && !"data".equals(scheme)
                    && !"file".equals(scheme) && !"content".equals(scheme)
                    && !"about".equals(scheme);
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    static boolean isPdf(String value) {
        String path = path(value);
        return path.endsWith(".pdf");
    }

    static boolean isVideo(String value) {
        String path = path(value);
        return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m3u8");
    }

    static boolean isAudio(String value) {
        String path = path(value);
        return path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".aac")
                || path.endsWith(".ogg") || path.endsWith(".wav") || path.endsWith(".flac");
    }

    private static String path(String value) {
        if (value == null) return "";
        try {
            String path = URI.create(value).getPath();
            return path == null ? "" : path.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException error) {
            return "";
        }
    }

    static boolean isSafeDownload(String value) {
        return isSafeHttpUrl(value) && (isPdf(value) || value.toLowerCase(Locale.ROOT).endsWith(".apk"));
    }
}
