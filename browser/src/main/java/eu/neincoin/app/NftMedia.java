package eu.neincoin.app;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class NftMedia {
    private NftMedia() {}

    static String normalizeUri(String value) {
        if (value == null || value.isEmpty()) return "";
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (scheme == null) return "";
            if ("https".equalsIgnoreCase(scheme)) return isPublicHttpUrl(value) ? value : "";
            if ("ipfs".equalsIgnoreCase(scheme)) return gatewayUri(uri, "https://ipfs.io/ipfs/", true);
            if ("ar".equalsIgnoreCase(scheme)) return gatewayUri(uri, "https://arweave.net/", false);
            return "";
        } catch (URISyntaxException | IllegalArgumentException error) {
            return "";
        }
    }

    static boolean isPublicHttpUrl(String value) {
        if (value == null || value.isEmpty()) return false;
        try {
            URI uri = new URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.isOpaque()) return false;
            if (uri.getRawUserInfo() != null || uri.getRawFragment() != null) return false;
            if (uri.getPort() < -1 || uri.getPort() > 65535) return false;
            String host = uri.getHost();
            if (host == null || host.isEmpty()) return false;
            return isPublicHost(host);
        } catch (URISyntaxException | IllegalArgumentException error) {
            return false;
        }
    }

    private static String gatewayUri(URI uri, String gateway, boolean ipfs) {
        if (uri.isOpaque() || uri.getRawFragment() != null || uri.getRawUserInfo() != null) return "";
        String identifier = uri.getRawAuthority();
        if (identifier == null || identifier.length() < 2 || identifier.length() > 128) return "";
        String pattern = ipfs ? "[A-Za-z0-9]+" : "[A-Za-z0-9_-]+";
        if (!identifier.matches(pattern)) return "";
        String path = uri.getRawPath();
        if (path == null) path = "";
        String query = uri.getRawQuery();
        return gateway + identifier + path + (query == null ? "" : "?" + query);
    }

    private static boolean isPublicHost(String value) {
        String host = value.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.isEmpty() || host.length() > 253 || host.indexOf('%') >= 0) return false;
        if (host.startsWith("[") && host.endsWith("]")) {
            byte[] address = ipv6(host.substring(1, host.length() - 1));
            return address != null && isPublicIpv6(address);
        }
        if (host.indexOf(':') >= 0) return false;
        byte[] ipv4 = ipv4(host);
        if (ipv4 != null) return isPublicIpv4(ipv4);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home")
                || host.endsWith(".invalid") || host.endsWith(".test") || host.endsWith(".example")) {
            return false;
        }
        String[] labels = host.split("\\.", -1);
        if (labels.length < 2 || digits(labels[labels.length - 1])) return false;
        for (String label : labels) {
            if (label.isEmpty() || label.length() > 63 || !asciiLetterOrDigit(label.charAt(0))
                    || !asciiLetterOrDigit(label.charAt(label.length() - 1))) return false;
            for (int index = 1; index < label.length() - 1; index++) {
                char character = label.charAt(index);
                if (!asciiLetterOrDigit(character) && character != '-') return false;
            }
        }
        return true;
    }

    private static boolean asciiLetterOrDigit(char value) {
        return value >= 'a' && value <= 'z' || value >= '0' && value <= '9';
    }

    private static boolean digits(String value) {
        if (value.isEmpty()) return false;
        for (int index = 0; index < value.length(); index++) {
            if (value.charAt(index) < '0' || value.charAt(index) > '9') return false;
        }
        return true;
    }

    private static byte[] ipv4(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) return null;
        byte[] address = new byte[4];
        for (int index = 0; index < parts.length; index++) {
            String part = parts[index];
            if (part.isEmpty() || part.length() > 3 || !digits(part)) return null;
            if (part.length() > 1 && part.charAt(0) == '0') return null;
            int number;
            try {
                number = Integer.parseInt(part);
            } catch (NumberFormatException error) {
                return null;
            }
            if (number > 255) return null;
            address[index] = (byte) number;
        }
        return address;
    }

    private static boolean isPublicIpv4(byte[] address) {
        int first = address[0] & 255;
        int second = address[1] & 255;
        int third = address[2] & 255;
        if (first == 0 || first == 10 || first == 127 || first >= 224) return false;
        if (first == 100 && second >= 64 && second <= 127) return false;
        if (first == 169 && second == 254) return false;
        if (first == 172 && second >= 16 && second <= 31) return false;
        if (first == 192 && second == 168) return false;
        if (first == 192 && second == 0 && (third == 0 || third == 2)) return false;
        if (first == 192 && second == 88 && third == 99) return false;
        if (first == 198 && (second == 18 || second == 19)) return false;
        if (first == 198 && second == 51 && third == 100) return false;
        if (first == 203 && second == 0 && third == 113) return false;
        return true;
    }

    private static byte[] ipv6(String value) {
        if (value.isEmpty() || value.indexOf('%') >= 0) return null;
        String expanded = value;
        if (value.indexOf('.') >= 0) {
            int colon = value.lastIndexOf(':');
            if (colon < 0) return null;
            byte[] embedded = ipv4(value.substring(colon + 1));
            if (embedded == null) return null;
            int high = (embedded[0] & 255) << 8 | embedded[1] & 255;
            int low = (embedded[2] & 255) << 8 | embedded[3] & 255;
            expanded = value.substring(0, colon + 1) + Integer.toHexString(high) + ":" + Integer.toHexString(low);
        }
        String[] halves = expanded.split("::", -1);
        if (halves.length > 2) return null;
        List<Integer> left = ipv6Groups(halves[0]);
        List<Integer> right = halves.length == 2 ? ipv6Groups(halves[1]) : new ArrayList<>();
        if (left == null || right == null) return null;
        int count = left.size() + right.size();
        if (halves.length == 1 ? count != 8 : count >= 8) return null;
        List<Integer> groups = new ArrayList<>(left);
        if (halves.length == 2) {
            for (int index = count; index < 8; index++) groups.add(0);
            groups.addAll(right);
        }
        byte[] address = new byte[16];
        for (int index = 0; index < 8; index++) {
            int group = groups.get(index);
            address[index * 2] = (byte) (group >>> 8);
            address[index * 2 + 1] = (byte) group;
        }
        return address;
    }

    private static List<Integer> ipv6Groups(String value) {
        List<Integer> groups = new ArrayList<>();
        if (value.isEmpty()) return groups;
        String[] parts = value.split(":", -1);
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 4) return null;
            for (int index = 0; index < part.length(); index++) {
                if (Character.digit(part.charAt(index), 16) < 0) return null;
            }
            groups.add(Integer.parseInt(part, 16));
        }
        return groups;
    }

    private static boolean isPublicIpv6(byte[] address) {
        int first = address[0] & 255;
        int second = address[1] & 255;
        boolean allZero = true;
        for (byte value : address) {
            if (value != 0) {
                allZero = false;
                break;
            }
        }
        if (allZero) return false;
        boolean loopback = true;
        for (int index = 0; index < 15; index++) {
            if (address[index] != 0) {
                loopback = false;
                break;
            }
        }
        if (loopback && address[15] == 1) return false;
        if ((first & 254) == 252 || first == 254 && (second & 192) == 128
                || first == 254 && (second & 192) == 192 || first == 255) return false;
        if (first == 32 && second == 1 && (address[2] & 255) == 13 && (address[3] & 255) == 184) return false;
        if (first == 32 && second == 1 && (address[2] & 255) == 0 && (address[3] & 255) == 2) return false;
        if (first == 32 && second == 1 && (address[2] & 255) == 0
                && ((address[3] & 255) == 16 || (address[3] & 255) == 32)) return false;
        if (first == 1 && second == 0 && allZero(address, 2, 8)) return false;
        if (first == 0 && second == 100 && (address[2] & 255) == 255 && (address[3] & 255) == 155
                && (address[4] & 255) == 0 && (address[5] & 255) == 1) return false;
        if (first == 63 && (second & 240) == 255 || first == 95 && second == 0) return false;
        boolean mapped = allZero(address, 0, 10) && (address[10] & 255) == 255 && (address[11] & 255) == 255;
        boolean compatible = allZero(address, 0, 12);
        if (mapped || compatible) {
            byte[] embedded = new byte[]{address[12], address[13], address[14], address[15]};
            return isPublicIpv4(embedded);
        }
        if (first == 0 && second == 100 && (address[2] & 255) == 255 && (address[3] & 255) == 155
                && allZero(address, 4, 12)) {
            byte[] embedded = new byte[]{address[12], address[13], address[14], address[15]};
            return isPublicIpv4(embedded);
        }
        return true;
    }

    private static boolean allZero(byte[] values, int start, int end) {
        for (int index = start; index < end; index++) {
            if (values[index] != 0) return false;
        }
        return true;
    }
}
