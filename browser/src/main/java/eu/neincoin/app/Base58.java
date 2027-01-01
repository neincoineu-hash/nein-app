package eu.neincoin.app;

import java.math.BigInteger;
import java.security.SecureRandom;

final class Base58 {
    private static final String ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";
    private static final BigInteger BASE = BigInteger.valueOf(58);

    private Base58() {}

    static String encode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        BigInteger value = new BigInteger(1, bytes);
        StringBuilder result = new StringBuilder();
        while (value.signum() > 0) {
            BigInteger[] division = value.divideAndRemainder(BASE);
            result.append(ALPHABET.charAt(division[1].intValue()));
            value = division[0];
        }
        for (byte valueByte : bytes) {
            if (valueByte != 0) break;
            result.append('1');
        }
        return result.reverse().toString();
    }

    static String randomAddress() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return encode(bytes);
    }

    static byte[] decode(String text) {
        if (text == null) throw new IllegalArgumentException("Missing Base58 value");
        BigInteger value = BigInteger.ZERO;
        int leadingZeroes = 0;
        boolean leading = true;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            int digit = ALPHABET.indexOf(character);
            if (digit < 0) throw new IllegalArgumentException("Invalid Base58 character");
            value = value.multiply(BASE).add(BigInteger.valueOf(digit));
            if (leading && character == '1') leadingZeroes++;
            else leading = false;
        }
        byte[] significant = value.signum() == 0 ? new byte[0] : value.toByteArray();
        int offset = significant.length > 0 && significant[0] == 0 ? 1 : 0;
        byte[] decoded = new byte[leadingZeroes + significant.length - offset];
        System.arraycopy(significant, offset, decoded, leadingZeroes, significant.length - offset);
        if (!encode(decoded).equals(text)) throw new IllegalArgumentException("Non-canonical Base58 value");
        return decoded;
    }

    static byte[] decodeAddress(String text) {
        if (text == null || text.length() < 32 || text.length() > 44) {
            throw new IllegalArgumentException("Invalid Solana address");
        }
        byte[] decoded = decode(text);
        if (decoded.length != 32) throw new IllegalArgumentException("Invalid Solana address");
        return decoded;
    }

    static boolean isSolanaAddress(String text) {
        try {
            decodeAddress(text);
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }
}
