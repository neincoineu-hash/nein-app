package eu.neincoin.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class NftMediaTest {
    @Test public void keepsSafeHttpsUrls() {
        String url = "https://cdn.neincoin.eu/nft/image.png?size=large";
        assertEquals(url, NftMedia.normalizeUri(url));
        assertTrue(NftMedia.isPublicHttpUrl(url));
        assertTrue(NftMedia.isPublicHttpUrl("https://8.8.8.8/image.png"));
        assertTrue(NftMedia.isPublicHttpUrl("https://[2001:4860:4860::8888]/image.png"));
        assertTrue(NftMedia.isPublicHttpUrl("https://cdn.neincoin.eu:8443/image.png"));
    }

    @Test public void normalizesIpfsAndArweaveUris() {
        assertEquals("https://ipfs.io/ipfs/QmYwAPJzv5CZsnAzt8auVZRnGiGh6h4z4h2Y6k5Y2YkYkY/path/image.png",
                NftMedia.normalizeUri("ipfs://QmYwAPJzv5CZsnAzt8auVZRnGiGh6h4z4h2Y6k5Y2YkYkY/path/image.png"));
        assertEquals("https://ipfs.io/ipfs/bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/image.png?download=1",
                NftMedia.normalizeUri("ipfs://bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/image.png?download=1"));
        assertEquals("https://arweave.net/Tx_123-abc", NftMedia.normalizeUri("ar://Tx_123-abc"));
    }

    @Test public void rejectsUnsafeSchemesCredentialsAndFragments() {
        String[] values = {null, "", "http://cdn.neincoin.eu/image.png", "javascript:alert(1)",
                "data:image/png;base64,AAAA", "file:///sdcard/image.png", "ftp://cdn.neincoin.eu/image.png",
                "ipfs:/bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/image.png",
                "https://user:password@cdn.neincoin.eu/image.png", "https://@cdn.neincoin.eu/image.png",
                "https://cdn.neincoin.eu/image.png#fragment", "ipfs://CID/image.png#fragment",
                "ar://transaction#fragment", "https:///missing-host", "https://cdn_neincoin.eu/image.png",
                "https://cdn.neincoin.eu:99999/image.png"};
        for (String value : values) assertEquals("", NftMedia.normalizeUri(value));
    }

    @Test public void rejectsLocalPrivateAndReservedIpv4Hosts() {
        String[] hosts = {"localhost", "wallet.localhost", "printer.local", "service.internal",
                "127.0.0.1", "10.0.0.8", "100.64.0.1", "169.254.1.1", "172.16.0.1", "172.31.255.255",
                "192.168.1.20", "192.0.0.1", "192.0.2.10", "198.18.0.1", "198.51.100.2",
                "203.0.113.4", "224.0.0.1", "255.255.255.255", "0.0.0.0", "2130706433", "127.1",
                "0177.0.0.1", "0x7f.0.0.1"};
        for (String host : hosts) assertFalse(host, NftMedia.isPublicHttpUrl("https://" + host + "/image.png"));
    }

    @Test public void rejectsLocalPrivateAndReservedIpv6Hosts() {
        String[] hosts = {"::", "::1", "fc00::1", "fd12::1", "fe80::1", "fec0::1", "ff02::1",
                "2001:db8::1", "2001:2::1", "100::1", "::ffff:127.0.0.1", "::ffff:10.0.0.1",
                "::192.168.1.1", "fe80::1%25wlan0"};
        for (String host : hosts) assertFalse(host, NftMedia.isPublicHttpUrl("https://[" + host + "]/image.png"));
        assertTrue(NftMedia.isPublicHttpUrl("https://[::ffff:8.8.8.8]/image.png"));
    }

    @Test public void rejectsMalformedGatewayIdentifiers() {
        assertEquals("", NftMedia.normalizeUri("ipfs://user@CID/image.png"));
        assertEquals("", NftMedia.normalizeUri("ipfs://CID:443/image.png"));
        assertEquals("", NftMedia.normalizeUri("ar://user@transaction"));
        assertEquals("", NftMedia.normalizeUri("ar://transaction:443"));
        assertEquals("", NftMedia.normalizeUri("ipfs:///image.png"));
    }
}
