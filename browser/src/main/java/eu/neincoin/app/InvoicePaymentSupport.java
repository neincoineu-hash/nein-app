package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class InvoicePaymentSupport {
    public static final class VerifiedPayment {
        public final String signature;
        public final long paidAt;

        private VerifiedPayment(String signature, long paidAt) {
            this.signature = signature;
            this.paidAt = paidAt;
        }
    }

    private InvoicePaymentSupport() {}

    public static ArrayList<String> walletAddresses(Context context) {
        SharedPreferences preferences = WalletBalances.preferences(context);
        ArrayList<String> result = new ArrayList<>();
        for (String address : WalletBalances.allAddresses(preferences)) {
            if (Base58.isSolanaAddress(address) && !result.contains(address)) result.add(address);
        }
        return result;
    }

    public static String walletName(Context context, String address) {
        return WalletBalances.displayName(WalletBalances.preferences(context), address, "Wallet");
    }

    public static boolean isValidAddress(String address) {
        return Base58.isSolanaAddress(address);
    }

    public static String newPaymentReference() {
        return Base58.randomAddress();
    }

    public static String normalizeAmount(String asset, String amount) {
        SolanaPay.Asset parsedAsset = asset(asset);
        String value = amount == null ? "" : amount.trim().replace(',', '.');
        if (!value.matches("[0-9]+(?:\\.[0-9]+)?")) {
            throw new IllegalArgumentException("Amount must be a decimal number");
        }
        BigDecimal decimal = new BigDecimal(value);
        if (decimal.signum() <= 0 || decimal.scale() > parsedAsset.decimals) {
            throw new IllegalArgumentException("Invalid crypto amount");
        }
        return decimal.stripTrailingZeros().toPlainString();
    }

    public static String paymentUri(String recipient, String asset, String amount,
                                    String label, String message, String reference) {
        if (!Base58.isSolanaAddress(reference)) throw new IllegalArgumentException("Invalid payment reference");
        return SolanaPay.createUri(recipient, asset(asset), normalizeAmount(asset, amount),
                label, message, reference);
    }

    public static Bitmap paymentQr(String contents, int size) throws WriterException {
        if (contents == null || contents.isEmpty()) throw new IllegalArgumentException("Empty QR contents");
        if (size < 1) throw new IllegalArgumentException("Invalid QR size");
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 4);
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

    public static VerifiedPayment verifyPayment(String recipient, String asset, String amount, String reference)
            throws IOException {
        SolanaPaymentVerifier.Verification verification = SolanaPaymentVerifier.verify(
                recipient, asset, normalizeAmount(asset, amount), reference);
        return new VerifiedPayment(verification.signature, verification.paidAt);
    }

    private static SolanaPay.Asset asset(String asset) {
        if ("SOL".equals(asset)) return SolanaPay.Asset.SOL;
        if ("NEIN".equals(asset)) return SolanaPay.Asset.NEIN;
        throw new IllegalArgumentException("Unsupported crypto asset");
    }
}
