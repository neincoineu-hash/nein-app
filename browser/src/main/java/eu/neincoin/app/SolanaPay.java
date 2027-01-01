package eu.neincoin.app;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

final class SolanaPay {
    static final String NEIN_MINT = "9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188";

    enum Asset {
        SOL(9),
        NEIN(6);

        final int decimals;

        Asset(int decimals) {
            this.decimals = decimals;
        }
    }

    static final class Transfer {
        final String originalUri;
        final String address;
        final Asset asset;
        final String amount;
        final String reference;
        final String label;
        final String message;
        final String memo;

        private Transfer(String originalUri, String address, Asset asset, String amount,
                         String reference, String label, String message, String memo) {
            this.originalUri = originalUri;
            this.address = address;
            this.asset = asset;
            this.amount = amount;
            this.reference = reference;
            this.label = label;
            this.message = message;
            this.memo = memo;
        }
    }

    private SolanaPay() {}

    static String createUri(String address, Asset asset, String amount, String label, String message) {
        return createUri(address, asset, amount, label, message, "");
    }

    static String createUri(String address, Asset asset, String amount, String label, String message,
                            String reference) {
        if (!Base58.isSolanaAddress(address)) throw new IllegalArgumentException("Invalid Solana address");
        if (asset == null) throw new IllegalArgumentException("Missing asset");
        if (reference != null && !reference.isEmpty() && !Base58.isSolanaAddress(reference)) {
            throw new IllegalArgumentException("Invalid Solana Pay reference");
        }
        StringBuilder uri = new StringBuilder("solana:").append(address);
        String normalizedAmount = normalizeAmount(amount, asset.decimals);
        boolean hasQuery = false;
        if (!normalizedAmount.isEmpty()) {
            uri.append("?amount=").append(encode(normalizedAmount));
            hasQuery = true;
        }
        if (asset == Asset.NEIN) {
            uri.append(hasQuery ? '&' : '?').append("spl-token=").append(encode(NEIN_MINT));
            hasQuery = true;
        }
        if (label != null && !label.isEmpty()) {
            uri.append(hasQuery ? '&' : '?').append("label=").append(encode(label));
            hasQuery = true;
        }
        if (message != null && !message.isEmpty()) {
            uri.append(hasQuery ? '&' : '?').append("message=").append(encode(message));
            hasQuery = true;
        }
        if (reference != null && !reference.isEmpty()) {
            uri.append(hasQuery ? '&' : '?').append("reference=").append(encode(reference));
        }
        return uri.toString();
    }

    static Transfer parseTransferUri(String uri) {
        if (uri == null || uri.isEmpty() || uri.length() > 2048 || !uri.startsWith("solana:")) {
            throw invalidUri();
        }
        if (uri.indexOf('#') >= 0) throw invalidUri();
        String rest = uri.substring("solana:".length());
        int queryStart = rest.indexOf('?');
        String address = queryStart < 0 ? rest : rest.substring(0, queryStart);
        if (!Base58.isSolanaAddress(address)) throw invalidUri();
        String amount = "";
        String mint = "";
        String reference = "";
        String label = "";
        String message = "";
        String memo = "";
        HashSet<String> names = new HashSet<>();
        if (queryStart >= 0) {
            String query = rest.substring(queryStart + 1);
            if (!query.isEmpty()) {
                for (String parameter : query.split("&", -1)) {
                    int separator = parameter.indexOf('=');
                    String rawName = separator < 0 ? parameter : parameter.substring(0, separator);
                    String rawValue = separator < 0 ? "" : parameter.substring(separator + 1);
                    String name = decode(rawName);
                    if (!names.add(name)) throw invalidUri();
                    String value = decode(rawValue);
                    switch (name) {
                        case "amount":
                            amount = value;
                            break;
                        case "spl-token":
                            mint = value;
                            break;
                        case "reference":
                            if (!Base58.isSolanaAddress(value)) throw invalidUri();
                            reference = value;
                            break;
                        case "label":
                            label = value;
                            break;
                        case "message":
                            message = value;
                            break;
                        case "memo":
                            memo = value;
                            break;
                        default:
                            throw invalidUri();
                    }
                }
            }
        }
        Asset asset = Asset.SOL;
        if (names.contains("spl-token")) {
            if (!NEIN_MINT.equals(mint)) throw invalidUri();
            asset = Asset.NEIN;
        }
        if (names.contains("amount")
                && (amount.isEmpty() || !amount.equals(amount.trim()))) throw invalidUri();
        String normalizedAmount = amount.isEmpty() ? "" : normalizeAmount(amount, asset.decimals);
        return new Transfer(uri, address, asset, normalizedAmount, reference, label, message, memo);
    }

    private static IllegalArgumentException invalidUri() {
        return new IllegalArgumentException("Invalid Solana Pay transfer URI");
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (IllegalArgumentException | UnsupportedEncodingException error) {
            throw invalidUri();
        }
    }

    static Bitmap qrBitmap(String contents, int size) throws WriterException {
        if (contents == null || contents.isEmpty()) throw new IllegalArgumentException("Empty QR contents");
        if (size < 1) throw new IllegalArgumentException("Invalid QR size");
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 1);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        BitMatrix matrix = new QRCodeWriter().encode(contents, BarcodeFormat.QR_CODE, size, size, hints);
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            int offset = y * size;
            for (int x = 0; x < size; x++) {
                pixels[offset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size);
        return bitmap;
    }

    private static String normalizeAmount(String amount, int decimals) {
        if (amount == null || amount.trim().isEmpty()) return "";
        String value = amount.trim();
        if (!value.matches("[0-9]+(?:\\.[0-9]+)?")) {
            throw new IllegalArgumentException("Amount must be a decimal number");
        }
        BigDecimal decimal;
        try {
            decimal = new BigDecimal(value);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Invalid amount", error);
        }
        if (decimal.signum() <= 0) throw new IllegalArgumentException("Amount must be positive");
        if (decimal.scale() > decimals) throw new IllegalArgumentException("Too many decimal places");
        return decimal.stripTrailingZeros().toPlainString();
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException error) {
            throw new AssertionError(error);
        }
    }
}
