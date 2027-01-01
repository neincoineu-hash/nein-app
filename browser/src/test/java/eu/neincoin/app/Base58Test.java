package eu.neincoin.app;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;

public final class Base58Test {
    @Test public void encodesKnownValue() {
        assertEquals("JxF12TrwUP45BMd", Base58.encode("Hello World".getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void preservesLeadingZeroes() {
        assertEquals("11", Base58.encode(new byte[]{0, 0}));
        assertEquals("", Base58.encode(new byte[0]));
    }

    @Test public void validatesSolanaAddresses() {
        assertEquals(true, Base58.isSolanaAddress("9CyK7exfYwcbWiH1efxmrgqZ3mzxMaMq8CNnYCiDe188"));
        assertEquals(true, Base58.isSolanaAddress("11111111111111111111111111111111"));
        assertEquals(false, Base58.isSolanaAddress("0OIl-invalid-address"));
        assertEquals(false, Base58.isSolanaAddress("1234"));
        assertEquals(false, Base58.isSolanaAddress(null));
    }
}
